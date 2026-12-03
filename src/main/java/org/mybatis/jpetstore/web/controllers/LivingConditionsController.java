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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Category;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.LivingConditionsService;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
@RequestMapping("/adopt")
public class LivingConditionsController {

  static final String CSRF_ATTRIBUTE = LivingConditionsController.class.getName() + ".csrf";
  private static final String CONDITIONS = "redirect:/adopt/conditions";
  private static final String FORM = "adopt/Conditions";

  private final LivingConditionsService conditionsService;
  private final RecommendationService recommendations;

  public LivingConditionsController(LivingConditionsService conditionsService, RecommendationService recommendations) {
    this.conditionsService = conditionsService;
    this.recommendations = recommendations;
  }

  @InitBinder("livingConditions")
  void initBinder(WebDataBinder binder) {
    binder.setAllowedFields("space", "width", "depth", "unit", "careMinutes", "canWalk", "hasPets", "petKinds",
        "preferredAnimalIds", "excludedAnimalIds", "additionalConditions");
    binder.setAutoGrowNestedPaths(false);
  }

  @GetMapping({ "", "/", "/conditions" })
  public String showConditions(HttpSession session, Model model) {
    AdoptionFlow flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
    model.addAttribute("livingConditions", flow == null ? new LivingConditions() : flow.getConditions());
    return showForm(session, model, conditionsService.getAnimalOptions());
  }

  @PostMapping("/conditions")
  public String saveConditions(@ModelAttribute LivingConditions livingConditions, BindingResult errors,
      @RequestParam(value = "csrfToken", required = false) String csrfToken, HttpServletRequest request, Model model,
      RedirectAttributes redirect) {
    HttpSession session = request.getSession(false);
    String expected = session == null ? null : (String) session.getAttribute(CSRF_ATTRIBUTE);
    if (expected == null || !expected.equals(csrfToken)) {
      return restart(redirect);
    }

    Map<Category, List<Product>> options = conditionsService.getAnimalOptions();
    conditionsService.validate(livingConditions, errors, options.values());
    if (errors.hasErrors()) {
      return showForm(session, model, options);
    }
    synchronized (WebUtils.getSessionMutex(session)) {
      session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE,
          new AdoptionFlow(conditionsService.normalize(livingConditions)));
    }
    return "redirect:/adopt/recommendations";
  }

  @GetMapping("/recommendations")
  public String showRecommendations(HttpServletRequest request, Model model, RedirectAttributes redirect) {
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = flow(session);
    if (flow == null) {
      return restart(redirect);
    }
    Result result = recommendations.recommend(flow.getConditions());
    model.addAttribute("recommendations", result);
    model.addAttribute("selectedAnimalId",
        result.contains(flow.getSelectedAnimalId()) ? flow.getSelectedAnimalId() : null);
    model.addAttribute("flowRevision", flow.getRevision());
    model.addAttribute("csrfToken", session.getAttribute(CSRF_ATTRIBUTE));
    model.addAttribute("adoptPage", true);
    return "adopt/Recommendations";
  }

  @PostMapping("/recommendations/select")
  public String selectAnimal(@RequestParam(value = "animalId", required = false) String animalId,
      @RequestParam(value = "revision", required = false) String revision,
      @RequestParam(value = "csrfToken", required = false) String csrfToken, HttpServletRequest request,
      RedirectAttributes redirect) {
    HttpSession session = request.getSession(false);
    AdoptionFlow snapshot = flow(session);
    if (snapshot == null || csrfToken == null || !csrfToken.equals(session.getAttribute(CSRF_ATTRIBUTE))) {
      return restart(redirect);
    }
    boolean eligible = snapshot.getRevision().toString().equals(revision) && animalId != null
        && recommendations.recommend(snapshot.getConditions()).contains(animalId);
    synchronized (WebUtils.getSessionMutex(session)) {
      if (eligible && flow(session) == snapshot) {
        session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, snapshot.withSelectedAnimal(animalId));
      } else {
        redirect.addFlashAttribute("adoptNotice", "현재 추천 목록을 확인한 후 다시 선택해 주세요.");
      }
    }
    return "redirect:/adopt/recommendations";
  }

  private static AdoptionFlow flow(HttpSession session) {
    return session == null ? null : (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private String showForm(HttpSession session, Model model, Map<Category, List<Product>> options) {
    String token;
    synchronized (WebUtils.getSessionMutex(session)) {
      token = (String) session.getAttribute(CSRF_ATTRIBUTE);
      if (token == null) {
        token = UUID.randomUUID().toString();
        session.setAttribute(CSRF_ATTRIBUTE, token);
      }
    }
    model.addAttribute("csrfToken", token);
    model.addAttribute("animalOptions", options);
    model.addAttribute("adoptPage", true);
    model.addAttribute("spaceLimit", LivingConditionsService.SPACE_LIMIT);
    model.addAttribute("petKindsLimit", LivingConditionsService.PET_KINDS_LIMIT);
    model.addAttribute("notesLimit", LivingConditionsService.NOTES_LIMIT);
    return FORM;
  }

  private String restart(RedirectAttributes redirect) {
    redirect.addFlashAttribute("adoptNotice", "입력 화면을 다시 열었습니다. 생활 조건을 확인하고 제출해 주세요.");
    return CONDITIONS;
  }
}
