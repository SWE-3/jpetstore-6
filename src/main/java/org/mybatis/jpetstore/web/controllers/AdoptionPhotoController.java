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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator.InvalidPhotoException;
import org.mybatis.jpetstore.service.PhotoCompositeService;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
@RequestMapping("/adopt/photo")
public class AdoptionPhotoController {

  /** 외부 AI 전송에 동의한 사진 ID를 담는 세션 속성 */
  static final String CONSENT_ATTRIBUTE = AdoptionPhotoController.class.getName() + ".consent";
  private static final String PHOTO = "redirect:/adopt/photo";
  private static final String RECOMMENDATIONS = "redirect:/adopt/recommendations";
  private final RecommendationService recommendations;
  private final AdoptionPhotoValidator validator;
  /** 합성 시작과 비동기 호출을 맡는 서비스. 둘 다 null이면 합성을 시작하지 않는다(기존 테스트 호환). */
  private final PhotoCompositeService composites;
  private final AdoptionAiDispatcher dispatcher;

  public AdoptionPhotoController(RecommendationService recommendations, AdoptionPhotoValidator validator) {
    this(recommendations, validator, null, null);
  }

  @Autowired
  public AdoptionPhotoController(RecommendationService recommendations, AdoptionPhotoValidator validator,
      PhotoCompositeService composites, AdoptionAiDispatcher dispatcher) {
    this.recommendations = recommendations;
    this.validator = validator;
    this.composites = composites;
    this.dispatcher = dispatcher;
  }

  @GetMapping
  public String show(HttpServletRequest request, HttpServletResponse response, Model model, RedirectAttributes redirect)
      throws IOException {
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = currentFlow(session);
    Candidate selected = selectedCandidate(flow);
    if (selected == null) {
      redirect.addFlashAttribute("adoptNotice", "생활 조건과 선택한 동물을 다시 확인해 주세요.");
      return recover(flow);
    }
    response.setHeader("Cache-Control", "no-store");
    model.addAttribute("adoptPage", true);
    model.addAttribute("animalName", selected.getProduct().getName());
    model.addAttribute("photo", flow.getPhoto());
    model.addAttribute("photoSkipped", flow.isPhotoSkipped());
    model.addAttribute("csrfToken", photoFormToken(session, flow));
    model.addAttribute("revision", flow.getRevision());
    model.addAttribute("acceptedTypes", validator.getAcceptedTypes());
    model.addAttribute("maxBytes", validator.getMaxBytes());
    PhotoCompositeJob job;
    synchronized (WebUtils.getSessionMutex(session)) {
      if (currentFlow(session) != flow) {
        return PHOTO;
      }
      job = flow.getCompositeJob();
    }
    model.addAttribute("canCompose",
        composites != null && dispatcher != null && flow.getPhoto() != null && !flow.isPhotoSkipped());
    model.addAttribute("photoConsented",
        flow.getPhoto() != null && flow.getPhoto().getId().equals(session.getAttribute(CONSENT_ATTRIBUTE)));
    if (job != null) {
      model.addAttribute("compositeState", job.getState().name());
      if (job.getState() == PhotoCompositeJob.State.FAILED) {
        model.addAttribute("failedJobId", job.getTicket().jobId);
      }
      if (job.getState() == PhotoCompositeJob.State.SUCCEEDED) {
        AdoptionPhoto result = job.getResult();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(result.getSize());
        result.writeTo(bytes);
        model.addAttribute("compositeImage",
            "data:" + result.getContentType() + ";base64," + Base64.getEncoder().encodeToString(bytes.toByteArray()));
      }
    }
    return "adopt/Photo";
  }

  /**
   * 사진 합성 시작 및 재시도(POST, CSRF·리비전 검증, 외부 전송 동의 필요).
   * <ul>
   * <li>동의는 사진 단위로 세션에 기록하며 사진을 교체·삭제하면 무효</li>
   * <li>동의 파라미터가 없고 기록된 동의도 없으면 호출 없음</li>
   * <li>시도가 없으면 시작, 폼이 지정한 현재 실패 시도만 새 요청 ID로 재시도, 진행 중·성공이면 새 호출 없음</li>
   * <li>실제 호출은 세션 잠금 밖의 스레드에서 실행, 결과는 GET 화면에서 확인</li>
   * </ul>
   */
  @PostMapping("/compose")
  public String compose(HttpServletRequest request, RedirectAttributes redirect) {
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = currentFlow(session);
    if (selectedCandidate(flow) == null || !authorized(request, session, flow, true)) {
      return recover(flow);
    }
    AdoptionPhoto photo = flow.getPhoto();
    if (composites == null || dispatcher == null || photo == null || flow.isPhotoSkipped()) {
      redirect.addFlashAttribute("photoNotice", "합성할 사진이 없거나 합성 기능을 사용할 수 없습니다.");
      return PHOTO;
    }
    PhotoCompositeService.Request reserved = null;
    synchronized (WebUtils.getSessionMutex(session)) {
      if (currentFlow(session) != flow) {
        return PHOTO;
      }
      PhotoCompositeJob job = flow.getCompositeJob();
      String failedJobId = request.getParameter("failedJobId");
      boolean retry = failedJobId != null && !failedJobId.isEmpty();
      if (retry && (job == null || job.getState() != PhotoCompositeJob.State.FAILED
          || !job.getTicket().jobId.toString().equals(failedJobId))) {
        return PHOTO;
      }
      if ("true".equals(request.getParameter("consent"))) {
        session.setAttribute(CONSENT_ATTRIBUTE, photo.getId());
      }
      if (!photo.getId().equals(session.getAttribute(CONSENT_ATTRIBUTE))) {
        redirect.addFlashAttribute("photoNotice", "사진을 외부 AI 서비스로 전송하는 것에 동의해야 합성할 수 있습니다.");
        return PHOTO;
      }
      if (job == null) {
        job = composites.start(session, flow.getRevision(), flow.getSelectedAnimalId(), photo.getId()).orElse(null);
      } else if (retry) {
        job = composites.retry(session, job.getTicket().jobId).orElse(null);
      }
      if (job != null && job.getState() == PhotoCompositeJob.State.READY) {
        reserved = composites.claim(session, job.getTicket().jobId).orElse(null);
      }
    }
    if (reserved != null) {
      dispatcher.dispatchComposite(session, reserved);
    }
    return PHOTO;
  }

  @GetMapping("/original/{id}")
  public void original(@PathVariable("id") String id, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("X-Content-Type-Options", "nosniff");
    AdoptionFlow flow = currentFlow(request.getSession(false));
    AdoptionPhoto photo = flow == null ? null : flow.getPhoto();
    if (photo == null || !photo.getId().toString().equals(id)
        || flow.getSelectedAnimalId() != null && selectedCandidate(flow) == null
        || currentFlow(request.getSession(false)) != flow) {
      response.sendError(HttpServletResponse.SC_NOT_FOUND);
      return;
    }
    response.setContentType(photo.getContentType());
    response.setContentLength(photo.getSize());
    photo.writeTo(response.getOutputStream());
  }

  @PostMapping("/upload")
  public String upload(HttpServletRequest request, RedirectAttributes redirect) {
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = currentFlow(session);
    if (selectedCandidate(flow) == null) {
      return recover(flow);
    }
    Collection<Part> parts = Collections.emptyList();
    try {
      parts = request.getParts();
      if (!authorized(request, session, flow, false)) {
        return RECOMMENDATIONS;
      }
      if (parts.stream().filter(part -> part.getSubmittedFileName() != null).count() != 1) {
        throw new InvalidPhotoException("사진을 한 장 선택해 주세요.");
      }
      AdoptionPhoto photo = validator.validate(request.getPart("photo"));
      if (!update(request, session, flow, flow.withPhoto(photo))) {
        return recover(currentFlow(request.getSession(false)));
      }
      redirect.addFlashAttribute("photoNotice", "사진을 저장했습니다.");
    } catch (InvalidPhotoException e) {
      redirect.addFlashAttribute("photoNotice", e.getMessage());
    } catch (IOException | ServletException | IllegalStateException | IllegalArgumentException e) {
      redirect.addFlashAttribute("photoNotice", "사진을 업로드하지 못했습니다. 파일과 용량을 확인하고 다시 시도해 주세요.");
    } finally {
      for (Part part : parts) {
        try {
          part.delete();
        } catch (IOException ignored) {
          // The servlet container also removes request parts when the request ends.
        }
      }
    }
    return PHOTO;
  }

  @PostMapping("/cancel")
  public String cancel(HttpServletRequest request, RedirectAttributes redirect) {
    return clearPhoto(request, redirect, false);
  }

  @PostMapping("/skip")
  public String skip(HttpServletRequest request, RedirectAttributes redirect) {
    return clearPhoto(request, redirect, true);
  }

  private String clearPhoto(HttpServletRequest request, RedirectAttributes redirect, boolean skip) {
    HttpSession session = request.getSession(false);
    AdoptionFlow flow = currentFlow(session);
    if (selectedCandidate(flow) == null || !authorized(request, session, flow, false)) {
      return recover(flow);
    }
    if (!update(request, session, flow, skip ? flow.skipPhoto() : flow.withPhoto(null))) {
      return recover(currentFlow(request.getSession(false)));
    }
    redirect.addFlashAttribute("photoNotice", skip ? "사진 단계를 건너뛰었습니다." : "저장된 사진을 삭제했습니다.");
    return PHOTO;
  }

  private Candidate selectedCandidate(AdoptionFlow flow) {
    if (flow == null || flow.getSelectedAnimalId() == null) {
      return null;
    }
    return recommendations.recommend(flow.getConditions()).getCandidates().stream()
        .filter(candidate -> flow.getSelectedAnimalId().equals(candidate.getProduct().getProductId())).findFirst()
        .orElse(null);
  }

  private static boolean authorized(HttpServletRequest request, HttpSession session, AdoptionFlow flow,
      boolean requirePhotoToken) {
    String submitted = request.getParameter("csrfToken");
    return submitted != null && (submitted.equals(photoFormToken(session, flow))
        || !requirePhotoToken && submitted.equals(session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE)))
        && flow.getRevision().toString().equals(request.getParameter("revision"));
  }

  // A replacement photo can share the flow revision with the previous photo.
  private static String photoFormToken(HttpSession session, AdoptionFlow flow) {
    String token = (String) session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE);
    return token == null || flow.getPhoto() == null ? token : token + "." + flow.getPhoto().getId();
  }

  private static boolean update(HttpServletRequest request, HttpSession session, AdoptionFlow expected,
      AdoptionFlow next) {
    synchronized (WebUtils.getSessionMutex(session)) {
      HttpSession current = request.getSession(false);
      if (currentFlow(current) != expected) {
        return false;
      }
      current.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, next);
      return true;
    }
  }

  private static AdoptionFlow currentFlow(HttpSession session) {
    return session == null ? null : (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private static String recover(AdoptionFlow flow) {
    return flow == null ? "redirect:/adopt/conditions" : RECOMMENDATIONS;
  }
}
