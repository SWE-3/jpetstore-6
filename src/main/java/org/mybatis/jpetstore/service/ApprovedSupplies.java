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

import java.util.List;

import org.mybatis.jpetstore.domain.LivingConditions;

/** Reads preparation requirements from an approved source for the selected animal and conditions. */
public interface ApprovedSupplies {

  List<Supply> findForAnimal(String animalProductId, LivingConditions conditions);

  enum Necessity {
    REQUIRED, OPTIONAL, UNDECIDED
  }

  final class Supply {
    public final String id;
    public final String animalProductId;
    public final String name;
    public final String specification;
    public final boolean approved;
    public final String sourceId;
    public final String sourceVersion;
    public final Necessity necessity;
    public final Integer baseQuantity;
    public final Mapping mapping;

    public Supply(String id, String animalProductId, String name, String specification, boolean approved,
        String sourceId, String sourceVersion, Necessity necessity, Integer baseQuantity, Mapping mapping) {
      this.id = id;
      this.animalProductId = animalProductId;
      this.name = name;
      this.specification = specification;
      this.approved = approved;
      this.sourceId = sourceId;
      this.sourceVersion = sourceVersion;
      this.necessity = necessity;
      this.baseQuantity = baseQuantity;
      this.mapping = mapping;
    }
  }

  /** Reference to a single approved costing item, chosen by the provider. */
  final class Mapping {
    public final String itemId;
    public final String productId;

    public Mapping(String itemId, String productId) {
      this.itemId = itemId;
      this.productId = productId;
    }
  }
}
