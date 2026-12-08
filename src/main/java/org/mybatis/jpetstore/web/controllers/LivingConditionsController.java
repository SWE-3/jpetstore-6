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

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.Category;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator.InvalidPhotoException;
import org.mybatis.jpetstore.service.LivingConditionsService;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.ResultSnapshot;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.web.bind.annotation.ResponseBody;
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
  private final AdoptionPhotoValidator photoValidator;
  /** 추천 설명을 비동기로 만드는 디스패처. null이면 설명 없이 DB 추천 결과만 보여 준다(기존 테스트 호환). */
  private final AdoptionAiDispatcher dispatcher;

  public LivingConditionsController(LivingConditionsService conditionsService, RecommendationService recommendations,
      AdoptionPhotoValidator photoValidator) {
    this(conditionsService, recommendations, photoValidator, null);
  }

  @Autowired
  public LivingConditionsController(LivingConditionsService conditionsService, RecommendationService recommendations,
      AdoptionPhotoValidator photoValidator, AdoptionAiDispatcher dispatcher) {
    this.conditionsService = conditionsService;
    this.recommendations = recommendations;
    this.photoValidator = photoValidator;
    this.dispatcher = dispatcher;
  }

  @InitBinder("livingConditions")
  void initBinder(WebDataBinder binder) {
    binder.setAllowedFields("space", "width", "depth", "unit", "careMinutes", "careHours", "canWalk", "hasPets",
        "petKinds", "preferredCategoryIds", "preferredAnimalIds", "excludedAnimalIds", "additionalConditions");
    binder.setAutoGrowNestedPaths(false);
  }

  @GetMapping({ "", "/", "/conditions" })
  public String showConditions(HttpSession session, Model model) {
    AdoptionFlow flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
    LivingConditions conditions = flow == null ? new LivingConditions() : flow.getConditions();
    conditions.setWidth(conditions.getWidthCm() == null ? null : conditions.getWidthCm().movePointLeft(2));
    conditions.setDepth(conditions.getDepthCm() == null ? null : conditions.getDepthCm().movePointLeft(2));
    conditions.setUnit("m");
    model.addAttribute("livingConditions", conditions);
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
    if (request.getParameter("careHours") != null && request.getParameter("careMinutes") != null) {
      errors.rejectValue("careHours", "ambiguous", "돌봄 시간은 시간 단위로만 입력해 주세요.");
    }
    conditionsService.validate(livingConditions, errors, options.values());
    AdoptionFlow previous = flow(session);
    AdoptionPhoto photo = previous == null ? null : previous.getPhoto();
    if ("true".equals(request.getParameter("removePhoto"))) {
      photo = null;
    }
    Collection<Part> parts = Collections.emptyList();
    try {
      if (request.getContentType() != null && request.getContentType().startsWith("multipart/")) {
        parts = request.getParts();
        long files = parts.stream().filter(part -> part.getSubmittedFileName() != null && part.getSize() > 0).count();
        Part uploaded = request.getPart("photo");
        if (files > 1 || files == 1 && (uploaded == null || uploaded.getSize() == 0)) {
          throw new InvalidPhotoException("사진을 한 장 선택해 주세요.");
        }
        if (uploaded != null && uploaded.getSize() > 0) {
          photo = photoValidator.validate(uploaded);
        }
      }
    } catch (InvalidPhotoException e) {
      errors.reject("photo", e.getMessage());
    } catch (IOException | ServletException | IllegalStateException | IllegalArgumentException e) {
      errors.reject("photo", "사진 파일과 용량을 확인하고 다시 선택해 주세요.");
    } finally {
      for (Part part : parts) {
        try {
          part.delete();
        } catch (IOException ignored) {
          // The servlet container also cleans up request parts.
        }
      }
    }
    if (errors.hasErrors()) {
      model.addAttribute("photoNotice", "입력 오류를 수정해 주세요. 새로 선택한 사진은 다시 선택해야 합니다.");
      return showForm(session, model, options);
    }
    synchronized (WebUtils.getSessionMutex(session)) {
      if (flow(session) != previous) {
        redirect.addFlashAttribute("adoptNotice", "다른 화면에서 입력이 변경되었습니다. 현재 조건을 확인해 주세요.");
        return CONDITIONS;
      }
      session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE,
          new AdoptionFlow(conditionsService.normalize(livingConditions, options)).withPhoto(photo));
    }
    AdoptionFlow submitted = flow(session);
    if (dispatcher != null && submitted != null) {
      // 상태를 바꾸는 POST에서만 설명 생성 시작. 추천 화면(GET)은 조회 전용
      dispatcher.startExplanations(session, submitted, recommendations.recommend(submitted.getConditions()),
          () -> flow(session));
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
    if (dispatcher != null) {
      // 지연·실패 시 빈 맵이 되어 DB 추천 결과만 표시
      model.addAttribute("recommendationExplanations", dispatcher.awaitExplanations(session, flow.getRevision()));
      model.addAttribute("explanationState", dispatcher.explanationState(session, flow.getRevision()));
    }
    model.addAttribute("selectedAnimalId",
        result.contains(flow.getSelectedAnimalId()) ? flow.getSelectedAnimalId() : null);
    model.addAttribute("flowRevision", flow.getRevision());
    model.addAttribute("csrfToken", session.getAttribute(CSRF_ATTRIBUTE));
    model.addAttribute("adoptPage", true);
    return "adopt/Recommendations";
  }

  /**
   * 추천 설명의 진행 상태 조회(화면의 주기적 확인용).
   * <ul>
   * <li>새 작업을 시작하지 않으며 세션의 현재 흐름 리비전과 일치할 때만 응답</li>
   * <li>응답 형식: state(NONE, RUNNING, DONE, EMPTY)와 explanations(상품ID별 reason, cautions, sourceVersions)</li>
   * </ul>
   */
  @GetMapping(value = "/recommendations/explanations", produces = "application/json;charset=UTF-8")
  @ResponseBody
  public Map<String, Object> explanationStatus(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = flow(session);
    Map<String, Object> body = new LinkedHashMap<>();
    if (flow == null || dispatcher == null) {
      body.put("state", "NONE");
      body.put("explanations", Collections.emptyMap());
      return body;
    }
    body.put("state", dispatcher.explanationState(session, flow.getRevision()));
    body.put("explanations", dispatcher.finishedExplanations(session, flow.getRevision()));
    return body;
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
    Result candidates = recommendations.recommend(snapshot.getConditions());
    boolean eligible = snapshot.getRevision().toString().equals(revision) && animalId != null
        && candidates.contains(animalId);
    synchronized (WebUtils.getSessionMutex(session)) {
      if (eligible && flow(session) == snapshot) {
        AdoptionFlow selected = snapshot.withSelectedAnimal(animalId);
        ResultSnapshot.Selection previous = (ResultSnapshot.Selection) session
            .getAttribute(ResultSnapshot.Selection.class.getName());
        session.setAttribute(ResultSnapshot.Selection.class.getName(),
            new ResultSnapshot.Selection(selected.getRevision(), candidates,
                dispatcher == null ? Collections.emptyMap()
                    : dispatcher.finishedExplanations(session, snapshot.getRevision()),
                previous != null && previous.revision.equals(snapshot.getRevision()) ? previous : null));
        session.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, selected);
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
    AdoptionFlow current = flow(session);
    model.addAttribute("photo", current == null ? null : current.getPhoto());
    model.addAttribute("acceptedTypes", photoValidator.getAcceptedTypes());
    model.addAttribute("maxBytes", photoValidator.getMaxBytes());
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
