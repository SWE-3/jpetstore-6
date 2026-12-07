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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.mapper.ProductMapper;
import org.mybatis.jpetstore.service.ApprovedSupplies;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.RecommendationService;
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
  private static final String TOKEN = "fixture-token";
  private static final String ANIMAL = "fixture-animal";
  private final MockHttpSession session = new MockHttpSession();
  private AdoptionFlow flow;
  private final ApprovedSupplies supplies = mock(ApprovedSupplies.class);
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    Product product = new Product();
    product.setProductId(ANIMAL);
    product.setName("Fixture animal");
    ProductMapper products = mock(ProductMapper.class);
    when(products.getAdoptionProducts()).thenReturn(List.of(product));
    Profile profile = new Profile(true, 0, false, false, null, null, "Fixture source", "Fixture caution");
    RecommendationService recommendations = new RecommendationService(products,
        Optional.of(() -> Map.of(ANIMAL, profile)));
    LivingConditions conditions = new LivingConditions();
    conditions.setCareMinutes(30);
    flow = new AdoptionFlow(conditions).withSelectedAnimal(ANIMAL).skipPhoto();
    ItemMapper items = mock(ItemMapper.class);
    when(items.getSupplyCatalogItem("item"))
        .thenReturn(new SupplyCatalogItem("item", "product", new BigDecimal("10.00"), "fixture-sale", 2));
    when(supplies.findForAnimal(any(), any()))
        .thenReturn(List.of(supply("food", ANIMAL, true, new Mapping("item", "product")),
            supply("foreign", "another", true, null), supply("unapproved", ANIMAL, false, null)));
    mvc = MockMvcBuilders.standaloneSetup(new SupplyEstimateController(recommendations,
        new SupplyEstimateService(recommendations, items, Optional.of(supplies)), "fixture-sale"::equals)).build();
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
