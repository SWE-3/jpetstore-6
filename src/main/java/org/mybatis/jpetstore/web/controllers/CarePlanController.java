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

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.CarePlanClient;
import org.mybatis.jpetstore.service.CarePlanService;
import org.mybatis.jpetstore.service.CarePlanService.Status;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
public class CarePlanController {

  private final CarePlanService plans;
  /** 양육 계획 생성을 비동기로 실행하는 디스패처. null이면 생성을 시작하지 않고 상태만 보여 준다(기존 테스트 호환). */
  private final AdoptionAiDispatcher dispatcher;

  public CarePlanController(CarePlanService plans) {
    this(plans, null);
  }

  @Autowired
  public CarePlanController(CarePlanService plans, AdoptionAiDispatcher dispatcher) {
    this.plans = plans;
    this.dispatcher = dispatcher;
  }

  /**
   * 양육 계획 생성 시작 및 재시도(POST, CSRF·리비전 검증).
   * <ul>
   * <li>시도가 없으면 예약, 폼이 지정한 현재 실패 시도만 새 요청 ID로 재시도 예약</li>
   * <li>승인 근거가 없거나 진행 중·성공 상태이면 새 호출 없음</li>
   * <li>실제 호출은 세션 잠금 밖의 스레드에서 실행, 결과는 GET 화면에서 확인</li>
   * </ul>
   */
  @PostMapping("/adopt/care-plan/generate")
  public String generate(HttpServletRequest request, RedirectAttributes redirect) {
    HttpSession session = request.getSession(false);
    if (session == null) {
      return "redirect:/adopt/conditions";
    }
    CarePlanClient.Request reserved = null;
    synchronized (WebUtils.getSessionMutex(session)) {
      AdoptionFlow flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
      if (flow == null) {
        return "redirect:/adopt/conditions";
      }
      Object token = session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE);
      boolean authorized = token != null && token.equals(request.getParameter("csrfToken"))
          && flow.getRevision().toString().equals(request.getParameter("revision"));
      String animalId = flow.getSelectedAnimalId();
      if (!authorized || dispatcher == null || !plans.hasApprovedSources(animalId)
          || !plans.canEnter(session, flow.getRevision(), animalId)) {
        redirect.addFlashAttribute("adoptNotice", "양육 계획을 시작할 수 없습니다. 선택한 동물과 승인 자료를 확인해 주세요.");
        return "redirect:/adopt/care-plan";
      }
      Status status = plans.find(session, flow.getRevision(), animalId).orElse(null);
      if (status == null) {
        reserved = plans.start(session, flow.getRevision(), animalId).orElse(null);
      } else if (status.state == CarePlanService.State.FAILED
          && status.requestId.toString().equals(request.getParameter("failedRequestId"))) {
        reserved = plans.retry(session, status.requestId).orElse(null);
      }
    }
    if (reserved != null) {
      dispatcher.dispatchCarePlan(session, reserved);
    }
    return "redirect:/adopt/care-plan";
  }

  @GetMapping("/adopt/care-plan")
  public String show(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) {
    response.setHeader("Cache-Control", "no-store");
    HttpSession session = request.getSession(false);
    if (session == null) {
      return "redirect:/adopt/conditions";
    }
    synchronized (WebUtils.getSessionMutex(session)) {
      AdoptionFlow flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
      if (flow == null) {
        return "redirect:/adopt/conditions";
      }
      String animalId = flow.getSelectedAnimalId();
      Candidate animal = plans.eligibleAnimal(session, flow.getRevision(), animalId).orElse(null);
      if (animal == null) {
        redirect.addFlashAttribute("adoptNotice", "생활 조건과 선택한 동물을 다시 확인해 주세요.");
        return "redirect:/adopt/recommendations";
      }
      model.addAttribute("adoptPage", true);
      model.addAttribute("animal", animal);
      Status status = plans.find(session, flow.getRevision(), animalId).orElse(null);
      model.addAttribute("csrfToken", session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE));
      model.addAttribute("revision", flow.getRevision());
      model.addAttribute("canGenerate", dispatcher != null && plans.hasApprovedSources(animalId));
      if (status == null || status.failure == CarePlanService.Failure.UNAVAILABLE) {
        model.addAttribute("hasApprovedSources", plans.hasApprovedSources(animalId));
      }
      if (status != null) {
        model.addAttribute("carePlanState", status.state.name());
        if (status.state == CarePlanService.State.FAILED) {
          model.addAttribute("failedRequestId", status.requestId);
        }
        if (status.failure != null) {
          model.addAttribute("carePlanFailure", status.failure.name());
        }
        if (status.state == CarePlanService.State.SUCCEEDED) {
          model.addAttribute("planId", status.requestId);
          if (flow.getCompositeJob() != null
              && flow.getCompositeJob().getState() == PhotoCompositeJob.State.SUCCEEDED) {
            model.addAttribute("imageId", flow.getCompositeJob().getTicket().jobId);
          }
          model.addAttribute("preparation", status.plan.preparation);
          model.addAttribute("days", status.plan.days);
          model.addAttribute("professionalChecks", status.plan.professionalChecks);
          model.addAttribute("sourceVersions", status.plan.sourceVersions);
        }
      }
      return "adopt/CarePlan";
    }
  }
}
