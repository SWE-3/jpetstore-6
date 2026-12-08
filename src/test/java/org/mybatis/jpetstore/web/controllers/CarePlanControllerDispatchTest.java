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
 * 책임: CarePlanController의 양육 계획 생성 시작(AI 호출 연결) 테스트.
 * - 승인 근거가 있고 시도가 없으면 예약 후 디스패처가 호출되는지
 * - 승인 근거가 없으면 호출을 시작하지 않는지
 */
package org.mybatis.jpetstore.web.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.CarePlanClient;
import org.mybatis.jpetstore.service.CarePlanService;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

class CarePlanControllerDispatchTest {

  private final CarePlanService plans = mock(CarePlanService.class);
  private final AdoptionAiDispatcher dispatcher = mock(AdoptionAiDispatcher.class);

  private MockHttpServletRequest requestWith(AdoptionFlow flow) {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setSession(session);
    return request;
  }

  private AdoptionFlow eligibleFlow() {
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal("PET");
    when(plans.eligibleAnimal(any(), any(), any())).thenReturn(Optional.of(mock(Candidate.class)));
    return flow;
  }

  @Test
  void 승인_근거가_있고_시도가_없으면_예약_후_디스패처를_호출한다() {
    AdoptionFlow flow = eligibleFlow();
    CarePlanClient.Request reserved = mock(CarePlanClient.Request.class);
    when(plans.hasApprovedSources("PET")).thenReturn(true);
    when(plans.find(any(), any(), any())).thenReturn(Optional.empty());
    when(plans.start(any(), any(), any())).thenReturn(Optional.of(reserved));
    MockHttpServletRequest request = requestWith(flow);

    new CarePlanController(plans, dispatcher).show(request, new MockHttpServletResponse(), new ExtendedModelMap(),
        new RedirectAttributesModelMap());

    verify(dispatcher).dispatchCarePlan(request.getSession(false), reserved);
  }

  @Test
  void 승인_근거가_없으면_호출을_시작하지_않는다() {
    AdoptionFlow flow = eligibleFlow();
    when(plans.hasApprovedSources("PET")).thenReturn(false);
    when(plans.find(any(), any(), any())).thenReturn(Optional.empty());

    new CarePlanController(plans, dispatcher).show(requestWith(flow), new MockHttpServletResponse(),
        new ExtendedModelMap(), new RedirectAttributesModelMap());

    verify(plans, never()).start(any(), any(), any());
    verify(dispatcher, never()).dispatchCarePlan(any(), any());
  }
}
