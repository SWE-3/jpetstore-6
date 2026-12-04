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
    conditions.setWidth(new BigDecimal("1.5"));
    conditions.setUnit("m");
    conditions.setAdditionalConditions("private free text");
    flow = new AdoptionFlow(conditions);
    Product product = new Product();
    product.setProductId("PET");
    Profile approved = new Profile("PET", true, 30, false, false, null, null, "summary", "note", "source", "v1");
    result = new Result(Collections.singletonList(new Candidate(product, approved, Collections.emptyList(), false)),
        Collections.emptyList());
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
    assertThat(explanations.get("PET").reason).isEqualTo("test explanation");
    assertThat(result.getCandidates().get(0).getEvidence()).isEqualTo("summary");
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

  private static Explanation explanation(String candidate, String source, String version) {
    return new Explanation(candidate, "test explanation", Collections.singletonList("test caution"),
        Collections.singletonMap(source, version));
  }
}
