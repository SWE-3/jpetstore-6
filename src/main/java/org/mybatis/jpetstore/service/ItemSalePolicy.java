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

/** Interpretation of the current inventory ITEM status once the catalog policy is agreed. */
public interface ItemSalePolicy {

  boolean canSell(String statusCode);

  default Status statusOf(String statusCode) {
    return canSell(statusCode) ? Status.SELLABLE : Status.NOT_FOR_SALE;
  }

  enum Status {
    UNCONFIRMED, SELLABLE, NOT_FOR_SALE
  }
}
