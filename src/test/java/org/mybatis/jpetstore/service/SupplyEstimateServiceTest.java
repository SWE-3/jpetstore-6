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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.SupplyEstimateService.CostState;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.jpetstore.service.SupplyEstimateService.MappingState;
import org.mybatis.jpetstore.service.SupplyEstimateService.StockState;
import org.springframework.mock.web.MockHttpSession;

class SupplyEstimateServiceTest {

  private static final String ANIMAL = "TEST-ANIMAL";
  private static final String GOODS = "TEST-GOODS";
  private final MockHttpSession session = new MockHttpSession();
  private final RecommendationService recommendations = mock(RecommendationService.class);
  private final ItemMapper items = mock(ItemMapper.class);
  private AdoptionFlow flow;

  @BeforeEach
  void setUp() {
    Product product = new Product();
    product.setProductId(ANIMAL);
    when(recommendations.recommend(any()))
        .thenReturn(new Result(Collections.singletonList(new Candidate(product, null, Collections.emptyList(), false)),
            Collections.emptyList()));
    flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal(ANIMAL);
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
  }

  @Test
  void calculatesOnlyApprovedApplicableSuppliesAndAccountsForOwnership() {
    when(items.getSupplyCatalogItem("ONE")).thenReturn(item("ONE", "2.10", "P", 5));
    when(items.getSupplyCatalogItem("TWO")).thenReturn(item("TWO", "3.25", "P", 1));
    SupplyEstimateService service = service(required("one", 2, mapping("ONE")), required("two", 1, mapping("TWO")),
        new Supply("unapproved", ANIMAL, "fixture", null, false, "source", "v1", Necessity.REQUIRED, 1, null),
        new Supply("foreign", "OTHER", "fixture", null, true, "source", "v1", Necessity.REQUIRED, 1, null));

    Estimate all = estimate(service, Collections.emptySet());
    assertThat(all.lines).extracting(line -> line.supply.id).containsExactly("one", "two");
    assertThat(all.lines.get(0).purchaseQuantity).isEqualTo(2);
    assertThat(all.lines.get(0).estimatedAmount).isEqualByComparingTo("4.20");
    assertThat(all.completeTotal).isEqualByComparingTo("7.45");

    Estimate owned = estimate(service, Collections.singleton("one"));
    assertThat(owned.lines.get(0).purchaseQuantity).isZero();
    assertThat(owned.lines.get(0).costState).isEqualTo(CostState.OWNED);
    assertThat(owned.completeTotal).isEqualByComparingTo("3.25");
    assertThat(estimate(service, new HashSet<>(Arrays.asList("one", "two"))).completeTotal).isZero();
    assertThat(service.estimate(session, flow.getRevision(), ANIMAL, Collections.singleton("foreign"))).isEmpty();
  }

  @Test
  void separatesMissingMappingsPricesQuantitiesAndKnownSubtotal() {
    when(items.getSupplyCatalogItem("WRONG")).thenReturn(item("WRONG", "10.00", "P", 4));
    when(items.getSupplyCatalogItem("UNKNOWN")).thenReturn(item("UNKNOWN", null, null, null));
    when(items.getSupplyCatalogItem("NEGATIVE")).thenReturn(item("NEGATIVE", "-0.10", "P", 4));
    when(items.getSupplyCatalogItem("CURRENT")).thenReturn(item("CURRENT", "5.45", "X", 1));
    Estimate estimate = estimate(service(required("known", 2, mapping("CURRENT")), required("unmapped", 2, null),
        required("missing", 1, mapping("MISSING")), required("badLink", 2, new Mapping("WRONG", "OTHER-PRODUCT")),
        required("unknownPrice", 1, mapping("UNKNOWN")), required("negativePrice", 1, mapping("NEGATIVE")),
        required("unknownQuantity", null, null), required("negativeQuantity", -1, null),
        required("zeroQuantity", 0, null)), Collections.emptySet());

    assertThat(estimate.calculatedRequiredSubtotal).isEqualByComparingTo("10.90");
    assertThat(estimate.completeTotal).isNull();
    assertThat(estimate.lines).extracting(line -> line.mappingState).containsExactly(MappingState.VERIFIED,
        MappingState.UNMAPPED, MappingState.INVALID, MappingState.INVALID, MappingState.VERIFIED, MappingState.VERIFIED,
        MappingState.UNMAPPED, MappingState.UNMAPPED, MappingState.UNMAPPED);
    assertThat(estimate.lines).extracting(line -> line.costState).containsExactly(CostState.CALCULATED,
        CostState.ITEM_UNVERIFIED, CostState.ITEM_UNVERIFIED, CostState.ITEM_UNVERIFIED, CostState.PRICE_UNKNOWN,
        CostState.PRICE_INVALID, CostState.QUANTITY_UNKNOWN, CostState.QUANTITY_INVALID, CostState.QUANTITY_INVALID);
    assertThat(estimate.lines.subList(1, 9)).allMatch(line -> line.estimatedAmount == null);
    assertThat(estimate.lines.get(0).stockState).isEqualTo(StockState.INSUFFICIENT);
    assertThat(estimate.lines.get(0).item.saleStatusCode).isEqualTo("X");
    assertThat(estimate.lines.get(4).item.saleStatusCode).isNull();
    assertThat(estimate.lines.get(4).stockState).isEqualTo(StockState.UNKNOWN);
  }

  @Test
  void requotesCurrentPricesAndDoesNotAggregateAmbiguousItemsOrOptionalScope() {
    when(items.getSupplyCatalogItem("UPDATED")).thenReturn(item("UPDATED", "1.20", "P", 0),
        item("UPDATED", "2.75", "P", 5));
    SupplyEstimateService service = service(required("one", 1, mapping("UPDATED")));
    Estimate first = estimate(service, Collections.emptySet());
    assertThat(first.completeTotal).isEqualByComparingTo("1.20");
    assertThat(first.lines.get(0).stockState).isEqualTo(StockState.OUT_OF_STOCK);
    assertThat(estimate(service, Collections.emptySet()).completeTotal).isEqualByComparingTo("2.75");

    when(items.getSupplyCatalogItem("SHARED")).thenReturn(item("SHARED", "3.00", "P", 5));
    Estimate ambiguous = estimate(service(required("one", 2, mapping("SHARED")), required("two", 1, mapping("SHARED"))),
        Collections.emptySet());
    assertThat(ambiguous.lines).extracting(line -> line.costState).containsExactly(CostState.DUPLICATE_ITEM,
        CostState.DUPLICATE_ITEM);
    assertThat(ambiguous.calculatedRequiredSubtotal).isNull();
    assertThat(ambiguous.completeTotal).isNull();

    Supply optional = new Supply("maybe", ANIMAL, "fixture", null, true, "source", "v1", Necessity.OPTIONAL, 1,
        mapping("SHARED"));
    Estimate undecided = estimate(service(optional), Collections.emptySet());
    assertThat(undecided.lines.get(0).estimatedAmount).isEqualByComparingTo("3.00");
    assertThat(undecided.completeTotal).isNull();
  }

  @Test
  void rejectsInvalidOrChangedFlowAndAmbiguousSupplyIds() {
    Supply supply = required("one", null, null);
    SupplyEstimateService service = service(supply);
    MockHttpSession other = new MockHttpSession();
    other.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE,
        new AdoptionFlow(new LivingConditions()).withSelectedAnimal(ANIMAL));
    assertThat(service.estimate(other, flow.getRevision(), ANIMAL, Collections.emptySet())).isEmpty();
    assertThat(service.estimate(session, UUID.randomUUID(), ANIMAL, Collections.emptySet())).isEmpty();
    assertThat(service(supply, supply).estimate(session, flow.getRevision(), ANIMAL, Collections.emptySet())).isEmpty();
    assertThat(new SupplyEstimateService(recommendations, items, Optional.empty()).estimate(session, flow.getRevision(),
        ANIMAL, Collections.emptySet())).isEmpty();

    SupplyEstimateService changing = new SupplyEstimateService(recommendations, items,
        Optional.of((product, conditions) -> {
          session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, new AdoptionFlow(conditions).withSelectedAnimal(ANIMAL));
          return Collections.singletonList(supply);
        }));
    assertThat(changing.estimate(session, flow.getRevision(), ANIMAL, Collections.emptySet())).isEmpty();
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow.withSelectedAnimal("OTHER"));
    assertThat(service.estimate(session, flow.getRevision(), ANIMAL, Collections.emptySet())).isEmpty();
    AdoptionFlow unselected = new AdoptionFlow(new LivingConditions());
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, unselected);
    assertThat(service.estimate(session, unselected.getRevision(), ANIMAL, Collections.emptySet())).isEmpty();
  }

  @Test
  void quotesRequiredUnitPricesAndExplicitAdditionsWithoutUsingCareQuantities() {
    when(items.getSupplyCatalogItem("ONE")).thenReturn(item("ONE", "2.10", "P", 5));
    when(items.getSupplyCatalogItem("TWO")).thenReturn(item("TWO", "3.25", "P", 1));
    Supply optional = new Supply("optional", ANIMAL, "fixture", null, true, "source", "v1", Necessity.OPTIONAL, 1,
        mapping("ONE"));
    SupplyEstimateService service = service(required("one", null, mapping("ONE")), required("two", 9, mapping("TWO")),
        optional);

    Estimate quote = unitQuote(service, Collections.emptySet(), Collections.emptyMap());
    assertThat(quote.getLines()).extracting(line -> line.getSupplyId()).containsExactly("one", "two");
    assertThat(quote.getLines()).extracting(line -> line.getPurchaseQuantity()).containsExactly(1, 1);
    assertThat(quote.getLines().get(0).getUnitPrice()).isEqualByComparingTo("2.10");
    assertThat(quote.getCompleteTotal()).isEqualByComparingTo("5.35");
    assertThat(quote.getUnpricedSupplyIds()).isEmpty();

    Estimate additional = unitQuote(service, Collections.emptySet(), Collections.singletonMap("one", 2));
    assertThat(additional.getLines().get(0).getPurchaseQuantity()).isEqualTo(3);
    assertThat(additional.getLines().get(0).getEstimatedAmount()).isEqualByComparingTo("6.30");
    assertThat(additional.getCompleteTotal()).isEqualByComparingTo("9.55");
    assertThat(unitQuote(service, Collections.singleton("one"), Collections.emptyMap()).getCompleteTotal())
        .isEqualByComparingTo("3.25");
    assertThat(
        unitQuote(service, new HashSet<>(Arrays.asList("one", "two")), Collections.emptyMap()).getCompleteTotal())
            .isZero();
    assertThat(session.getAttribute("cart")).isNull();
    assertThatThrownBy(() -> quote.getLines().clear()).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void preservesUnpricedRowsAndReturnsSubtotalUntilAllRequiredItemsCanBeQuoted() {
    when(items.getSupplyCatalogItem("KNOWN")).thenReturn(item("KNOWN", "2.10", "P", 0));
    when(items.getSupplyCatalogItem("NO-PRICE")).thenReturn(item("NO-PRICE", null, "P", 3));
    when(items.getSupplyCatalogItem("INVALID-PRICE")).thenReturn(item("INVALID-PRICE", "-1", "P", 3));
    SupplyEstimateService service = service(required("known", null, mapping("KNOWN")), required("unmapped", null, null),
        required("unknownPrice", null, mapping("NO-PRICE")), required("invalidPrice", null, mapping("INVALID-PRICE")));
    Estimate quote = unitQuote(service, Collections.emptySet(), Collections.emptyMap());
    assertThat(quote.getCompleteTotal()).isNull();
    assertThat(quote.getCalculatedRequiredSubtotal()).isEqualByComparingTo("2.10");
    assertThat(quote.getUnpricedSupplyIds()).containsExactly("unmapped", "unknownPrice", "invalidPrice");
    assertThat(quote.getLines()).extracting(line -> line.getCostState()).containsExactly(CostState.CALCULATED,
        CostState.ITEM_UNVERIFIED, CostState.PRICE_UNKNOWN, CostState.PRICE_INVALID);
    assertThat(quote.getLines().get(0).getStockState()).isEqualTo(StockState.OUT_OF_STOCK);
    assertThat(quote.getLines().get(2).getUnitPrice()).isNull();
    assertThat(quote.getLines().get(3).getUnitPrice()).isNull();
    assertThat(
        unitQuote(service, Collections.singleton("known"), Collections.emptyMap()).getCalculatedRequiredSubtotal())
            .isNull();
    assertThatThrownBy(() -> quote.getUnpricedSupplyIds().clear()).isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejectsForeignOptionalNullNegativeAndOverflowingAdditionsAndOwnedConflicts() {
    when(items.getSupplyCatalogItem("ONE")).thenReturn(item("ONE", "0.00", "P", Integer.MAX_VALUE));
    Supply optional = new Supply("optional", ANIMAL, "fixture", null, true, "source", "v1", Necessity.OPTIONAL, 1,
        mapping("ONE"));
    SupplyEstimateService service = service(required("one", null, mapping("ONE")), optional);
    for (Integer count : Arrays.asList(null, -1, Integer.MAX_VALUE)) {
      Map<String, Integer> additions = new HashMap<>();
      additions.put("one", count);
      assertThat(service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.emptySet(), additions))
          .isEmpty();
    }
    for (String id : Arrays.asList("foreign", "optional")) {
      assertThat(service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.emptySet(),
          Collections.singletonMap(id, 1))).isEmpty();
      assertThat(service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.singleton(id),
          Collections.emptyMap())).isEmpty();
    }
    assertThat(service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.singleton("one"),
        Collections.singletonMap("one", 1))).isEmpty();
    assertThat(service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, null, Collections.emptyMap())).isEmpty();
    assertThat(service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.emptySet(), null)).isEmpty();
    Estimate largest = unitQuote(service, Collections.emptySet(),
        Collections.singletonMap("one", Integer.MAX_VALUE - 1));
    assertThat(largest.getLines().get(0).getPurchaseQuantity()).isEqualTo(Integer.MAX_VALUE);
    assertThat(largest.getCompleteTotal()).isZero();
  }

  @Test
  void requotesUnitPricesRejectsStaleSessionsAndKeepsSharedRequiredItemsUnpriced() {
    when(items.getSupplyCatalogItem("ONE")).thenReturn(item("ONE", "1.20", "P", 5), item("ONE", "2.75", "P", 5));
    SupplyEstimateService service = service(required("one", null, mapping("ONE")));
    assertThat(unitQuote(service, Collections.emptySet(), Collections.emptyMap()).getCompleteTotal())
        .isEqualByComparingTo("1.20");
    assertThat(unitQuote(service, Collections.emptySet(), Collections.emptyMap()).getCompleteTotal())
        .isEqualByComparingTo("2.75");
    assertThat(service.quoteUnitPrices(new MockHttpSession(), flow.getRevision(), ANIMAL, Collections.emptySet(),
        Collections.emptyMap())).isEmpty();
    assertThat(
        service.quoteUnitPrices(session, UUID.randomUUID(), ANIMAL, Collections.emptySet(), Collections.emptyMap()))
            .isEmpty();
    Estimate duplicate = unitQuote(
        service(required("one", null, mapping("ONE")), required("two", null, mapping("ONE"))), Collections.emptySet(),
        Collections.emptyMap());
    assertThat(duplicate.getLines()).extracting(line -> line.getCostState()).containsOnly(CostState.DUPLICATE_ITEM);
    assertThat(duplicate.getCompleteTotal()).isNull();
    assertThat(duplicate.getCalculatedRequiredSubtotal()).isNull();
  }

  @Test
  void doesNotTreatMissingApprovedDataAsAFreeQuoteOrChangeTheExistingCart() {
    Cart cart = mock(Cart.class);
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    SupplyEstimateService unavailable = new SupplyEstimateService(recommendations, items, Optional.empty());
    assertThat(unavailable.quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.emptySet(),
        Collections.emptyMap())).isEmpty();
    assertThat(
        service().quoteUnitPrices(session, flow.getRevision(), ANIMAL, Collections.emptySet(), Collections.emptyMap()))
            .isEmpty();
    when(items.getSupplyCatalogItem("ONE")).thenReturn(item("ONE", "2.10", "P", 5));
    Estimate quote = unitQuote(service(required("one", null, mapping("ONE"))), Collections.emptySet(),
        Collections.singletonMap("one", 1));
    assertThat(quote.getCompleteTotal()).isEqualByComparingTo("4.20");
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isSameAs(cart);
    verifyNoInteractions(cart);
  }

  private Estimate unitQuote(SupplyEstimateService service, Set<String> owned, Map<String, Integer> additions) {
    return service.quoteUnitPrices(session, flow.getRevision(), ANIMAL, owned, additions).get();
  }

  private Estimate estimate(SupplyEstimateService service, Set<String> owned) {
    return service.estimate(session, flow.getRevision(), ANIMAL, owned).get();
  }

  private SupplyEstimateService service(Supply... supplies) {
    List<Supply> rows = Arrays.asList(supplies);
    return new SupplyEstimateService(recommendations, items, Optional.of((product, conditions) -> rows));
  }

  private static Supply required(String id, Integer quantity, Mapping mapping) {
    return new Supply(id, ANIMAL, "fixture", null, true, "source", "v1", Necessity.REQUIRED, quantity, mapping);
  }

  private static Mapping mapping(String itemId) {
    return new Mapping(itemId, GOODS);
  }

  private static SupplyCatalogItem item(String id, String price, String status, Integer stock) {
    return new SupplyCatalogItem(id, GOODS, price == null ? null : new BigDecimal(price), status, stock);
  }
}
