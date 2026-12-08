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
 * 책임: Java 어댑터와 실제 FastAPI 서버 사이의 계약 테스트(CI 자동 실행용).
 * - 환경변수 JPETSTORE_AI_CONTRACT_URL(rag 모드)이 있을 때만 실행, 설명 계약은 STUB_URL(stub 모드)도 필요
 * - 외부 AI 키 불필요
 * - 추천 설명·양육 계획의 요청 수용과 응답 해석, 처리 불가 요청의 IOException 확인
 * - 승인 근거는 원천 데이터(rag-data JSONL)의 문서 ID와 본문 해시로 구성
 */
package org.mybatis.jpetstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.ApprovedCandidate;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;
import org.springframework.mock.env.MockEnvironment;

@EnabledIfEnvironmentVariable(named = "JPETSTORE_AI_CONTRACT_URL", matches = "http.+")
class FastApiContractTest {

  private static final String ANIMAL = "K9-BD-01";

  private AiHttpTransport transport() {
    return transport("JPETSTORE_AI_CONTRACT_URL");
  }

  private AiHttpTransport transport(String urlVariable) {
    return new AiHttpTransport(new MockEnvironment().withProperty("JPETSTORE_AI_BASE_URL", System.getenv(urlVariable))
        .withProperty("JPETSTORE_AI_CONNECT_TIMEOUT_MS", "3000").withProperty("JPETSTORE_AI_READ_TIMEOUT_MS", "10000")
        .withProperty("JPETSTORE_AI_MAX_RESPONSE_BYTES", "1048576"));
  }

  private LivingConditions conditions() {
    LivingConditions conditions = new LivingConditions();
    conditions.setCareMinutes(60);
    conditions.setWidth(java.math.BigDecimal.TEN);
    conditions.setDepth(java.math.BigDecimal.TEN);
    return conditions;
  }

  /** 원천 JSONL에서 해당 동물의 제공 가능한 문서 ID와 본문 해시 수집 */
  private Map<String, String> approvedSources() throws IOException {
    ObjectMapper json = new ObjectMapper();
    Map<String, String> sources = new LinkedHashMap<>();
    for (String line : Files.readAllLines(Paths.get("rag-data/jpetstore_first14_rag.jsonl"), StandardCharsets.UTF_8)) {
      if (line.trim().isEmpty()) {
        continue;
      }
      JsonNode document = json.readTree(line);
      JsonNode meta = document.get("metadata");
      if ("available".equals(meta.get("care_flow_status").asText())
          && !meta.get("requires_confirmed_species").asBoolean()
          && ANIMAL.equals(meta.get("product_ids").get(0).asText())) {
        sources.put(document.get("id").asText(), meta.get("content_sha256").asText());
      }
    }
    return sources;
  }

  @Test
  @EnabledIfEnvironmentVariable(named = "JPETSTORE_AI_CONTRACT_STUB_URL", matches = "http.+")
  void 추천_설명_계약() throws IOException {
    Product product = new Product();
    product.setProductId(ANIMAL);
    Profile profile = new Profile(ANIMAL, true, 30, false, false, java.math.BigDecimal.ONE, java.math.BigDecimal.ONE,
        "summary", "note", "src", "v1");
    UUID requestId = UUID.randomUUID();
    RecommendationExplanationClient.Request request = new RecommendationExplanationClient.Request(requestId,
        UUID.randomUUID(), conditions(), Collections
            .singletonList(new ApprovedCandidate(new Candidate(product, profile, Collections.emptyList(), false))));

    // rag 모드에는 설명 모델이 없어 실패(DB 추천 결과 유지), 응답 형식은 stub 서버로 확인
    assertThatThrownBy(() -> new FastApiRecommendationExplanationClient(transport()).explain(request))
        .isInstanceOf(IOException.class);
    RecommendationExplanationClient.Response response = new FastApiRecommendationExplanationClient(
        transport("JPETSTORE_AI_CONTRACT_STUB_URL")).explain(request);

    assertThat(response.requestId).isEqualTo(requestId);
    assertThat(response.explanations).hasSize(1);
  }

  @Test
  void 양육_계획_계약() throws IOException {
    CarePlanClient.Request request = new CarePlanClient.Request(UUID.randomUUID(), UUID.randomUUID(), ANIMAL,
        conditions(), approvedSources());

    CarePlanClient.Response response = new FastApiCarePlanClient(transport()).generate(request);

    assertThat(response.requestId).isEqualTo(request.requestId);
    assertThat(response.plan.days).hasSize(14);
  }

  @Test
  void 지원하지_않는_근거는_IOException이다() {
    CarePlanClient.Request request = new CarePlanClient.Request(UUID.randomUUID(), UUID.randomUUID(), ANIMAL,
        conditions(), Collections.singletonMap("unknown", "hash"));

    assertThatThrownBy(() -> new FastApiCarePlanClient(transport()).generate(request)).isInstanceOf(IOException.class);
  }
}
