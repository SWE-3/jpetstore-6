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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Product;
import org.mybatis.jpetstore.mapper.ProductMapper;
import org.mybatis.jpetstore.service.VerifiedCareProfiles.Profile;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class RecommendationService {

  private static final Pattern IMAGE = Pattern
      .compile("^<image src=\"/jpetstore(/images/[a-zA-Z0-9_-]+[.](?:gif|png|jpg|jpeg))\">");

  private static final Set<String> REFERENCE_PHOTOS = Collections.unmodifiableSet(new LinkedHashSet<>(
      Arrays.asList("AV-BG-01", "AV-CB-01", "AV-CN-01", "AV-CT-01", "AV-SB-02", "FI-BT-01", "FI-FW-01", "FI-FW-02",
          "FI-SW-01", "FI-SW-02", "FL-DLH-02", "FL-DSH-01", "FL-MC-01", "FL-RB-01", "FL-RD-01", "K9-BD-01", "K9-CW-01",
          "K9-DL-01", "K9-PO-02", "K9-RT-01", "K9-RT-02", "RP-BD-01", "RP-CG-01", "RP-LG-01", "RP-LI-02", "RP-SN-01")));

  /** 추천 표시에 필요한 최소 충족 조건 수 */
  private static final int MIN_MATCHED_CONDITIONS = 2;

  /* 생활 확인 항목별 제외 분류: 털·깃털 알레르기, 5세 미만 아이(파충류의 살모넬라 위험), 소음 */
  private static final List<String> ALLERGY_CATEGORIES = Arrays.asList("DOGS", "CATS", "BIRDS");
  private static final List<String> CHILD_CATEGORIES = Collections.singletonList("REPTILES");
  private static final List<String> NOISY_CATEGORIES = Arrays.asList("DOGS", "BIRDS");

  /** 화면에 보여 줄 최대 추천 수 */
  static final int MAX_CANDIDATES = 5;

  private final ProductMapper products;
  private final Optional<VerifiedCareProfiles> careProfiles;

  public RecommendationService(ProductMapper products, Optional<VerifiedCareProfiles> careProfiles) {
    this.products = products;
    this.careProfiles = careProfiles;
  }

  public Result recommend(LivingConditions conditions) {
    Map<String, Profile> profiles = careProfiles.map(VerifiedCareProfiles::findByProductId)
        .orElseGet(Collections::emptyMap);
    List<Candidate> candidates = new ArrayList<>();
    Set<String> reasons = new LinkedHashSet<>();
    for (Product product : products.getAdoptionProducts()) {
      String id = product.getProductId();
      Profile profile = profiles.get(id);
      if (conditions.getExcludedAnimalIds().contains(id)) {
        reasons.add("제외 동물로 지정한 항목을 뺐습니다. 생활 조건에서 제외 목록을 확인할 수 있습니다.");
      } else if (!complete(profile)) {
        reasons.add("검증된 필수 사육 조건을 확보하지 못한 동물은 추천에서 제외했습니다.");
      } else if (!profile.active) {
        reasons.add("현재 추천 대상으로 등록되지 않은 동물이 있습니다.");
      } else {
        List<String> matched = new ArrayList<>();
        boolean suitable = meetsConditions(conditions, profile, matched, reasons)
            & meetsHousehold(conditions, product.getCategoryId(), matched, reasons);
        if (suitable && matched.size() >= MIN_MATCHED_CONDITIONS) {
          candidates.add(new Candidate(product, profile, matched, conditions.getPreferredAnimalIds().contains(id)));
        } else if (suitable) {
          reasons.add("확인할 수 있는 필수 조건이 " + MIN_MATCHED_CONDITIONS + "개 미만인 동물은 추천에서 제외했습니다.");
        }
      }
    }
    return new Result(top(candidates), new ArrayList<>(reasons), candidates.size());
  }

  /** 선호 우선, 같은 순위에서는 분류를 번갈아 선택해 한 종류만 채워지지 않게 함 */
  private static List<Candidate> top(List<Candidate> candidates) {
    List<Candidate> sorted = new ArrayList<>(candidates);
    sorted.sort(Comparator.comparing(Candidate::isPreferred).reversed()
        .thenComparing(candidate -> -candidate.getMatchedConditions().size())
        .thenComparing(candidate -> candidate.getProduct().getProductId()));
    Map<String, Integer> seen = new HashMap<>();
    Map<Candidate, Integer> turn = new HashMap<>();
    for (Candidate candidate : sorted) {
      turn.put(candidate,
          seen.merge(candidate.getProduct().getCategoryId() + "/" + candidate.isPreferred(), 1, Integer::sum));
    }
    sorted.sort(Comparator.comparing(Candidate::isPreferred).reversed().thenComparing(turn::get));
    return sorted.subList(0, Math.min(sorted.size(), MAX_CANDIDATES));
  }

  private static boolean complete(Profile profile) {
    return profile != null && profile.minimumCareMinutes >= 0 && profile.minimumCareMinutes <= 1440
        && validDimension(profile.minimumWidthCm) && validDimension(profile.minimumDepthCm)
        && StringUtils.hasText(profile.evidence) && StringUtils.hasText(profile.caution);
  }

  private static boolean validDimension(BigDecimal value) {
    return value == null || value.signum() > 0;
  }

  private static boolean meetsConditions(LivingConditions input, Profile profile, List<String> matched,
      Set<String> reasons) {
    boolean time = input.getCareMinutes() != null && input.getCareMinutes() >= profile.minimumCareMinutes;
    boolean walk = !profile.requiresWalking || Boolean.TRUE.equals(input.getCanWalk());
    boolean pets = !profile.requiresPetFreeHome || Boolean.FALSE.equals(input.getHasPets());
    boolean space = meetsDimension(input.getWidthCm(), profile.minimumWidthCm)
        && meetsDimension(input.getDepthCm(), profile.minimumDepthCm);

    recordCheck(time, "하루 돌봄 시간", matched, reasons);
    if (profile.requiresWalking) {
      recordCheck(walk, "산책 가능 여부", matched, reasons);
    }
    if (profile.requiresPetFreeHome) {
      recordCheck(pets, "기존 반려동물 유무", matched, reasons);
    }
    if (profile.minimumWidthCm != null || profile.minimumDepthCm != null) {
      recordCheck(space, "사육 공간 치수", matched, reasons);
    }
    return time && walk && pets && space;
  }

  private static boolean meetsHousehold(LivingConditions input, String category, List<String> matched,
      Set<String> reasons) {
    return household(input.getHasAllergy(), ALLERGY_CATEGORIES, category, "털·깃털 알레르기", "알레르기 제약 없음", matched, reasons)
        & household(input.getHasYoungChild(), CHILD_CATEGORIES, category, "5세 미만 아이", "어린아이 제약 없음", matched, reasons)
        & household(input.getNeedsQuiet(), NOISY_CATEGORIES, category, "조용한 환경", "소음 제약 없음", matched, reasons);
  }

  /** "없음" 답도 확인을 통과한 근거로 기록, 미응답은 근거에서 제외 */
  private static boolean household(Boolean answer, List<String> excluded, String category, String label,
      String noneLabel, List<String> matched, Set<String> reasons) {
    if (answer == null) {
      return true;
    }
    boolean passed = !answer || !excluded.contains(category);
    recordCheck(passed, answer ? label : noneLabel, matched, reasons);
    return passed;
  }

  private static boolean meetsDimension(BigDecimal actual, BigDecimal minimum) {
    return minimum == null || actual != null && actual.compareTo(minimum) >= 0;
  }

  private static void recordCheck(boolean passed, String label, List<String> matched, Set<String> reasons) {
    if (passed) {
      matched.add(label);
    } else {
      reasons.add("다시 확인할 생활 조건 · " + label);
    }
  }

  public static final class Result {
    private final List<Candidate> candidates;
    private final List<String> reasons;

    private final int total;

    Result(List<Candidate> candidates, List<String> reasons) {
      this(candidates, reasons, candidates.size());
    }

    Result(List<Candidate> candidates, List<String> reasons, int total) {
      this.total = total;
      this.candidates = Collections.unmodifiableList(candidates);
      this.reasons = Collections.unmodifiableList(reasons);
    }

    public List<Candidate> getCandidates() {
      return candidates;
    }

    public List<String> getReasons() {
      return reasons;
    }

    /** 조건에 맞은 전체 수(화면 표시 수보다 클 수 있음) */
    public int getTotal() {
      return total;
    }

    public boolean contains(String id) {
      return candidates.stream().anyMatch(candidate -> candidate.getProduct().getProductId().equals(id));
    }
  }

  public static final class Candidate {
    private final Product product;
    private final Profile profile;
    private final List<String> matchedConditions;
    private final boolean preferred;

    Candidate(Product product, Profile profile, List<String> matchedConditions, boolean preferred) {
      this.product = product;
      this.profile = profile;
      this.matchedConditions = Collections.unmodifiableList(matchedConditions);
      this.preferred = preferred;
    }

    public Product getProduct() {
      return product;
    }

    public String getImagePath() {
      if (REFERENCE_PHOTOS.contains(product.getProductId())) {
        return "/images/animals/" + product.getProductId() + ".jpg";
      }
      String description = product.getDescription();
      Matcher matcher = IMAGE.matcher(description == null ? "" : description);
      return matcher.find() ? matcher.group(1) : null;
    }

    public List<String> getMatchedConditions() {
      return matchedConditions;
    }

    public boolean isPreferred() {
      return preferred;
    }

    String getSourceId() {
      return profile.sourceId;
    }

    String getSourceVersion() {
      return profile.sourceVersion;
    }

    public String getEvidence() {
      return profile.evidence;
    }

    public String getCaution() {
      return profile.caution;
    }
  }
}
