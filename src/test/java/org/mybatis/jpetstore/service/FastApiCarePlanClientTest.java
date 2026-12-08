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
 * 책임: FastApiCarePlanClient(FR-05 양육 계획 어댑터) 테스트.
 * - 요청 JSON이 API 명세 §5 형식인지(승인 근거 맵 포함)
 * - 1~14일 계획 응답이 Plan DTO로 변환되는지
 * - 알 수 없는 필드·누락·형식 오류·HTTP 오류가 IOException이 되는지
 */
package org.mybatis.jpetstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.CarePlanClient.Request;
import org.mybatis.jpetstore.service.CarePlanClient.Response;

class FastApiCarePlanClientTest {

  private final UUID requestId = UUID.randomUUID();
  private final UUID revision = UUID.randomUUID();

  @Test
  void 요청은_승인_근거_맵을_포함하고_정상_응답은_계획으로_변환된다() throws IOException {
    try (FakeAiServer server = new FakeAiServer()) {
      server.respond(200, planJson(14));

      Response response = new FastApiCarePlanClient(server.transport()).generate(request());

      assertThat(server.method).isEqualTo("POST");
      assertThat(server.path).isEqualTo("/v1/care-plans/generate");
      JsonNode sent = new ObjectMapper().readTree(server.requestBody);
      assertThat(sent.get("productId").asText()).isEqualTo("PET");
      assertThat(sent.get("careMinutes").asInt()).isEqualTo(60);
      assertThat(sent.get("approvedSourceVersions").get("doc-1").asText()).isEqualTo("hash-1");
      assertThat(sent.get("approvedSourceVersions").get("doc-2").asText()).isEqualTo("hash-2");

      assertThat(response.requestId).isEqualTo(requestId);
      assertThat(response.productId).isEqualTo("PET");
      assertThat(response.plan.preparation).containsExactly("준비 1");
      assertThat(response.plan.days).hasSize(14);
      assertThat(response.plan.days.get(0).number).isEqualTo(1);
      assertThat(response.plan.days.get(13).actions).containsExactly("행동 14");
      assertThat(response.plan.professionalChecks).containsExactly("전문가 확인");
      assertThat(response.plan.sourceVersions).containsEntry("doc-1", "hash-1");
    }
  }

  @Test
  void 계약과_다른_응답은_모두_IOException이다() throws IOException {
    String[] bad = {
        // 최상위 알 수 없는 필드
        planJson(14).replace("\"plan\":", "\"extra\":1,\"plan\":"),
        // plan 내부 알 수 없는 필드
        planJson(14).replace("\"professionalChecks\"", "\"note\":[],\"professionalChecks\""),
        // 일차 번호가 숫자가 아님
        planJson(14).replace("\"number\":1,", "\"number\":\"1\","),
        // plan 누락
        "{\"requestId\":\"" + requestId + "\",\"flowRevision\":\"" + revision + "\",\"productId\":\"PET\"}", "[]" };
    for (String body : bad) {
      try (FakeAiServer server = new FakeAiServer()) {
        server.respond(200, body);
        assertThatThrownBy(() -> new FastApiCarePlanClient(server.transport()).generate(request()))
            .isInstanceOf(IOException.class);
      }
    }
  }

  @Test
  void HTTP_오류_상태는_IOException이다() throws IOException {
    try (FakeAiServer server = new FakeAiServer()) {
      server.respond(422, "{\"requestId\":null,\"errorCode\":\"INSUFFICIENT_EVIDENCE\",\"retryable\":false}");
      assertThatThrownBy(() -> new FastApiCarePlanClient(server.transport()).generate(request()))
          .isInstanceOf(IOException.class).hasMessage("AI HTTP status 422");
    }
  }

  private Request request() {
    LivingConditions conditions = new LivingConditions();
    conditions.setCareMinutes(60);
    Map<String, String> sources = new LinkedHashMap<>();
    sources.put("doc-1", "hash-1");
    sources.put("doc-2", "hash-2");
    return new Request(requestId, revision, "PET", conditions, sources);
  }

  private String planJson(int dayCount) {
    StringBuilder days = new StringBuilder();
    for (int day = 1; day <= dayCount; day++) {
      days.append(day > 1 ? "," : "").append("{\"number\":").append(day).append(",\"actions\":[\"행동 ").append(day)
          .append("\"]}");
    }
    return "{\"requestId\":\"" + requestId + "\",\"flowRevision\":\"" + revision + "\",\"productId\":\"PET\","
        + "\"plan\":{\"preparation\":[\"준비 1\"],\"days\":[" + days + "],\"professionalChecks\":[\"전문가 확인\"],"
        + "\"sourceVersions\":{\"doc-1\":\"hash-1\"}}}";
  }
}
