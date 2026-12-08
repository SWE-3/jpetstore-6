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
 * 책임: 입양 흐름의 AI 작업을 요청 스레드 밖에서 실행하고 결과를 Service에 기록하는 디스패처.
 * - 양육 계획(FR-05): FastAPI 호출 후 CarePlanService.complete/fail
 * - 사진 합성(FR-04): FastAPI 호출 후 PhotoCompositeService.complete/fail
 * - 어떤 경우에도 작업이 RUNNING으로 남지 않도록 예외를 실패로 기록
 *
 * 연결 대상: Controller(시작 시점 결정), Service(상태 검증·기록), Client(FastAPI 어댑터)
 */
package org.mybatis.jpetstore.service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.service.CarePlanService.Failure;
import org.springframework.stereotype.Service;

@Service
public class AdoptionAiDispatcher {

  private final CarePlanService plans;
  private final CarePlanClient carePlanClient;
  private final PhotoCompositeService composites;
  private final PhotoCompositeClient compositeClient;
  private final ExecutorService executor;

  public AdoptionAiDispatcher(CarePlanService plans, CarePlanClient carePlanClient, PhotoCompositeService composites,
      PhotoCompositeClient compositeClient, ExecutorService executor) {
    this.plans = plans;
    this.carePlanClient = carePlanClient;
    this.composites = composites;
    this.compositeClient = compositeClient;
    this.executor = executor;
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
}
