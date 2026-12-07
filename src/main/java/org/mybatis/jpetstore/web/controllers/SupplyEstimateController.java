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

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.service.ItemSalePolicy;
import org.mybatis.jpetstore.service.ItemSalePolicy.Status;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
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
@RequestMapping("/adopt/supplies")
public class SupplyEstimateController {

  private static final String QUANTITY_PREFIX = "additionalQuantity.";
  private final RecommendationService recommendations;
  private final SupplyEstimateService estimates;
  private final ItemSalePolicy salePolicy;

  public SupplyEstimateController(RecommendationService recommendations, SupplyEstimateService estimates,
      ItemSalePolicy salePolicy) {
    this.recommendations = recommendations;
    this.estimates = estimates;
    this.salePolicy = salePolicy;
  }

  @GetMapping
  public String show(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) {
    return render(request, response, model, redirect, false);
  }

  @PostMapping
  public String requote(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) {
    return render(request, response, model, redirect, true);
  }

  private String render(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect, boolean submitted) {
    response.setHeader("Cache-Control", "no-store");
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = currentFlow(session);
    Object token = session == null ? null : session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE);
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
      String[] ownedValues = request.getParameterValues("ownedIds");
      Set<String> owned = ownedValues == null ? Collections.emptySet() : new HashSet<>(Arrays.asList(ownedValues));
      Optional<Map<String, Integer>> quantities = readQuantities(request.getParameterMap());
      if (quantities.isPresent()) {
        additions = quantities.get();
        estimate = estimates.quoteUnitPrices(session, flow.getRevision(), animalId, owned, additions);
      }
      if (!estimate.isPresent()) {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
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
    AdoptionFlow current = currentFlow(request.getSession(false));
    if (current == null || !current.matchesSelection(flow.getRevision(), animalId)) {
      return recover(redirect);
    }
    model.addAttribute("adoptPage", true);
    model.addAttribute("animalName", selected.getProduct().getName());
    model.addAttribute("estimate", estimate.orElse(null));
    model.addAttribute("additionalQuantities", additions);
    model.addAttribute("saleStatuses", saleStatuses);
    model.addAttribute("csrfToken", token);
    model.addAttribute("revision", flow.getRevision());
    return "adopt/Supplies";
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

  private static AdoptionFlow currentFlow(HttpSession session) {
    return session == null ? null : (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private static String recover(RedirectAttributes redirect) {
    redirect.addFlashAttribute("adoptNotice", "현재 추천 목록에서 선택한 동물을 다시 확인해 주세요.");
    return "redirect:/adopt/recommendations";
  }
}
