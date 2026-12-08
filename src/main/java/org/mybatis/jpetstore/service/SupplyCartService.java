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
package org.mybatis.jpetstore.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.CartItem;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.jpetstore.service.SupplyEstimateService.Line;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.WebUtils;

@Service
public class SupplyCartService {

  private static final String SUBMISSIONS = SupplyCartService.class.getName() + ".submissions";
  private static final int MAX_REQUEST_IDS = 128;

  private final SupplyEstimateService estimates;
  private final ItemMapper items;
  private final Optional<ItemSalePolicy> salePolicy;

  public SupplyCartService(SupplyEstimateService estimates, ItemMapper items, Optional<ItemSalePolicy> salePolicy) {
    this.estimates = estimates;
    this.items = items;
    this.salePolicy = salePolicy;
  }

  public Result add(HttpSession session, Request request) {
    if (session == null || request == null || request.requestId == null || request.selections == null
        || request.selections.isEmpty()) {
      return result(Code.INVALID_REQUEST);
    }
    Object mutex;
    try {
      mutex = WebUtils.getSessionMutex(session);
    } catch (IllegalStateException e) {
      return result(Code.INVALID_FLOW);
    }
    synchronized (mutex) {
      return addToCurrentCart(session, request);
    }
  }

  private Result addToCurrentCart(HttpSession session, Request request) {
    if (!isCurrent(session, request)) {
      return result(Code.INVALID_FLOW);
    }
    Journal journal = (Journal) session.getAttribute(SUBMISSIONS);
    if (journal == null || !request.flowRevision.equals(journal.revision)) {
      journal = new Journal(request.flowRevision);
      session.setAttribute(SUBMISSIONS, journal);
    }
    Submission submission = journal.requests.get(request.requestId);
    if (submission != null) {
      if (!sameBody(submission.selections, request.selections)) {
        return result(Code.REQUEST_CONFLICT);
      }
      if (submission.applied) {
        return result(Code.ALREADY_ADDED);
      }
    }
    Code inputError = validateSelections(request.selections);
    if (inputError != null) {
      return result(inputError);
    }
    if (submission == null) {
      if (journal.requests.size() >= MAX_REQUEST_IDS) {
        return result(Code.REQUEST_LIMIT);
      }
      submission = new Submission(request.selections);
      journal.requests.put(request.requestId, submission);
    }
    Estimate estimate = estimates
        .estimate(session, request.flowRevision, request.animalProductId, Collections.emptySet()).orElse(null);
    if (estimate == null) {
      return result(Code.APPROVED_MAPPING_UNAVAILABLE);
    }
    Map<String, Line> approved = new HashMap<>();
    for (Line line : estimate.lines) {
      approved.put(line.supply.id, line);
    }
    for (Selection selection : request.selections) {
      Line line = approved.get(selection.supplyId);
      if (line == null || line.supply.mapping == null
          || !isOption(line.supply.mapping, selection.itemId, approved.values())) {
        return new Result(Code.UNAPPROVED_ITEM, selection.itemId, null);
      }
    }

    Cart existing = (Cart) session.getAttribute(Cart.SESSION_ATTRIBUTE);
    Cart cart = existing == null ? new Cart() : existing;
    List<Addition> additions = new ArrayList<>();
    for (Selection selection : request.selections) {
      Line line = approved.get(selection.supplyId);
      // The FR-06 quote supplies approved mapping metadata. Use a new catalog read at the mutation boundary.
      SupplyCatalogItem latest = items.getSupplyCatalogItem(selection.itemId);
      CartItem inCart = cart.getItemById(selection.itemId);
      long combined = (inCart == null ? 0L : inCart.getQuantity()) + selection.quantity.intValue();
      Code failure = validateCurrent(line.supply.mapping.productId, latest, selection, inCart, combined, salePolicy);
      if (failure != null) {
        return new Result(failure, selection.itemId, latest);
      }
      Item fullItem = inCart == null ? items.getCurrentCartItem(selection.itemId) : null;
      if (inCart == null && !sameCatalogItem(fullItem, latest)) {
        return new Result(Code.ITEM_CHANGED, selection.itemId, latest);
      }
      additions.add(new Addition(selection.itemId, fullItem, (int) combined));
    }
    if (!isCurrent(session, request)) {
      return result(Code.INVALID_FLOW);
    }
    for (Addition addition : additions) {
      if (addition.newItem != null) {
        cart.addItem(addition.newItem, true);
      }
      cart.setQuantityByItemId(addition.itemId, addition.quantity);
      cart.getItemById(addition.itemId).setInStock(true);
    }
    if (existing == null) {
      session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    }
    submission.applied = true;
    return result(Code.ADDED);
  }

  /** 승인된 기본 품목이거나 같은 연결 상품의 후보 품목인지 확인. 다른 용품의 기본 품목은 제외. */
  private boolean isOption(ApprovedSupplies.Mapping mapping, String itemId, Collection<Line> lines) {
    if (itemId.equals(mapping.itemId)) {
      return true;
    }
    if (lines.stream().anyMatch(other -> other.supply.mapping != null && itemId.equals(other.supply.mapping.itemId))) {
      return false;
    }
    SupplyCatalogItem option = items.getSupplyCatalogItem(itemId);
    return option != null && mapping.productId != null && mapping.productId.equals(option.productId);
  }

  static Code validateCurrent(String productId, SupplyCatalogItem latest, Selection selection, CartItem existing,
      long combined, Optional<ItemSalePolicy> salePolicy) {
    if (latest == null) {
      return Code.ITEM_NOT_FOUND;
    }
    if (!selection.itemId.equals(latest.itemId) || !StringUtils.hasText(productId)
        || !productId.equals(latest.productId)) {
      return Code.MAPPING_CHANGED;
    }
    if (latest.listPrice == null || latest.listPrice.signum() < 0) {
      return Code.INVALID_PRICE;
    }
    if (selection.confirmedPrice == null || latest.listPrice.compareTo(selection.confirmedPrice) != 0) {
      return Code.PRICE_CONFIRMATION_REQUIRED;
    }
    if (existing != null && (existing.getItem().getProduct() == null
        || !latest.productId.equals(existing.getItem().getProduct().getProductId())
        || existing.getItem().getListPrice() == null
        || latest.listPrice.compareTo(existing.getItem().getListPrice()) != 0)) {
      return Code.CART_ITEM_CONFLICT;
    }
    if (combined > Integer.MAX_VALUE || (existing != null && existing.getQuantity() < 1)) {
      return Code.INVALID_QUANTITY;
    }
    if (latest.inventoryQuantity == null || latest.inventoryQuantity < 0) {
      return Code.STOCK_UNKNOWN;
    }
    if (latest.inventoryQuantity < combined) {
      return latest.inventoryQuantity == 0 ? Code.OUT_OF_STOCK : Code.INSUFFICIENT_STOCK;
    }
    if (!salePolicy.isPresent() || !StringUtils.hasText(latest.saleStatusCode)) {
      return Code.SALE_POLICY_UNCONFIRMED;
    }
    ItemSalePolicy.Status saleStatus = salePolicy.get().statusOf(latest.saleStatusCode);
    if (saleStatus == ItemSalePolicy.Status.SELLABLE) {
      return null;
    }
    return saleStatus == ItemSalePolicy.Status.NOT_FOR_SALE ? Code.NOT_FOR_SALE : Code.SALE_POLICY_UNCONFIRMED;
  }

  static boolean sameCatalogItem(Item detail, SupplyCatalogItem latest) {
    return detail != null && latest.itemId.equals(detail.getItemId()) && detail.getProduct() != null
        && latest.productId.equals(detail.getProduct().getProductId()) && detail.getListPrice() != null
        && latest.listPrice.compareTo(detail.getListPrice()) == 0 && latest.inventoryQuantity == detail.getQuantity()
        && Objects.equals(latest.saleStatusCode, detail.getStatus());
  }

  private static boolean isCurrent(HttpSession session, Request request) {
    try {
      AdoptionFlow flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
      return flow != null && flow.matchesSelection(request.flowRevision, request.animalProductId);
    } catch (IllegalStateException e) {
      return false;
    }
  }

  private static Code validateSelections(List<Selection> selections) {
    Set<String> ids = new HashSet<>();
    for (Selection selection : selections) {
      if (selection == null || !StringUtils.hasText(selection.itemId) || !StringUtils.hasText(selection.supplyId)
          || (selection.confirmedPrice != null && selection.confirmedPrice.signum() < 0)) {
        return Code.INVALID_REQUEST;
      }
      try {
        if (selection.quantity == null || selection.quantity.intValueExact() <= 0) {
          return Code.INVALID_QUANTITY;
        }
      } catch (ArithmeticException e) {
        return Code.INVALID_QUANTITY;
      }
      if (!ids.add(selection.itemId)) {
        return Code.DUPLICATE_ITEM;
      }
    }
    return null;
  }

  private static boolean sameBody(List<Selection> first, List<Selection> second) {
    if (first.size() != second.size()) {
      return false;
    }
    for (int i = 0; i < first.size(); i++) {
      Selection a = first.get(i);
      Selection b = second.get(i);
      if (b == null || !a.itemId.equals(b.itemId) || !a.supplyId.equals(b.supplyId) || b.quantity == null
          || a.quantity.compareTo(b.quantity) != 0 || !samePrice(a.confirmedPrice, b.confirmedPrice)) {
        return false;
      }
    }
    return true;
  }

  private static boolean samePrice(BigDecimal a, BigDecimal b) {
    return a == null ? b == null : b != null && a.compareTo(b) == 0;
  }

  private static Result result(Code code) {
    return new Result(code, null, null);
  }

  public enum Code {
    ADDED, ALREADY_ADDED, INVALID_REQUEST, INVALID_FLOW, REQUEST_CONFLICT, REQUEST_LIMIT, APPROVED_MAPPING_UNAVAILABLE,
    UNAPPROVED_ITEM, DUPLICATE_ITEM, INVALID_QUANTITY, ITEM_NOT_FOUND, ITEM_CHANGED, MAPPING_CHANGED, INVALID_PRICE,
    PRICE_CONFIRMATION_REQUIRED, CART_ITEM_CONFLICT, STOCK_UNKNOWN, OUT_OF_STOCK, INSUFFICIENT_STOCK,
    SALE_POLICY_UNCONFIRMED, NOT_FOR_SALE
  }

  public static final class Request {
    public final UUID requestId;
    public final UUID flowRevision;
    public final String animalProductId;
    public final List<Selection> selections;

    public Request(UUID requestId, UUID flowRevision, String animalProductId, List<Selection> selections) {
      this.requestId = requestId;
      this.flowRevision = flowRevision;
      this.animalProductId = animalProductId;
      this.selections = selections == null ? null : Collections.unmodifiableList(new ArrayList<>(selections));
    }
  }

  public static final class Selection {
    public final String supplyId;
    public final String itemId;
    public final BigDecimal quantity;
    public final BigDecimal confirmedPrice;

    public Selection(String supplyId, String itemId, BigDecimal quantity, BigDecimal confirmedPrice) {
      this.supplyId = supplyId;
      this.itemId = itemId;
      this.quantity = quantity;
      this.confirmedPrice = confirmedPrice;
    }
  }

  public static final class Result {
    public final Code code;
    public final String itemId;
    public final SupplyCatalogItem latest;

    private Result(Code code, String itemId, SupplyCatalogItem latest) {
      this.code = code;
      this.itemId = itemId;
      this.latest = latest;
    }
  }

  private static final class Journal {
    private final UUID revision;
    private final Map<UUID, Submission> requests = new HashMap<>();

    private Journal(UUID revision) {
      this.revision = revision;
    }
  }

  private static final class Submission {
    private final List<Selection> selections;
    private boolean applied;

    private Submission(List<Selection> selections) {
      this.selections = selections;
    }
  }

  private static final class Addition {
    private final String itemId;
    private final Item newItem;
    private final int quantity;

    private Addition(String itemId, Item newItem, int quantity) {
      this.itemId = itemId;
      this.newItem = newItem;
      this.quantity = quantity;
    }
  }
}
