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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper.KnowledgeRow;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper.SupplyRow;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.ItemSalePolicy.Status;

class PostgresqlAdoptionDataTest {

  private final AdoptionDataMapper data = mock(AdoptionDataMapper.class);

  @Test
  void missingOptionalSchemasReturnUnavailableWithoutQueryingMissingTables() {
    assertThat(new PostgresqlApprovedSupplies(data).findForAnimal("ANIMAL", new LivingConditions())).isEmpty();
    assertThat(new PostgresqlApprovedCarePlanSources(data).findApprovedSourceVersions("ANIMAL")).isEmpty();
    assertThat(new PostgresqlItemSalePolicy(data).statusOf("P")).isEqualTo(Status.UNCONFIRMED);
    verify(data, never()).findApprovedSupplies("ANIMAL");
    verify(data, never()).findApprovedKnowledge("ANIMAL");
    verify(data, never()).findApprovedSaleStatus("P");
  }

  @Test
  void suppliesPreserveUnmappedRowsWithoutInventingPricesOrQuantities() {
    when(data.hasSupplyTables()).thenReturn(true);
    SupplyRow row = new SupplyRow("ANIMAL", "food", "Fixture food", "fixture", "fixture-source", "v1", true, null, null,
        null);
    when(data.findApprovedSupplies("ANIMAL")).thenReturn(Collections.singletonList(row));
    PostgresqlApprovedSupplies supplies = new PostgresqlApprovedSupplies(data);
    List<Supply> result = supplies.findForAnimal("ANIMAL", new LivingConditions());
    assertThat(result).hasSize(1);
    assertThat(result.get(0).mapping).isNull();
    assertThat(result.get(0).baseQuantity).isNull();
    assertThat(result.get(0).sourceVersion).isEqualTo("v1");
    assertThatThrownBy(result::clear).isInstanceOf(UnsupportedOperationException.class);
    when(data.findApprovedSupplies("ANIMAL")).thenReturn(Arrays.asList(row, row));
    assertThat(supplies.findForAnimal("ANIMAL", new LivingConditions())).isEmpty();
    when(data.findApprovedSupplies("ANIMAL")).thenReturn(Collections.singletonList(
        new SupplyRow("OTHER", "food", "Fixture food", null, "fixture-source", "v1", true, null, "GOODS", "ITEM")));
    assertThat(supplies.findForAnimal("ANIMAL", new LivingConditions())).isEmpty();
  }

  @Test
  void careSourcesRequireFullCoverageAndExactContentHashes() throws Exception {
    when(data.hasKnowledgeTables()).thenReturn(true);
    List<KnowledgeRow> rows = knowledge();
    when(data.findApprovedKnowledge("ANIMAL")).thenReturn(rows);
    PostgresqlApprovedCarePlanSources sources = new PostgresqlApprovedCarePlanSources(data);
    Map<String, String> result = sources.findApprovedSourceVersions("ANIMAL");
    assertThat(result).hasSize(20);
    assertThatThrownBy(result::clear).isInstanceOf(UnsupportedOperationException.class);
    rows.remove(rows.size() - 1);
    assertThat(sources.findApprovedSourceVersions("ANIMAL")).isEmpty();
    rows = knowledge();
    KnowledgeRow first = rows.get(0);
    rows.set(0, new KnowledgeRow(first.documentId, first.productId, first.sourceVersion, first.contentHash,
        first.content + " altered", first.topic, first.day));
    when(data.findApprovedKnowledge("ANIMAL")).thenReturn(rows);
    assertThat(sources.findApprovedSourceVersions("ANIMAL")).isEmpty();
  }

  @Test
  void careSourcesRejectDuplicateDaysAndForeignOrUnversionedEvidence() throws Exception {
    when(data.hasKnowledgeTables()).thenReturn(true);
    PostgresqlApprovedCarePlanSources sources = new PostgresqlApprovedCarePlanSources(data);
    for (String invalid : Arrays.asList("duplicate", "foreign", "version")) {
      List<KnowledgeRow> rows = knowledge();
      KnowledgeRow last = rows.remove(rows.size() - 1);
      rows.add(new KnowledgeRow(last.documentId, "foreign".equals(invalid) ? "OTHER" : "ANIMAL",
          "version".equals(invalid) ? "unreviewed" : last.sourceVersion, last.contentHash, last.content, "day",
          "duplicate".equals(invalid) ? 13 : 14));
      when(data.findApprovedKnowledge("ANIMAL")).thenReturn(rows);
      assertThat(sources.findApprovedSourceVersions("ANIMAL")).isEmpty();
    }
  }

  @Test
  void saleCodesAreNeverGuessedAndAreReadAgainAfterChanges() {
    when(data.hasSaleStatusTable()).thenReturn(true);
    when(data.findApprovedSaleStatus("P")).thenReturn(null, true, false, null);
    when(data.findApprovedSaleStatus("UNKNOWN")).thenReturn((Boolean) null);
    PostgresqlItemSalePolicy policy = new PostgresqlItemSalePolicy(data);
    assertThat(policy.statusOf("P")).isEqualTo(Status.UNCONFIRMED);
    assertThat(policy.statusOf("P")).isEqualTo(Status.SELLABLE);
    assertThat(policy.statusOf("P")).isEqualTo(Status.NOT_FOR_SALE);
    assertThat(policy.canSell("P")).isFalse();
    assertThat(policy.statusOf("UNKNOWN")).isEqualTo(Status.UNCONFIRMED);
    assertThat(policy.statusOf(" ")).isEqualTo(Status.UNCONFIRMED);
  }

  private static List<KnowledgeRow> knowledge() throws Exception {
    List<KnowledgeRow> rows = new ArrayList<>();
    for (String topic : Arrays.asList("overview", "setup", "routine", "preventive", "urgent", "follow_up")) {
      rows.add(row(topic, topic, null));
    }
    for (int day = 1; day <= 14; day++) {
      rows.add(row("day-" + day, "day", day));
    }
    return rows;
  }

  private static KnowledgeRow row(String id, String topic, Integer day) throws Exception {
    String content = "Fixture guidance for " + id;
    byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
    StringBuilder hash = new StringBuilder();
    for (byte b : digest) {
      hash.append(String.format("%02x", b & 0xff));
    }
    return new KnowledgeRow(id, "ANIMAL", hash.toString(), hash.toString(), content, topic, day);
  }
}
