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
package org.mybatis.jpetstore.web.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.mapper.ProductMapper;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator;
import org.mybatis.jpetstore.service.PhotoCompositeService;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockPart;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AdoptionPhotoControllerTest {

  private static final String PHOTO = "/adopt/photo";
  private static final String TOKEN = "test-token";
  private final MockHttpSession session = new MockHttpSession();
  private MockMvc mvc;
  private byte[] png;
  private ProductMapper products;
  private Product animal;
  private PhotoCompositeService composites;

  @BeforeEach
  void setUp() throws Exception {
    animal = new Product();
    animal.setProductId("FIXTURE");
    animal.setName("Fixture animal");
    products = mock(ProductMapper.class);
    when(products.getAdoptionProducts()).thenReturn(Collections.singletonList(animal));
    Profile profile = new Profile(true, 0, false, false, java.math.BigDecimal.ONE, java.math.BigDecimal.ONE,
        "Fixture source", "Fixture caution");
    RecommendationService recommendations = new RecommendationService(products,
        Optional.of(() -> Collections.singletonMap(animal.getProductId(), profile)));
    AdoptionPhotoValidator validator = new AdoptionPhotoValidator("jpeg,png", 1024, 64, 16);
    composites = new PhotoCompositeService(recommendations, validator);
    mvc = MockMvcBuilders
        .standaloneSetup(
            new AdoptionPhotoController(recommendations, validator, composites, mock(AdoptionAiDispatcher.class)))
        .build();
    LivingConditions conditions = new LivingConditions();
    conditions.setCareMinutes(30);
    conditions.setWidth(java.math.BigDecimal.TEN);
    conditions.setDepth(java.math.BigDecimal.TEN);
    setFlow(new AdoptionFlow(conditions).withSelectedAnimal(animal.getProductId()));
    session.setAttribute(LivingConditionsController.CSRF_ATTRIBUTE, TOKEN);
    png = image("png", 4);
  }

  @Test
  void uploadsPreviewsReplacesAndDeletesOriginal() throws Exception {
    String revision = flow().getRevision().toString();
    assertThat(upload("house.png", "image/png", png, revision, TOKEN).getResponse().getRedirectedUrl())
        .isEqualTo(PHOTO);
    String first = previewPath();
    MvcResult page = mvc.perform(get(PHOTO).session(session)).andReturn();
    assertThat(page.getModelAndView().getModel()).containsEntry("animalName", "Fixture animal").containsEntry("photo",
        flow().getPhoto());

    MvcResult preview = mvc.perform(get(first).session(session)).andReturn();
    assertThat(preview.getResponse().getContentType()).isEqualTo("image/png");
    assertThat(preview.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
    assertThat(preview.getResponse().getContentAsByteArray()).isEqualTo(png);
    assertThat(mvc.perform(get(first).session(new MockHttpSession())).andReturn().getResponse().getStatus())
        .isEqualTo(404);

    byte[] jpeg = image("jpeg", 4);
    upload("../house.jpg", "image/jpeg", jpeg, revision, TOKEN);
    assertThat(previewPath()).isNotEqualTo(first);
    assertThat(mvc.perform(get(first).session(session)).andReturn().getResponse().getStatus()).isEqualTo(404);
    String second = previewPath();
    assertThat(mvc.perform(get(second).session(session)).andReturn().getResponse().getContentAsByteArray())
        .isEqualTo(jpeg);
    action("cancel");
    assertThat(flow().getPhoto()).isNull();
    assertThat(flow().getRevision().toString()).isEqualTo(revision);
    assertThat(mvc.perform(get(second).session(session)).andReturn().getResponse().getStatus()).isEqualTo(404);
  }

  @Test
  void showsCurrentAttemptAndOnlyItsValidatedResult() throws Exception {
    upload("house.png", "image/png", png, flow().getRevision().toString(), TOKEN);
    PhotoCompositeJob job = composites
        .start(session, flow().getRevision(), animal.getProductId(), flow().getPhoto().getId()).get();
    assertThat(photoModel()).containsEntry("compositeState", "READY").doesNotContainKey("compositeImage");
    PhotoCompositeService.Request first = composites.claim(session, job.getTicket().jobId).get();
    assertThat(photoModel()).containsEntry("compositeState", "RUNNING");
    composites.fail(session, first.ticket);
    assertThat(photoModel()).containsEntry("compositeState", "FAILED").doesNotContainKey("compositeImage");
    PhotoCompositeJob retry = composites.retry(session, first.ticket.jobId).get();
    PhotoCompositeService.Request second = composites.claim(session, retry.getTicket().jobId).get();
    byte[] result = image("png", 3);
    assertThat(composites.complete(session, second.ticket, "image/png", result)).isTrue();
    assertThat(photoModel()).containsEntry("compositeState", "SUCCEEDED").containsEntry("compositeImage",
        "data:image/png;base64," + Base64.getEncoder().encodeToString(result));
    action("cancel");
    assertThat(photoModel()).doesNotContainKeys("compositeState", "compositeImage");
  }

  private Map<String, Object> photoModel() throws Exception {
    return mvc.perform(get(PHOTO).session(session)).andReturn().getModelAndView().getModel();
  }

  @Test
  void rejectsBadFilesWithoutDiscardingPreviousPhoto() throws Exception {
    String revision = flow().getRevision().toString();
    upload("house.png", "image/png", png, revision, TOKEN);
    String original = previewPath();
    assertRejected("house.exe", "image/png", png, "확장자");
    assertRejected("house.png", "image/jpeg", png, "형식");
    assertRejected("house.jpg", "image/jpeg", png, "손상");
    assertRejected("house.png", "image/png", new byte[1025], "용량");
    assertRejected("house.png", "image/png", Arrays.copyOf(png, png.length - 1), "손상");
    byte[] corrupt = png.clone();
    corrupt[29] ^= 1;
    assertRejected("house.png", "image/png", corrupt, "손상");
    assertRejected("house.png", "image/png", image("png", 9), "픽셀");
    assertThat(previewPath()).isEqualTo(original);
  }

  @Test
  void requiresCurrentSelectionRevisionAndCsrf() throws Exception {
    String revision = flow().getRevision().toString();
    upload("house.png", "image/png", png, revision, "wrong");
    assertThat(flow().getPhoto()).isNull();
    upload("house.png", "image/png", png, revision, TOKEN);
    String original = previewPath();
    when(products.getAdoptionProducts()).thenReturn(Collections.emptyList());
    assertThat(mvc.perform(get(original).session(session)).andReturn().getResponse().getStatus()).isEqualTo(404);
    when(products.getAdoptionProducts()).thenReturn(Collections.singletonList(animal));
    setFlow(new AdoptionFlow(flow().getConditions()).withSelectedAnimal(animal.getProductId()));
    upload("house.png", "image/png", png, revision, TOKEN);
    assertThat(flow().getPhoto()).isNull();
    assertThat(mvc.perform(get(original).session(session)).andReturn().getResponse().getStatus()).isEqualTo(404);

    setFlow(flow().withSelectedAnimal("OTHER"));
    assertThat(mvc.perform(get(PHOTO).session(session)).andReturn().getResponse().getRedirectedUrl())
        .isEqualTo("/adopt/recommendations");
    assertThat(mvc.perform(get(PHOTO)).andReturn().getResponse().getRedirectedUrl()).isEqualTo("/adopt/conditions");
    assertThat(mvc.perform(multipart(PHOTO + "/upload")).andReturn().getResponse().getRedirectedUrl())
        .isEqualTo("/adopt/conditions");
  }

  @Test
  void skipsAndClearsPhotoAndCanResume() throws Exception {
    upload("house.png", "image/png", png, flow().getRevision().toString(), TOKEN);
    String original = previewPath();
    action("skip");
    assertThat(flow().isPhotoSkipped()).isTrue();
    assertThat(flow().getPhoto()).isNull();
    assertThat(mvc.perform(get(original).session(session)).andReturn().getResponse().getStatus()).isEqualTo(404);
    upload("house.png", "image/png", png, flow().getRevision().toString(), TOKEN);
    assertThat(flow().isPhotoSkipped()).isFalse();
    assertThat(flow().getPhoto()).isNotNull();
    assertThat(flow().withSelectedAnimal("OTHER").getPhoto()).isNull();
  }

  private void assertRejected(String name, String contentType, byte[] bytes, String message) throws Exception {
    assertThat(
        upload(name, contentType, bytes, flow().getRevision().toString(), TOKEN).getFlashMap().get("photoNotice"))
            .asString().contains(message);
  }

  private MvcResult upload(String name, String contentType, byte[] bytes, String revision, String csrf)
      throws Exception {
    MockPart part = new MockPart("photo", name, bytes) {
      @Override
      public void delete() {
        // The fixture is stored in memory.
      }
    };
    part.getHeaders().setContentType(MediaType.parseMediaType(contentType));
    return mvc.perform(
        multipart(PHOTO + "/upload").part(part).session(session).param("csrfToken", csrf).param("revision", revision))
        .andReturn();
  }

  private void action(String action) throws Exception {
    assertThat(mvc.perform(post(PHOTO + "/" + action).session(session).param("csrfToken", TOKEN).param("revision",
        flow().getRevision().toString())).andReturn().getResponse().getRedirectedUrl()).isEqualTo(PHOTO);
  }

  private AdoptionFlow flow() {
    return (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private void setFlow(AdoptionFlow flow) {
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
  }

  private String previewPath() {
    return PHOTO + "/original/" + flow().getPhoto().getId();
  }

  private static byte[] image(String format, int size) throws Exception {
    try (ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
      ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB), format, buffer);
      return buffer.toByteArray();
    }
  }
}
