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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.mybatis.jpetstore.domain.LivingConditions;

/** Java-side adapter contract. Its wire format is left to the agreed FastAPI adapter. */
public interface CarePlanClient {

  Response generate(Request request) throws IOException;

  final class Request {
    public final UUID requestId;
    public final UUID flowRevision;
    public final String productId;
    public final Integer careMinutes;
    public final BigDecimal widthCm;
    public final BigDecimal depthCm;
    public final Boolean canWalk;
    public final Boolean hasPets;
    public final Boolean hasAllergy;
    public final Boolean hasYoungChild;
    public final Boolean needsQuiet;
    public final String additionalConditions;
    public final Map<String, String> approvedSourceVersions;

    Request(UUID requestId, UUID flowRevision, String productId, LivingConditions conditions,
        Map<String, String> approvedSourceVersions) {
      this.requestId = requestId;
      this.flowRevision = flowRevision;
      this.productId = productId;
      this.careMinutes = conditions.getCareMinutes();
      this.widthCm = conditions.getWidthCm();
      this.depthCm = conditions.getDepthCm();
      this.canWalk = conditions.getCanWalk();
      this.hasPets = conditions.getHasPets();
      this.hasAllergy = conditions.getHasAllergy();
      this.hasYoungChild = conditions.getHasYoungChild();
      this.needsQuiet = conditions.getNeedsQuiet();
      this.additionalConditions = conditions.getAdditionalConditions();
      this.approvedSourceVersions = Collections.unmodifiableMap(new LinkedHashMap<>(approvedSourceVersions));
    }
  }

  final class Response {
    public final UUID requestId;
    public final UUID flowRevision;
    public final String productId;
    public final Plan plan;

    public Response(UUID requestId, UUID flowRevision, String productId, Plan plan) {
      this.requestId = requestId;
      this.flowRevision = flowRevision;
      this.productId = productId;
      this.plan = plan;
    }
  }

  final class Plan {
    public final List<String> preparation;
    public final List<Day> days;
    public final List<String> professionalChecks;
    public final Map<String, String> sourceVersions;

    public Plan(List<String> preparation, List<Day> days, List<String> professionalChecks,
        Map<String, String> sourceVersions) {
      this.preparation = snapshot(preparation);
      this.days = snapshot(days);
      this.professionalChecks = snapshot(professionalChecks);
      this.sourceVersions = sourceVersions == null ? null
          : Collections.unmodifiableMap(new LinkedHashMap<>(sourceVersions));
    }
  }

  final class Day {
    public final int number;
    public final List<String> actions;

    public Day(int number, List<String> actions) {
      this.number = number;
      this.actions = snapshot(actions);
    }

    public int getNumber() {
      return number;
    }

    public List<String> getActions() {
      return actions;
    }
  }

  static <T> List<T> snapshot(List<T> values) {
    return values == null ? null : Collections.unmodifiableList(new ArrayList<>(values));
  }
}
