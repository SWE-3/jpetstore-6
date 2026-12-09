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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.mapper.ProductMapper;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;

class RecommendationServiceTest {

  private final ProductMapper products = mock(ProductMapper.class);
  private final Map<String, Profile> profiles = new HashMap<>();
  private final RecommendationService service = new RecommendationService(products, Optional.of(() -> profiles));

  @Test
  void filtersBeforeRankingAndRejectsUnknownProducts() {
    Product first = product("A", "<image src=\"/jpetstore/images/fish1.gif\">");
    Product preferred = product("B", "<image src=\"https://example.com/animal.jpg\">");
    when(products.getAdoptionProducts()).thenReturn(Arrays.asList(first, preferred, product("C", null),
        product("D", null), product("E", null), product("F", null)));
    Profile eligible = profile(true, 30, false, false, new BigDecimal("1"));
    profiles.put("A", eligible);
    profiles.put("B", eligible);
    profiles.put("C", eligible);
    profiles.put("D", profile(true, 31, false, false, new BigDecimal("1")));
    profiles.put("F", profile(false, 30, false, false, new BigDecimal("1")));
    profiles.put("UNKNOWN", eligible);
    LivingConditions input = conditions();
    input.setPreferredAnimalIds(Arrays.asList("B", "D", "E", "F", "UNKNOWN"));
    input.setExcludedAnimalIds(Collections.singletonList("C"));

    Result result = service.recommend(input);
    assertThat(result.getCandidates()).extracting(c -> c.getProduct().getProductId()).containsExactly("B", "A");
    assertThat(result.getCandidates()).extracting(Candidate::getImagePath).containsExactly(null, "/images/fish1.gif");
    assertThat(result.getReasons()).hasSize(4);
  }

  @Test
  void knownAnimalsUseTheSameLocalReferencePhotosAsTheCatalog() {
    when(products.getAdoptionProducts()).thenReturn(
        Arrays.asList(product("K9-PO-02", null), product("FI-SW-01", "<image src=\"/jpetstore/images/fish1.gif\">")));
    profiles.put("K9-PO-02", profile(true, 30, false, false, new BigDecimal("1")));
    profiles.put("FI-SW-01", profile(true, 30, false, false, new BigDecimal("1")));
    Result result = service.recommend(conditions());
    assertThat(result.getCandidates()).extracting(Candidate::getImagePath)
        .containsExactly("/images/animals/FI-SW-01.jpg", "/images/animals/K9-PO-02.jpg");
    profiles.clear();
    assertThat(service.recommend(conditions()).getCandidates()).isEmpty();
  }

  @Test
  void requiresMeasurementsWalkingAndPetFreeHomeWhenApplicable() {
    when(products.getAdoptionProducts()).thenReturn(Collections.singletonList(product("A", null)));
    profiles.put("A", profile(true, 30, true, true, new BigDecimal("100")));
    LivingConditions input = conditions();
    input.setWidth(null);
    input.setDepth(null);
    input.setCanWalk(false);
    input.setHasPets(true);
    assertThat(service.recommend(input).getCandidates()).isEmpty();
    assertThat(service.recommend(input).getReasons()).hasSize(3);
    input.setCanWalk(true);
    input.setHasPets(false);
    input.setUnit("m");
    input.setWidth(BigDecimal.ONE);
    input.setDepth(BigDecimal.ONE);
    assertThat(service.recommend(input).getCandidates().get(0).getMatchedConditions()).hasSize(4);
  }

  @Test
  void rejectsMissingAndIncompleteEvidence() {
    when(products.getAdoptionProducts()).thenReturn(Arrays.asList(product("A", null), product("B", null)));
    profiles.put("B", new Profile(true, 30, false, false, null, null, "", "Fixture caution"));
    Result result = service.recommend(conditions());
    assertThat(result.getCandidates()).isEmpty();
    assertThat(result.getReasons()).singleElement().asString().contains("검증된 필수 사육 조건");
    assertThat(new RecommendationService(products, Optional.empty()).recommend(conditions()).getCandidates()).isEmpty();
  }

  @Test
  void 충족_조건이_하나뿐이면_제외하고_생활_확인_항목은_분류별로_거른다() {
    Product dog = product("A", null);
    dog.setCategoryId("DOGS");
    Product fish = product("B", null);
    fish.setCategoryId("FISH");
    when(products.getAdoptionProducts()).thenReturn(Arrays.asList(dog, fish));
    profiles.put("A", profile(true, 30, false, false, null));
    profiles.put("B", profile(true, 30, false, false, null));
    assertThat(service.recommend(conditions()).getCandidates()).isEmpty();

    profiles.put("A", profile(true, 30, false, false, BigDecimal.ONE));
    profiles.put("B", profile(true, 30, false, false, BigDecimal.ONE));
    LivingConditions input = conditions();
    input.setHasAllergy(true);
    Result result = service.recommend(input);
    assertThat(result.getCandidates()).extracting(c -> c.getProduct().getProductId()).containsExactly("B");
    assertThat(result.getCandidates().get(0).getMatchedConditions()).contains("털·깃털 알레르기");
  }

  @Test
  void 최대_5마리이며_분류를_섞어_보여준다() {
    List<Product> list = new ArrayList<>();
    for (String category : Arrays.asList("BIRDS", "CATS", "DOGS")) {
      for (int number = 1; number <= 3; number++) {
        Product item = product(category + number, null);
        item.setCategoryId(category);
        list.add(item);
        profiles.put(category + number, profile(true, 30, false, false, BigDecimal.ONE));
      }
    }
    when(products.getAdoptionProducts()).thenReturn(list);

    Result result = service.recommend(conditions());
    assertThat(result.getTotal()).isEqualTo(9);
    assertThat(result.getCandidates()).extracting(c -> c.getProduct().getProductId()).containsExactly("BIRDS1", "CATS1",
        "DOGS1", "BIRDS2", "CATS2");
  }

  private static LivingConditions conditions() {
    LivingConditions input = new LivingConditions();
    input.setCareMinutes(30);
    input.setWidth(BigDecimal.TEN);
    input.setDepth(BigDecimal.TEN);
    return input;
  }

  private static Product product(String id, String description) {
    Product product = new Product();
    product.setProductId(id);
    product.setDescription(description);
    return product;
  }

  private static Profile profile(boolean active, int minutes, boolean walking, boolean petFree, BigDecimal dimension) {
    return new Profile(active, minutes, walking, petFree, dimension, dimension, "Fixture source", "Fixture caution");
  }
}
