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
 * 책임: 입양 흐름 컨트롤러가 공통으로 쓰는 세션 조회와 요청 검증.
 * - 세션의 현재 흐름(AdoptionFlow) 조회
 * - CSRF 토큰 조회, 폼의 리비전 일치 여부와 CSRF 일치 여부 확인
 */
package org.mybatis.jpetstore.web.controllers;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;

final class AdoptionSession {

  private AdoptionSession() {
  }

  /** 세션이 없거나 흐름이 없으면 null */
  static AdoptionFlow flow(HttpSession session) {
    return session == null ? null : (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  static String csrfToken(HttpSession session) {
    return session == null ? null : (String) session.getAttribute(LivingConditionsController.CSRF_ATTRIBUTE);
  }

  static boolean matchesRevision(HttpServletRequest request, AdoptionFlow flow) {
    return flow.getRevision().toString().equals(request.getParameter("revision"));
  }

  /** CSRF 토큰과 리비전이 모두 일치하는 요청인지 확인 */
  static boolean isAuthorized(HttpServletRequest request, HttpSession session, AdoptionFlow flow) {
    String token = csrfToken(session);
    return token != null && token.equals(request.getParameter("csrfToken")) && matchesRevision(request, flow);
  }
}
