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

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationService.Candidate;
import org.mybatis.jpetstore.service.RecommendationService.Result;

/** Version 1 is a value snapshot. No session, original photo or checkout data is serialized. */
public final class ResultSnapshot {
  public final int version = 1;
  public LivingConditions conditions;
  public List<Animal> recommendations;
  public String selectedAnimalId;
  public String generatedAt;
  public CarePlanClient.Plan plan;
  public final List<SupplyRef> supplies = new ArrayList<>();

  public static final class SupplyRef {
    public String id, name, specification, sourceId, sourceVersion, itemId, productId;

    SupplyRef(ApprovedSupplies.Supply supply) {
      id = supply.id;
      name = supply.name;
      specification = supply.specification;
      sourceId = supply.sourceId;
      sourceVersion = supply.sourceVersion;
      if (supply.mapping != null) {
        itemId = supply.mapping.itemId;
        productId = supply.mapping.productId;
      }
    }
  }

  public static final class Selection implements Serializable {
    private static final long serialVersionUID = 1L;
    public final UUID revision;
    public final List<Animal> animals = new ArrayList<>();

    public Selection(UUID revision, Result result, Map<String, Explanation> explanations, Selection previous) {
      this.revision = revision;
      Map<String, Animal> prior = new java.util.HashMap<>();
      if (previous != null) {
        previous.animals.forEach(animal -> prior.put(animal.id, animal));
      }
      for (Candidate candidate : result.getCandidates()) {
        String id = candidate.getProduct().getProductId();
        Explanation explanation = explanations.get(id);
        Animal saved = prior.get(id);
        if (explanation == null && saved != null && saved.reason != null
            && saved.matchedConditions.equals(candidate.getMatchedConditions())
            && java.util.Objects.equals(saved.sourceId, candidate.getSourceId())
            && java.util.Objects.equals(saved.sourceVersion, candidate.getSourceVersion())) {
          explanation = new Explanation(id, saved.reason, saved.cautions, saved.explanationSources);
        }
        if (explanation != null && !java.util.Objects.equals(candidate.getSourceVersion(),
            explanation.sourceVersions.get(candidate.getSourceId()))) {
          explanation = null;
        }
        animals.add(new Animal(candidate, explanation));
      }
    }
  }

  public static final class Animal implements Serializable {
    private static final long serialVersionUID = 1L;
    public final String id, name, evidence, caution, sourceId, sourceVersion, reason;
    public final boolean preferred;
    public final List<String> matchedConditions, cautions;
    public final Map<String, String> explanationSources;

    Animal(Candidate candidate, Explanation explanation) {
      id = candidate.getProduct().getProductId();
      name = candidate.getProduct().getName();
      preferred = candidate.isPreferred();
      matchedConditions = candidate.getMatchedConditions();
      evidence = candidate.getEvidence();
      caution = candidate.getCaution();
      sourceId = candidate.getSourceId();
      sourceVersion = candidate.getSourceVersion();
      reason = explanation == null ? null : explanation.reason;
      cautions = explanation == null ? Collections.emptyList() : explanation.cautions;
      explanationSources = explanation == null ? Collections.emptyMap() : explanation.sourceVersions;
    }
  }
}
