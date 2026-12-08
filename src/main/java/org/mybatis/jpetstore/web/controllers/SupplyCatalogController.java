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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCatalogService;
import org.mybatis.jpetstore.service.SupplyCatalogService.Listing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
@RequestMapping("/catalog/supplies")
public class SupplyCatalogController {

  private static final Logger LOG = LoggerFactory.getLogger(SupplyCatalogController.class);
  private static final String VIEW = "catalog/Supplies";
  private static final String REDIRECT = "redirect:/catalog/supplies";
  private static final String OFFERS = SupplyCatalogController.class.getName() + ".offers";
  private static final int MAX_SEARCH_LENGTH = 100;
  private static final int MAX_PAGES = 8;
  private static final Map<String, String> CATEGORIES;
  private static final Map<String, String> SUPPLY_CATEGORIES;

  static {
    Map<String, String> categories = new LinkedHashMap<>();
    categories.put("FISH", "어류");
    categories.put("DOGS", "강아지");
    categories.put("REPTILES", "파충류");
    categories.put("CATS", "고양이");
    categories.put("BIRDS", "조류");
    CATEGORIES = Collections.unmodifiableMap(categories);
    Map<String, String> supplies = new LinkedHashMap<>();
    supplies.put("feeding", "먹이·급수");
    supplies.put("walking", "산책");
    supplies.put("transport", "이동");
    supplies.put("hygiene", "위생");
    supplies.put("housing", "생활 공간");
    supplies.put("grooming", "미용");
    supplies.put("aquarium", "수조 관리");
    supplies.put("environment", "환경 관리");
    SUPPLY_CATEGORIES = Collections.unmodifiableMap(supplies);
  }

  private final SupplyCatalogService catalog;

  public SupplyCatalogController(SupplyCatalogService catalog) {
    this.catalog = catalog;
  }

  @GetMapping
  public String view(@RequestParam(defaultValue = "") String category, @RequestParam(defaultValue = "") String q,
      HttpSession session, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "no-store");
    model.addAttribute("suppliesPage", true);
    model.addAttribute("animalCategories", CATEGORIES);
    model.addAttribute("supplyCategories", SUPPLY_CATEGORIES);
    if ((!category.isEmpty() && !CATEGORIES.containsKey(category)) || q.length() > MAX_SEARCH_LENGTH
        || q.chars().anyMatch(Character::isISOControl)) {
      response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
      model.addAttribute("catalogError", "검색어와 동물 분류를 다시 확인해 주세요.");
      return VIEW;
    }

    String search = q.trim();
    model.addAttribute("selectedCategory", category);
    model.addAttribute("search", search);
    try {
      List<Listing> listings = catalog.find(category, search);
      model.addAttribute("listings", listings);
      PageOffers page = new PageOffers(category, search);
      for (Listing listing : listings) {
        if (listing.isPurchasable()) {
          page.offers.put(listing.getItemId(), new Offer(listing.getProductId(), listing.getPrice()));
        }
      }
      if (!page.offers.isEmpty()) {
        String token = UUID.randomUUID().toString();
        synchronized (WebUtils.getSessionMutex(session)) {
          Map<String, PageOffers> pages = pages(session);
          if (pages.size() >= MAX_PAGES) {
            pages.remove(pages.keySet().iterator().next());
          }
          pages.put(token, page);
        }
        model.addAttribute("offerToken", token);
      }
    } catch (DataAccessException e) {
      LOG.warn("용품 카탈로그 조회 실패 ({})", e.getClass().getSimpleName());
      response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
      model.addAttribute("catalogError", "용품 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.");
    }
    return VIEW;
  }

  @PostMapping("/add")
  public String add(@RequestParam(defaultValue = "") String offerToken, @RequestParam(defaultValue = "") String itemId,
      @RequestParam(defaultValue = "") String quantity, HttpSession session, RedirectAttributes redirect) {
    synchronized (WebUtils.getSessionMutex(session)) {
      PageOffers page = offerToken.length() == 36 ? pages(session).get(offerToken) : null;
      Offer offer = page == null ? null : page.offers.get(itemId);
      if (offer == null) {
        redirect.addFlashAttribute("cartFeedback", "상품 정보를 확인할 수 없습니다.");
        return REDIRECT;
      }
      redirect.addAttribute("category", page.category);
      redirect.addAttribute("q", page.search);
      if (offer.applied) {
        return feedback(redirect, Code.ALREADY_ADDED);
      }
      int count;
      try {
        count = Integer.parseInt(quantity);
      } catch (NumberFormatException e) {
        return feedback(redirect, Code.INVALID_QUANTITY);
      }
      try {
        Code result = catalog.add(session, itemId, offer.productId, offer.price, count);
        offer.applied = result == Code.ADDED;
        return feedback(redirect, result);
      } catch (DataAccessException e) {
        LOG.warn("용품 장바구니 추가 실패 ({})", e.getClass().getSimpleName());
        redirect.addFlashAttribute("cartFeedback", "상품 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.");
        return REDIRECT;
      }
    }
  }

  @SuppressWarnings("unchecked")
  private static Map<String, PageOffers> pages(HttpSession session) {
    Map<String, PageOffers> pages = (Map<String, PageOffers>) session.getAttribute(OFFERS);
    if (pages == null) {
      pages = new LinkedHashMap<>();
      session.setAttribute(OFFERS, pages);
    }
    return pages;
  }

  private static String feedback(RedirectAttributes redirect, Code code) {
    String message;
    switch (code) {
      case ADDED:
      case ALREADY_ADDED:
        message = "장바구니에 상품을 담았습니다.";
        redirect.addFlashAttribute("cartAdded", true);
        break;
      case INVALID_QUANTITY:
        message = "구매 수량을 다시 확인해 주세요.";
        break;
      case OUT_OF_STOCK:
      case INSUFFICIENT_STOCK:
        message = "재고가 부족합니다.";
        break;
      case PRICE_CONFIRMATION_REQUIRED:
      case CART_ITEM_CONFLICT:
        message = "상품 가격이 변경되었습니다. 다시 확인해 주세요.";
        break;
      case UNAPPROVED_ITEM:
      case INVALID_PRICE:
      case NOT_FOR_SALE:
      case SALE_POLICY_UNCONFIRMED:
        message = "현재 판매할 수 없는 상품입니다.";
        break;
      default:
        message = "상품 정보를 확인할 수 없습니다.";
    }
    redirect.addFlashAttribute("cartFeedback", message);
    return REDIRECT;
  }

  private static final class PageOffers implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private final String category;
    private final String search;
    private final Map<String, Offer> offers = new LinkedHashMap<>();

    private PageOffers(String category, String search) {
      this.category = category;
      this.search = search;
    }
  }

  private static final class Offer implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private final String productId;
    private final BigDecimal price;
    private boolean applied;

    private Offer(String productId, BigDecimal price) {
      this.productId = productId;
      this.price = price;
    }
  }
}
