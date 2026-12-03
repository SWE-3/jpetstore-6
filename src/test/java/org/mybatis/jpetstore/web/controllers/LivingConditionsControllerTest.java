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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Category;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.mapper.ProductMapper;
import org.mybatis.jpetstore.service.CatalogService;
import org.mybatis.jpetstore.service.LivingConditionsService;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindingResult;

class LivingConditionsControllerTest {

  private static final String CONDITIONS = "/adopt/conditions";
  private static final String RECOMMENDATIONS = "/adopt/recommendations";
  private MockMvc mvc;
  private MockHttpSession session;
  private String token;
  private final Map<String, Profile> profiles = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    Category category = new Category();
    category.setCategoryId("TEST-CAT");
    category.setName("Test category");
    Product animal = new Product();
    animal.setProductId("TEST-PET");
    animal.setName("Test pet");

    CatalogService catalog = mock(CatalogService.class);
    when(catalog.getCategoryList()).thenReturn(Collections.singletonList(category));
    when(catalog.getProductListByCategory("TEST-CAT")).thenReturn(Collections.singletonList(animal));

    Product other = new Product();
    other.setProductId("OTHER-PET");
    ProductMapper products = mock(ProductMapper.class);
    when(products.getAdoptionProducts()).thenReturn(Arrays.asList(animal, other));
    RecommendationService recommendations = new RecommendationService(products, Optional.of(() -> profiles));
    mvc = MockMvcBuilders
        .standaloneSetup(new LivingConditionsController(new LivingConditionsService(catalog), recommendations)).build();
    MvcResult page = mvc.perform(get(CONDITIONS)).andReturn();
    session = (MockHttpSession) page.getRequest().getSession(false);
    token = (String) model(page).get("csrfToken");
    assertThat(model(page)).containsKey("animalOptions");
  }

  @Test
  void savesWithoutPhotoAndRestoresFromNextStep() throws Exception {
    MvcResult result = mvc.perform(
        submission("  거실  ", "45", "true", "true").param("width", "1.25").param("depth", "2").param("unit", "m")
            .param("petKinds", "고양이").param("preferredAnimalIds", "TEST-PET").param("additionalConditions", "낮에 재택근무"))
        .andReturn();

    assertThat(result.getResponse().getRedirectedUrl()).isEqualTo(RECOMMENDATIONS);
    AdoptionFlow saved = flow();
    assertThat(saved.getConditions().getWidthCm()).isEqualByComparingTo("125");
    assertThat(saved.getConditions().getDepthCm()).isEqualByComparingTo("200");
    assertThat(saved.getConditions().getAdditionalConditions()).isEqualTo("낮에 재택근무");
    assertThat(mvc.perform(get(RECOMMENDATIONS).session(session)).andReturn().getModelAndView().getViewName())
        .isEqualTo("adopt/Recommendations");

    LivingConditions restored = (LivingConditions) model(mvc.perform(get(CONDITIONS).session(session)).andReturn())
        .get("livingConditions");
    assertThat(restored.getSpace()).isEqualTo("거실");
    assertThat(restored.getCareMinutes()).isEqualTo(45);
    assertThat(restored.getUnit()).isEqualTo("m");
    assertThat(restored.getPetKinds()).isEqualTo("고양이");
    assertThat(restored.getPreferredAnimalIds()).containsExactly("TEST-PET");
    restored.getPreferredAnimalIds().clear();
    assertThat(saved.getConditions().getPreferredAnimalIds()).containsExactly("TEST-PET");
  }

  @Test
  void validatesSelectionAndInvalidatesPreviousSelectionRevision() throws Exception {
    Profile approved = new Profile(true, 30, false, false, null, null, "Fixture source", "Fixture caution");
    profiles.put("TEST-PET", approved);
    profiles.put("OTHER-PET", approved);
    mvc.perform(submission("room", "45", "true", "false"));
    AdoptionFlow initial = flow();

    mvc.perform(selection(initial, "UNKNOWN", token));
    assertThat(flow()).isSameAs(initial);
    mvc.perform(selection(initial, "TEST-PET", "invalid"));
    assertThat(flow()).isSameAs(initial);
    mvc.perform(selection(initial, "TEST-PET", token));
    AdoptionFlow first = flow();
    assertThat(first.matchesSelection(first.getRevision(), "TEST-PET")).isTrue();
    mvc.perform(selection(first, "TEST-PET", token));
    assertThat(flow()).isSameAs(first);

    mvc.perform(selection(initial, "OTHER-PET", token));
    assertThat(flow()).isSameAs(first);
    profiles.remove("OTHER-PET");
    mvc.perform(selection(first, "OTHER-PET", token));
    assertThat(flow()).isSameAs(first);
    profiles.put("OTHER-PET", approved);
    mvc.perform(selection(first, "OTHER-PET", token));
    assertThat(flow().getSelectedAnimalId()).isEqualTo("OTHER-PET");
    assertThat(flow().matchesSelection(first.getRevision(), "TEST-PET")).isFalse();

    AdoptionFlow second = flow();
    mvc.perform(submission("room", "50", "true", "false"));
    assertThat(flow().getSelectedAnimalId()).isNull();
    assertThat(flow().getRevision()).isNotEqualTo(second.getRevision());
  }

  @Test
  void redirectsSelectionWithoutSession() throws Exception {
    assertThat(mvc.perform(post(RECOMMENDATIONS + "/select")).andReturn().getResponse().getRedirectedUrl())
        .isEqualTo(CONDITIONS);
  }

  private MockHttpServletRequestBuilder selection(AdoptionFlow flow, String id, String submittedToken) {
    return post(RECOMMENDATIONS + "/select").session(session).param("revision", flow.getRevision().toString())
        .param("animalId", id).param("csrfToken", submittedToken);
  }

  @Test
  void rejectsMissingRequiredFields() throws Exception {
    BindingResult result = reject(post(CONDITIONS).session(session).param("csrfToken", token));
    assertThat(result.getFieldErrors()).extracting("field").contains("space", "careMinutes", "canWalk", "hasPets");
    assertThat(flow()).isNull();
  }

  @Test
  void rejectsMalformedAndOutOfRangeNumbersAndUnits() throws Exception {
    BindingResult result = reject(
        submission("거실", "many", "maybe", "false").param("width", "wide").param("depth", "-1.5").param("unit", "in"));
    assertThat(result.getFieldErrors()).extracting("field").contains("careMinutes", "canWalk", "width", "depth",
        "unit");
    assertThat(result.getFieldError("width").getRejectedValue()).isEqualTo("wide");
    assertThat(result.getFieldError("careMinutes").getRejectedValue()).isEqualTo("many");

    assertThat(
        reject(submission("거실", "1441", "true", "false").param("width", "101").param("depth", "0").param("unit", "m"))
            .getFieldErrors()).extracting("field").contains("careMinutes", "width", "depth");

    assertThat(reject(submission("거실", "0", "true", "false").param("width", "10")).hasFieldErrors("depth")).isTrue();
  }

  @Test
  void rejectsOverlappingAndUnknownAnimalIds() throws Exception {
    BindingResult result = reject(submission("거실", "30", "false", "false")
        .param("preferredAnimalIds", "TEST-PET", "UNKNOWN-ID").param("excludedAnimalIds", "TEST-PET"));
    assertThat(result.getFieldError("preferredAnimalIds").getCode()).isEqualTo("unknown");
    assertThat(result.getFieldError("excludedAnimalIds").getCode()).isEqualTo("overlap");
    assertThat(((LivingConditions) result.getTarget()).getPreferredAnimalIds()).contains("TEST-PET");
  }

  @Test
  void requiresExistingPetKindsOnlyWhenPetsArePresent() throws Exception {
    assertThat(reject(submission("거실", "30", "true", "true")).hasFieldErrors("petKinds")).isTrue();
    assertThat(reject(submission("거실", "30", "true", "false").param("petKinds", "고양이")).hasFieldErrors("petKinds"))
        .isTrue();
  }

  @Test
  void preservesInvalidDraftOnScreenAndPreviousValidSessionSnapshot() throws Exception {
    mvc.perform(submission("기존 공간", "30", "true", "false")).andReturn();
    AdoptionFlow saved = flow();
    assertThat(saved).isNotNull();

    BindingResult result = reject(submission("수정 공간", "-1", "true", "false").param("additionalConditions", "유지할 메모"));
    LivingConditions rejected = (LivingConditions) result.getTarget();
    assertThat(rejected.getSpace()).isEqualTo("수정 공간");
    assertThat(rejected.getAdditionalConditions()).isEqualTo("유지할 메모");
    assertThat(flow().getRevision()).isEqualTo(saved.getRevision());
    assertThat(flow().getConditions().getSpace()).isEqualTo("기존 공간");
  }

  @Test
  void returnsToInputWhenSessionIsMissingOrTokenDoesNotMatch() throws Exception {
    MvcResult missing = mvc.perform(get(RECOMMENDATIONS)).andReturn();
    assertThat(missing.getResponse().getRedirectedUrl()).isEqualTo(CONDITIONS);
    assertThat(missing.getFlashMap().get("adoptNotice")).isNotNull();

    assertThat(mvc.perform(post(CONDITIONS).param("csrfToken", token)).andReturn().getResponse().getRedirectedUrl())
        .isEqualTo(CONDITIONS);
    assertThat(mvc.perform(post(CONDITIONS).session(session).param("csrfToken", "invalid")).andReturn().getResponse()
        .getRedirectedUrl()).isEqualTo(CONDITIONS);
    assertThat(flow()).isNull();
  }

  private MockHttpServletRequestBuilder submission(String space, String minutes, String walk, String pets) {
    return post(CONDITIONS).session(session).param("csrfToken", token).param("space", space)
        .param("careMinutes", minutes).param("canWalk", walk).param("hasPets", pets);
  }

  private BindingResult reject(MockHttpServletRequestBuilder request) throws Exception {
    MvcResult result = mvc.perform(request).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getModelAndView().getViewName()).isEqualTo("adopt/Conditions");
    return (BindingResult) model(result).get(BindingResult.MODEL_KEY_PREFIX + "livingConditions");
  }

  private AdoptionFlow flow() {
    return (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private static Map<String, Object> model(MvcResult result) {
    return result.getModelAndView().getModel();
  }
}
