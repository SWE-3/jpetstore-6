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
 * 책임: FR-04 사진 합성을 FastAPI에 요청하는 어댑터.
 * - 원본 사진을 base64로 인코딩해 작업 식별자 5종과 함께 명세 §4 JSON으로 전송
 * - 응답의 식별자 5종(jobId, requestId, flowRevision, productId, photoId)이 현재 시도와 모두 같을 때만 수용
 * - 이미지 base64를 디코딩해 원시 바이트로 반환(형식·크기 검증은 PhotoCompositeService)
 *
 * 경로: POST /v1/composites
 */
package org.mybatis.jpetstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

import org.mybatis.jpetstore.domain.PhotoCompositeJob.Ticket;
import org.springframework.stereotype.Component;

/** 사진 합성 어댑터. POST /v1/composites (API 명세 §4, A안: base64 JSON). */
@Component
public class FastApiPhotoCompositeClient implements PhotoCompositeClient {

  static final String PATH = "/v1/composites";

  private final AiHttpTransport transport;

  public FastApiPhotoCompositeClient(AiHttpTransport transport) {
    this.transport = transport;
  }

  @Override
  public Result compose(PhotoCompositeService.Request request) throws IOException {
    byte[] body = transport.exchange("POST", PATH, FastApiJson.CONTENT_TYPE, FastApiJson.write(toJson(request)));
    return parse(FastApiJson.read(body), request.ticket);
  }

  static ObjectNode toJson(PhotoCompositeService.Request request) throws IOException {
    Ticket ticket = request.ticket;
    ByteArrayOutputStream photo = new ByteArrayOutputStream(request.original.getSize());
    request.original.writeTo(photo);
    ObjectNode node = FastApiJson.object();
    node.put("jobId", ticket.jobId.toString());
    node.put("requestId", ticket.requestId.toString());
    node.put("flowRevision", ticket.revision.toString());
    node.put("productId", ticket.productId);
    node.put("photoId", ticket.photoId.toString());
    ObjectNode image = node.putObject("image");
    image.put("contentType", request.original.getContentType());
    image.put("dataBase64", Base64.getEncoder().encodeToString(photo.toByteArray()));
    return node;
  }

  /** 식별자 5종이 현재 시도와 모두 같아야 하며, 하나라도 다르면 응답을 거부한다. */
  static Result parse(JsonNode root, Ticket ticket) throws IOException {
    FastApiJson.exactObject(root, "jobId", "requestId", "flowRevision", "productId", "photoId", "image");
    if (!ticket.jobId.equals(FastApiJson.uuid(root, "jobId"))
        || !ticket.requestId.equals(FastApiJson.uuid(root, "requestId"))
        || !ticket.revision.equals(FastApiJson.uuid(root, "flowRevision"))
        || !ticket.productId.equals(FastApiJson.text(root, "productId"))
        || !ticket.photoId.equals(FastApiJson.uuid(root, "photoId"))) {
      throw FastApiJson.invalid();
    }
    JsonNode image = FastApiJson.exactObject(root.get("image"), "contentType", "dataBase64");
    try {
      return new Result(FastApiJson.text(image, "contentType"),
          Base64.getDecoder().decode(FastApiJson.text(image, "dataBase64")));
    } catch (IllegalArgumentException e) {
      throw FastApiJson.invalid();
    }
  }
}
