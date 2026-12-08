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

import java.io.IOException;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Response;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;

class RecommendationExplanationServiceTest {

  private final LivingConditions conditions = new LivingConditions();
  private final AdoptionFlow flow;
  private final Result result;

  RecommendationExplanationServiceTest() {
    conditions.setCareMinutes(45);
    conditions.setWidth(java.math.BigDecimal.TEN);
    conditions.setDepth(java.math.BigDecimal.TEN);
    conditions.setWidth(new BigDecimal("1.5"));
    conditions.setUnit("m");
    conditions.setAdditionalConditions("private free text");
    flow = new AdoptionFlow(conditions);
    result = new Result(Collections.singletonList(candidate("PET", "source")), Collections.emptyList());
  }

  @Test
  void validatesNormalResponseAndPreservesTheDatabaseResult() {
    Map<String, Explanation> explanations = run(request -> {
      assertThat(request.careMinutes).isEqualTo(45);
      assertThat(request.widthCm).isEqualByComparingTo("150");
      assertThat(request.candidates.get(0).productId).isEqualTo("PET");
      assertThat(request.candidates.get(0).sourceVersion).isEqualTo("v1");
      return new Response(request.requestId, request.flowRevision,
          Collections.singletonList(explanation("PET", "source", "v1")));
    });
    assertThat(explanations.get("PET").getReason()).isEqualTo("test explanation");
    assertThat(explanations.get("PET").getCautions()).containsExactly("test caution");
    assertThat(explanations.get("PET").getSourceVersions()).containsOnlyKeys("source").containsEntry("source", "v1");
    assertThat(result.getCandidates().get(0).getEvidence()).isEqualTo("summary");
  }

  @Test
  void keepsDatabaseCandidatesWhenAnExplanationIsOmittedOrItsSourceIsUnavailable() {
    Candidate other = candidate("OTHER", "other-source");
    Candidate missingSource = candidate("NO-SOURCE", null);
    Result databaseResult = new Result(Arrays.asList(other, result.getCandidates().get(0), missingSource),
        Collections.emptyList());
    RecommendationExplanationClient client = request -> {
      assertThat(request.candidates).extracting(candidate -> candidate.productId).containsExactly("OTHER", "PET");
      return new Response(request.requestId, request.flowRevision,
          Collections.singletonList(explanation("PET", "source", "v1")));
    };
    RecommendationExplanationService service = new RecommendationExplanationService(Optional.of(client));

    assertThat(service.explain(flow, databaseResult, () -> flow)).containsOnlyKeys("PET");
    assertThat(databaseResult.getCandidates()).extracting(candidate -> candidate.getProduct().getProductId())
        .containsExactly("OTHER", "PET", "NO-SOURCE");
    assertThat(service.explain(flow, new Result(Collections.singletonList(missingSource), Collections.emptyList()),
        () -> flow)).isEmpty();
  }

  @Test
  void rejectsMalformedContentWrongCandidateSourceVersionAndCorrelation() {
    assertThat(run(request -> new Response(request.requestId, request.flowRevision, null))).isEmpty();
    assertThat(run(request -> new Response(request.requestId, request.flowRevision,
        Collections.singletonList(new Explanation("PET", " ", Collections.emptyList(), Collections.emptyMap())))))
            .isEmpty();
    for (Explanation invalid : new Explanation[] { explanation("OTHER", "source", "v1"),
        explanation("PET", "wrong", "v1"), explanation("PET", "source", "old") }) {
      assertThat(
          run(request -> new Response(request.requestId, request.flowRevision, Collections.singletonList(invalid))))
              .isEmpty();
    }
    assertThat(run(request -> new Response(UUID.randomUUID(), request.flowRevision,
        Collections.singletonList(explanation("PET", "source", "v1"))))).isEmpty();
    assertThat(run(request -> new Response(request.requestId, UUID.randomUUID(),
        Collections.singletonList(explanation("PET", "source", "v1"))))).isEmpty();
  }

  @Test
  void keepsCandidatesWithoutClientOrOnFailureAndRejectsWorkForAnOldSessionRevision() {
    assertThat(new RecommendationExplanationService(Optional.empty()).explain(flow, result, () -> flow)).isEmpty();
    assertThat(run(request -> {
      throw new IOException();
    })).isEmpty();
    assertThat(run(request -> {
      throw new SocketTimeoutException();
    })).isEmpty();
    AtomicReference<AdoptionFlow> current = new AtomicReference<>(flow);
    RecommendationExplanationClient late = request -> {
      current.set(flow.withSelectedAnimal("PET"));
      return new Response(request.requestId, request.flowRevision,
          Collections.singletonList(explanation("PET", "source", "v1")));
    };
    assertThat(new RecommendationExplanationService(Optional.of(late)).explain(flow, result, current::get)).isEmpty();
    assertThat(result.contains("PET")).isTrue();
  }

  private Map<String, Explanation> run(RecommendationExplanationClient client) {
    return new RecommendationExplanationService(Optional.of(client)).explain(flow, result, () -> flow);
  }

  private static Candidate candidate(String id, String sourceId) {
    Product product = new Product();
    product.setProductId(id);
    Profile profile = new Profile(id, true, 30, false, false, java.math.BigDecimal.ONE, java.math.BigDecimal.ONE,
        "summary", "note", sourceId, "v1");
    return new Candidate(product, profile, Collections.emptyList(), false);
  }

  private static Explanation explanation(String candidate, String source, String version) {
    return new Explanation(candidate, "test explanation", Collections.singletonList("test caution"),
        Collections.singletonMap(source, version));
  }
}
