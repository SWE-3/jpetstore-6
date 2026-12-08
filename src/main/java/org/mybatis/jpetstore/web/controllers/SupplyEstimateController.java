/*
 *    Copyright 2010-2026 the original author or authors.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
package org.mybatis.jpetstore.web.controllers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.service.ItemSalePolicy;
import org.mybatis.jpetstore.service.ItemSalePolicy.Status;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.SupplyCartService;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCartService.Result;
import org.mybatis.jpetstore.service.SupplyCartService.Selection;
import org.mybatis.jpetstore.service.SupplyEstimateService;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.jpetstore.service.SupplyEstimateService.Line;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/adopt")
public class SupplyEstimateController {

  private static final String QUANTITY_PREFIX = "additionalQuantity.";
  private static final String ITEM_PREFIX = "cartItem.";
  private static final String PRICE_PREFIX = "cartPrice.";
  private final RecommendationService recommendations;
  private final SupplyEstimateService estimates;
  private final ItemSalePolicy salePolicy;
  private final SupplyCartService supplyCart;

  public SupplyEstimateController(RecommendationService recommendations, SupplyEstimateService estimates,
      ItemSalePolicy salePolicy, SupplyCartService supplyCart) {
    this.recommendations = recommendations;
    this.estimates = estimates;
    this.salePolicy = salePolicy;
    this.supplyCart = supplyCart;
  }

  @GetMapping("/supplies")
  public String show(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) {
    return render(request, response, model, redirect, false);
  }

  @PostMapping("/supplies")
  public String requote(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) {
    return render(request, response, model, redirect, true);
  }

  @PostMapping("/cart/items")
  public String addToCart(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) {
    response.setHeader("Cache-Control", "no-store");
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = AdoptionSession.flow(session);
    String token = AdoptionSession.csrfToken(session);
    if (flow == null || token == null) {
      redirect.addFlashAttribute("adoptNotice", "입양 세션이 만료되었습니다. 생활 조건부터 다시 진행해 주세요.");
      return "redirect:/adopt/conditions";
    }
    if (!token.equals(singleParameter(request, "csrfToken"))) {
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      model.addAttribute("cartError", "요청을 확인할 수 없습니다. 준비물 화면을 다시 열고 시도해 주세요.");
      return render(request, response, model, redirect, false);
    }
    if (flow.getSelectedAnimalId() == null
        || !flow.getRevision().toString().equals(singleParameter(request, "revision"))) {
      return recover(redirect);
    }

    Optional<Map<String, Integer>> quantities = readQuantities(request.getParameterMap());
    UUID requestId = parseRequestId(singleParameter(request, "cartRequestId"));
    List<Selection> selections = quantities.isPresent() && requestId != null ? readSelections(request, quantities.get())
        : Collections.emptyList();
    if (selections.isEmpty()) {
      response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
      model.addAttribute("cartError",
          quantities.isPresent() ? "장바구니에 담을 준비물과 상품 정보를 확인해 주세요." : cartMessage(Code.INVALID_QUANTITY));
      return render(request, response, model, redirect, true);
    }

    Result result = supplyCart.add(session,
        new SupplyCartService.Request(requestId, flow.getRevision(), flow.getSelectedAnimalId(), selections));
    if (result.code == Code.ADDED || result.code == Code.ALREADY_ADDED) {
      redirect.addFlashAttribute("supplyCartNotice",
          result.code == Code.ADDED ? "선택한 준비물을 장바구니에 담았습니다." : "이미 반영된 요청입니다. 준비물을 중복으로 담지 않았습니다.");
      return "redirect:/cart";
    }
    if (result.code == Code.INVALID_FLOW) {
      return recover(redirect);
    }

    response.setStatus(result.code == Code.INVALID_QUANTITY || result.code == Code.INVALID_REQUEST
        || result.code == Code.DUPLICATE_ITEM ? HttpServletResponse.SC_BAD_REQUEST : HttpServletResponse.SC_CONFLICT);
    model.addAttribute("cartError", cartMessage(result.code));
    model.addAttribute("cartErrorItem", result.itemId);
    if (result.code == Code.PRICE_CONFIRMATION_REQUIRED) {
      addPriceConfirmation(model, selections, result);
    }
    return render(request, response, model, redirect, true);
  }

  private String render(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect, boolean submitted) {
    response.setHeader("Cache-Control", "no-store");
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = AdoptionSession.flow(session);
    String token = AdoptionSession.csrfToken(session);
    if (flow == null || token == null) {
      return "redirect:/adopt/conditions";
    }
    if (submitted && (!token.equals(request.getParameter("csrfToken"))
        || !flow.getRevision().toString().equals(request.getParameter("revision")))) {
      return recover(redirect);
    }
    String animalId = flow.getSelectedAnimalId();
    if (animalId == null) {
      return recover(redirect);
    }
    Candidate selected = recommendations.recommend(flow.getConditions()).getCandidates().stream()
        .filter(candidate -> Objects.equals(animalId, candidate.getProduct().getProductId())).findFirst().orElse(null);
    if (selected == null) {
      return recover(redirect);
    }

    Map<String, Integer> additions = Collections.emptyMap();
    Optional<Estimate> estimate = Optional.empty();
    if (submitted) {
      Optional<Map<String, Integer>> quantities = readQuantities(request.getParameterMap());
      if (quantities.isPresent()) {
        additions = quantities.get();
        estimate = estimates.quoteUnitPrices(session, flow.getRevision(), animalId, readOwned(request), additions,
            readChosen(request));
        if (estimate.isPresent()) {
          Map<String, String> selectedItems = new HashMap<>();
          String[] selectedIds = request.getParameterValues("cartSupplyIds");
          if (selectedIds != null) {
            for (String id : selectedIds) {
              selectedItems.put(id, singleParameter(request, ITEM_PREFIX + id));
            }
          }
          model.addAttribute("cartSelectedItems", selectedItems);
        }
      }
      if (!estimate.isPresent()) {
        if (!model.containsAttribute("cartError")) {
          response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        }
        model.asMap().remove("cartConfirmation");
        model.addAttribute("supplyError", "현재 준비물의 보유 여부와 추가 구매 개수를 확인해 주세요. 기본값으로 다시 표시합니다.");
        additions = Collections.emptyMap();
      }
    }
    if (!estimate.isPresent()) {
      estimate = estimates.quoteUnitPrices(session, flow.getRevision(), animalId, Collections.emptySet(),
          Collections.emptyMap());
    }

    Map<String, Status> saleStatuses = new HashMap<>();
    Map<String, Status> statusesByCode = new HashMap<>();
    if (estimate.isPresent()) {
      for (Line line : estimate.get().getLines()) {
        String code = line.getSaleStatusCode();
        if (code != null) {
          saleStatuses.put(line.getSupplyId(), statusesByCode.computeIfAbsent(code, salePolicy::statusOf));
        }
      }
    }
    AdoptionFlow current = AdoptionSession.flow(request.getSession(false));
    if (current == null || !current.matchesSelection(flow.getRevision(), animalId)) {
      return recover(redirect);
    }
    model.addAttribute("adoptPage", true);
    model.addAttribute("animalName", selected.getProduct().getName());
    model.addAttribute("animalId", animalId);
    model.addAttribute("estimate", estimate.orElse(null));
    model.addAttribute("supplyOptions", estimate.map(estimates::options).orElse(null));
    model.addAttribute("additionalQuantities", additions);
    model.addAttribute("saleStatuses", saleStatuses);
    model.addAttribute("csrfToken", token);
    model.addAttribute("revision", flow.getRevision());
    model.addAttribute("cartRequestId", UUID.randomUUID());
    return "adopt/Supplies";
  }

  private static Map<String, String> readChosen(HttpServletRequest request) {
    Map<String, String> chosen = new HashMap<>();
    request.getParameterMap().forEach((name, values) -> {
      if (name.startsWith(ITEM_PREFIX) && values.length == 1) {
        chosen.put(name.substring(ITEM_PREFIX.length()), values[0]);
      }
    });
    return chosen;
  }

  private static Set<String> readOwned(HttpServletRequest request) {
    String[] owned = request.getParameterValues("ownedIds");
    return owned == null ? Collections.emptySet() : new HashSet<>(Arrays.asList(owned));
  }

  private static List<Selection> readSelections(HttpServletRequest request, Map<String, Integer> additions) {
    String[] ids = request.getParameterValues("cartSupplyIds");
    if (ids == null) {
      return Collections.emptyList();
    }
    Set<String> owned = readOwned(request);
    List<Selection> selections = new ArrayList<>();
    for (String id : ids) {
      String itemId = singleParameter(request, ITEM_PREFIX + id);
      String price = singleParameter(request, PRICE_PREFIX + id);
      if (owned.contains(id) || itemId == null || price == null
          || !price.isEmpty() && !price.matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
        return Collections.emptyList();
      }
      BigDecimal quantity = BigDecimal.valueOf(1L + additions.getOrDefault(id, 0));
      selections.add(new Selection(id, itemId, quantity, price.isEmpty() ? null : new BigDecimal(price)));
    }
    return selections;
  }

  private static String singleParameter(HttpServletRequest request, String name) {
    String[] values = request.getParameterValues(name);
    return values != null && values.length == 1 ? values[0] : null;
  }

  private static UUID parseRequestId(String value) {
    if (value == null || value.length() != 36) {
      return null;
    }
    try {
      UUID id = UUID.fromString(value);
      return id.toString().equalsIgnoreCase(value) ? id : null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static void addPriceConfirmation(Model model, List<Selection> selections, Result result) {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Selection selection : selections) {
      boolean changed = result.itemId.equals(selection.itemId);
      BigDecimal price = changed ? result.latest.listPrice : selection.confirmedPrice;
      Map<String, Object> row = new HashMap<>();
      row.put("supplyId", selection.supplyId);
      row.put("itemId", selection.itemId);
      row.put("quantity", selection.quantity);
      row.put("priorPrice", selection.confirmedPrice);
      row.put("price", price);
      row.put("changed", changed);
      rows.add(row);
    }
    model.addAttribute("cartConfirmation", rows);
  }

  private static String cartMessage(Code code) {
    switch (code) {
      case PRICE_CONFIRMATION_REQUIRED:
        return "현재 단가를 다시 확인해 주세요. 아직 장바구니에 담지 않았습니다.";
      case CART_ITEM_CONFLICT:
        return "장바구니에 담긴 같은 상품의 단가 또는 정보가 현재 상품과 다릅니다. 기존 장바구니에서 상품을 확인해 주세요.";
      case OUT_OF_STOCK:
        return "품절된 상품이 있어 선택한 준비물을 담지 못했습니다.";
      case INSUFFICIENT_STOCK:
        return "이미 장바구니에 담긴 수량을 포함하면 재고가 부족합니다. 구매 수량을 확인해 주세요.";
      case STOCK_UNKNOWN:
        return "현재 재고를 확인할 수 없습니다.";
      case NOT_FOR_SALE:
        return "현재 판매할 수 없는 상품입니다.";
      case SALE_POLICY_UNCONFIRMED:
        return "상품의 판매 상태가 아직 확정되지 않았습니다.";
      case UNAPPROVED_ITEM:
      case MAPPING_CHANGED:
        return "선택한 준비물과 연결 상품이 일치하지 않습니다. 현재 준비물의 연결 상품을 확인해 주세요.";
      case APPROVED_MAPPING_UNAVAILABLE:
      case ITEM_NOT_FOUND:
        return "승인된 연결 상품을 확인할 수 없습니다.";
      case ITEM_CHANGED:
        return "처리 중 상품 정보가 바뀌었습니다. 현재 준비물 정보를 확인하고 다시 시도해 주세요.";
      case INVALID_PRICE:
        return "현재 상품 단가를 확인할 수 없습니다.";
      case INVALID_QUANTITY:
        return "구매 수량이 올바르지 않습니다. 추가 구매 개수와 장바구니 수량을 확인해 주세요.";
      case DUPLICATE_ITEM:
        return "같은 상품이 여러 번 선택되었습니다. 상품마다 한 번만 선택해 주세요.";
      case REQUEST_CONFLICT:
        return "같은 요청으로 서로 다른 내용이 제출되었습니다. 장바구니를 먼저 확인해 주세요.";
      case REQUEST_LIMIT:
        return "현재 입양 흐름에서 처리할 수 있는 요청 수를 초과했습니다. 생활 조건부터 다시 진행해 주세요.";
      default:
        return "장바구니 추가 요청을 확인할 수 없습니다. 준비물과 수량을 다시 확인해 주세요.";
    }
  }

  private static Optional<Map<String, Integer>> readQuantities(Map<String, String[]> parameters) {
    Map<String, Integer> additions = new HashMap<>();
    for (Map.Entry<String, String[]> parameter : parameters.entrySet()) {
      if (!parameter.getKey().startsWith(QUANTITY_PREFIX)) {
        continue;
      }
      String[] values = parameter.getValue();
      if (values.length != 1 || !values[0].matches("[0-9]+")) {
        return Optional.empty();
      }
      try {
        additions.put(parameter.getKey().substring(QUANTITY_PREFIX.length()), Integer.valueOf(values[0]));
      } catch (NumberFormatException e) {
        return Optional.empty();
      }
    }
    return Optional.of(additions);
  }

  private static String recover(RedirectAttributes redirect) {
    redirect.addFlashAttribute("adoptNotice", "현재 추천 목록에서 선택한 동물을 다시 확인해 주세요.");
    return "redirect:/adopt/recommendations";
  }
}
