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
 * 책임: FR-05 양육 계획 생성을 FastAPI에 요청하는 어댑터.
 * - Java 내부 DTO(CarePlanClient.Request)를 명세 §5 JSON으로 변환해 전송
 *   (승인 근거 ID와 버전 맵 approvedSourceVersions 포함)
 * - 응답의 준비 항목·1~14일 일정·전문가 확인 항목·근거 버전을 엄격히 파싱
 * - 일차 범위·근거 대조는 CarePlanService가 수행
 *
 * 경로: POST /v1/care-plans/generate
 */
package org.mybatis.jpetstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** 양육 계획 어댑터. POST /v1/care-plans/generate (API 명세 §5). */
@Component
public class FastApiCarePlanClient implements CarePlanClient {

  static final String PATH = "/v1/care-plans/generate";

  private final AiHttpTransport transport;

  public FastApiCarePlanClient(AiHttpTransport transport) {
    this.transport = transport;
  }

  @Override
  public Response generate(Request request) throws IOException {
    byte[] body = transport.exchange("POST", PATH, FastApiJson.CONTENT_TYPE, FastApiJson.write(toJson(request)));
    return parse(FastApiJson.read(body));
  }

  static ObjectNode toJson(Request request) {
    ObjectNode node = FastApiJson.object();
    node.put("requestId", request.requestId.toString());
    node.put("flowRevision", request.flowRevision.toString());
    node.put("productId", request.productId);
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
    if (request.hasAllergy != null) {
      node.put("hasAllergy", request.hasAllergy);
    }
    if (request.hasYoungChild != null) {
      node.put("hasYoungChild", request.hasYoungChild);
    }
    if (request.needsQuiet != null) {
      node.put("needsQuiet", request.needsQuiet);
    }
    if (request.additionalConditions != null && !request.additionalConditions.trim().isEmpty()) {
      node.put("additionalConditions", request.additionalConditions.trim());
    }
    FastApiJson.putStringMap(node, "approvedSourceVersions", request.approvedSourceVersions);
    return node;
  }

  static Response parse(JsonNode root) throws IOException {
    FastApiJson.exactObject(root, "requestId", "flowRevision", "productId", "plan");
    JsonNode plan = FastApiJson.exactObject(root.get("plan"), "preparation", "days", "professionalChecks",
        "sourceVersions");
    List<Day> days = new ArrayList<>();
    for (JsonNode item : FastApiJson.array(plan, "days")) {
      FastApiJson.exactObject(item, "number", "actions");
      days.add(new Day(FastApiJson.integer(item, "number"), FastApiJson.strings(item, "actions")));
    }
    return new Response(FastApiJson.uuid(root, "requestId"), FastApiJson.uuid(root, "flowRevision"),
        FastApiJson.text(root, "productId"), new Plan(FastApiJson.strings(plan, "preparation"), days,
            FastApiJson.strings(plan, "professionalChecks"), FastApiJson.stringMap(plan, "sourceVersions")));
  }
}
