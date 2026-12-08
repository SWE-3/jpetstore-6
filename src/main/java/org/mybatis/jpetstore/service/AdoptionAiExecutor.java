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
 * 책임: 입양 흐름의 AI 호출 전용 스레드풀.
 * - 작은 고정 크기(AI 호출은 느리고 비용이 있어 동시 호출 제한), 대기열 초과 시 즉시 거부
 * - AdoptionAiDispatcher와 RecommendationExplanationStore가 공유
 */
package org.mybatis.jpetstore.service;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

@Component
public class AdoptionAiExecutor extends ThreadPoolExecutor implements DisposableBean {

  /** 동시 실행 AI 호출 수와 대기열 크기 */
  private static final int THREADS = 2;
  private static final int QUEUE = 16;

  public AdoptionAiExecutor() {
    super(THREADS, THREADS, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE), runnable -> {
      Thread thread = new Thread(runnable, "adopt-ai");
      thread.setDaemon(true);
      return thread;
    });
  }

  @Override
  public void destroy() {
    shutdownNow();
  }
}
