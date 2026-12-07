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

import org.mybatis.jpetstore.mapper.AdoptionDataMapper;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Repository
public class PostgresqlItemSalePolicy implements ItemSalePolicy {

  private final AdoptionDataMapper data;

  public PostgresqlItemSalePolicy(AdoptionDataMapper data) {
    this.data = data;
  }

  @Override
  public boolean canSell(String statusCode) {
    return statusOf(statusCode) == Status.SELLABLE;
  }

  @Override
  public Status statusOf(String statusCode) {
    if (!StringUtils.hasText(statusCode) || !data.hasSaleStatusTable()) {
      return Status.UNCONFIRMED;
    }
    Boolean allowed = data.findApprovedSaleStatus(statusCode);
    return allowed == null ? Status.UNCONFIRMED : allowed ? Status.SELLABLE : Status.NOT_FOR_SALE;
  }
}
