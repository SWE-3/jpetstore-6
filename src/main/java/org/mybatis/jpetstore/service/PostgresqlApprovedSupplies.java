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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper.SupplyRow;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Repository
public class PostgresqlApprovedSupplies implements ApprovedSupplies {

  private final AdoptionDataMapper data;

  public PostgresqlApprovedSupplies(AdoptionDataMapper data) {
    this.data = data;
  }

  @Override
  public List<Supply> findForAnimal(String productId, LivingConditions conditions) {
    if (!StringUtils.hasText(productId) || conditions == null || !data.hasSupplyTables()) {
      return Collections.emptyList();
    }
    List<Supply> result = new ArrayList<>();
    Set<String> ids = new HashSet<>();
    for (SupplyRow row : data.findApprovedSupplies(productId)) {
      if (row == null || !productId.equals(row.productId) || !Boolean.TRUE.equals(row.required)
          || !StringUtils.hasText(row.supplyId) || !StringUtils.hasText(row.name) || !StringUtils.hasText(row.sourceId)
          || !StringUtils.hasText(row.sourceVersion) || !ids.add(row.supplyId)) {
        return Collections.emptyList();
      }
      Mapping mapping = row.itemId == null && row.saleProductId == null ? null
          : new Mapping(row.itemId, row.saleProductId);
      result.add(new Supply(row.supplyId, productId, row.name, row.specification, true, row.sourceId, row.sourceVersion,
          Necessity.REQUIRED, row.baseQuantity, mapping));
    }
    return Collections.unmodifiableList(result);
  }
}
