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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.mybatis.jpetstore.mapper.AdoptionDataMapper;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper.KnowledgeRow;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Repository
public class PostgresqlApprovedCarePlanSources implements ApprovedCarePlanSources {

  private static final Set<String> TOPICS = Collections.unmodifiableSet(
      new HashSet<>(Arrays.asList("overview", "setup", "routine", "preventive", "urgent", "follow_up")));
  private final AdoptionDataMapper data;

  public PostgresqlApprovedCarePlanSources(AdoptionDataMapper data) {
    this.data = data;
  }

  @Override
  public Map<String, String> findApprovedSourceVersions(String productId) {
    if (!StringUtils.hasText(productId) || !data.hasKnowledgeTables()) {
      return Collections.emptyMap();
    }
    List<KnowledgeRow> rows = data.findApprovedKnowledge(productId);
    Map<String, String> result = new LinkedHashMap<>();
    Set<String> topics = new HashSet<>();
    Set<Integer> days = new HashSet<>();
    for (KnowledgeRow row : rows) {
      if (row == null || !productId.equals(row.productId) || !StringUtils.hasText(row.documentId)
          || !StringUtils.hasText(row.content) || row.sourceVersion == null
          || !row.sourceVersion.matches("[0-9a-f]{64}") || !row.sourceVersion.equals(row.contentHash)
          || !row.sourceVersion.equals(hash(row.content))
          || result.putIfAbsent(row.documentId, row.sourceVersion) != null) {
        return Collections.emptyMap();
      }
      if ("day".equals(row.topic)) {
        if (row.day == null || row.day < 1 || row.day > 14 || !days.add(row.day)) {
          return Collections.emptyMap();
        }
      } else if (row.day != null || !TOPICS.contains(row.topic) || !topics.add(row.topic)) {
        return Collections.emptyMap();
      }
    }
    return days.size() == 14 && topics.equals(TOPICS) ? Collections.unmodifiableMap(result) : Collections.emptyMap();
  }

  private static String hash(String content) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
      StringBuilder result = new StringBuilder(64);
      for (byte b : digest) {
        result.append(String.format("%02x", b & 0xff));
      }
      return result.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is unavailable", e);
    }
  }
}
