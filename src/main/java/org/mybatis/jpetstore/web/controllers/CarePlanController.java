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
import org.mybatis.jpetstore.service.CarePlanService;
import org.mybatis.jpetstore.service.CarePlanService.Status;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
public class CarePlanController {

  private final CarePlanService plans;

  public CarePlanController(CarePlanService plans) {
    this.plans = plans;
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
      if (status == null || status.failure == CarePlanService.Failure.UNAVAILABLE) {
        model.addAttribute("hasApprovedSources", plans.hasApprovedSources(animalId));
      }
      if (status != null) {
        model.addAttribute("carePlanState", status.state.name());
        if (status.failure != null) {
          model.addAttribute("carePlanFailure", status.failure.name());
        }
        if (status.state == CarePlanService.State.SUCCEEDED) {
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
