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
import java.util.UUID;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.SavedResult;
import org.mybatis.jpetstore.service.SavedResultService;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.TransactionException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
@RequestMapping("/adopt/history")
public class SavedResultController {
  private final SavedResultService history;

  public SavedResultController(SavedResultService history) {
    this.history = history;
  }

  @ModelAttribute
  public void privatePage(HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("X-Content-Type-Options", "nosniff");
  }

  @GetMapping
  public String list(HttpServletRequest request, @RequestParam(defaultValue = "1") String page, Model model) {
    HttpSession session = request.getSession(false);
    int number;
    try {
      number = Integer.parseInt(page);
    } catch (NumberFormatException ex) {
      throw new SavedResultService.NotFound();
    }
    if (number < 1) {
      throw new SavedResultService.NotFound();
    }
    List<SavedResult> rows = history.list(session, number);
    model.addAttribute("rows", rows.subList(0, Math.min(20, rows.size())));
    model.addAttribute("more", rows.size() > 20);
    model.addAttribute("pageNumber", number);
    addToken(session, model);
    return "adopt/History";
  }

  @PostMapping
  public String save(HttpServletRequest request, RedirectAttributes redirect) {
    HttpSession session = checked(request);
    long id = history.save(session, request.getParameter("revision"), request.getParameter("planId"),
        request.getParameter("imageId"), "yes".equals(request.getParameter("imageConsent")));
    redirect.addFlashAttribute("historyNotice", "입양 결과를 보관함에 저장했습니다.");
    return "redirect:/adopt/history/" + id;
  }

  @GetMapping("/{key}")
  public String show(HttpServletRequest request, @PathVariable String key, Model model) {
    HttpSession session = request.getSession(false);
    SavedResult result = history.detail(session, id(key));
    model.addAttribute("result", result);
    model.addAttribute("snapshot", history.content(result));
    addToken(session, model);
    return "adopt/HistoryDetail";
  }

  @GetMapping("/{key}/image")
  public void image(HttpServletRequest request, @PathVariable String key, HttpServletResponse response)
      throws java.io.IOException {
    SavedResult row = history.image(request.getSession(false), id(key));
    response.setContentType(row.imageType);
    response.setContentLength(row.imageData.length);
    response.getOutputStream().write(row.imageData);
  }

  @PostMapping("/{key}/delete")
  public String delete(HttpServletRequest request, @PathVariable String key, RedirectAttributes redirect) {
    history.delete(checked(request), id(key));
    redirect.addFlashAttribute("historyNotice", "저장 결과를 삭제했습니다.");
    return "redirect:/adopt/history";
  }

  private static long id(String key) {
    try {
      long value = Long.parseLong(key);
      if (value > 0) {
        return value;
      }
    } catch (NumberFormatException ignored) {
      /* same response for all unknown IDs */ }
    throw new SavedResultService.NotFound();
  }

  private static void addToken(HttpSession session, Model model) {
    synchronized (WebUtils.getSessionMutex(session)) {
      Object token = session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE);
      if (token == null) {
        token = UUID.randomUUID().toString();
        session.setAttribute(LivingConditionsController.CSRF_ATTRIBUTE, token);
      }
      model.addAttribute("csrfToken", token);
    }
  }

  private static HttpSession checked(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session == null || session.getAttribute("accountBean") == null) {
      throw new SavedResultService.SignInRequired();
    }
    String token = request.getParameter("csrfToken");
    if (token == null || !token.equals(session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE))) {
      throw new InvalidToken();
    }
    return session;
  }

  private static class InvalidToken extends RuntimeException {
    private static final long serialVersionUID = 1L;
  }

  @ExceptionHandler(IllegalStateException.class)
  public String invalidatedDuringRequest(IllegalStateException ex, HttpServletRequest request) {
    if (request.getSession(false) == null) {
      return "redirect:/account/";
    }
    throw ex;
  }

  @ExceptionHandler(SavedResultService.SignInRequired.class)
  public String signIn() {
    return "redirect:/account/";
  }

  @ExceptionHandler({ InvalidToken.class, SavedResultService.NotFound.class, SavedResultService.InvalidResult.class,
      DataAccessException.class, TransactionException.class })
  public String failure(Exception ex, HttpServletResponse response, Model model) {
    int status = ex instanceof InvalidToken ? 403
        : (ex instanceof DataAccessException || ex instanceof TransactionException) ? 503
            : ex instanceof SavedResultService.InvalidResult ? 409 : 404;
    response.setStatus(status);
    String message;
    switch (status) {
      case 403:
        message = "요청을 확인할 수 없습니다. 화면을 다시 열어 주세요.";
        break;
      case 503:
        message = "보관함에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.";
        break;
      case 409:
        message = "현재 결과를 저장할 수 없습니다. 선택 동물과 양육 계획, 합성 상태를 다시 확인해 주세요.";
        break;
      default:
        message = "저장 결과를 찾을 수 없습니다.";
    }
    model.addAttribute("historyError", message);
    return "adopt/History";
  }
}
