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

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Session snapshot of the validated conditions for the recommendation step. */
public final class AdoptionFlow implements Serializable {

  private static final long serialVersionUID = 1L;

  public static final String SESSION_ATTRIBUTE = AdoptionFlow.class.getName();

  private final UUID revision = UUID.randomUUID();
  private final LivingConditions conditions;
  private final String selectedAnimalId;

  public AdoptionFlow(LivingConditions conditions) {
    this(conditions, null);
  }

  private AdoptionFlow(LivingConditions conditions, String selectedAnimalId) {
    this.conditions = new LivingConditions(conditions);
    this.selectedAnimalId = selectedAnimalId;
  }

  public String getSelectedAnimalId() {
    return selectedAnimalId;
  }

  public AdoptionFlow withSelectedAnimal(String animalId) {
    return Objects.equals(selectedAnimalId, animalId) ? this : new AdoptionFlow(conditions, animalId);
  }

  public boolean matchesSelection(UUID expectedRevision, String animalId) {
    return selectedAnimalId != null && revision.equals(expectedRevision) && selectedAnimalId.equals(animalId);
  }

  public UUID getRevision() {
    return revision;
  }

  public LivingConditions getConditions() {
    return new LivingConditions(conditions);
  }
}
