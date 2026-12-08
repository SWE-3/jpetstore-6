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

import java.io.IOException;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.CarePlanClient.Day;
import org.mybatis.jpetstore.service.CarePlanClient.Plan;
import org.mybatis.jpetstore.service.CarePlanClient.Request;
import org.mybatis.jpetstore.service.CarePlanClient.Response;
import org.mybatis.jpetstore.service.CarePlanService.Failure;
import org.mybatis.jpetstore.service.CarePlanService.State;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.util.WebUtils;

class CarePlanServiceTest {

  private static final String ANIMAL = "TEST-ANIMAL";
  private static final Map<String, String> APPROVED = Collections.singletonMap("source-fixture", "v1");
  private final MockHttpSession session = new MockHttpSession();
  private final LivingConditionsService conditionsService = new LivingConditionsService(mock(CatalogService.class));
  private final RecommendationService recommendations = mock(RecommendationService.class);
  private final ApprovedCarePlanSources sources = productId -> APPROVED;
  private CarePlanService service;

  @Test
  void withdrawnOrReplacedApprovalCannotPublishOrKeepAnOldPlan() {
    Map<String, String> current = new HashMap<>(APPROVED);
    service = new CarePlanService(conditionsService, recommendations, Optional.of(productId -> current));
    Request first = start().get();
    current.clear();
    assertThat(service.complete(session, response(first, plan(days(), APPROVED)))).isFalse();
    assertThat(status().failure).isEqualTo(Failure.UNAVAILABLE);
    current.putAll(APPROVED);
    Request retry = service.retry(session, first.requestId).get();
    assertThat(service.complete(session, response(retry, plan(days(), APPROVED)))).isTrue();
    assertThat(service.find(session, UUID.randomUUID(), ANIMAL)).isEmpty();
    assertThat(service.find(session, flow().getRevision(), "OTHER")).isEmpty();
    assertThat(status().state).isEqualTo(State.SUCCEEDED);
    current.put("source-fixture", "v2");
    assertThat(status().state).isEqualTo(State.FAILED);
    assertThat(status().failure).isEqualTo(Failure.UNAVAILABLE);
    assertThat(status().plan).isNull();
    assertThat(flow().getSelectedAnimalId()).isEqualTo(ANIMAL);
  }

  @BeforeEach
  void setUp() {
    Product product = new Product();
    product.setProductId(ANIMAL);
    when(recommendations.recommend(any()))
        .thenReturn(new Result(Collections.singletonList(new Candidate(product, null, Collections.emptyList(), false)),
            Collections.emptyList()));
    service = new CarePlanService(conditionsService, recommendations, Optional.of(sources));
    replaceFlow(new AdoptionFlow(conditions()).withSelectedAnimal(ANIMAL));
  }

  @Test
  void validatesAndOrdersFourteenDaysWithoutAPhoto() throws IOException {
    assertThat(flow().getPhoto()).isNull();
    assertThat(service.canEnter(session, flow().getRevision(), ANIMAL)).isTrue();
    Request request = start().get();
    assertThat(request.careMinutes).isEqualTo(45);
    assertThat(request.widthCm).isEqualByComparingTo("150");
    assertThat(request.approvedSourceVersions).isEqualTo(APPROVED);
    List<Day> reversed = days();
    Collections.reverse(reversed);
    CarePlanClient stub = input -> response(input, plan(reversed, APPROVED));
    assertThat(service.complete(session, stub.generate(request))).isTrue();
    assertThat(status().state).isEqualTo(State.SUCCEEDED);
    assertThat(status().plan.days).extracting(day -> day.number)
        .containsExactlyElementsOf(IntStream.rangeClosed(1, 14).boxed().collect(Collectors.toList()));
    assertThat(start()).isEmpty();
  }

  @Test
  void rejectsInvalidConditionsAndSelectionAndDoesNotDependOnAnEvidenceProviderForEntry() {
    CarePlanService withoutSources = new CarePlanService(conditionsService, recommendations, Optional.empty());
    assertThat(withoutSources.canEnter(session, flow().getRevision(), ANIMAL)).isTrue();
    assertThat(withoutSources.start(session, flow().getRevision(), ANIMAL)).isEmpty();
    assertThat(service.start(session, UUID.randomUUID(), ANIMAL)).isEmpty();
    replaceFlow(new AdoptionFlow(conditions()));
    assertThat(start()).isEmpty();
    replaceFlow(flow().withSelectedAnimal("NOT-APPROVED"));
    assertThat(service.start(session, flow().getRevision(), "NOT-APPROVED")).isEmpty();
    replaceFlow(new AdoptionFlow(new LivingConditions()).withSelectedAnimal(ANIMAL));
    assertThat(start()).isEmpty();
    session.invalidate();
    assertThat(service.start(session, UUID.randomUUID(), ANIMAL)).isEmpty();
  }

  @Test
  void doesNotCouplePlanningToCompositionFailureOrPhotoSkip() {
    AdoptionPhoto photo = new AdoptionPhoto("image/png", new byte[] { 1 });
    replaceFlow(flow().withPhoto(photo));
    PhotoCompositeService composite = new PhotoCompositeService(recommendations,
        new AdoptionPhotoValidator("png", 1024, 100, 10));
    PhotoCompositeJob job = composite.start(session, flow().getRevision(), ANIMAL, photo.getId()).get();
    assertThat(composite.claim(session, job.getTicket().jobId)).isPresent();
    assertThat(composite.fail(session, job.getTicket())).isTrue();
    Request request = start().get();
    replaceFlow(flow().skipPhoto());
    assertThat(flow().isPhotoSkipped()).isTrue();
    assertThat(start()).isEmpty();
    assertThat(service.complete(session, response(request, plan(days(), APPROVED)))).isTrue();
  }

  @Test
  void rejectsForeignSessionAndWrongIdentifiersAndDiscardsChangedFlow() {
    Request request = start().get();
    Plan valid = plan(days(), APPROVED);
    MockHttpSession foreign = new MockHttpSession();
    foreign.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow());
    assertThat(service.complete(foreign, response(request, valid))).isFalse();
    assertThat(service.complete(session, new Response(UUID.randomUUID(), request.flowRevision, ANIMAL, valid)))
        .isFalse();
    assertThat(service.complete(session, new Response(request.requestId, UUID.randomUUID(), ANIMAL, valid))).isFalse();
    assertThat(service.complete(session, new Response(request.requestId, request.flowRevision, "OTHER", valid)))
        .isFalse();
    assertThat(status().state).isEqualTo(State.RUNNING);
    replaceFlow(flow().withSelectedAnimal("OTHER"));
    assertThat(service.complete(session, response(request, valid))).isFalse();
    replaceFlow(new AdoptionFlow(conditions()).withSelectedAnimal(ANIMAL));
    Request next = start().get();
    LivingConditions edited = conditions();
    edited.setCareMinutes(60);
    replaceFlow(new AdoptionFlow(edited).withSelectedAnimal(ANIMAL));
    assertThat(service.complete(session, response(next, valid))).isFalse();
    assertThat(service.find(session, flow().getRevision(), ANIMAL)).isEmpty();
  }

  @Test
  void rejectsMalformedPlansAndUnapprovedSourceVersions() {
    List<Day> duplicate = days();
    duplicate.set(0, duplicate.get(1));
    List<Day> outOfRange = days();
    outOfRange.set(0, new Day(15, Collections.singletonList("fixture")));
    List<Day> blank = days();
    blank.set(0, new Day(1, Collections.singletonList(" ")));
    Plan[] invalid = { null, plan(duplicate, APPROVED), plan(outOfRange, APPROVED),
        plan(days().subList(1, 14), APPROVED), plan(blank, APPROVED),
        plan(days(), Collections.singletonMap("unknown", "v1")),
        plan(days(), Collections.singletonMap("source-fixture", "v0")),
        new Plan(Collections.emptyList(), days(), Collections.emptyList(), APPROVED) };
    Request first = start().get();
    for (Plan malformed : invalid) {
      assertThat(service.complete(session, response(first, malformed))).isFalse();
      assertThat(status().state).isEqualTo(State.FAILED);
      assertThat(status().failure).isEqualTo(Failure.INVALID_RESPONSE);
      first = service.retry(session, first.requestId).get();
    }
  }

  @Test
  void deduplicatesConcurrentStartsAndRetriesOnlyTheCurrentFailure() throws Exception {
    ExecutorService threads = Executors.newFixedThreadPool(2);
    CountDownLatch go = new CountDownLatch(1);
    UUID revision = flow().getRevision();
    Request first;
    try {
      Callable<Optional<Request>> task = () -> {
        go.await();
        return service.start(session, revision, ANIMAL);
      };
      Future<Optional<Request>> left = threads.submit(task);
      Future<Optional<Request>> right = threads.submit(task);
      go.countDown();
      Optional<Request> a = left.get(5, TimeUnit.SECONDS);
      Optional<Request> b = right.get(5, TimeUnit.SECONDS);
      assertThat(a.isPresent()).isNotEqualTo(b.isPresent());
      first = a.orElseGet(b::get);
    } finally {
      threads.shutdownNow();
    }
    CarePlanClient timeout = request -> {
      throw new SocketTimeoutException();
    };
    try {
      timeout.generate(first);
    } catch (SocketTimeoutException e) {
      assertThat(service.fail(session, first, Failure.TIMEOUT)).isTrue();
    }
    assertThat(status().failure).isEqualTo(Failure.TIMEOUT);
    assertThat(flow().getSelectedAnimalId()).isEqualTo(ANIMAL);
    assertThat(flow().getConditions().getCareMinutes()).isEqualTo(45);
    Request second = service.retry(session, first.requestId).get();
    assertThat(second.requestId).isNotEqualTo(first.requestId);
    assertThat(service.retry(session, first.requestId)).isEmpty();
    assertThat(service.complete(session, response(first, plan(days(), APPROVED)))).isFalse();
    assertThat(service.fail(session, second, Failure.UNAVAILABLE)).isTrue();
    assertThat(status().failure).isEqualTo(Failure.UNAVAILABLE);
  }

  private Optional<Request> start() {
    return service.start(session, flow().getRevision(), ANIMAL);
  }

  private CarePlanService.Status status() {
    return service.find(session, flow().getRevision(), ANIMAL).get();
  }

  private AdoptionFlow flow() {
    return (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private void replaceFlow(AdoptionFlow next) {
    synchronized (WebUtils.getSessionMutex(session)) {
      session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, next);
    }
  }

  private static LivingConditions conditions() {
    LivingConditions conditions = new LivingConditions();
    conditions.setSpace("test room");
    conditions.setCareMinutes(45);
    conditions.setCanWalk(false);
    conditions.setHasPets(false);
    conditions.setHasAllergy(false);
    conditions.setHasYoungChild(false);
    conditions.setNeedsQuiet(false);
    conditions.setWidth(new BigDecimal("1.5"));
    conditions.setDepth(BigDecimal.ONE);
    return conditions;
  }

  private static Response response(Request request, Plan plan) {
    return new Response(request.requestId, request.flowRevision, request.productId, plan);
  }

  private static Plan plan(List<Day> days, Map<String, String> sources) {
    return new Plan(Collections.singletonList("fixture preparation"), days, Collections.emptyList(), sources);
  }

  private static List<Day> days() {
    List<Day> result = new ArrayList<>();
    IntStream.rangeClosed(1, 14).forEach(day -> result.add(new Day(day, Collections.singletonList("fixture action"))));
    return result;
  }
}
