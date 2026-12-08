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
 * 책임: 입양 흐름의 AI 호출을 요청 스레드 밖에서 실행하고 결과를 세션 상태에 기록하는 디스패처.
 * - 양육 계획(FR-05): 예약된 요청을 FastAPI에 보내고 CarePlanService.complete/fail로 결과 기록
 * - 사진 합성(FR-04): 점유된 요청을 FastAPI에 보내고 PhotoCompositeService.complete/fail로 결과 기록
 * - 추천 설명(FR-02): 화면이 오래 멈추지 않도록 제한 시간만 기다리고, 늦으면 DB 결과만 먼저 보여 준 뒤
 *   끝난 결과를 세션에 보관해 다음 조회에 표시
 * - 화면이 진행 상태를 보여 줄 수 있도록 추천 설명의 상태(NONE/RUNNING/DONE/EMPTY)와 끝난 결과를 조회만 하는 메서드 제공
 * - 어떤 경우에도 작업이 RUNNING으로 남지 않도록 예외를 실패로 기록
 *
 * 연결 대상: Controller(시작 시점 결정), Service(상태 검증·기록), Client(FastAPI 어댑터)
 * 스레드풀은 작은 고정 크기(AI 호출은 느리고 비용이 있으므로 동시 호출을 제한)이며 대기열이 차면 즉시 실패 처리
 */
package org.mybatis.jpetstore.service;

import java.io.IOException;
import java.io.Serializable;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.service.CarePlanService.Failure;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.util.WebUtils;

@Service
public class AdoptionAiDispatcher implements DisposableBean {

  static final String EXPLANATION_ATTRIBUTE = AdoptionAiDispatcher.class.getName() + ".explanations";
  /** 동시 실행 AI 호출 수와 대기열 크기. 초과 시 호출 없이 실패로 기록 */
  private static final int THREADS = 2;
  private static final int QUEUE = 16;
  /** 추천 화면의 설명 대기 최대 시간. 초과 시 DB 결과만 먼저 표시 */
  static final long EXPLAIN_WAIT_MILLIS = 8000;
  /** 빈 설명으로 끝난 뒤 재시도까지의 최소 간격(AI 장애 시 조회마다 호출하지 않기 위한 제한) */
  static final long EMPTY_RETRY_MILLIS = 30000;

  private final CarePlanService plans;
  private final CarePlanClient carePlanClient;
  private final PhotoCompositeService composites;
  private final PhotoCompositeClient compositeClient;
  private final RecommendationExplanationService explanationService;
  private final ExecutorService executor;

  @Autowired
  public AdoptionAiDispatcher(CarePlanService plans, CarePlanClient carePlanClient, PhotoCompositeService composites,
      PhotoCompositeClient compositeClient, RecommendationExplanationService explanationService) {
    this(plans, carePlanClient, composites, compositeClient, explanationService, newPool());
  }

  AdoptionAiDispatcher(CarePlanService plans, CarePlanClient carePlanClient, PhotoCompositeService composites,
      PhotoCompositeClient compositeClient, RecommendationExplanationService explanationService,
      ExecutorService executor) {
    this.plans = plans;
    this.carePlanClient = carePlanClient;
    this.composites = composites;
    this.compositeClient = compositeClient;
    this.explanationService = explanationService;
    this.executor = executor;
  }

  private static ExecutorService newPool() {
    return new ThreadPoolExecutor(THREADS, THREADS, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE),
        runnable -> {
          Thread thread = new Thread(runnable, "adopt-ai");
          thread.setDaemon(true);
          return thread;
        });
  }

  /** 예약된 양육 계획 요청의 비동기 호출. 결과·실패는 CarePlanService에 기록 */
  public void dispatchCarePlan(HttpSession session, CarePlanClient.Request request) {
    execute(() -> {
      try {
        plans.complete(session, carePlanClient.generate(request));
      } catch (IOException e) {
        plans.fail(session, request, failureOf(e));
      } catch (RuntimeException e) {
        plans.fail(session, request, Failure.UNAVAILABLE);
      }
    }, () -> plans.fail(session, request, Failure.UNAVAILABLE));
  }

  /** 점유한 사진 합성 요청의 비동기 호출. 결과 이미지 검증·기록은 PhotoCompositeService 담당 */
  public void dispatchComposite(HttpSession session, PhotoCompositeService.Request request) {
    execute(() -> {
      try {
        PhotoCompositeClient.Result result = compositeClient.compose(request);
        composites.complete(session, request.ticket, result.contentType, result.image);
      } catch (IOException | RuntimeException e) {
        composites.fail(session, request.ticket);
      }
    }, () -> composites.fail(session, request.ticket));
  }

  /**
   * 추천 설명 비동기 생성 시작(상태를 바꾸는 POST 요청 전용).
   * <ul>
   * <li>같은 리비전의 작업이 진행 중이거나 결과가 있으면 새 호출 없음(중복 제출 방지)</li>
   * <li>대기열 초과 시 시작 없이 DB 추천 결과만 표시</li>
   * </ul>
   */
  public void startExplanations(HttpSession session, AdoptionFlow flow, Result result,
      Supplier<AdoptionFlow> currentFlow) {
    synchronized (WebUtils.getSessionMutex(session)) {
      ExplanationSlot slot = slot(session);
      if (slot != null && slot.revision.equals(flow.getRevision()) && !slot.expired()) {
        return;
      }
      ExplanationSlot created = new ExplanationSlot(flow.getRevision());
      try {
        created.future = executor.submit((Callable<Map<String, Explanation>>) () -> {
          Map<String, Explanation> explained;
          try {
            explained = explanationService.explain(flow, result, currentFlow);
          } catch (RuntimeException e) {
            explained = Collections.emptyMap();
          }
          created.complete(explained);
          return explained;
        });
      } catch (RejectedExecutionException e) {
        return;
      }
      session.setAttribute(EXPLANATION_ATTRIBUTE, created);
    }
  }

  /**
   * 추천 화면(GET)용 설명 조회. 새 작업을 시작하지 않으며, 진행 중이면 {@link #EXPLAIN_WAIT_MILLIS}까지만 대기. 지연·미요청 시 빈 맵 반환
   */
  public Map<String, Explanation> awaitExplanations(HttpSession session, UUID revision) {
    ExplanationSlot slot = currentSlot(session, revision);
    if (slot == null) {
      return Collections.emptyMap();
    }
    Future<Map<String, Explanation>> future = slot.future;
    if (future == null) {
      return slot.explanations();
    }
    try {
      return future.get(EXPLAIN_WAIT_MILLIS, TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Collections.emptyMap();
    } catch (ExecutionException | TimeoutException e) {
      return slot.explanations();
    }
  }

  /**
   * 추천 설명의 현재 상태 조회(새 작업 시작 없음).
   * <ul>
   * <li>NONE: 요청 없음 또는 다른 리비전</li>
   * <li>RUNNING: 생성 중</li>
   * <li>DONE: 설명 있음</li>
   * <li>EMPTY: 종료됐으나 설명 없음, DB 추천 결과만 표시</li>
   * </ul>
   */
  public String explanationState(HttpSession session, UUID revision) {
    ExplanationSlot slot = currentSlot(session, revision);
    if (slot == null) {
      return "NONE";
    }
    if (!slot.done()) {
      return "RUNNING";
    }
    return slot.explanations().isEmpty() ? "EMPTY" : "DONE";
  }

  /** 끝난 추천 설명의 조회 전용 메서드. 없거나 생성 중이면 빈 맵 */
  public Map<String, Explanation> finishedExplanations(HttpSession session, UUID revision) {
    ExplanationSlot slot = currentSlot(session, revision);
    return slot == null ? Collections.emptyMap() : slot.explanations();
  }

  private ExplanationSlot currentSlot(HttpSession session, UUID revision) {
    synchronized (WebUtils.getSessionMutex(session)) {
      ExplanationSlot slot = slot(session);
      return slot != null && slot.revision.equals(revision) ? slot : null;
    }
  }

  private static ExplanationSlot slot(HttpSession session) {
    try {
      Object value = session.getAttribute(EXPLANATION_ATTRIBUTE);
      return value instanceof ExplanationSlot ? (ExplanationSlot) value : null;
    } catch (IllegalStateException e) {
      return null;
    }
  }

  private void execute(Runnable task, Runnable onRejected) {
    try {
      executor.execute(task);
    } catch (RejectedExecutionException e) {
      onRejected.run();
    }
  }

  /** 실패 원인 구분: 시간 초과는 TIMEOUT, 응답 형식 오류는 INVALID_RESPONSE, 그 밖의 전송 실패는 UNAVAILABLE */
  static Failure failureOf(IOException e) {
    if (e instanceof SocketTimeoutException) {
      return Failure.TIMEOUT;
    }
    return e instanceof AiContractException ? Failure.INVALID_RESPONSE : Failure.UNAVAILABLE;
  }

  @Override
  public void destroy() {
    executor.shutdownNow();
  }

  /** 세션 보관용 추천 설명 결과. 직렬화 제외(transient) 값이므로 세션 복원 뒤 재생성 */
  static final class ExplanationSlot implements Serializable {

    private static final long serialVersionUID = 1L;

    final UUID revision;
    transient volatile Future<Map<String, Explanation>> future;
    private transient volatile Map<String, Explanation> explanations;
    private transient volatile long completedAt;

    ExplanationSlot(UUID revision) {
      this.revision = revision;
    }

    void complete(Map<String, Explanation> value) {
      this.explanations = value;
      this.completedAt = System.currentTimeMillis();
    }

    boolean done() {
      return completedAt > 0;
    }

    Map<String, Explanation> explanations() {
      Map<String, Explanation> value = explanations;
      return value == null ? Collections.emptyMap() : value;
    }

    /** 재생성 조건: 복원되어 결과가 없거나, 빈 결과로 끝난 뒤 일정 시간 경과 */
    boolean expired() {
      if (future == null && explanations == null) {
        return true;
      }
      Map<String, Explanation> value = explanations;
      return value != null && value.isEmpty() && System.currentTimeMillis() - completedAt > EMPTY_RETRY_MILLIS;
    }
  }
}
