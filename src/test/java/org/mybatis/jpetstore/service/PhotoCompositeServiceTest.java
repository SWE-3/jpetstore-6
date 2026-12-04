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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.domain.PhotoCompositeJob.State;
import org.mybatis.jpetstore.domain.PhotoCompositeJob.Ticket;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.PhotoCompositeService.Request;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.util.WebUtils;

class PhotoCompositeServiceTest {

  private static final String ANIMAL = "TEST-ANIMAL";
  private final MockHttpSession session = new MockHttpSession();
  private PhotoCompositeService service;
  private AdoptionPhoto original;

  @BeforeEach
  void setUp() throws IOException {
    RecommendationService recommendations = mock(RecommendationService.class);
    Product product = new Product();
    product.setProductId(ANIMAL);
    Candidate candidate = new Candidate(product, null, Collections.emptyList(), false);
    when(recommendations.recommend(any()))
        .thenReturn(new Result(Collections.singletonList(candidate), Collections.emptyList()));
    service = new PhotoCompositeService(recommendations, new AdoptionPhotoValidator("jpeg,png", 4096, 100, 10));
    original = new AdoptionPhoto("image/png", testImage());
    replaceFlow(new AdoptionFlow(new LivingConditions()).withPhoto(original).withSelectedAnimal(ANIMAL));
  }

  @Test
  void usesPhotoFromFirstSelectionAndAcceptsOnlyTheCurrentSessionsJob() throws IOException {
    assertThat(flow().getPhoto()).isSameAs(original);
    PhotoCompositeJob job = start().get();
    Ticket ticket = job.getTicket();
    assertThat(job.getState()).isEqualTo(State.READY);
    MockHttpSession other = new MockHttpSession();
    other.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE,
        new AdoptionFlow(new LivingConditions()).withPhoto(original).withSelectedAnimal(ANIMAL));
    assertThat(service.claim(other, ticket.jobId)).isEmpty();
    assertThat(service.find(other, ticket.jobId)).isEmpty();

    Request request = service.claim(session, ticket.jobId).get();
    assertThat(request.original).isSameAs(original);
    assertThat(service.complete(other, request.ticket, "image/png", testImage())).isFalse();
    assertThat(service.complete(session, request.ticket, "image/png", testImage())).isTrue();
    PhotoCompositeJob completed = service.find(session, ticket.jobId).get();
    assertThat(completed.getState()).isEqualTo(State.SUCCEEDED);
    assertThat(completed.getResult().getContentType()).isEqualTo("image/png");
    assertThat(service.complete(session, ticket, "image/png", testImage())).isFalse();
  }

  @Test
  void rejectsMissingSelectionMissingPhotoSkippedPhotoAndIneligibleProduct() {
    replaceFlow(new AdoptionFlow(new LivingConditions()).withPhoto(original));
    assertThat(service.start(session, flow().getRevision(), ANIMAL, original.getId())).isEmpty();
    replaceFlow(flow().withSelectedAnimal("UNKNOWN"));
    assertThat(service.start(session, flow().getRevision(), "UNKNOWN", original.getId())).isEmpty();
    replaceFlow(flow().withSelectedAnimal(ANIMAL));
    assertThat(service.start(session, flow().getRevision(), ANIMAL, original.getId())).isEmpty();
    replaceFlow(flow().withPhoto(original).skipPhoto());
    assertThat(service.start(session, flow().getRevision(), ANIMAL, original.getId())).isEmpty();
    session.invalidate();
    assertThat(service.start(session, UUID.randomUUID(), ANIMAL, original.getId())).isEmpty();
  }

  @Test
  void concurrentStartsReturnOneJobAndOnlyOneCallerMayClaimIt() throws Exception {
    ExecutorService threads = Executors.newFixedThreadPool(2);
    CountDownLatch go = new CountDownLatch(1);
    AdoptionFlow snapshot = flow();
    try {
      Callable<Boolean> attempt = () -> {
        go.await();
        PhotoCompositeJob job = service.start(session, snapshot.getRevision(), ANIMAL, original.getId()).get();
        return service.claim(session, job.getTicket().jobId).isPresent();
      };
      Future<Boolean> first = threads.submit(attempt);
      Future<Boolean> second = threads.submit(attempt);
      go.countDown();
      assertThat(first.get(5, TimeUnit.SECONDS)).isNotEqualTo(second.get(5, TimeUnit.SECONDS));
      assertThat(start().get().getState()).isEqualTo(State.RUNNING);
    } finally {
      threads.shutdownNow();
    }
  }

  @Test
  void rejectsWrongCorrelationAndDropsWorkOnReplacementDeletionOrAnimalChange() throws IOException {
    Ticket first = claim();
    byte[] image = testImage();
    Ticket[] mismatches = { new Ticket(first.jobId, UUID.randomUUID(), first.revision, first.productId, first.photoId),
        new Ticket(first.jobId, first.requestId, UUID.randomUUID(), first.productId, first.photoId),
        new Ticket(first.jobId, first.requestId, first.revision, "OTHER", first.photoId),
        new Ticket(first.jobId, first.requestId, first.revision, first.productId, UUID.randomUUID()) };
    for (Ticket ticket : mismatches) {
      assertThat(service.complete(session, ticket, "image/png", image)).isFalse();
    }
    assertThat(service.find(session, first.jobId).get().getState()).isEqualTo(State.RUNNING);

    replaceFlow(flow().withPhoto(new AdoptionPhoto("image/png", image)));
    assertThat(flow().getRevision()).isEqualTo(first.revision);
    assertThat(service.complete(session, first, "image/png", image)).isFalse();
    assertThat(service.find(session, first.jobId)).isEmpty();
    Ticket second = claim();
    replaceFlow(flow().withPhoto(null));
    assertThat(service.complete(session, second, "image/png", image)).isFalse();
    replaceFlow(flow().withPhoto(original));
    Ticket third = claim();
    replaceFlow(flow().withSelectedAnimal("OTHER"));
    assertThat(flow().getPhoto()).isNull();
    assertThat(service.find(session, third.jobId)).isEmpty();
    assertThat(service.complete(session, third, "image/png", image)).isFalse();
  }

  @Test
  void failedAttemptPreservesInputsAndExplicitRetryRejectsThePreviousResponse() throws IOException {
    Ticket first = claim();
    assertThat(service.complete(session, first, "image/png", new byte[] { 1 })).isFalse();
    assertThat(service.find(session, first.jobId).get().getState()).isEqualTo(State.FAILED);
    assertThat(flow().getPhoto()).isSameAs(original);
    assertThat(flow().getSelectedAnimalId()).isEqualTo(ANIMAL);
    assertThat(start().get().getTicket().jobId).isEqualTo(first.jobId);
    Ticket second = service.retry(session, first.jobId).get().getTicket();
    assertThat(second.requestId).isNotEqualTo(first.requestId);
    assertThat(service.retry(session, first.jobId)).isEmpty();
    assertThat(service.claim(session, second.jobId)).isPresent();
    assertThat(service.complete(session, first, "image/png", testImage())).isFalse();
    assertThat(service.fail(session, second)).isTrue();
    Ticket third = service.retry(session, second.jobId).get().getTicket();
    assertThat(service.claim(session, third.jobId)).isPresent();
    assertThat(service.complete(session, third, "image/png", testImage())).isTrue();
  }

  private Optional<PhotoCompositeJob> start() {
    return service.start(session, flow().getRevision(), ANIMAL, flow().getPhoto().getId());
  }

  private Ticket claim() {
    return service.claim(session, start().get().getTicket().jobId).get().ticket;
  }

  private AdoptionFlow flow() {
    return (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private void replaceFlow(AdoptionFlow next) {
    synchronized (WebUtils.getSessionMutex(session)) {
      session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, next);
    }
  }

  private static byte[] testImage() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", output);
    return output.toByteArray();
  }
}
