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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.mapper.ProductMapper;
import org.mybatis.jpetstore.service.ApprovedSupplies;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.ItemSalePolicy;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.SupplyCartService;
import org.mybatis.jpetstore.service.SupplyEstimateService;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SupplyEstimateControllerTest {

  private static final String URL = "/adopt/supplies";
  private static final String CART_URL = "/adopt/cart/items";
  private static final String TOKEN = "fixture-token";
  private static final String ANIMAL = "fixture-animal";
  private final MockHttpSession session = new MockHttpSession();
  private AdoptionFlow flow;
  private final ApprovedSupplies supplies = mock(ApprovedSupplies.class);
  private final ItemMapper items = mock(ItemMapper.class);
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    Product product = new Product();
    product.setProductId(ANIMAL);
    product.setName("Fixture animal");
    ProductMapper products = mock(ProductMapper.class);
    when(products.getAdoptionProducts()).thenReturn(List.of(product));
    Profile profile = new Profile(true, 0, false, false, java.math.BigDecimal.ONE, java.math.BigDecimal.ONE,
        "Fixture source", "Fixture caution");
    RecommendationService recommendations = new RecommendationService(products,
        Optional.of(() -> Map.of(ANIMAL, profile)));
    LivingConditions conditions = new LivingConditions();
    conditions.setCareMinutes(30);
    conditions.setWidth(java.math.BigDecimal.TEN);
    conditions.setDepth(java.math.BigDecimal.TEN);
    flow = new AdoptionFlow(conditions).withSelectedAnimal(ANIMAL).skipPhoto();
    catalog("item", "10.00", "fixture-sale", 2);
    when(supplies.findForAnimal(any(), any()))
        .thenReturn(List.of(supply("food", ANIMAL, true, new Mapping("item", "product")),
            supply("foreign", "another", true, null), supply("unapproved", ANIMAL, false, null)));
    SupplyEstimateService estimates = new SupplyEstimateService(recommendations, items, Optional.of(supplies));
    ItemSalePolicy salePolicy = "fixture-sale"::equals;
    mvc = MockMvcBuilders.standaloneSetup(new SupplyEstimateController(recommendations, estimates, salePolicy,
        new SupplyCartService(estimates, items, Optional.of(salePolicy)))).build();
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    session.setAttribute(LivingConditionsController.CSRF_ATTRIBUTE, TOKEN);
  }

  @Test
  void requotesOnlyCurrentApprovedSuppliesWithoutChangingFlowOrCart() throws Exception {
    Cart cart = new Cart();
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    MvcResult page = mvc.perform(get(URL).session(session)).andExpect(status().isOk()).andReturn();
    assertThat(page.getModelAndView().getViewName()).isEqualTo("adopt/Supplies");
    assertThat(page.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
    Estimate initial = estimate(page);
    assertThat(initial.getLines()).extracting(line -> line.getSupplyId()).containsExactly("food");
    assertThat(initial.getCompleteTotal()).isEqualByComparingTo("10.00");

    Estimate added = estimate(
        mvc.perform(submission().param("additionalQuantity.food", "2")).andExpect(status().isOk()).andReturn());
    assertThat(added.getLines().get(0).getEstimatedAmount()).isEqualByComparingTo("30.00");
    assertThat(added.getCompleteTotal()).isEqualByComparingTo("30.00");
    Estimate owned = estimate(
        mvc.perform(submission().param("ownedIds", "food")).andExpect(status().isOk()).andReturn());
    assertThat(owned.getLines().get(0).isOwned()).isTrue();
    assertThat(owned.getCompleteTotal()).isZero();
    assertThat(session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE)).isSameAs(flow);
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isSameAs(cart);
    assertThat(cart.getNumberOfItems()).isZero();
  }

  @Test
  void distinguishesPartialSubtotalFromMissingApprovedList() throws Exception {
    when(supplies.findForAnimal(any(), any())).thenReturn(
        List.of(supply("food", ANIMAL, true, new Mapping("item", "product")), supply("unmapped", ANIMAL, true, null)));
    Estimate quote = estimate(mvc.perform(get(URL).session(session)).andExpect(status().isOk()).andReturn());
    assertThat(quote.getUnpricedSupplyIds()).containsExactly("unmapped");
    assertThat(quote.getCalculatedRequiredSubtotal()).isEqualByComparingTo("10.00");
    assertThat(quote.getCompleteTotal()).isNull();

    when(supplies.findForAnimal(any(), any())).thenReturn(List.of());
    assertThat(estimate(mvc.perform(get(URL).session(session)).andExpect(status().isOk()).andReturn())).isNull();
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();
  }

  @Test
  void rejectsMalformedQuantitiesAndIdsOutsideTheCurrentQuote() throws Exception {
    for (String value : List.of("-1", "1.5", "", "2147483647", "2147483648")) {
      mvc.perform(submission().param("additionalQuantity.food", value)).andExpect(status().isBadRequest());
    }
    mvc.perform(submission().param("additionalQuantity.food", "0", "1")).andExpect(status().isBadRequest());
    mvc.perform(submission().param("additionalQuantity.foreign", "2")).andExpect(status().isBadRequest());
    mvc.perform(submission().param("ownedIds", "foreign")).andExpect(status().isBadRequest());
    mvc.perform(submission().param("ownedIds", "food").param("additionalQuantity.food", "1"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void requiresSessionCsrfAndCurrentRevision() throws Exception {
    mvc.perform(get(URL)).andExpect(redirectedUrl("/adopt/conditions"));
    mvc.perform(post(URL).session(session).param("revision", flow.getRevision().toString()))
        .andExpect(redirectedUrl("/adopt/recommendations"));
    mvc.perform(post(URL).session(session).param("csrfToken", TOKEN).param("revision", "stale"))
        .andExpect(redirectedUrl("/adopt/recommendations"));
  }

  @Test
  void addsOnlySelectedQuantityAndReplayingThePostDoesNotAddAgain() throws Exception {
    addSecondSupply();
    Cart cart = new Cart();
    cart.addItem(item("existing", "20.00", "fixture-sale", 5), true);
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    String key = UUID.randomUUID().toString();

    for (String notice : List.of("선택한 준비물", "이미 반영된 요청")) {
      MvcResult result = mvc.perform(
          cartSubmission(key, "food", "item", "10.00").param("additionalQuantity.food", "1").param("ownedIds", "bed"))
          .andExpect(redirectedUrl("/cart")).andReturn();
      assertThat(result.getFlashMap().get("supplyCartNotice").toString()).contains(notice);
    }
    assertThat(cart.getNumberOfItems()).isEqualTo(2);
    assertThat(cart.getItemById("item").getQuantity()).isEqualTo(2);
    assertThat(cart.getItemById("existing").getQuantity()).isEqualTo(1);
    assertThat(cart.containsItemId("bed-item")).isFalse();

    mvc.perform(cartSubmission(key, "food", "item", "10.00")).andExpect(status().isConflict());
    assertThat(cart.getItemById("item").getQuantity()).isEqualTo(2);
  }

  @Test
  void keepsPreviouslyConfirmedPricesForOtherItemsAndRequiresAFreshRequestId() throws Exception {
    addSecondSupply();
    catalog("item", "12.50", "fixture-sale", 2);
    catalog("bed-item", "8.75", "fixture-sale", 10);
    String original = UUID.randomUUID().toString();
    MvcResult first = mvc
        .perform(cartSubmission(original, "food", "item", "10.00").param("cartSupplyIds", "bed")
            .param("cartItem.bed", "bed-item").param("cartPrice.bed", "8.00"))
        .andExpect(status().isConflict()).andReturn();
    Map<String, Object> firstModel = first.getModelAndView().getModel();
    assertThat(firstModel.get("cartErrorItem")).isEqualTo("item");
    assertThat((List<?>) firstModel.get("cartConfirmation")).hasSize(2);
    String firstRetry = firstModel.get("cartRequestId").toString();
    assertThat(firstRetry).isNotEqualTo(original);
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();
    mvc.perform(cartSubmission(original, "food", "item", "12.50").param("cartSupplyIds", "bed")
        .param("cartItem.bed", "bed-item").param("cartPrice.bed", "8.00")).andExpect(status().isConflict());

    MvcResult second = mvc
        .perform(cartSubmission(firstRetry, "food", "item", "12.50").param("cartSupplyIds", "bed")
            .param("cartItem.bed", "bed-item").param("cartPrice.bed", "8.00"))
        .andExpect(status().isConflict()).andReturn();
    Map<String, Object> secondModel = second.getModelAndView().getModel();
    assertThat(secondModel.get("cartErrorItem")).isEqualTo("bed-item");
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();

    mvc.perform(cartSubmission(secondModel.get("cartRequestId").toString(), "food", "item", "12.50")
        .param("cartSupplyIds", "bed").param("cartItem.bed", "bed-item").param("cartPrice.bed", "8.75"))
        .andExpect(redirectedUrl("/cart"));
    Cart cart = (Cart) session.getAttribute(Cart.SESSION_ATTRIBUTE);
    assertThat(cart.getSubTotal()).isEqualByComparingTo("21.25");
  }

  @Test
  void rejectsMissingSelectionOwnedItemsForgedValuesAndStaleForms() throws Exception {
    mvc.perform(post(CART_URL)).andExpect(redirectedUrl("/adopt/conditions"));
    mvc.perform(post(CART_URL).session(session)).andExpect(status().isForbidden());
    mvc.perform(post(CART_URL).session(session).param("csrfToken", TOKEN).param("revision", "stale"))
        .andExpect(redirectedUrl("/adopt/recommendations"));
    mvc.perform(post(CART_URL).session(session).param("csrfToken", TOKEN)
        .param("revision", flow.getRevision().toString()).param("cartRequestId", UUID.randomUUID().toString()))
        .andExpect(status().isBadRequest());
    String key = UUID.randomUUID().toString();
    mvc.perform(cartSubmission(key, "food", "item", "10.00").param("ownedIds", "food"))
        .andExpect(status().isBadRequest());
    mvc.perform(cartSubmission(key, "food", "item", "10.00").param("additionalQuantity.food", "2147483647"))
        .andExpect(status().isBadRequest());
    mvc.perform(cartSubmission(key, "food", "item", "-10.00")).andExpect(status().isBadRequest());
    mvc.perform(cartSubmission(key, "food", "different-item", "10.00")).andExpect(status().isConflict());
    mvc.perform(cartSubmission(UUID.randomUUID().toString(), "foreign", "item", "10.00"))
        .andExpect(status().isConflict());
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();
  }

  @Test
  void validatesStockAndSaleStatusBeforeChangingAnExistingCart() throws Exception {
    Cart cart = new Cart();
    cart.addItem(item("item", "10.00", "fixture-sale", 2), true);
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    MvcResult shortage = mvc
        .perform(
            cartSubmission(UUID.randomUUID().toString(), "food", "item", "10.00").param("additionalQuantity.food", "1"))
        .andExpect(status().isConflict()).andReturn();
    assertThat(shortage.getModelAndView().getModel().get("cartError").toString()).contains("재고가 부족");
    assertCartFailure("fixture-sale", 0, "품절");
    assertCartFailure("fixture-blocked", 4, "판매할 수 없는");
    assertCartFailure(null, 4, "아직 확정되지");
    assertThat(cart.getItemById("item").getQuantity()).isEqualTo(1);
  }

  private void assertCartFailure(String saleCode, int stock, String message) throws Exception {
    catalog("item", "10.00", saleCode, stock);
    MvcResult result = mvc.perform(cartSubmission(UUID.randomUUID().toString(), "food", "item", "10.00"))
        .andExpect(status().isConflict()).andReturn();
    assertThat(result.getModelAndView().getModel().get("cartError").toString()).contains(message);
  }

  private void addSecondSupply() {
    when(supplies.findForAnimal(any(), any()))
        .thenReturn(List.of(supply("food", ANIMAL, true, new Mapping("item", "product")),
            supply("bed", ANIMAL, true, new Mapping("bed-item", "product"))));
    catalog("bed-item", "8.00", "fixture-sale", 10);
  }

  private void catalog(String id, String price, String status, int quantity) {
    when(items.getSupplyCatalogItem(id))
        .thenReturn(new SupplyCatalogItem(id, "product", new BigDecimal(price), status, quantity));
    when(items.getCurrentCartItem(id)).thenReturn(item(id, price, status, quantity));
  }

  private static Item item(String id, String price, String status, int quantity) {
    Product product = new Product();
    product.setProductId("product");
    Item item = new Item();
    item.setItemId(id);
    item.setProduct(product);
    item.setListPrice(new BigDecimal(price));
    item.setStatus(status);
    item.setQuantity(quantity);
    return item;
  }

  private MockHttpServletRequestBuilder cartSubmission(String key, String supplyId, String itemId, String price) {
    return post(CART_URL).session(session).param("csrfToken", TOKEN).param("revision", flow.getRevision().toString())
        .param("cartRequestId", key).param("cartSupplyIds", supplyId).param("cartItem." + supplyId, itemId)
        .param("cartPrice." + supplyId, price);
  }

  private MockHttpServletRequestBuilder submission() {
    return post(URL).session(session).param("csrfToken", TOKEN).param("revision", flow.getRevision().toString());
  }

  private static Estimate estimate(MvcResult result) {
    return (Estimate) result.getModelAndView().getModel().get("estimate");
  }

  private static Supply supply(String id, String animal, boolean approved, Mapping mapping) {
    return new Supply(id, animal, id, "fixture specification", approved, "source", "v1", Necessity.REQUIRED, null,
        mapping);
  }
}
