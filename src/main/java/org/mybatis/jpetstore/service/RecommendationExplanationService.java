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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.ApprovedCandidate;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Request;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Response;
import org.mybatis.jpetstore.service.RecommendationExplanationGuard.References;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class RecommendationExplanationService {

  private final Optional<RecommendationExplanationClient> client;

  public RecommendationExplanationService(Optional<RecommendationExplanationClient> client) {
    this.client = client;
  }

  /**
   * Returns optional display text for a DB result computed from the supplied flow. The caller supplies the current
   * session flow and must recheck it before publishing delayed results.
   */
  public Map<String, Explanation> explain(AdoptionFlow flow, Result result, Supplier<AdoptionFlow> currentFlow) {
    if (!client.isPresent() || !sameRevision(flow, currentFlow.get())) {
      return Collections.emptyMap();
    }
    List<ApprovedCandidate> candidates = result.getCandidates().stream()
        .filter(c -> StringUtils.hasText(c.getSourceId()) && StringUtils.hasText(c.getSourceVersion()))
        .map(ApprovedCandidate::new).collect(Collectors.toList());
    if (candidates.isEmpty()) {
      return Collections.emptyMap();
    }
    Request request = new Request(UUID.randomUUID(), flow.getRevision(), flow.getConditions(),
        Collections.unmodifiableList(candidates));
    try {
      Response response = client.get().explain(request);
      return sameRevision(flow, currentFlow.get()) ? validate(request, response) : Collections.emptyMap();
    } catch (IOException e) {
      return Collections.emptyMap();
    }
  }

  private static boolean sameRevision(AdoptionFlow expected, AdoptionFlow current) {
    return current != null && expected.getRevision().equals(current.getRevision());
  }

  private static Map<String, Explanation> validate(Request request, Response response) {
    if (response == null || response.explanations == null || response.explanations.size() > request.candidates.size()) {
      return Collections.emptyMap();
    }
    Map<String, Set<String>> allowed = new HashMap<>();
    Map<String, Map<String, String>> versions = new HashMap<>();
    for (ApprovedCandidate candidate : request.candidates) {
      allowed.put(candidate.productId, Collections.singleton(candidate.sourceId));
      versions.put(candidate.productId, Collections.singletonMap(candidate.sourceId, candidate.sourceVersion));
    }
    List<References> references = new ArrayList<>();
    Map<String, Explanation> accepted = new LinkedHashMap<>();
    for (Explanation explanation : response.explanations) {
      if (explanation == null || !StringUtils.hasText(explanation.reason) || explanation.cautions == null
          || explanation.cautions.stream().anyMatch(caution -> !StringUtils.hasText(caution))
          || explanation.sourceVersions == null) {
        return Collections.emptyMap();
      }
      Map<String, String> sources = new LinkedHashMap<>(explanation.sourceVersions);
      if (!versions.getOrDefault(explanation.productId, Collections.emptyMap()).entrySet()
          .containsAll(sources.entrySet())) {
        return Collections.emptyMap();
      }
      references.add(new References(explanation.productId, new ArrayList<>(sources.keySet())));
      accepted.put(explanation.productId, new Explanation(explanation.productId, explanation.reason,
          Collections.unmodifiableList(new ArrayList<>(explanation.cautions)), Collections.unmodifiableMap(sources)));
    }
    return RecommendationExplanationGuard.accepts(request.requestId, request.flowRevision, response.requestId,
        response.flowRevision, allowed, references) ? Collections.unmodifiableMap(accepted) : Collections.emptyMap();
  }
}
