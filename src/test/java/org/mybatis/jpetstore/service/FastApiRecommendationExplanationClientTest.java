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

/*
 * 파일 개요
 *
 * 책임: FastApiRecommendationExplanationClient(FR-02 추천 설명 어댑터) 테스트.
 * - 요청 JSON이 API 명세 §3 형식인지(경로·필드·null 생략)
 * - 정상 응답이 Response DTO로 변환되는지
 * - 알 수 없는 필드·누락·잘못된 형식·HTTP 오류가 IOException이 되는지
 */
package org.mybatis.jpetstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.ApprovedCandidate;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Request;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Response;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;

class FastApiRecommendationExplanationClientTest {

  private final UUID requestId = UUID.randomUUID();
  private final UUID revision = UUID.randomUUID();

  @Test
  void 요청은_명세_형식으로_전송되고_정상_응답은_변환된다() throws IOException {
    try (FakeAiServer server = new FakeAiServer()) {
      server.respond(200,
          "{\"requestId\":\"" + requestId + "\",\"flowRevision\":\"" + revision
              + "\",\"explanations\":[{\"productId\":\"PET\",\"reason\":\"잘 맞습니다.\",\"cautions\":[\"확인 필요\"],"
              + "\"sourceVersions\":{\"src\":\"v1\"}}]}");

      Response response = new FastApiRecommendationExplanationClient(server.transport()).explain(request());

      assertThat(server.method).isEqualTo("POST");
      assertThat(server.path).isEqualTo("/v1/recommendations/explain");
      assertThat(server.contentType).startsWith("application/json");
      JsonNode sent = new ObjectMapper().readTree(server.requestBody);
      assertThat(sent.get("requestId").asText()).isEqualTo(requestId.toString());
      assertThat(sent.get("flowRevision").asText()).isEqualTo(revision.toString());
      assertThat(sent.get("careMinutes").asInt()).isEqualTo(45);
      assertThat(sent.get("widthCm").decimalValue()).isEqualByComparingTo("150");
      assertThat(sent.has("canWalk")).isFalse(); // 입력하지 않은 값은 보내지 않는다.
      JsonNode candidate = sent.get("candidates").get(0);
      assertThat(candidate.get("productId").asText()).isEqualTo("PET");
      assertThat(candidate.get("sourceId").asText()).isEqualTo("src");
      assertThat(candidate.get("sourceVersion").asText()).isEqualTo("v1");
      assertThat(candidate.get("evidence").asText()).isEqualTo("summary");
      // 추가 조건 메모는 2026-12-09 결정으로 전달하며, 사진 등 다른 개인 정보는 포함하지 않는다.
      assertThat(sent.get("additionalConditions").asText()).isEqualTo("private free text");

      assertThat(response.requestId).isEqualTo(requestId);
      assertThat(response.flowRevision).isEqualTo(revision);
      assertThat(response.explanations).hasSize(1);
      assertThat(response.explanations.get(0).reason).isEqualTo("잘 맞습니다.");
      assertThat(response.explanations.get(0).cautions).containsExactly("확인 필요");
      assertThat(response.explanations.get(0).sourceVersions).containsEntry("src", "v1");
    }
  }

  @Test
  void 계약과_다른_응답은_모두_IOException이다() throws IOException {
    String ids = "\"requestId\":\"" + requestId + "\",\"flowRevision\":\"" + revision + "\"";
    String item = "{\"productId\":\"PET\",\"reason\":\"r\",\"cautions\":[],\"sourceVersions\":{}}";
    String[] bad = {
        // 명세에 없는 필드
        "{" + ids + ",\"explanations\":[],\"extra\":1}",
        // 필수 필드 누락
        "{" + ids + "}",
        // 설명 항목의 알 수 없는 필드
        "{" + ids + ",\"explanations\":[{\"productId\":\"PET\",\"reason\":\"r\",\"cautions\":[],"
            + "\"sourceVersions\":{},\"price\":10}]}",
        // 형식이 다른 값
        "{" + ids + ",\"explanations\":[{\"productId\":\"PET\",\"reason\":1,\"cautions\":[],\"sourceVersions\":{}}]}",
        "{\"requestId\":\"not-a-uuid\",\"flowRevision\":\"" + revision + "\",\"explanations\":[" + item + "]}",
        "{" + ids + ",\"explanations\":[{\"productId\":\"PET\",\"reason\":\"r\",\"cautions\":[1],"
            + "\"sourceVersions\":{}}]}",
        "not json" };
    for (String body : bad) {
      try (FakeAiServer server = new FakeAiServer()) {
        server.respond(200, body);
        assertThatThrownBy(() -> new FastApiRecommendationExplanationClient(server.transport()).explain(request()))
            .isInstanceOf(IOException.class);
      }
    }
  }

  @Test
  void HTTP_오류_상태는_IOException이다() throws IOException {
    try (FakeAiServer server = new FakeAiServer()) {
      server.respond(503, "{\"requestId\":null,\"errorCode\":\"UPSTREAM_UNAVAILABLE\",\"retryable\":true}");
      assertThatThrownBy(() -> new FastApiRecommendationExplanationClient(server.transport()).explain(request()))
          .isInstanceOf(IOException.class).hasMessage("AI HTTP status 503");
    }
  }

  private Request request() {
    LivingConditions conditions = new LivingConditions();
    conditions.setCareMinutes(45);
    conditions.setWidth(java.math.BigDecimal.TEN);
    conditions.setDepth(java.math.BigDecimal.TEN);
    conditions.setWidth(new BigDecimal("1.5"));
    conditions.setUnit("m");
    conditions.setAdditionalConditions("private free text");
    Product product = new Product();
    product.setProductId("PET");
    Profile profile = new Profile("PET", true, 30, false, false, java.math.BigDecimal.ONE, java.math.BigDecimal.ONE,
        "summary", "note", "src", "v1");
    Candidate candidate = new Candidate(product, profile, Collections.singletonList("돌봄 시간 충족"), false);
    return new Request(requestId, revision, conditions, Collections.singletonList(new ApprovedCandidate(candidate)));
  }
}
