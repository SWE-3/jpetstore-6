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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.service.RecommendationExplanationGuard.References;

class RecommendationExplanationGuardTest {

  @Test
  void validatesCandidateReferencesAndRevision() {
    UUID request = UUID.randomUUID();
    UUID revision = UUID.randomUUID();
    Map<String, Set<String>> candidates = Collections.singletonMap("A", Collections.singleton("approved:v1"));
    References approved = new References("A", Collections.singletonList("approved:v1"));
    assertThat(RecommendationExplanationGuard.accepts(request, revision, request, revision, candidates,
        Collections.singletonList(approved))).isTrue();
    assertThat(RecommendationExplanationGuard.accepts(request, revision, request, UUID.randomUUID(), candidates,
        Collections.singletonList(approved))).isFalse();
    assertThat(RecommendationExplanationGuard.accepts(request, revision, request, revision, candidates,
        Collections.singletonList(new References("B", Collections.singletonList("approved:v1"))))).isFalse();
    assertThat(RecommendationExplanationGuard.accepts(request, revision, request, revision, candidates,
        Collections.singletonList(new References("A", Collections.singletonList("approved:v2"))))).isFalse();
    assertThat(RecommendationExplanationGuard.accepts(request, revision, request, revision, candidates,
        Arrays.asList(approved, approved))).isFalse();
  }
}
