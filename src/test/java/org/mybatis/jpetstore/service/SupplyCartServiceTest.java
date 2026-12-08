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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCartService.Request;
import org.mybatis.jpetstore.service.SupplyCartService.Selection;
import org.springframework.mock.web.MockHttpSession;

class SupplyCartServiceTest {

  private static final String ANIMAL = "ANIMAL";
  private static final String GOODS = "GOODS";
  private final MockHttpSession session = new MockHttpSession();
  private final AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal(ANIMAL);
  private final ItemMapper items = mock(ItemMapper.class);
  private final Map<String, SupplyCatalogItem> catalog = new HashMap<>();
  private SupplyEstimateService estimates;
  private SupplyCartService service;

  @Test
  void anUnconfirmedDatabaseSaleCodeDoesNotBecomeAConfirmedSalesBan() {
    ItemSalePolicy unconfirmed = new ItemSalePolicy() {
      @Override
      public boolean canSell(String code) {
        return false;
      }

      @Override
      public Status statusOf(String code) {
        return Status.UNCONFIRMED;
      }
    };
    SupplyCartService guarded = new SupplyCartService(estimates, items, Optional.of(unconfirmed));
    assertThat(guarded.add(session, request(line("one", "ITEM1", "1", "10"))).code)
        .isEqualTo(Code.SALE_POLICY_UNCONFIRMED);
    assertThat(cart()).isNull();
  }

  @BeforeEach
  void setUp() {
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    RecommendationService recommendations = mock(RecommendationService.class);
    Result result = new Result(
        Collections.singletonList(new Candidate(product(ANIMAL), null, Collections.emptyList(), false)),
        Collections.emptyList());
    when(recommendations.recommend(any())).thenReturn(result);
    ApprovedSupplies approved = (animal, conditions) -> Arrays.asList(supply("one", "ITEM1", ANIMAL, true),
        supply("two", "ITEM2", ANIMAL, true), supply("three", "ITEM3", "OTHER", true),
        supply("four", "ITEM4", ANIMAL, false));
    estimates = new SupplyEstimateService(recommendations, items, Optional.of(approved));
    service = new SupplyCartService(estimates, items, Optional.of("TEST-SALE"::equals));
    when(items.getSupplyCatalogItem(any())).thenAnswer(invocation -> catalog.get(invocation.getArgument(0)));
    when(items.getCurrentCartItem(any())).thenAnswer(invocation -> detail(catalog.get(invocation.getArgument(0))));
    stock("ITEM1", GOODS, "10.00", "TEST-SALE", 5);
    stock("ITEM2", GOODS, "2.00", "TEST-SALE", 5);
  }

  @Test
  void addsOnlyExplicitSelectionAndPreservesOtherCartLines() {
    Cart old = new Cart();
    old.addItem(detail(new SupplyCatalogItem("EXISTING", GOODS, BigDecimal.ONE, "TEST-SALE", 1)), true);
    session.setAttribute(Cart.SESSION_ATTRIBUTE, old);
    Request request = request(line("one", "ITEM1", "2", "10"));
    assertThat(service.add(session, request).code).isEqualTo(Code.ADDED);
    assertThat(cart()).isSameAs(old);
    assertThat(cart().getItemById("EXISTING").getQuantity()).isEqualTo(1);
    assertThat(cart().getItemById("ITEM1").getQuantity()).isEqualTo(2);
    assertThat(cart().containsItemId("ITEM2")).isFalse();
    assertThat(cart().getSubTotal()).isEqualByComparingTo("21.00");
    assertThat(service.add(session, request).code).isEqualTo(Code.ALREADY_ADDED);
    assertThat(cart().getItemById("ITEM1").getQuantity()).isEqualTo(2);
    assertThat(service.add(session, request(line("one", "ITEM1", "1", "10"))).code).isEqualTo(Code.ADDED);
    assertThat(cart().getItemById("ITEM1").getQuantity()).isEqualTo(3);
  }

  @Test
  void validatesEntireBatchBeforeChangingTheCartAndAllowsSameBodyToRetry() {
    Request request = request(line("one", "ITEM1", "2", "10"), line("two", "ITEM2", "1", "2"));
    stock("ITEM2", GOODS, "2.00", "TEST-SALE", 0);
    assertThat(service.add(session, request).code).isEqualTo(Code.OUT_OF_STOCK);
    assertThat(cart()).isNull();
    assertThat(service.add(session, new Request(request.requestId, flow.getRevision(), ANIMAL,
        Collections.singletonList(line("one", "ITEM1", "1", "10")))).code).isEqualTo(Code.REQUEST_CONFLICT);
    stock("ITEM2", GOODS, "2.00", "TEST-SALE", 5);
    assertThat(service.add(session, request).code).isEqualTo(Code.ADDED);
    assertThat(cart().getItemById("ITEM1").getQuantity()).isEqualTo(2);
    assertThat(cart().getItemById("ITEM2").getQuantity()).isEqualTo(1);
  }

  @Test
  void 같은_연결_상품의_후보_품목은_담고_다른_상품의_품목은_거부() {
    stock("ITEM1-B", GOODS, "20.00", "TEST-SALE", 5);
    stock("ELSEWHERE", "UNRELATED", "1.00", "TEST-SALE", 5);
    assertThat(service.add(session, request(line("one", "ELSEWHERE", "1", "1"))).code).isEqualTo(Code.UNAPPROVED_ITEM);
    assertThat(service.add(session, request(line("one", "ITEM1-B", "1", "20"))).code).isEqualTo(Code.ADDED);
    assertThat(cart().containsItemId("ITEM1-B")).isTrue();
    assertThat(cart().containsItemId("ITEM1")).isFalse();
  }

  @Test
  void rejectsUnknownMappingWrongScopeAndMissingCatalogItem() {
    Selection first = line("one", "ITEM1", "1", "10");
    assertThat(service.add(new MockHttpSession(), request(first)).code).isEqualTo(Code.INVALID_FLOW);
    assertThat(service.add(session,
        new Request(UUID.randomUUID(), UUID.randomUUID(), ANIMAL, Collections.singletonList(first))).code)
            .isEqualTo(Code.INVALID_FLOW);
    assertThat(service.add(session, request(line("one", "ITEM2", "1", "2"))).code).isEqualTo(Code.UNAPPROVED_ITEM);
    assertThat(service.add(session, request(line("three", "ITEM3", "1", "2"))).code).isEqualTo(Code.UNAPPROVED_ITEM);
    assertThat(service.add(session, request(line("four", "ITEM4", "1", "2"))).code).isEqualTo(Code.UNAPPROVED_ITEM);
    catalog.remove("ITEM1");
    assertThat(service.add(session, request(first)).code).isEqualTo(Code.ITEM_NOT_FOUND);
    stock("ITEM1", "UNRELATED", "10", "TEST-SALE", 5);
    assertThat(service.add(session, request(first)).code).isEqualTo(Code.MAPPING_CHANGED);
    Request beforeChange = request(first);
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow.withSelectedAnimal("OTHER"));
    assertThat(service.add(session, beforeChange).code).isEqualTo(Code.INVALID_FLOW);
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, new AdoptionFlow(new LivingConditions()));
    assertThat(service.add(session, beforeChange).code).isEqualTo(Code.INVALID_FLOW);
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE,
        new AdoptionFlow(new LivingConditions()).withSelectedAnimal(ANIMAL));
    assertThat(service.add(session, beforeChange).code).isEqualTo(Code.INVALID_FLOW);
    assertThat(cart()).isNull();
  }

  @Test
  void rejectsInvalidQuantitiesDuplicatesOverflowAndInsufficientCombinedStock() {
    for (String quantity : Arrays.asList("0", "-1", "1.5", "2147483648")) {
      assertThat(service.add(session, request(line("one", "ITEM1", quantity, "10"))).code)
          .isEqualTo(Code.INVALID_QUANTITY);
    }
    assertThat(service.add(session, request(line("one", "ITEM1", "1", "10"), line("one", "ITEM1", "2", "10"))).code)
        .isEqualTo(Code.DUPLICATE_ITEM);
    assertThat(service.add(session, request(line("one", "ITEM1", "4", "10"))).code).isEqualTo(Code.ADDED);
    assertThat(service.add(session, request(line("one", "ITEM1", "2", "10"))).code).isEqualTo(Code.INSUFFICIENT_STOCK);
    assertThat(cart().getItemById("ITEM1").getQuantity()).isEqualTo(4);
    cart().setQuantityByItemId("ITEM1", Integer.MAX_VALUE);
    assertThat(service.add(session, request(line("one", "ITEM1", "1", "10"))).code).isEqualTo(Code.INVALID_QUANTITY);
  }

  @Test
  void requotesDatabasePriceAndRequiresAnExplicitPolicyAndFreshConfirmation() {
    Request request = request(line("one", "ITEM1", "1", "10"));
    stock("ITEM1", GOODS, "11.75", "TEST-SALE", 5);
    SupplyCartService.Result changed = service.add(session, request);
    assertThat(changed.code).isEqualTo(Code.PRICE_CONFIRMATION_REQUIRED);
    assertThat(changed.latest.listPrice).isEqualByComparingTo("11.75");
    assertThat(cart()).isNull();
    SupplyCartService off = new SupplyCartService(estimates, items, Optional.empty());
    Selection confirmed = line("one", "ITEM1", "1", "11.75");
    assertThat(off.add(session, request(confirmed)).code).isEqualTo(Code.SALE_POLICY_UNCONFIRMED);
    stock("ITEM1", GOODS, "11.75", "OFF", 5);
    assertThat(service.add(session, request(confirmed)).code).isEqualTo(Code.NOT_FOR_SALE);
    stock("ITEM1", GOODS, null, "TEST-SALE", 5);
    assertThat(service.add(session, request(confirmed)).code).isEqualTo(Code.INVALID_PRICE);
    stock("ITEM1", GOODS, "-1", "TEST-SALE", 5);
    assertThat(service.add(session, request(confirmed)).code).isEqualTo(Code.INVALID_PRICE);
    stock("ITEM1", GOODS, "11.75", "TEST-SALE", null);
    assertThat(service.add(session, request(confirmed)).code).isEqualTo(Code.STOCK_UNKNOWN);
    stock("ITEM1", GOODS, "11.75", "TEST-SALE", 5);
    assertThat(service.add(session, request(confirmed)).code).isEqualTo(Code.ADDED);
    assertThat(cart().getSubTotal()).isEqualByComparingTo("11.75");
    stock("ITEM1", GOODS, "12.00", "TEST-SALE", 5);
    assertThat(service.add(session, request(line("one", "ITEM1", "1", "12.00"))).code)
        .isEqualTo(Code.CART_ITEM_CONFLICT);
    assertThat(cart().getSubTotal()).isEqualByComparingTo("11.75");
    verify(items, never()).updateInventoryQuantity(any());
  }

  @Test
  void concurrentRetriesWithTheSameKeyMutateOnce() throws Exception {
    Request request = request(line("one", "ITEM1", "1", "10"));
    ExecutorService executor = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    try {
      Callable<Code> attempt = () -> {
        start.await();
        return service.add(session, request).code;
      };
      Future<Code> first = executor.submit(attempt);
      Future<Code> second = executor.submit(attempt);
      start.countDown();
      assertThat(Arrays.asList(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS)))
          .containsExactlyInAnyOrder(Code.ADDED, Code.ALREADY_ADDED);
      assertThat(cart().getItemById("ITEM1").getQuantity()).isEqualTo(1);
    } finally {
      executor.shutdownNow();
    }
  }

  private Cart cart() {
    return (Cart) session.getAttribute(Cart.SESSION_ATTRIBUTE);
  }

  private Request request(Selection... selections) {
    return new Request(UUID.randomUUID(), flow.getRevision(), ANIMAL, Arrays.asList(selections));
  }

  private static Selection line(String supply, String item, String quantity, String price) {
    return new Selection(supply, item, new BigDecimal(quantity), new BigDecimal(price));
  }

  private void stock(String id, String product, String price, String state, Integer quantity) {
    catalog.put(id, new SupplyCatalogItem(id, product, price == null ? null : new BigDecimal(price), state, quantity));
  }

  private static Supply supply(String id, String itemId, String animal, boolean approved) {
    return new Supply(id, animal, "fixture", null, approved, "source", "v1", Necessity.REQUIRED, 1,
        new Mapping(itemId, GOODS));
  }

  private static Product product(String id) {
    Product product = new Product();
    product.setProductId(id);
    return product;
  }

  private static Item detail(SupplyCatalogItem facts) {
    Item item = new Item();
    item.setItemId(facts.itemId);
    item.setProduct(product(facts.productId));
    item.setStatus(facts.saleStatusCode);
    item.setListPrice(facts.listPrice);
    item.setQuantity(facts.inventoryQuantity == null ? 0 : facts.inventoryQuantity);
    return item;
  }
}
