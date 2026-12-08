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
 * 책임: FastAPI 어댑터 3종이 공유하는 JSON 직렬화와 엄격한 응답 파싱 도구.
 * - 요청: Jackson ObjectNode 생성과 바이트 직렬화
 * - 응답: 필드 집합이 API 명세와 정확히 일치하는지 검사한 뒤 값을 꺼냄
 * - 계약 위반은 모두 IOException으로 알려 호출부가 실패로 처리하게 함
 *
 * 명세: docs/AI_API_SPECIFICATION.md
 */
package org.mybatis.jpetstore.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** FastAPI 어댑터 공통 JSON 도구. 응답 필드 집합이 계약과 정확히 일치해야 하며 위반은 {@link IOException}으로 전달 */
final class FastApiJson {

  static final String CONTENT_TYPE = "application/json; charset=utf-8";
  private static final ObjectMapper MAPPER = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
      DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);

  private FastApiJson() {
  }

  static ObjectNode object() {
    return MAPPER.createObjectNode();
  }

  static byte[] write(ObjectNode node) throws IOException {
    try {
      return MAPPER.writeValueAsBytes(node);
    } catch (JsonProcessingException e) {
      throw new IOException("AI request could not be serialized");
    }
  }

  static JsonNode read(byte[] body) throws IOException {
    try {
      return MAPPER.readTree(body);
    } catch (IOException e) {
      throw new AiContractException("AI response is not valid JSON");
    }
  }

  /** 객체이고 필드 이름이 {@code names}와 정확히 일치할 때만 노드 반환 */
  static JsonNode exactObject(JsonNode node, String... names) throws IOException {
    if (node == null || !node.isObject() || node.size() != names.length) {
      throw invalid();
    }
    for (String name : names) {
      if (!node.has(name)) {
        throw invalid();
      }
    }
    return node;
  }

  static String text(JsonNode node, String name) throws IOException {
    JsonNode value = node.get(name);
    if (value == null || !value.isTextual()) {
      throw invalid();
    }
    return value.asText();
  }

  static UUID uuid(JsonNode node, String name) throws IOException {
    try {
      return UUID.fromString(text(node, name));
    } catch (IllegalArgumentException e) {
      throw invalid();
    }
  }

  static int integer(JsonNode node, String name) throws IOException {
    JsonNode value = node.get(name);
    if (value == null || !value.isInt()) {
      throw invalid();
    }
    return value.asInt();
  }

  static JsonNode array(JsonNode node, String name) throws IOException {
    JsonNode value = node.get(name);
    if (value == null || !value.isArray()) {
      throw invalid();
    }
    return value;
  }

  static List<String> strings(JsonNode node, String name) throws IOException {
    List<String> values = new ArrayList<>();
    for (JsonNode item : array(node, name)) {
      if (!item.isTextual()) {
        throw invalid();
      }
      values.add(item.asText());
    }
    return values;
  }

  static Map<String, String> stringMap(JsonNode node, String name) throws IOException {
    JsonNode value = node.get(name);
    if (value == null || !value.isObject()) {
      throw invalid();
    }
    Map<String, String> result = new LinkedHashMap<>();
    Iterator<Map.Entry<String, JsonNode>> fields = value.fields();
    while (fields.hasNext()) {
      Map.Entry<String, JsonNode> field = fields.next();
      if (!field.getValue().isTextual()) {
        throw invalid();
      }
      result.put(field.getKey(), field.getValue().asText());
    }
    return Collections.unmodifiableMap(result);
  }

  static void putStrings(ObjectNode node, String name, Collection<String> values) {
    node.putArray(name);
    values.forEach(value -> node.withArray(name).add(value));
  }

  static void putStringMap(ObjectNode node, String name, Map<String, String> values) {
    ObjectNode target = node.putObject(name);
    values.forEach(target::put);
  }

  static IOException invalid() {
    return new AiContractException("AI response does not match the contract");
  }
}
