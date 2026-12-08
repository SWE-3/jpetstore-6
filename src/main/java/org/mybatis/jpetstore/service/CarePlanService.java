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
package org.mybatis.jpetstore.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.CarePlanClient.Day;
import org.mybatis.jpetstore.service.CarePlanClient.Plan;
import org.mybatis.jpetstore.service.CarePlanClient.Request;
import org.mybatis.jpetstore.service.CarePlanClient.Response;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.util.WebUtils;

@Service
public class CarePlanService {

  private static final String SESSION_ATTRIBUTE = CarePlanService.class.getName() + ".attempt";
  private static final int DAYS = 14;

  private final LivingConditionsService conditionsService;
  private final RecommendationService recommendations;
  private final Optional<ApprovedCarePlanSources> sources;

  public CarePlanService(LivingConditionsService conditionsService, RecommendationService recommendations,
      Optional<ApprovedCarePlanSources> sources) {
    this.conditionsService = conditionsService;
    this.recommendations = recommendations;
    this.sources = sources;
  }

  public boolean canEnter(HttpSession session, UUID revision, String productId) {
    return eligibleAnimal(session, revision, productId).isPresent();
  }

  public Optional<Candidate> eligibleAnimal(HttpSession session, UUID revision, String productId) {
    return inSession(session, flow -> eligibleAnimal(flow, revision, productId));
  }

  public boolean hasApprovedSources(String productId) {
    return !approvedSources(productId).isEmpty();
  }

  private Map<String, String> approvedSources(String productId) {
    return sources.map(provider -> provider.findApprovedSourceVersions(productId)).orElse(Collections.emptyMap());
  }

  /** Only the caller receiving a new request may dispatch it outside the session lock. */
  public Optional<Request> start(HttpSession session, UUID revision, String productId) {
    return inSession(session, flow -> {
      if (current(session, flow) != null) {
        return null;
      }
      return reserve(session, flow, revision, productId);
    });
  }

  public Optional<Request> retry(HttpSession session, UUID failedRequestId) {
    return inSession(session, flow -> {
      Attempt attempt = current(session, flow);
      if (attempt == null || attempt.status.state != State.FAILED
          || !attempt.request.requestId.equals(failedRequestId)) {
        return null;
      }
      return reserve(session, flow, attempt.request.flowRevision, attempt.request.productId);
    });
  }

  /**
   * 버튼 입력 한 번의 처리 결정. 호출해야 할 요청이 있을 때만 반환.
   * <ul>
   * <li>만든 적 없고 실패 ID도 없음: 새로 시작</li>
   * <li>현재 실패한 시도의 ID가 일치: 재시도</li>
   * <li>그 밖(생성 중, 성공, 오래된 실패 화면): 동작 없음</li>
   * </ul>
   */
  public Optional<Request> startOrRetry(HttpSession session, UUID revision, String productId, String failedRequestId) {
    synchronized (WebUtils.getSessionMutex(session)) {
      Status status = find(session, revision, productId).orElse(null);
      if (failedRequestId == null || failedRequestId.isEmpty()) {
        return status == null ? start(session, revision, productId) : Optional.empty();
      }
      boolean current = status != null && status.state == State.FAILED
          && status.requestId.toString().equals(failedRequestId);
      return current ? retry(session, status.requestId) : Optional.empty();
    }
  }

  public Optional<Status> find(HttpSession session, UUID revision, String productId) {
    return inSession(session, flow -> {
      Attempt attempt = current(session, flow);
      if (attempt == null || !flow.matchesSelection(revision, productId)) {
        return null;
      }
      if (attempt.status.state == State.SUCCEEDED && !approvedNow(productId, attempt.status.plan.sourceVersions)) {
        store(session, attempt.request, State.FAILED, null, Failure.UNAVAILABLE);
        attempt = current(session, flow);
      }
      return attempt.status;
    });
  }

  public boolean complete(HttpSession session, Response response) {
    if (response == null) {
      return false;
    }
    return inSession(session, flow -> {
      Attempt attempt = current(session, flow);
      if (!matchesRunning(attempt, response.requestId, response.flowRevision, response.productId)) {
        return false;
      }
      Plan checked = validate(response.plan, attempt.request);
      boolean approved = checked != null && approvedNow(response.productId, checked.sourceVersions);
      Failure failure = checked == null ? Failure.INVALID_RESPONSE : approved ? null : Failure.UNAVAILABLE;
      store(session, attempt.request, approved ? State.SUCCEEDED : State.FAILED, approved ? checked : null, failure);
      return approved;
    }).orElse(false);
  }

  public boolean fail(HttpSession session, Request request, Failure failure) {
    if (request == null || failure == null) {
      return false;
    }
    return inSession(session, flow -> {
      Attempt attempt = current(session, flow);
      if (!matchesRunning(attempt, request.requestId, request.flowRevision, request.productId)) {
        return false;
      }
      store(session, attempt.request, State.FAILED, null, failure);
      return true;
    }).orElse(false);
  }

  private boolean approvedNow(String productId, Map<String, String> versions) {
    return approvedSources(productId).entrySet().containsAll(versions.entrySet());
  }

  private Request reserve(HttpSession session, AdoptionFlow flow, UUID revision, String productId) {
    if (eligibleAnimal(flow, revision, productId) == null) {
      return null;
    }
    Map<String, String> approved = approvedSources(productId);
    if (approved.isEmpty()) {
      return null;
    }
    Map<String, String> snapshot = new LinkedHashMap<>(approved);
    if (snapshot.entrySet().stream()
        .anyMatch(entry -> !StringUtils.hasText(entry.getKey()) || !StringUtils.hasText(entry.getValue()))) {
      return null;
    }
    Request request = new Request(UUID.randomUUID(), revision, productId, flow.getConditions(), snapshot);
    store(session, request, State.RUNNING, null, null);
    return request;
  }

  private Candidate eligibleAnimal(AdoptionFlow flow, UUID revision, String productId) {
    if (!flow.matchesSelection(revision, productId)) {
      return null;
    }
    LivingConditions conditions = flow.getConditions();
    BeanPropertyBindingResult errors = new BeanPropertyBindingResult(conditions, "livingConditions");
    conditionsService.validate(conditions, errors, conditionsService.getAnimalOptions().values());
    if (errors.hasErrors()) {
      return null;
    }
    return recommendations.recommend(conditions).getCandidates().stream()
        .filter(candidate -> productId.equals(candidate.getProduct().getProductId())).findFirst().orElse(null);
  }

  private static Plan validate(Plan plan, Request request) {
    if (plan == null || !validText(plan.preparation) || plan.preparation.isEmpty()
        || !validText(plan.professionalChecks) || plan.days == null || plan.days.size() != DAYS
        || plan.sourceVersions == null || plan.sourceVersions.isEmpty()
        || !request.approvedSourceVersions.entrySet().containsAll(plan.sourceVersions.entrySet())) {
      return null;
    }
    boolean[] seen = new boolean[DAYS + 1];
    for (Day day : plan.days) {
      if (day == null || day.number < 1 || day.number > DAYS || seen[day.number] || !validText(day.actions)
          || day.actions.isEmpty()) {
        return null;
      }
      seen[day.number] = true;
    }
    List<Day> ordered = new ArrayList<>(plan.days);
    ordered.sort(Comparator.comparingInt(day -> day.number));
    return new Plan(plan.preparation, ordered, plan.professionalChecks, plan.sourceVersions);
  }

  private static boolean validText(List<String> values) {
    return values != null && values.stream().allMatch(StringUtils::hasText);
  }

  private static boolean matchesRunning(Attempt attempt, UUID requestId, UUID revision, String productId) {
    return attempt != null && attempt.status.state == State.RUNNING && attempt.request.requestId.equals(requestId)
        && attempt.request.flowRevision.equals(revision) && attempt.request.productId.equals(productId);
  }

  private static Attempt current(HttpSession session, AdoptionFlow flow) {
    Attempt attempt = (Attempt) session.getAttribute(SESSION_ATTRIBUTE);
    if (attempt != null && !flow.matchesSelection(attempt.request.flowRevision, attempt.request.productId)) {
      session.removeAttribute(SESSION_ATTRIBUTE);
      return null;
    }
    return attempt;
  }

  private static void store(HttpSession session, Request request, State state, Plan plan, Failure failure) {
    session.setAttribute(SESSION_ATTRIBUTE, new Attempt(request, new Status(request.requestId, state, plan, failure)));
  }

  private static <T> Optional<T> inSession(HttpSession session, Function<AdoptionFlow, T> action) {
    if (session == null) {
      return Optional.empty();
    }
    Object mutex;
    try {
      mutex = WebUtils.getSessionMutex(session);
    } catch (IllegalStateException e) {
      return Optional.empty();
    }
    synchronized (mutex) {
      AdoptionFlow flow;
      try {
        flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
      } catch (IllegalStateException e) {
        return Optional.empty();
      }
      return flow == null ? Optional.empty() : Optional.ofNullable(action.apply(flow));
    }
  }

  public enum State {
    RUNNING, SUCCEEDED, FAILED
  }

  public enum Failure {
    UNAVAILABLE, TIMEOUT, INVALID_RESPONSE
  }

  public static final class Status {
    public final UUID requestId;
    public final State state;
    public final Instant generatedAt;
    public final Plan plan;
    public final Failure failure;

    private Status(UUID requestId, State state, Plan plan, Failure failure) {
      this.requestId = requestId;
      this.state = state;
      this.generatedAt = state == State.SUCCEEDED ? Instant.now() : null;
      this.plan = plan;
      this.failure = failure;
    }
  }

  private static final class Attempt {
    private final Request request;
    private final Status status;

    private Attempt(Request request, Status status) {
      this.request = request;
      this.status = status;
    }
  }
}
