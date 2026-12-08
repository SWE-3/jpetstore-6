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
import org.mybatis.jpetstore.service.AdoptionPhotoValidator;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator.InvalidPhotoException;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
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

  private static final String PHOTO = "redirect:/adopt/photo";
  private static final String RECOMMENDATIONS = "redirect:/adopt/recommendations";
  private final RecommendationService recommendations;
  private final AdoptionPhotoValidator validator;

  public AdoptionPhotoController(RecommendationService recommendations, AdoptionPhotoValidator validator) {
    this.recommendations = recommendations;
    this.validator = validator;
  }

  @GetMapping
  public String show(HttpServletRequest request, HttpServletResponse response, Model model,
      RedirectAttributes redirect) throws IOException {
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
    model.addAttribute("csrfToken", session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE));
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
    if (job != null) {
      model.addAttribute("compositeState", job.getState().name());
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
      if (!authorized(request, session, flow)) {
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
    if (selectedCandidate(flow) == null || !authorized(request, session, flow)) {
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

  private static boolean authorized(HttpServletRequest request, HttpSession session, AdoptionFlow flow) {
    Object token = session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE);
    return token != null && token.equals(request.getParameter("csrfToken"))
        && flow.getRevision().toString().equals(request.getParameter("revision"));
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
