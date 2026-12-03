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

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Candidate and source allow-list validation for the planned explanation adapter. */
public final class RecommendationExplanationGuard {

  private RecommendationExplanationGuard() {
  }

  public static boolean accepts(UUID requestId, UUID flowRevision, UUID responseRequestId, UUID responseFlowRevision,
      Map<String, Set<String>> candidateSources, List<References> explanations) {
    if (!requestId.equals(responseRequestId) || !flowRevision.equals(responseFlowRevision) || explanations == null
        || explanations.size() > candidateSources.size()) {
      return false;
    }
    Set<String> seen = new HashSet<>();
    for (References explanation : explanations) {
      if (explanation == null || explanation.productId == null || !seen.add(explanation.productId)) {
        return false;
      }
      Set<String> allowed = candidateSources.get(explanation.productId);
      if (allowed == null || explanation.sourceIds == null || explanation.sourceIds.isEmpty()
          || !allowed.containsAll(explanation.sourceIds)) {
        return false;
      }
    }
    return true;
  }

  public static final class References {
    private final String productId;
    private final List<String> sourceIds;

    public References(String productId, List<String> sourceIds) {
      this.productId = productId;
      this.sourceIds = sourceIds;
    }
  }
}
