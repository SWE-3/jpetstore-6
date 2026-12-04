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

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@EnabledIfEnvironmentVariable(named = "JPETSTORE_DB_URL", matches = "jdbc:postgresql:.*")
class SupplyCatalogPostgresqlIT {

  @Test
  void readsSeededItemPriceAndStockFromPostgresql() throws Exception {
    DriverManagerDataSource db = new DriverManagerDataSource(System.getenv("JPETSTORE_DB_URL"),
        System.getenv("JPETSTORE_DB_USER"), System.getenv("JPETSTORE_DB_PASSWORD"));
    SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
    factoryBean.setDataSource(db);
    factoryBean.setTypeAliasesPackage("org.mybatis.jpetstore.domain");
    SqlSessionFactory factory = factoryBean.getObject();
    factory.getConfiguration().addMapper(ItemMapper.class);
    try (SqlSession session = factory.openSession()) {
      session.getConnection().setReadOnly(true);
      ItemMapper mapper = session.getMapper(ItemMapper.class);
      SupplyCatalogItem item = mapper.getSupplyCatalogItem("EST-1");
      assertThat(item.itemId).isEqualTo("EST-1");
      assertThat(item.productId).isEqualTo("FI-SW-01");
      assertThat(item.listPrice).isEqualByComparingTo("16.50");
      assertThat(item.inventoryQuantity).isPositive();
      assertThat(item.saleStatusCode).isEqualTo("P");
      assertThat(mapper.getSupplyCatalogItem("FR06-MISSING")).isNull();
    }
  }
}
