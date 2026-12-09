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
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;

/** Java-side contract. A FastAPI adapter translates these values after the wire contract is agreed. */
public interface RecommendationExplanationClient {

  Response explain(Request request) throws IOException;

  final class Request {
    public final UUID requestId;
    public final UUID flowRevision;
    public final Integer careMinutes;
    public final BigDecimal widthCm;
    public final BigDecimal depthCm;
    public final Boolean canWalk;
    public final Boolean hasPets;
    public final String additionalConditions;
    public final List<ApprovedCandidate> candidates;

    Request(UUID requestId, UUID flowRevision, LivingConditions conditions, List<ApprovedCandidate> candidates) {
      this.requestId = requestId;
      this.flowRevision = flowRevision;
      this.careMinutes = conditions.getCareMinutes();
      this.widthCm = conditions.getWidthCm();
      this.depthCm = conditions.getDepthCm();
      this.canWalk = conditions.getCanWalk();
      this.hasPets = conditions.getHasPets();
      this.additionalConditions = conditions.getAdditionalConditions();
      this.candidates = candidates;
    }
  }

  final class ApprovedCandidate {
    public final String productId;
    public final List<String> matchedConditions;
    public final String evidence;
    public final String sourceId;
    public final String sourceVersion;

    ApprovedCandidate(Candidate candidate) {
      this.productId = candidate.getProduct().getProductId();
      this.matchedConditions = candidate.getMatchedConditions();
      this.evidence = candidate.getEvidence();
      this.sourceId = candidate.getSourceId();
      this.sourceVersion = candidate.getSourceVersion();
    }
  }

  final class Response {
    public final UUID requestId;
    public final UUID flowRevision;
    public final List<Explanation> explanations;

    public Response(UUID requestId, UUID flowRevision, List<Explanation> explanations) {
      this.requestId = requestId;
      this.flowRevision = flowRevision;
      this.explanations = explanations;
    }
  }

  final class Explanation {
    public final String productId;
    public final String reason;
    public final List<String> cautions;
    public final Map<String, String> sourceVersions;

    public Explanation(String productId, String reason, List<String> cautions, Map<String, String> sourceVersions) {
      this.productId = productId;
      this.reason = reason;
      this.cautions = cautions;
      this.sourceVersions = sourceVersions;
    }

    public String getReason() {
      return reason;
    }

    public List<String> getCautions() {
      return cautions;
    }

    public Map<String, String> getSourceVersions() {
      return sourceVersions;
    }
  }
}
