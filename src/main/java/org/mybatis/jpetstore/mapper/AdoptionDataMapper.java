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
package org.mybatis.jpetstore.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;

public interface AdoptionDataMapper {

  boolean hasSupplyTables();

  boolean hasKnowledgeTables();

  boolean hasSaleStatusTable();

  List<SupplyRow> findApprovedSupplies(String productId);

  List<SupplyListingRow> findSupplyListings(@Param("itemId") String itemId);

  boolean hasSupplyMapping(String itemId);

  final class SupplyListingRow {
    public String supplyId;
    public String supplyName;
    public String supplyCategory;
    public String animalCategory;
    public String specification;
    public String itemId;
    public String saleProductId;
    public String productName;
    public String productDescription;
    public String productCategory;
    public String itemLabel;
  }

  List<KnowledgeRow> findApprovedKnowledge(String productId);

  Boolean findApprovedSaleStatus(String code);

  final class SupplyRow {
    public final String productId;
    public final String supplyId;
    public final String name;
    public final String specification;
    public final String sourceId;
    public final String sourceVersion;
    public final Boolean required;
    public final Integer baseQuantity;
    public final String saleProductId;
    public final String itemId;

    public SupplyRow(String productId, String supplyId, String name, String specification, String sourceId,
        String sourceVersion, Boolean required, Integer baseQuantity, String saleProductId, String itemId) {
      this.productId = productId;
      this.supplyId = supplyId;
      this.name = name;
      this.specification = specification;
      this.sourceId = sourceId;
      this.sourceVersion = sourceVersion;
      this.required = required;
      this.baseQuantity = baseQuantity;
      this.saleProductId = saleProductId;
      this.itemId = itemId;
    }
  }

  final class KnowledgeRow {
    public final String documentId;
    public final String productId;
    public final String sourceVersion;
    public final String contentHash;
    public final String content;
    public final String topic;
    public final Integer day;

    public KnowledgeRow(String documentId, String productId, String sourceVersion, String contentHash, String content,
        String topic, Integer day) {
      this.documentId = documentId;
      this.productId = productId;
      this.sourceVersion = sourceVersion;
      this.contentHash = contentHash;
      this.content = content;
      this.topic = topic;
      this.day = day;
    }
  }
}
