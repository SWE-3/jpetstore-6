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
 * 책임: AdoptionAiDispatcher(AI 호출 비동기 디스패처) 테스트.
 * - 양육 계획: 성공은 complete, 시간 초과·형식 오류·전송 실패는 종류별 fail로 기록되는지
 * - 사진 합성: 성공은 complete, 실패는 fail로 기록되는지
 * - 실행기 대기열이 가득 차면 호출하지 않고 실패로 기록되는지
 * - 추천 설명: 같은 리비전은 재사용하고, 지연되면 빈 맵을 돌려주는지
 */
package org.mybatis.jpetstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.CarePlanService.Failure;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.mock.web.MockHttpSession;

class AdoptionAiDispatcherTest {

  private final CarePlanService plans = mock(CarePlanService.class);
  private final CarePlanClient planClient = mock(CarePlanClient.class);
  private final PhotoCompositeService composites = mock(PhotoCompositeService.class);
  private final PhotoCompositeClient compositeClient = mock(PhotoCompositeClient.class);
  private final RecommendationExplanationService explainer = mock(RecommendationExplanationService.class);
  private final MockHttpSession session = new MockHttpSession();

  /** 호출 스레드에서 즉시 실행하는 실행기. rejecting이 true이면 항상 거부 */
  private static final class DirectExecutor extends AbstractExecutorService {
    private final boolean rejecting;

    DirectExecutor(boolean rejecting) {
      this.rejecting = rejecting;
    }

    @Override
    public void execute(Runnable command) {
      if (rejecting) {
        throw new RejectedExecutionException();
      }
      command.run();
    }

    @Override
    public void shutdown() {
    }

    @Override
    public List<Runnable> shutdownNow() {
      return Collections.emptyList();
    }

    @Override
    public boolean isShutdown() {
      return false;
    }

    @Override
    public boolean isTerminated() {
      return false;
    }

    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) {
      return true;
    }
  }

  private AdoptionAiDispatcher dispatcher(boolean rejecting) {
    return new AdoptionAiDispatcher(plans, planClient, composites, compositeClient, explainer,
        new DirectExecutor(rejecting));
  }

  private CarePlanClient.Request planRequest() {
    return new CarePlanClient.Request(UUID.randomUUID(), UUID.randomUUID(), "PET", new LivingConditions(),
        Collections.singletonMap("doc-1", "hash"));
  }

  @Test
  void 양육_계획_성공은_결과를_기록한다() throws IOException {
    CarePlanClient.Request request = planRequest();
    CarePlanClient.Response response = new CarePlanClient.Response(request.requestId, request.flowRevision, "PET",
        null);
    when(planClient.generate(request)).thenReturn(response);

    dispatcher(false).dispatchCarePlan(session, request);

    verify(plans).complete(session, response);
  }

  @Test
  void 양육_계획_실패는_원인별로_구분해_기록한다() throws IOException {
    CarePlanClient.Request request = planRequest();
    when(planClient.generate(request)).thenThrow(new SocketTimeoutException("t"))
        .thenThrow(new AiContractException("c")).thenThrow(new IOException("io"))
        .thenThrow(new IllegalStateException());

    AdoptionAiDispatcher dispatcher = dispatcher(false);
    for (int i = 0; i < 4; i++) {
      dispatcher.dispatchCarePlan(session, request);
    }

    verify(plans).fail(session, request, Failure.TIMEOUT);
    verify(plans).fail(session, request, Failure.INVALID_RESPONSE);
    verify(plans, times(2)).fail(session, request, Failure.UNAVAILABLE);
  }

  @Test
  void 실행기가_거부하면_호출하지_않고_실패로_기록한다() throws IOException {
    CarePlanClient.Request request = planRequest();

    dispatcher(true).dispatchCarePlan(session, request);

    verify(planClient, times(0)).generate(any());
    verify(plans).fail(session, request, Failure.UNAVAILABLE);
  }

  @Test
  void 사진_합성_성공과_실패를_각각_기록한다() throws IOException {
    // 실제 서비스로 점유한 요청 확보, 디스패처에는 모의 서비스를 전달해 기록 호출만 확인
    Product pet = new Product();
    pet.setProductId("PET");
    RecommendationService recommendations = mock(RecommendationService.class);
    when(recommendations.recommend(any())).thenReturn(new Result(
        Collections.singletonList(new Candidate(pet, null, Collections.emptyList(), false)), Collections.emptyList()));
    PhotoCompositeService real = new PhotoCompositeService(recommendations,
        new AdoptionPhotoValidator("jpeg,png", 1024, 64, 16));
    AdoptionPhoto original = new AdoptionPhoto("image/png", new byte[] { 1 });
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withPhoto(original).withSelectedAnimal("PET");
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    UUID jobId = real.start(session, flow.getRevision(), "PET", original.getId()).get().getTicket().jobId;
    PhotoCompositeService.Request request = real.claim(session, jobId).get();
    when(compositeClient.compose(request)).thenReturn(new PhotoCompositeClient.Result("image/png", new byte[] { 1 }))
        .thenThrow(new IOException("io"));

    AdoptionAiDispatcher dispatcher = dispatcher(false);
    dispatcher.dispatchComposite(session, request);
    dispatcher.dispatchComposite(session, request);

    verify(composites).complete(eq(session), eq(request.ticket), eq("image/png"), any());
    verify(composites).fail(session, request.ticket);
  }

  @Test
  void 추천_설명은_같은_리비전이면_한_번만_생성한다() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());
    Result result = mock(Result.class);
    Map<String, Explanation> explained = Collections.singletonMap("PET",
        new Explanation("PET", "reason", Collections.emptyList(), Collections.singletonMap("d", "v1")));
    when(explainer.explain(any(), any(), any())).thenReturn(explained);

    AdoptionAiDispatcher dispatcher = dispatcher(false);
    dispatcher.startExplanations(session, flow, result, () -> flow);
    dispatcher.startExplanations(session, flow, result, () -> flow);

    assertThat(dispatcher.awaitExplanations(session, flow.getRevision())).isEqualTo(explained);
    verify(explainer, times(1)).explain(any(), any(), any());
  }

  @Test
  void 조회는_생성을_시작하지_않고_대기열_거부는_빈_맵이다() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());

    assertThat(dispatcher(false).awaitExplanations(session, flow.getRevision())).isEmpty();
    dispatcher(true).startExplanations(session, flow, mock(Result.class), () -> flow);
    assertThat(dispatcher(true).awaitExplanations(session, flow.getRevision())).isEmpty();
    verify(explainer, times(0)).explain(any(), any(), any());
  }

  @Test
  void 추천_설명_상태는_요청_전_NONE_완료_후_DONE_빈_결과면_EMPTY다() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());
    AdoptionAiDispatcher dispatcher = dispatcher(false);
    assertThat(dispatcher.explanationState(session, flow.getRevision())).isEqualTo("NONE");

    Map<String, Explanation> explained = Collections.singletonMap("PET",
        new Explanation("PET", "reason", Collections.emptyList(), Collections.singletonMap("d", "v1")));
    when(explainer.explain(any(), any(), any())).thenReturn(explained);
    dispatcher.startExplanations(session, flow, mock(Result.class), () -> flow);
    assertThat(dispatcher.explanationState(session, flow.getRevision())).isEqualTo("DONE");
    assertThat(dispatcher.finishedExplanations(session, flow.getRevision())).isEqualTo(explained);
    assertThat(dispatcher.explanationState(session, UUID.randomUUID())).isEqualTo("NONE");

    MockHttpSession other = new MockHttpSession();
    when(explainer.explain(any(), any(), any())).thenReturn(Collections.emptyMap());
    dispatcher.startExplanations(other, flow, mock(Result.class), () -> flow);
    assertThat(dispatcher.explanationState(other, flow.getRevision())).isEqualTo("EMPTY");
  }
}
