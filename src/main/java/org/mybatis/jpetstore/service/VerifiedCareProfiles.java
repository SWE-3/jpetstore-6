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
import java.util.Map;

/** Web-side port for an approved, DB-backed source of complete eligibility profiles. */
public interface VerifiedCareProfiles {

  Map<String, Profile> findByProductId();

  final class Profile {
    private final String productId;
    final boolean active;
    final int minimumCareMinutes;
    final boolean requiresWalking;
    final boolean requiresPetFreeHome;
    final BigDecimal minimumWidthCm;
    final BigDecimal minimumDepthCm;
    final String evidence;
    final String caution;
    final String sourceId;
    final String sourceVersion;

    public Profile(boolean active, int minimumCareMinutes, boolean requiresWalking, boolean requiresPetFreeHome,
        BigDecimal minimumWidthCm, BigDecimal minimumDepthCm, String evidence, String caution) {
      this(null, active, minimumCareMinutes, requiresWalking, requiresPetFreeHome, minimumWidthCm, minimumDepthCm,
          evidence, caution);
    }

    public Profile(String productId, boolean active, int minimumCareMinutes, boolean requiresWalking,
        boolean requiresPetFreeHome, BigDecimal minimumWidthCm, BigDecimal minimumDepthCm, String evidence,
        String caution) {
      this(productId, active, minimumCareMinutes, requiresWalking, requiresPetFreeHome, minimumWidthCm, minimumDepthCm,
          evidence, caution, null, null);
    }

    public Profile(String productId, boolean active, int minimumCareMinutes, boolean requiresWalking,
        boolean requiresPetFreeHome, BigDecimal minimumWidthCm, BigDecimal minimumDepthCm, String evidence,
        String caution, String sourceId, String sourceVersion) {
      this.productId = productId;
      this.active = active;
      this.minimumCareMinutes = minimumCareMinutes;
      this.requiresWalking = requiresWalking;
      this.requiresPetFreeHome = requiresPetFreeHome;
      this.minimumWidthCm = minimumWidthCm;
      this.minimumDepthCm = minimumDepthCm;
      this.evidence = evidence;
      this.caution = caution;
      this.sourceId = sourceId;
      this.sourceVersion = sourceVersion;
    }

    public String getProductId() {
      return productId;
    }
  }
}
