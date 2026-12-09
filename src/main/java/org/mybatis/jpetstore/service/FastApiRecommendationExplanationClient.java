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
 * 책임: FR-02 추천 설명을 FastAPI에 요청하는 어댑터.
 * - Java 내부 DTO(RecommendationExplanationClient.Request)를 명세 §3 JSON으로 변환해 전송
 * - 응답을 엄격히 파싱해 Response DTO로 변환(요청·리비전·후보·근거 검증은 RecommendationExplanationService 담당)
 * - 전송 실패·계약 위반은 IOException으로 전달, 호출부가 DB 설명을 유지함
 *
 * 경로: POST /v1/recommendations/explain
 */
package org.mybatis.jpetstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** 추천 설명 어댑터. POST /v1/recommendations/explain (API 명세 §3). */
@Component
public class FastApiRecommendationExplanationClient implements RecommendationExplanationClient {

  static final String PATH = "/v1/recommendations/explain";

  private final AiHttpTransport transport;

  public FastApiRecommendationExplanationClient(AiHttpTransport transport) {
    this.transport = transport;
  }

  @Override
  public Response explain(Request request) throws IOException {
    byte[] body = transport.exchange("POST", PATH, FastApiJson.CONTENT_TYPE, FastApiJson.write(toJson(request)));
    return parse(FastApiJson.read(body));
  }

  static ObjectNode toJson(Request request) {
    ObjectNode node = FastApiJson.object();
    node.put("requestId", request.requestId.toString());
    node.put("flowRevision", request.flowRevision.toString());
    if (request.careMinutes != null) {
      node.put("careMinutes", request.careMinutes);
    }
    if (request.widthCm != null) {
      node.put("widthCm", request.widthCm);
    }
    if (request.depthCm != null) {
      node.put("depthCm", request.depthCm);
    }
    if (request.canWalk != null) {
      node.put("canWalk", request.canWalk);
    }
    if (request.hasPets != null) {
      node.put("hasPets", request.hasPets);
    }
    if (request.additionalConditions != null && !request.additionalConditions.trim().isEmpty()) {
      node.put("additionalConditions", request.additionalConditions.trim());
    }
    node.putArray("candidates");
    for (ApprovedCandidate candidate : request.candidates) {
      ObjectNode item = node.withArray("candidates").addObject();
      item.put("productId", candidate.productId);
      FastApiJson.putStrings(item, "matchedConditions", candidate.matchedConditions);
      item.put("evidence", candidate.evidence);
      item.put("sourceId", candidate.sourceId);
      item.put("sourceVersion", candidate.sourceVersion);
    }
    return node;
  }

  static Response parse(JsonNode root) throws IOException {
    FastApiJson.exactObject(root, "requestId", "flowRevision", "explanations");
    List<Explanation> explanations = new ArrayList<>();
    for (JsonNode item : FastApiJson.array(root, "explanations")) {
      FastApiJson.exactObject(item, "productId", "reason", "cautions", "sourceVersions");
      explanations.add(new Explanation(FastApiJson.text(item, "productId"), FastApiJson.text(item, "reason"),
          FastApiJson.strings(item, "cautions"), FastApiJson.stringMap(item, "sourceVersions")));
    }
    return new Response(FastApiJson.uuid(root, "requestId"), FastApiJson.uuid(root, "flowRevision"), explanations);
  }
}
