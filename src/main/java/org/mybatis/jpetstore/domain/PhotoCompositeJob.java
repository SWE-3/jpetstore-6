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
package org.mybatis.jpetstore.domain;

import java.util.Objects;
import java.util.UUID;

/** Snapshot of the current internal composition attempt. */
public final class PhotoCompositeJob {

  public enum State {
    READY, RUNNING, SUCCEEDED, FAILED
  }

  private final Ticket ticket;
  private final State state;
  private final AdoptionPhoto result;

  public PhotoCompositeJob(Ticket ticket) {
    this(ticket, State.READY, null);
  }

  private PhotoCompositeJob(Ticket ticket, State state, AdoptionPhoto result) {
    this.ticket = ticket;
    this.state = state;
    this.result = result;
  }

  public Ticket getTicket() {
    return ticket;
  }

  public State getState() {
    return state;
  }

  public AdoptionPhoto getResult() {
    return result;
  }

  public PhotoCompositeJob running() {
    return new PhotoCompositeJob(ticket, State.RUNNING, null);
  }

  public PhotoCompositeJob finished(AdoptionPhoto image) {
    return new PhotoCompositeJob(ticket, image == null ? State.FAILED : State.SUCCEEDED, image);
  }

  /** Java correlation values. Their encoding in an external API is not defined here. */
  public static final class Ticket {
    public final UUID jobId;
    public final UUID requestId;
    public final UUID revision;
    public final String productId;
    public final UUID photoId;

    public Ticket(UUID jobId, UUID requestId, UUID revision, String productId, UUID photoId) {
      this.jobId = Objects.requireNonNull(jobId);
      this.requestId = Objects.requireNonNull(requestId);
      this.revision = Objects.requireNonNull(revision);
      this.productId = Objects.requireNonNull(productId);
      this.photoId = Objects.requireNonNull(photoId);
    }

    public boolean matches(Ticket other) {
      return jobId.equals(other.jobId) && requestId.equals(other.requestId) && revision.equals(other.revision)
          && productId.equals(other.productId) && photoId.equals(other.photoId);
    }
  }
}
