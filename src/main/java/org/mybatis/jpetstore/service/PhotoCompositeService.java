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

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.domain.PhotoCompositeJob.State;
import org.mybatis.jpetstore.domain.PhotoCompositeJob.Ticket;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator.InvalidPhotoException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.WebUtils;

@Service
public class PhotoCompositeService {

  private final RecommendationService recommendations;
  private final AdoptionPhotoValidator validator;

  public PhotoCompositeService(RecommendationService recommendations, AdoptionPhotoValidator validator) {
    this.recommendations = recommendations;
    this.validator = validator;
  }

  public Optional<PhotoCompositeJob> start(HttpSession session, UUID revision, String productId, UUID photoId) {
    if (productId == null || photoId == null) {
      return Optional.empty();
    }
    return withFlow(session, flow -> {
      AdoptionPhoto photo = flow.getPhoto();
      if (flow.isPhotoSkipped() || photo == null || !flow.matchesSelection(revision, productId)
          || !photo.getId().equals(photoId)) {
        return null;
      }
      PhotoCompositeJob current = flow.getCompositeJob();
      if (current != null) {
        return current;
      }
      return newAttempt(flow);
    });
  }

  public Optional<PhotoCompositeJob> find(HttpSession session, UUID jobId) {
    return withFlow(session, flow -> find(flow, jobId));
  }

  public Optional<PhotoCompositeJob> retry(HttpSession session, UUID failedJobId) {
    return withFlow(session, flow -> {
      PhotoCompositeJob current = find(flow, failedJobId);
      return current != null && current.getState() == State.FAILED ? newAttempt(flow) : null;
    });
  }

  /** 실패 ID가 없거나, 현재 실패한 시도의 ID와 일치하면 true. 오래된 재시도 화면의 입력 구분용 */
  public boolean isCurrentAttempt(AdoptionFlow flow, String failedJobId) {
    if (failedJobId == null || failedJobId.isEmpty()) {
      return true;
    }
    PhotoCompositeJob job = flow.getCompositeJob();
    return job != null && job.getState() == State.FAILED && job.getTicket().jobId.toString().equals(failedJobId);
  }

  /**
   * 버튼 입력 한 번의 처리 결정. 호출해야 할 요청이 있을 때만 점유해 반환.
   * <ul>
   * <li>시도 없음: 새로 시작</li>
   * <li>현재 실패한 시도의 ID가 일치: 재시도</li>
   * <li>그 밖(합성 중, 성공, 오래된 실패 화면): 동작 없음</li>
   * </ul>
   */
  public Optional<Request> startOrRetry(HttpSession session, AdoptionFlow flow, String failedJobId) {
    synchronized (WebUtils.getSessionMutex(session)) {
      if (!isCurrentAttempt(flow, failedJobId)) {
        return Optional.empty();
      }
      PhotoCompositeJob job = flow.getCompositeJob();
      if (job == null) {
        job = start(session, flow.getRevision(), flow.getSelectedAnimalId(), flow.getPhoto().getId()).orElse(null);
      } else if (failedJobId != null && !failedJobId.isEmpty()) {
        job = retry(session, job.getTicket().jobId).orElse(null);
      }
      return job != null && job.getState() == State.READY ? claim(session, job.getTicket().jobId) : Optional.empty();
    }
  }

  /** Claims a reservation once. The caller runs or queues the work outside the session lock. */
  public Optional<Request> claim(HttpSession session, UUID jobId) {
    return withFlow(session, flow -> {
      PhotoCompositeJob current = find(flow, jobId);
      if (current == null || current.getState() != State.READY) {
        return null;
      }
      flow.setCompositeJob(current.running());
      return new Request(current.getTicket(), flow.getPhoto());
    });
  }

  public boolean complete(HttpSession session, Ticket ticket, String contentType, byte[] image) {
    if (!withFlow(session, flow -> running(flow, ticket)).isPresent()) {
      return false;
    }
    AdoptionPhoto result;
    try {
      result = validator.validateComposite(contentType, image);
    } catch (IOException | InvalidPhotoException e) {
      fail(session, ticket);
      return false;
    }
    return finish(session, ticket, result);
  }

  public boolean fail(HttpSession session, Ticket ticket) {
    return finish(session, ticket, null);
  }

  private PhotoCompositeJob newAttempt(AdoptionFlow flow) {
    String productId = flow.getSelectedAnimalId();
    if (!recommendations.recommend(flow.getConditions()).contains(productId)) {
      return null;
    }
    Ticket ticket = new Ticket(UUID.randomUUID(), UUID.randomUUID(), flow.getRevision(), productId,
        flow.getPhoto().getId());
    PhotoCompositeJob job = new PhotoCompositeJob(ticket);
    flow.setCompositeJob(job);
    return job;
  }

  private static boolean finish(HttpSession session, Ticket ticket, AdoptionPhoto result) {
    return withFlow(session, flow -> {
      PhotoCompositeJob current = running(flow, ticket);
      if (current == null) {
        return null;
      }
      PhotoCompositeJob finished = current.finished(result);
      flow.setCompositeJob(finished);
      return finished;
    }).isPresent();
  }

  private static PhotoCompositeJob running(AdoptionFlow flow, Ticket ticket) {
    PhotoCompositeJob current = ticket == null ? null : find(flow, ticket.jobId);
    return current != null && current.getState() == State.RUNNING && current.getTicket().matches(ticket) ? current
        : null;
  }

  private static PhotoCompositeJob find(AdoptionFlow flow, UUID jobId) {
    PhotoCompositeJob current = flow.getCompositeJob();
    return current != null && current.getTicket().jobId.equals(jobId) ? current : null;
  }

  private static <T> Optional<T> withFlow(HttpSession session, Function<AdoptionFlow, T> action) {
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

  public static final class Request {
    public final Ticket ticket;
    public final AdoptionPhoto original;

    private Request(Ticket ticket, AdoptionPhoto original) {
      this.ticket = ticket;
      this.original = original;
    }
  }
}
