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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.WebUtils;

@Service
public class SupplyEstimateService {

  private final RecommendationService recommendations;
  private final ItemMapper items;
  private final Optional<ApprovedSupplies> supplies;

  public SupplyEstimateService(RecommendationService recommendations, ItemMapper items,
      Optional<ApprovedSupplies> supplies) {
    this.recommendations = recommendations;
    this.items = items;
    this.supplies = supplies;
  }

  /** Requotes current prices using only the owning session flow and the submitted ownership flags. */
  public Optional<Estimate> estimate(HttpSession session, UUID revision, String animalProductId, Set<String> ownedIds) {
    return estimate(session, revision, animalProductId, ownedIds, Collections.emptyMap());
  }

  private Optional<Estimate> estimate(HttpSession session, UUID revision, String animalProductId, Set<String> ownedIds,
      Map<String, String> chosenItems) {
    if (!supplies.isPresent() || ownedIds == null) {
      return Optional.empty();
    }
    Set<String> owned = new HashSet<>(ownedIds);
    AdoptionFlow flow = currentFlow(session);
    if (flow == null || !flow.matchesSelection(revision, animalProductId)
        || !recommendations.recommend(flow.getConditions()).contains(animalProductId)) {
      return Optional.empty();
    }

    List<Supply> rows = supplies.get().findForAnimal(animalProductId, flow.getConditions());
    Map<String, Supply> approved = new LinkedHashMap<>();
    if (rows != null) {
      for (Supply row : rows) {
        if (applicable(row, animalProductId) && approved.putIfAbsent(row.id, row) != null) {
          return Optional.empty();
        }
      }
    }
    if (approved.isEmpty() || !approved.keySet().containsAll(owned)) {
      return Optional.empty();
    }

    List<Line> lines = quoteLines(approved, owned, chosenItems);
    AdoptionFlow current = currentFlow(session);
    return current != null && current.matchesSelection(revision, animalProductId)
        ? Optional.of(new Estimate(revision, animalProductId, lines)) : Optional.empty();
  }

  /** Quotes one unit of each required item plus explicit user additions; no husbandry quantity is inferred. */
  public Optional<Estimate> quoteUnitPrices(HttpSession session, UUID revision, String animalProductId,
      Set<String> ownedIds, Map<String, Integer> additionalQuantities) {
    return quoteUnitPrices(session, revision, animalProductId, ownedIds, additionalQuantities, Collections.emptyMap());
  }

  /** 용품별로 고른 후보 품목(supplyId → itemId)을 반영한 견적. 연결 상품 밖의 품목은 기본 품목 유지. */
  public Optional<Estimate> quoteUnitPrices(HttpSession session, UUID revision, String animalProductId,
      Set<String> ownedIds, Map<String, Integer> additionalQuantities, Map<String, String> chosenItems) {
    if (ownedIds == null || additionalQuantities == null) {
      return Optional.empty();
    }
    Set<String> owned = new HashSet<>(ownedIds);
    Map<String, Integer> additions = new HashMap<>(additionalQuantities);
    Optional<Estimate> estimate = estimate(session, revision, animalProductId, owned, chosenItems);
    if (!estimate.isPresent()) {
      return Optional.empty();
    }
    List<Line> required = new ArrayList<>();
    Set<String> allowed = new HashSet<>();
    Map<String, Integer> needsByItem = new HashMap<>();
    for (Line line : estimate.get().lines) {
      if (line.supply.necessity == Necessity.REQUIRED) {
        required.add(line);
        allowed.add(line.supply.id);
        if (!line.owned && line.item != null) {
          needsByItem.merge(line.item.itemId, 1, Integer::sum);
        }
      }
    }
    if (required.isEmpty() || !allowed.containsAll(owned) || !allowed.containsAll(additions.keySet())) {
      return Optional.empty();
    }
    for (Map.Entry<String, Integer> addition : additions.entrySet()) {
      Integer quantity = addition.getValue();
      if (quantity == null || quantity < 0 || quantity == Integer.MAX_VALUE
          || owned.contains(addition.getKey()) && quantity > 0) {
        return Optional.empty();
      }
    }

    List<Line> lines = new ArrayList<>();
    for (Line line : required) {
      boolean duplicate = line.item != null && needsByItem.getOrDefault(line.item.itemId, 0) > 1;
      int quantity = 1 + additions.getOrDefault(line.supply.id, 0);
      lines.add(new Line(line.supply, line.item, line.owned, duplicate, quantity));
    }
    AdoptionFlow current = currentFlow(session);
    return current != null && current.matchesSelection(revision, animalProductId)
        ? Optional.of(new Estimate(revision, animalProductId, lines)) : Optional.empty();
  }

  private List<Line> quoteLines(Map<String, Supply> approved, Set<String> owned, Map<String, String> chosenItems) {
    Map<String, Optional<SupplyCatalogItem>> snapshots = new HashMap<>();
    Map<String, SupplyCatalogItem> verified = new HashMap<>();
    Map<String, Integer> needsByItem = new HashMap<>();
    Set<String> baseItems = new HashSet<>();
    approved.values().stream().filter(s -> s.mapping != null).forEach(s -> baseItems.add(s.mapping.itemId));
    for (Supply supply : approved.values()) {
      Mapping mapping = supply.mapping;
      if (mapping == null || !StringUtils.hasText(mapping.itemId) || !StringUtils.hasText(mapping.productId)) {
        continue;
      }
      String chosen = chosenItems.get(supply.id);
      SupplyCatalogItem item = null;
      if (StringUtils.hasText(chosen) && !baseItems.contains(chosen)) {
        item = snapshots.computeIfAbsent(chosen, id -> Optional.ofNullable(items.getSupplyCatalogItem(id)))
            .filter(option -> mapping.productId.equals(option.productId)).orElse(null);
      }
      if (item == null) {
        item = snapshots.computeIfAbsent(mapping.itemId, id -> Optional.ofNullable(items.getSupplyCatalogItem(id)))
            .filter(base -> mapping.itemId.equals(base.itemId)).orElse(null);
      }
      if (item != null && mapping.productId.equals(item.productId)) {
        verified.put(supply.id, item);
        if (!owned.contains(supply.id)) {
          needsByItem.merge(item.itemId, 1, Integer::sum);
        }
      }
    }

    List<Line> lines = new ArrayList<>();
    for (Supply supply : approved.values()) {
      SupplyCatalogItem item = verified.get(supply.id);
      boolean duplicateItem = item != null && needsByItem.getOrDefault(item.itemId, 0) > 1;
      lines.add(new Line(supply, item, owned.contains(supply.id), duplicateItem));
    }
    return lines;
  }

  /** 연결 상품에 속한 후보 품목 목록(supplyId → 가격순). */
  public Map<String, List<Item>> options(Estimate estimate) {
    Map<String, List<Item>> options = new HashMap<>();
    Set<String> baseItems = new HashSet<>();
    estimate.lines.stream().filter(l -> l.supply.mapping != null).forEach(l -> baseItems.add(l.supply.mapping.itemId));
    for (Line line : estimate.lines) {
      if (line.item != null) {
        List<Item> siblings = new ArrayList<>(items.getItemListByProduct(line.item.productId));
        siblings.removeIf(item -> item.getListPrice() == null
            || baseItems.contains(item.getItemId()) && !item.getItemId().equals(line.supply.mapping.itemId));
        siblings.sort(Comparator.comparing(Item::getListPrice));
        options.put(line.supply.id, siblings);
      }
    }
    return options;
  }

  private static boolean applicable(Supply row, String animalProductId) {
    return row != null && row.approved && Objects.equals(animalProductId, row.animalProductId)
        && StringUtils.hasText(row.id) && StringUtils.hasText(row.name) && StringUtils.hasText(row.sourceId)
        && StringUtils.hasText(row.sourceVersion);
  }

  private static AdoptionFlow currentFlow(HttpSession session) {
    if (session == null) {
      return null;
    }
    try {
      synchronized (WebUtils.getSessionMutex(session)) {
        return (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
      }
    } catch (IllegalStateException e) {
      return null;
    }
  }

  public enum MappingState {
    UNMAPPED, INVALID, VERIFIED
  }

  public enum StockState {
    UNKNOWN, OUT_OF_STOCK, INSUFFICIENT, AVAILABLE
  }

  public enum CostState {
    OWNED, QUANTITY_UNKNOWN, QUANTITY_INVALID, ITEM_UNVERIFIED, PRICE_UNKNOWN, PRICE_INVALID, DUPLICATE_ITEM, CALCULATED
  }

  public static final class Line {
    public final Supply supply;
    public final SupplyCatalogItem item;
    public final boolean owned;
    public final Integer purchaseQuantity;
    public final MappingState mappingState;
    public final StockState stockState;
    public final CostState costState;
    public final BigDecimal unitPrice;
    public final BigDecimal estimatedAmount;

    private Line(Supply supply, SupplyCatalogItem item, boolean owned, boolean duplicateItem) {
      this(supply, item, owned, duplicateItem, supply.baseQuantity);
    }

    private Line(Supply supply, SupplyCatalogItem item, boolean owned, boolean duplicateItem, Integer quantity) {
      this.supply = supply;
      this.item = item;
      this.owned = owned;
      this.purchaseQuantity = owned ? Integer.valueOf(0) : quantity != null && quantity > 0 ? quantity : null;
      this.mappingState = item != null ? MappingState.VERIFIED
          : supply.mapping == null ? MappingState.UNMAPPED : MappingState.INVALID;
      this.stockState = stock(item, purchaseQuantity);
      this.costState = cost(quantity, item, owned, duplicateItem);
      this.unitPrice = item != null && item.listPrice != null && item.listPrice.signum() >= 0 ? item.listPrice : null;
      this.estimatedAmount = costState == CostState.CALCULATED
          ? item.listPrice.multiply(BigDecimal.valueOf(purchaseQuantity)) : null;
    }

    public String getSupplyId() {
      return supply.id;
    }

    public String getSupplyName() {
      return supply.name;
    }

    public String getSpecification() {
      return supply.specification;
    }

    public String getItemId() {
      return item == null ? null : item.itemId;
    }

    public String getSaleStatusCode() {
      return item == null ? null : item.saleStatusCode;
    }

    public boolean isOwned() {
      return owned;
    }

    public BigDecimal getUnitPrice() {
      return unitPrice;
    }

    public Integer getPurchaseQuantity() {
      return purchaseQuantity;
    }

    public BigDecimal getEstimatedAmount() {
      return estimatedAmount;
    }

    public MappingState getMappingState() {
      return mappingState;
    }

    public StockState getStockState() {
      return stockState;
    }

    public CostState getCostState() {
      return costState;
    }
  }

  public static final class Estimate {
    public final UUID flowRevision;
    public final String animalProductId;
    public final List<Line> lines;
    public final BigDecimal calculatedRequiredSubtotal;
    public final BigDecimal completeTotal;
    public final List<String> unpricedSupplyIds;

    private Estimate(UUID revision, String animalProductId, List<Line> lines) {
      this.flowRevision = revision;
      this.animalProductId = animalProductId;
      this.lines = Collections.unmodifiableList(lines);
      BigDecimal subtotal = null;
      List<String> unpriced = new ArrayList<>();
      boolean complete = true;
      for (Line line : lines) {
        if (line.owned) {
          continue;
        }
        if (line.supply.necessity == Necessity.REQUIRED && line.estimatedAmount != null) {
          subtotal = subtotal == null ? line.estimatedAmount : subtotal.add(line.estimatedAmount);
        } else {
          complete = false;
          unpriced.add(line.supply.id);
        }
      }
      this.calculatedRequiredSubtotal = subtotal;
      this.completeTotal = complete ? (subtotal == null ? BigDecimal.ZERO : subtotal) : null;
      this.unpricedSupplyIds = Collections.unmodifiableList(unpriced);
    }

    public List<Line> getLines() {
      return lines;
    }

    public BigDecimal getCalculatedRequiredSubtotal() {
      return calculatedRequiredSubtotal;
    }

    public BigDecimal getCompleteTotal() {
      return completeTotal;
    }

    public List<String> getUnpricedSupplyIds() {
      return unpricedSupplyIds;
    }
  }

  private static StockState stock(SupplyCatalogItem item, Integer quantity) {
    if (item == null || item.inventoryQuantity == null || item.inventoryQuantity < 0) {
      return StockState.UNKNOWN;
    }
    if (item.inventoryQuantity == 0) {
      return StockState.OUT_OF_STOCK;
    }
    if (quantity == null) {
      return StockState.UNKNOWN;
    }
    return item.inventoryQuantity < quantity ? StockState.INSUFFICIENT : StockState.AVAILABLE;
  }

  private static CostState cost(Integer quantity, SupplyCatalogItem item, boolean owned, boolean duplicateItem) {
    if (owned) {
      return CostState.OWNED;
    }
    if (quantity == null) {
      return CostState.QUANTITY_UNKNOWN;
    }
    if (quantity <= 0) {
      return CostState.QUANTITY_INVALID;
    }
    if (item == null) {
      return CostState.ITEM_UNVERIFIED;
    }
    if (item.listPrice == null) {
      return CostState.PRICE_UNKNOWN;
    }
    if (item.listPrice.signum() < 0) {
      return CostState.PRICE_INVALID;
    }
    return duplicateItem ? CostState.DUPLICATE_ITEM : CostState.CALCULATED;
  }
}
