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

  private final UUID revision;
  private final LivingConditions conditions;
  private final String selectedAnimalId;
  private final transient AdoptionPhoto photo;
  private final boolean photoSkipped;
  private transient PhotoCompositeJob compositeJob;

  public AdoptionFlow(LivingConditions conditions) {
    this(conditions, null);
  }

  private AdoptionFlow(LivingConditions conditions, String selectedAnimalId) {
    this(conditions, selectedAnimalId, UUID.randomUUID(), null, false);
  }

  private AdoptionFlow(LivingConditions conditions, String selectedAnimalId, UUID revision, AdoptionPhoto photo,
      boolean photoSkipped) {
    this.conditions = new LivingConditions(conditions);
    this.revision = revision;
    this.photo = photo;
    this.photoSkipped = photoSkipped;
    this.selectedAnimalId = selectedAnimalId;
  }

  public String getSelectedAnimalId() {
    return selectedAnimalId;
  }

  public AdoptionFlow withSelectedAnimal(String animalId) {
    return Objects.equals(selectedAnimalId, animalId) ? this
        : new AdoptionFlow(conditions, animalId, UUID.randomUUID(), selectedAnimalId == null ? photo : null, false);
  }

  public boolean matchesSelection(UUID expectedRevision, String animalId) {
    return selectedAnimalId != null && revision.equals(expectedRevision) && selectedAnimalId.equals(animalId);
  }

  public AdoptionPhoto getPhoto() {
    return photo;
  }

  public boolean isPhotoSkipped() {
    return photoSkipped;
  }

  public AdoptionFlow withPhoto(AdoptionPhoto original) {
    return new AdoptionFlow(conditions, selectedAnimalId, revision, original, false);
  }

  public AdoptionFlow skipPhoto() {
    return new AdoptionFlow(conditions, selectedAnimalId, revision, null, true);
  }

  // The composite service accesses this slot under the same session mutex as flow replacement.
  public PhotoCompositeJob getCompositeJob() {
    return compositeJob;
  }

  public void setCompositeJob(PhotoCompositeJob job) {
    compositeJob = job;
  }

  public UUID getRevision() {
    return revision;
  }

  public LivingConditions getConditions() {
    return new LivingConditions(conditions);
  }
}
