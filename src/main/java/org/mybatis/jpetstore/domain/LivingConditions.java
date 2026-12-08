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
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Form data for the adoption living conditions step. */
public class LivingConditions implements Serializable {

  private static final long serialVersionUID = 1L;

  private String space;
  private BigDecimal width;
  private BigDecimal depth;
  private String unit = "m";
  private Integer careMinutes;
  private BigDecimal careHours;
  private List<String> preferredCategoryIds = new ArrayList<>();
  private Boolean canWalk;
  private Boolean hasPets;
  private String petKinds;
  private Boolean hasAllergy;
  private Boolean hasYoungChild;
  private Boolean needsQuiet;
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
    careHours = source.careHours;
    preferredCategoryIds = new ArrayList<>(source.preferredCategoryIds);
    canWalk = source.canWalk;
    hasPets = source.hasPets;
    petKinds = source.petKinds;
    hasAllergy = source.hasAllergy;
    hasYoungChild = source.hasYoungChild;
    needsQuiet = source.needsQuiet;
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
    // Do not overstate available care time when the input includes a fraction of a minute.
    if (careHours == null) {
      return careMinutes;
    }
    return careHours.multiply(BigDecimal.valueOf(60)).intValue();
  }

  public void setCareMinutes(Integer careMinutes) {
    this.careMinutes = careMinutes;
    careHours = null;
  }

  public BigDecimal getCareHours() {
    return careHours == null && careMinutes != null
        ? BigDecimal.valueOf(careMinutes).divide(BigDecimal.valueOf(60), 10, RoundingMode.UP).stripTrailingZeros()
        : careHours;
  }

  public void setCareHours(BigDecimal careHours) {
    this.careHours = careHours;
    careMinutes = null;
  }

  public List<String> getPreferredCategoryIds() {
    return preferredCategoryIds;
  }

  public void setPreferredCategoryIds(List<String> preferredCategoryIds) {
    this.preferredCategoryIds = preferredCategoryIds;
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

  public Boolean getHasAllergy() {
    return hasAllergy;
  }

  public void setHasAllergy(Boolean hasAllergy) {
    this.hasAllergy = hasAllergy;
  }

  public Boolean getHasYoungChild() {
    return hasYoungChild;
  }

  public void setHasYoungChild(Boolean hasYoungChild) {
    this.hasYoungChild = hasYoungChild;
  }

  public Boolean getNeedsQuiet() {
    return needsQuiet;
  }

  public void setNeedsQuiet(Boolean needsQuiet) {
    this.needsQuiet = needsQuiet;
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
