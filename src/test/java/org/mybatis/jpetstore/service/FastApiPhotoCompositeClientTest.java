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
 * 책임: FastApiPhotoCompositeClient(FR-04 사진 합성 어댑터) 테스트.
 * - 요청 JSON이 API 명세 §4 형식인지(식별자 5종과 원본 사진 base64)
 * - 식별자 5종이 모두 일치하는 응답만 이미지 바이트로 수용하는지
 * - 식별자 불일치·잘못된 base64·알 수 없는 필드·HTTP 오류가 IOException이 되는지
 */
package org.mybatis.jpetstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Collections;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.PhotoCompositeService.Request;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.mock.web.MockHttpSession;

class FastApiPhotoCompositeClientTest {

  private static final String ANIMAL = "TEST-ANIMAL";
  private Request request;
  private byte[] originalBytes;

  @BeforeEach
  void setUp() throws IOException {
    // 실제 서비스로 작업을 예약·점유해 Request를 얻는다(생성자가 비공개이기 때문).
    RecommendationService recommendations = mock(RecommendationService.class);
    Product product = new Product();
    product.setProductId(ANIMAL);
    when(recommendations.recommend(any()))
        .thenReturn(new Result(Collections.singletonList(new Candidate(product, null, Collections.emptyList(), false)),
            Collections.emptyList()));
    PhotoCompositeService service = new PhotoCompositeService(recommendations,
        new AdoptionPhotoValidator("jpeg,png", 4096, 100, 10));
    originalBytes = pngBytes();
    AdoptionPhoto original = new AdoptionPhoto("image/png", originalBytes);
    MockHttpSession session = new MockHttpSession();
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withPhoto(original).withSelectedAnimal(ANIMAL);
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    request = service
        .claim(session, service.start(session, flow.getRevision(), ANIMAL, original.getId()).get().getTicket().jobId)
        .get();
  }

  @Test
  void 요청은_식별자_5종과_사진을_담고_일치하는_응답은_이미지로_변환된다() throws IOException {
    byte[] resultBytes = pngBytes();
    try (FakeAiServer server = new FakeAiServer()) {
      server.respond(200, responseJson(request.ticket.jobId.toString(), request.ticket.photoId.toString(),
          Base64.getEncoder().encodeToString(resultBytes), ""));

      PhotoCompositeClient.Result result = new FastApiPhotoCompositeClient(server.transport()).compose(request);

      assertThat(server.path).isEqualTo("/v1/composites");
      JsonNode sent = new ObjectMapper().readTree(server.requestBody);
      assertThat(sent.get("jobId").asText()).isEqualTo(request.ticket.jobId.toString());
      assertThat(sent.get("requestId").asText()).isEqualTo(request.ticket.requestId.toString());
      assertThat(sent.get("flowRevision").asText()).isEqualTo(request.ticket.revision.toString());
      assertThat(sent.get("productId").asText()).isEqualTo(ANIMAL);
      assertThat(sent.get("photoId").asText()).isEqualTo(request.ticket.photoId.toString());
      assertThat(sent.get("image").get("contentType").asText()).isEqualTo("image/png");
      assertThat(Base64.getDecoder().decode(sent.get("image").get("dataBase64").asText())).isEqualTo(originalBytes);

      assertThat(result.contentType).isEqualTo("image/png");
      assertThat(result.image).isEqualTo(resultBytes);
    }
  }

  @Test
  void 식별자가_하나라도_다르거나_형식이_잘못된_응답은_IOException이다() throws IOException {
    String ok = Base64.getEncoder().encodeToString(pngBytes());
    String other = java.util.UUID.randomUUID().toString();
    String valid = responseJson(request.ticket.jobId.toString(), request.ticket.photoId.toString(), ok, "");
    String[] bad = {
        // jobId 불일치, photoId 불일치
        responseJson(other, request.ticket.photoId.toString(), ok, ""),
        responseJson(request.ticket.jobId.toString(), other, ok, ""),
        // 잘못된 base64
        responseJson(request.ticket.jobId.toString(), request.ticket.photoId.toString(), "***", ""),
        // 알 수 없는 필드
        responseJson(request.ticket.jobId.toString(), request.ticket.photoId.toString(), ok, ",\"extra\":1"), "{}",
        valid + " {}",
        responseJson(other, request.ticket.photoId.toString(), ok, ",\"jobId\":\"" + request.ticket.jobId + "\"") };
    for (String body : bad) {
      try (FakeAiServer server = new FakeAiServer()) {
        server.respond(200, body);
        assertThatThrownBy(() -> new FastApiPhotoCompositeClient(server.transport()).compose(request))
            .isInstanceOf(IOException.class);
      }
    }
  }

  @Test
  void HTTP_오류_상태는_IOException이다() throws IOException {
    try (FakeAiServer server = new FakeAiServer()) {
      server.respond(503, "{\"requestId\":null,\"errorCode\":\"UPSTREAM_UNAVAILABLE\",\"retryable\":true}");
      assertThatThrownBy(() -> new FastApiPhotoCompositeClient(server.transport()).compose(request))
          .isInstanceOf(IOException.class).hasMessage("AI HTTP status 503");
    }
  }

  private String responseJson(String jobId, String photoId, String base64, String extra) {
    return "{\"jobId\":\"" + jobId + "\",\"requestId\":\"" + request.ticket.requestId + "\",\"flowRevision\":\""
        + request.ticket.revision + "\",\"productId\":\"" + ANIMAL + "\",\"photoId\":\"" + photoId
        + "\",\"image\":{\"contentType\":\"image/png\",\"dataBase64\":\"" + base64 + "\"}" + extra + "}";
  }

  private static byte[] pngBytes() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", output);
    return output.toByteArray();
  }
}
