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
 * 책임: RecommendationExplanationStore(추천 설명 보관·조회) 테스트.
 * - 같은 리비전은 한 번만 생성, 조회는 생성을 시작하지 않음
 * - 상태 NONE·DONE·EMPTY 구분
 */
package org.mybatis.jpetstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.mock.web.MockHttpSession;

class RecommendationExplanationStoreTest {

  private final RecommendationExplanationService explainer = mock(RecommendationExplanationService.class);
  private final MockHttpSession session = new MockHttpSession();

  private RecommendationExplanationStore store(boolean rejecting) {
    return new RecommendationExplanationStore(explainer, new DirectExecutor(rejecting));
  }

  @Test
  void 추천_설명은_같은_리비전이면_한_번만_생성한다() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());
    Result result = mock(Result.class);
    Map<String, Explanation> explained = Collections.singletonMap("PET",
        new Explanation("PET", "reason", Collections.emptyList(), Collections.singletonMap("d", "v1")));
    when(explainer.explain(any(), any(), any())).thenReturn(explained);

    RecommendationExplanationStore store = store(false);
    store.startExplanations(session, flow, result, () -> flow);
    store.startExplanations(session, flow, result, () -> flow);

    assertThat(store.awaitExplanations(session, flow.getRevision())).isEqualTo(explained);
    verify(explainer, times(1)).explain(any(), any(), any());
  }

  @Test
  void 조회는_생성을_시작하지_않고_대기열_거부는_빈_맵이다() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());

    assertThat(store(false).awaitExplanations(session, flow.getRevision())).isEmpty();
    store(true).startExplanations(session, flow, mock(Result.class), () -> flow);
    assertThat(store(true).awaitExplanations(session, flow.getRevision())).isEmpty();
    verify(explainer, times(0)).explain(any(), any(), any());
  }

  @Test
  void 추천_설명_상태는_요청_전_NONE_완료_후_DONE_빈_결과면_EMPTY다() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());
    RecommendationExplanationStore store = store(false);
    assertThat(store.explanationState(session, flow.getRevision())).isEqualTo("NONE");

    Map<String, Explanation> explained = Collections.singletonMap("PET",
        new Explanation("PET", "reason", Collections.emptyList(), Collections.singletonMap("d", "v1")));
    when(explainer.explain(any(), any(), any())).thenReturn(explained);
    store.startExplanations(session, flow, mock(Result.class), () -> flow);
    assertThat(store.explanationState(session, flow.getRevision())).isEqualTo("DONE");
    assertThat(store.finishedExplanations(session, flow.getRevision())).isEqualTo(explained);
    assertThat(store.explanationState(session, UUID.randomUUID())).isEqualTo("NONE");

    MockHttpSession other = new MockHttpSession();
    when(explainer.explain(any(), any(), any())).thenReturn(Collections.emptyMap());
    store.startExplanations(other, flow, mock(Result.class), () -> flow);
    assertThat(store.explanationState(other, flow.getRevision())).isEqualTo("EMPTY");
  }
}
