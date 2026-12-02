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
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Form data for the adoption living conditions step. */
public class LivingConditions implements Serializable {

  private static final long serialVersionUID = 1L;

  private String space;
  private BigDecimal width;
  private BigDecimal depth;
  private String unit = "cm";
  private Integer careMinutes;
  private Boolean canWalk;
  private Boolean hasPets;
  private String petKinds;
  private List<String> preferredAnimalIds = new ArrayList<>();
  private List<String> excludedAnimalIds = new ArrayList<>();
  private String additionalConditions;

  public LivingConditions() {
  }

  public LivingConditions(LivingConditions source) {
    space = source.space;
    width = source.width;
    depth = source.depth;
    unit = source.unit;
    careMinutes = source.careMinutes;
    canWalk = source.canWalk;
    hasPets = source.hasPets;
    petKinds = source.petKinds;
    preferredAnimalIds = new ArrayList<>(source.preferredAnimalIds);
    excludedAnimalIds = new ArrayList<>(source.excludedAnimalIds);
    additionalConditions = source.additionalConditions;
  }

  public String getSpace() {
    return space;
  }

  public void setSpace(String space) {
    this.space = space;
  }

  public BigDecimal getWidth() {
    return width;
  }

  public void setWidth(BigDecimal width) {
    this.width = width;
  }

  public BigDecimal getDepth() {
    return depth;
  }

  public void setDepth(BigDecimal depth) {
    this.depth = depth;
  }

  public String getUnit() {
    return unit;
  }

  public void setUnit(String unit) {
    this.unit = unit;
  }

  public Integer getCareMinutes() {
    return careMinutes;
  }

  public void setCareMinutes(Integer careMinutes) {
    this.careMinutes = careMinutes;
  }

  public Boolean getCanWalk() {
    return canWalk;
  }

  public void setCanWalk(Boolean canWalk) {
    this.canWalk = canWalk;
  }

  public Boolean getHasPets() {
    return hasPets;
  }

  public void setHasPets(Boolean hasPets) {
    this.hasPets = hasPets;
  }

  public String getPetKinds() {
    return petKinds;
  }

  public void setPetKinds(String petKinds) {
    this.petKinds = petKinds;
  }

  public List<String> getPreferredAnimalIds() {
    return preferredAnimalIds;
  }

  public void setPreferredAnimalIds(List<String> preferredAnimalIds) {
    this.preferredAnimalIds = preferredAnimalIds;
  }

  public List<String> getExcludedAnimalIds() {
    return excludedAnimalIds;
  }

  public void setExcludedAnimalIds(List<String> excludedAnimalIds) {
    this.excludedAnimalIds = excludedAnimalIds;
  }

  public String getAdditionalConditions() {
    return additionalConditions;
  }

  public void setAdditionalConditions(String additionalConditions) {
    this.additionalConditions = additionalConditions;
  }

  public BigDecimal getWidthCm() {
    return toCentimeters(width);
  }

  public BigDecimal getDepthCm() {
    return toCentimeters(depth);
  }

  private BigDecimal toCentimeters(BigDecimal dimension) {
    return dimension == null || !"m".equals(unit) ? dimension : dimension.movePointRight(2);
  }
}
