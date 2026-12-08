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
 * 책임: AI 호출 시작·재시도 POST 엔드포인트 테스트(양육 계획, 사진 합성).
 * - 양육 계획: 시도 없음은 시작, 실패는 재시도, 승인 근거 없음·CSRF 불일치는 호출 없음
 * - 사진 합성: 동의 없으면 호출 없음, 동의하면 시작, 실패 상태는 동의 기록으로 재시도
 * - GET 화면 조회는 AI 호출을 시작하지 않음
 */
package org.mybatis.jpetstore.web.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator;
import org.mybatis.jpetstore.service.CarePlanClient;
import org.mybatis.jpetstore.service.CarePlanService;
import org.mybatis.jpetstore.service.PhotoCompositeService;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

class AiCallControllerTest {

  private static final String TOKEN = "token";

  private final CarePlanService plans = mock(CarePlanService.class);
  private final AdoptionAiDispatcher dispatcher = mock(AdoptionAiDispatcher.class);
  private final CarePlanController controller = new CarePlanController(plans, dispatcher);

  /** 판단 메서드는 실제 구현을 사용해 컨트롤러와 Service의 동작을 함께 확인 */
  @BeforeEach
  void useRealDecisions() {
    doCallRealMethod().when(plans).startOrRetry(any(), any(), any(), any());
    doCallRealMethod().when(composites).startOrRetry(any(), any(), any());
    doCallRealMethod().when(composites).isCurrentAttempt(any(), any());
  }

  private MockHttpServletRequest post(AdoptionFlow flow, String token) {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    session.setAttribute(LivingConditionsController.CSRF_ATTRIBUTE, TOKEN);
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/adopt/care-plan/generate");
    request.setSession(session);
    request.setParameter("csrfToken", token);
    request.setParameter("revision", flow.getRevision().toString());
    return request;
  }

  private AdoptionFlow eligibleFlow() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal("PET");
    when(plans.canEnter(any(), any(), any())).thenReturn(true);
    when(plans.hasApprovedSources("PET")).thenReturn(true);
    return flow;
  }

  @Test
  void 시도가_없으면_예약_후_디스패처를_호출한다() {
    AdoptionFlow flow = eligibleFlow();
    CarePlanClient.Request reserved = mock(CarePlanClient.Request.class);
    when(plans.find(any(), any(), any())).thenReturn(Optional.empty());
    when(plans.start(any(), any(), any())).thenReturn(Optional.of(reserved));
    MockHttpServletRequest request = post(flow, TOKEN);

    String view = controller.generate(request, new RedirectAttributesModelMap());

    assertThat(view).isEqualTo("redirect:/adopt/care-plan");
    verify(dispatcher).dispatchCarePlan(request.getSession(false), reserved);
  }

  @Test
  void 실패_상태이면_재시도를_예약해_호출한다() {
    AdoptionFlow flow = eligibleFlow();
    CarePlanService.Status failed = mock(CarePlanService.Status.class);
    CarePlanClient.Request reserved = mock(CarePlanClient.Request.class);
    UUID failedId = UUID.randomUUID();
    org.springframework.test.util.ReflectionTestUtils.setField(failed, "requestId", failedId);
    org.springframework.test.util.ReflectionTestUtils.setField(failed, "state", CarePlanService.State.FAILED);
    when(plans.find(any(), any(), any())).thenReturn(Optional.of(failed));
    when(plans.retry(any(), any())).thenReturn(Optional.of(reserved));
    MockHttpServletRequest request = post(flow, TOKEN);

    // 다른(오래된) 실패 ID를 담은 제출은 재시도 없음
    request.setParameter("failedRequestId", UUID.randomUUID().toString());
    controller.generate(request, new RedirectAttributesModelMap());
    verify(plans, never()).retry(any(), any());

    request.setParameter("failedRequestId", failedId.toString());
    controller.generate(request, new RedirectAttributesModelMap());

    verify(plans).retry(request.getSession(false), failedId);
    verify(dispatcher).dispatchCarePlan(request.getSession(false), reserved);
  }

  @Test
  void 승인_근거가_없거나_CSRF가_다르면_호출하지_않는다() {
    AdoptionFlow flow = eligibleFlow();
    controller.generate(post(flow, "wrong"), new RedirectAttributesModelMap());
    when(plans.hasApprovedSources("PET")).thenReturn(false);
    controller.generate(post(flow, TOKEN), new RedirectAttributesModelMap());

    verify(plans, never()).start(any(), any(), any());
    verify(dispatcher, never()).dispatchCarePlan(any(), any());
  }

  @Test
  void GET_화면_조회는_호출을_시작하지_않는다() {
    AdoptionFlow flow = eligibleFlow();
    when(plans.eligibleAnimal(any(), any(), any())).thenReturn(Optional.of(mock(Candidate.class)));
    when(plans.find(any(), any(), any())).thenReturn(Optional.empty());
    MockHttpServletRequest request = post(flow, TOKEN);
    ExtendedModelMap model = new ExtendedModelMap();

    controller.show(request, new MockHttpServletResponse(), model, new RedirectAttributesModelMap());

    verify(plans, never()).start(any(), any(), any());
    verify(dispatcher, never()).dispatchCarePlan(any(), any());
    assertThat(model).containsEntry("canGenerate", true).containsEntry("csrfToken", TOKEN);
  }

  // ---- 사진 합성 ----

  private final RecommendationService recommendations = mock(RecommendationService.class);
  private final PhotoCompositeService composites = mock(PhotoCompositeService.class);
  private final AdoptionPhotoController photos = new AdoptionPhotoController(recommendations,
      new AdoptionPhotoValidator("jpeg,png", 1024, 64, 16), composites, dispatcher);

  private AdoptionFlow photoFlow() {
    Product pet = new Product();
    pet.setProductId("PET");
    Candidate candidate = mock(Candidate.class);
    when(candidate.getProduct()).thenReturn(pet);
    Result result = mock(Result.class);
    when(result.getCandidates()).thenReturn(Collections.singletonList(candidate));
    when(recommendations.recommend(any())).thenReturn(result);
    return new AdoptionFlow(new LivingConditions()).withPhoto(new AdoptionPhoto("image/png", new byte[] { 1 }))
        .withSelectedAnimal("PET");
  }

  private MockHttpServletRequest composePost(AdoptionFlow flow, String consent) throws Exception {
    MockHttpServletRequest request = post(flow, TOKEN);
    ExtendedModelMap page = new ExtendedModelMap();
    photos.show(request, new MockHttpServletResponse(), page, new RedirectAttributesModelMap());
    request.setParameter("csrfToken", (String) page.get("csrfToken"));
    if (consent != null) {
      request.setParameter("consent", consent);
    }
    return request;
  }

  @Test
  void 동의가_없으면_합성을_시작하지_않는다() throws Exception {
    AdoptionFlow flow = photoFlow();

    photos.compose(composePost(flow, null), new RedirectAttributesModelMap());

    verify(composites, never()).start(any(), any(), any(), any());
    verify(dispatcher, never()).dispatchComposite(any(), any());
  }

  @Test
  void 동의하면_시작하고_이후_실패는_동의_기록으로_재시도한다() throws Exception {
    AdoptionFlow flow = photoFlow();
    PhotoCompositeJob ready = mock(PhotoCompositeJob.class);
    PhotoCompositeJob.Ticket ticket = new PhotoCompositeJob.Ticket(UUID.randomUUID(), UUID.randomUUID(),
        flow.getRevision(), "PET", flow.getPhoto().getId());
    when(ready.getTicket()).thenReturn(ticket);
    when(ready.getState()).thenReturn(PhotoCompositeJob.State.READY);
    PhotoCompositeService.Request claimed = mock(PhotoCompositeService.Request.class);
    when(composites.start(any(), any(), any(), any())).thenReturn(Optional.of(ready));
    when(composites.claim(any(), any())).thenReturn(Optional.of(claimed));
    MockHttpServletRequest first = composePost(flow, "true");

    photos.compose(first, new RedirectAttributesModelMap());

    verify(dispatcher).dispatchComposite(first.getSession(false), claimed);
    assertThat(first.getSession(false).getAttribute(AdoptionPhotoController.CONSENT_ATTRIBUTE))
        .isEqualTo(flow.getPhoto().getId());

    // 실패 상태: 같은 세션에서 동의 파라미터 없이, 실패 시도 ID를 지정해 재시도
    PhotoCompositeJob failed = mock(PhotoCompositeJob.class);
    when(failed.getTicket()).thenReturn(ticket);
    when(failed.getState()).thenReturn(PhotoCompositeJob.State.FAILED);
    AdoptionFlow failedFlow = flow;
    failedFlow.setCompositeJob(failed);
    when(composites.retry(any(), any())).thenReturn(Optional.of(ready));
    MockHttpServletRequest second = composePost(flow, null);
    second.setSession(first.getSession(false));
    second.setParameter("failedJobId", ticket.jobId.toString());

    photos.compose(second, new RedirectAttributesModelMap());

    verify(composites).retry(second.getSession(false), ticket.jobId);
  }

  @Test
  void consentFromPreviousPhotoDoesNotAuthorizeReplacement() throws Exception {
    AdoptionFlow flow = photoFlow();
    MockHttpServletRequest request = composePost(flow, "true");
    AdoptionFlow replacement = flow.withPhoto(new AdoptionPhoto("image/png", new byte[] { 2 }));
    request.getSession(false).setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, replacement);

    photos.compose(request, new RedirectAttributesModelMap());

    assertThat(request.getSession(false).getAttribute(AdoptionPhotoController.CONSENT_ATTRIBUTE)).isNull();
    verify(composites, never()).start(any(), any(), any(), any());
    verify(dispatcher, never()).dispatchComposite(any(), any());
  }

  @Test
  void retryWithoutMatchingCompositeDoesNotStartANewJob() throws Exception {
    MockHttpServletRequest request = composePost(photoFlow(), "true");
    request.setParameter("failedJobId", UUID.randomUUID().toString());
    photos.compose(request, new RedirectAttributesModelMap());
    verify(composites, never()).start(any(), any(), any(), any());
    verify(composites, never()).retry(any(), any());
  }

  @Test
  void retryWithoutMatchingPlanDoesNotStartANewPlan() {
    MockHttpServletRequest request = post(eligibleFlow(), TOKEN);
    request.setParameter("failedRequestId", UUID.randomUUID().toString());
    controller.generate(request, new RedirectAttributesModelMap());
    verify(plans, never()).start(any(), any(), any());
    verify(plans, never()).retry(any(), any());
  }

  @Test
  void 사진_GET_화면은_합성을_시작하지_않는다() throws Exception {
    AdoptionFlow flow = photoFlow();
    MockHttpServletRequest request = post(flow, TOKEN);

    photos.show(request, new MockHttpServletResponse(), new ExtendedModelMap(), new RedirectAttributesModelMap());

    verify(composites, never()).start(any(), any(), any(), any());
    verify(dispatcher, never()).dispatchComposite(any(), any());
  }
}
