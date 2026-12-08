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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.mybatis.jpetstore.domain.Category;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.Errors;

@Service
public class LivingConditionsService {

  public static final int SPACE_LIMIT = 200;
  public static final int PET_KINDS_LIMIT = 200;
  public static final int NOTES_LIMIT = 1000;
  private static final Set<String> CATEGORY_IDS = new HashSet<>(
      Arrays.asList("FISH", "DOGS", "CATS", "REPTILES", "BIRDS"));

  private static final int MINUTES_PER_DAY = 24 * 60;
  private static final BigDecimal MAX_DIMENSION_CM = new BigDecimal("10000");

  private final CatalogService catalogService;

  public LivingConditionsService(CatalogService catalogService) {
    this.catalogService = catalogService;
  }

  public Map<Category, List<Product>> getAnimalOptions() {
    Map<Category, List<Product>> options = new LinkedHashMap<>();
    for (Category category : catalogService.getCategoryList()) {
      if (!CATEGORY_IDS.contains(category.getCategoryId())) {
        continue;
      }
      List<Product> products = catalogService.getProductListByCategory(category.getCategoryId());
      if (!products.isEmpty()) {
        options.put(category, products);
      }
    }
    return options;
  }

  public void validate(LivingConditions input, Errors errors, Collection<List<Product>> options) {
    validateText(errors, "space", input.getSpace(), SPACE_LIMIT, true);
    validateText(errors, "petKinds", input.getPetKinds(), PET_KINDS_LIMIT, Boolean.TRUE.equals(input.getHasPets()));
    validateText(errors, "additionalConditions", input.getAdditionalConditions(), NOTES_LIMIT, false);

    if (Boolean.FALSE.equals(input.getHasPets()) && StringUtils.hasText(input.getPetKinds())) {
      errors.rejectValue("petKinds", "inconsistent", "반려동물이 없다면 종류를 비워 주세요.");
    }
    requireChoice(errors, "hasPets", input.getHasPets());
    requireChoice(errors, "canWalk", input.getCanWalk());
    requireChoice(errors, "hasAllergy", input.getHasAllergy());
    requireChoice(errors, "hasYoungChild", input.getHasYoungChild());
    requireChoice(errors, "needsQuiet", input.getNeedsQuiet());

    Integer minutes = input.getCareMinutes();
    BigDecimal hours = input.getCareHours();
    if (!errors.hasFieldErrors("careHours") && hours != null
        && (hours.signum() < 0 || hours.compareTo(BigDecimal.valueOf(24)) > 0)) {
      errors.rejectValue("careHours", "range", "하루 돌봄 시간은 0~24시간 사이로 입력해 주세요.");
    }
    if (!errors.hasFieldErrors("careHours") && !errors.hasFieldErrors("careMinutes")
        && (minutes == null || minutes < 0 || minutes > MINUTES_PER_DAY)) {
      errors.rejectValue("careMinutes", "range", "하루 돌봄 시간은 0~24시간 사이로 입력해 주세요.");
    }

    if (!"cm".equals(input.getUnit()) && !"m".equals(input.getUnit())) {
      errors.rejectValue("unit", "invalid", "치수 단위는 cm 또는 m를 선택해 주세요.");
    }
    BigDecimal maximum = "m".equals(input.getUnit()) ? MAX_DIMENSION_CM.movePointLeft(2) : MAX_DIMENSION_CM;
    validateDimension(errors, "width", input.getWidth(), maximum,
        input.getDepth() != null || errors.hasFieldErrors("depth"));
    validateDimension(errors, "depth", input.getDepth(), maximum,
        input.getWidth() != null || errors.hasFieldErrors("width"));

    Set<String> available = new HashSet<>();
    Set<String> categories = new HashSet<>();
    options.forEach(products -> products.forEach(product -> {
      if (CATEGORY_IDS.contains(product.getCategoryId())) {
        categories.add(product.getCategoryId());
      }
    }));
    if (!categories.containsAll(input.getPreferredCategoryIds())) {
      errors.rejectValue("preferredCategoryIds", "unknown", "목록에 등록된 동물 카테고리만 선택해 주세요.");
    }
    options.forEach(products -> products.forEach(product -> available.add(product.getProductId())));
    List<String> preferred = input.getPreferredAnimalIds();
    List<String> excluded = input.getExcludedAnimalIds();
    validateAnimals(errors, "preferredAnimalIds", preferred, available);
    validateAnimals(errors, "excludedAnimalIds", excluded, available);
    if (preferred.stream().anyMatch(new HashSet<>(excluded)::contains)) {
      errors.rejectValue("excludedAnimalIds", "overlap", "같은 동물을 선호와 제외에 동시에 선택할 수 없습니다.");
    }
  }

  public LivingConditions normalize(LivingConditions input) {
    LivingConditions normalized = new LivingConditions(input);
    normalized.setSpace(input.getSpace().trim());
    normalized.setPetKinds(trim(input.getPetKinds()));
    normalized.setAdditionalConditions(trim(input.getAdditionalConditions()));
    normalized.setPreferredAnimalIds(new ArrayList<>(new LinkedHashSet<>(input.getPreferredAnimalIds())));
    normalized.setExcludedAnimalIds(new ArrayList<>(new LinkedHashSet<>(input.getExcludedAnimalIds())));
    return normalized;
  }

  public LivingConditions normalize(LivingConditions input, Map<Category, List<Product>> options) {
    LivingConditions normalized = normalize(input);
    Set<String> preferred = new LinkedHashSet<>(normalized.getPreferredAnimalIds());
    options.forEach((category, products) -> {
      if (input.getPreferredCategoryIds().contains(category.getCategoryId())) {
        products.stream().filter(product -> !input.getExcludedAnimalIds().contains(product.getProductId()))
            .forEach(product -> preferred.add(product.getProductId()));
      }
    });
    normalized.setPreferredAnimalIds(new ArrayList<>(preferred));
    return normalized;
  }

  private static String trim(String value) {
    return value == null ? null : value.trim();
  }

  private static void requireChoice(Errors errors, String field, Boolean value) {
    if (value == null && !errors.hasFieldErrors(field)) {
      errors.rejectValue(field, "required", "항목을 선택해 주세요.");
    }
  }

  private static void validateText(Errors errors, String field, String value, int limit, boolean required) {
    if (required && !StringUtils.hasText(value)) {
      errors.rejectValue(field, "required", "내용을 입력해 주세요.");
    } else if (value != null && (value.length() > limit
        || value.codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\t' && c != '\r' && c != '\n'))) {
      errors.rejectValue(field, "invalid", limit + "자 이내로 입력하고 제어 문자는 제거해 주세요.");
    }
  }

  private static void validateDimension(Errors errors, String field, BigDecimal value, BigDecimal maximum,
      boolean otherDimensionEntered) {
    if (errors.hasFieldErrors(field)) {
      return;
    }
    if (value == null && otherDimensionEntered) {
      errors.rejectValue(field, "required", "가로와 세로를 함께 입력해 주세요.");
    } else if (value != null
        && (value.stripTrailingZeros().scale() > 2 || value.signum() <= 0 || value.compareTo(maximum) > 0)) {
      errors.rejectValue(field, "range", "0보다 크고 100m 이하인 치수를 소수 둘째 자리까지 입력해 주세요.");
    }
  }

  private static void validateAnimals(Errors errors, String field, List<String> ids, Set<String> available) {
    if (!available.containsAll(ids)) {
      errors.rejectValue(field, "unknown", "목록에 등록된 동물만 선택해 주세요.");
    }
  }
}
