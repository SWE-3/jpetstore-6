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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.SupplyCartService;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCartService.Request;
import org.mybatis.jpetstore.service.SupplyCartService.Selection;
import org.mybatis.jpetstore.service.SupplyEstimateService;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;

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
      String animal = "TEST-ANIMAL";
      RecommendationService recommendations = mock(RecommendationService.class);
      Result eligible = mock(Result.class);
      when(eligible.contains(animal)).thenReturn(true);
      when(recommendations.recommend(any())).thenReturn(eligible);
      Supply approved = new Supply("fixture-supply", animal, "fixture only", null, true, "fixture-source", "v1",
          Necessity.REQUIRED, 1, new Mapping(item.itemId, item.productId));
      SupplyEstimateService estimates = new SupplyEstimateService(recommendations, mapper,
          Optional.of((productId, conditions) -> Collections.singletonList(approved)));
      SupplyCartService supplyCart = new SupplyCartService(estimates, mapper, Optional.of(item.saleStatusCode::equals));
      AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal(animal);
      MockHttpSession webSession = new MockHttpSession();
      webSession.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
      Estimate quote = estimates.quoteUnitPrices(webSession, flow.getRevision(), animal, Collections.emptySet(),
          Collections.singletonMap(approved.id, 2)).get();
      assertThat(quote.getLines().get(0).getUnitPrice()).isEqualByComparingTo(item.listPrice);
      assertThat(quote.getLines().get(0).getPurchaseQuantity()).isEqualTo(3);
      assertThat(quote.getCompleteTotal()).isEqualByComparingTo("49.50");
      assertThat(webSession.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();
      Request request = new Request(UUID.randomUUID(), flow.getRevision(), animal,
          Collections.singletonList(new Selection(approved.id, item.itemId, BigDecimal.ONE, item.listPrice)));
      assertThat(supplyCart.add(webSession, request).code).isEqualTo(Code.ADDED);
      Cart cart = (Cart) webSession.getAttribute(Cart.SESSION_ATTRIBUTE);
      assertThat(cart.getSubTotal()).isEqualByComparingTo("16.50");
      assertThat(cart.getItemById(item.itemId).getQuantity()).isEqualTo(1);
      assertThat(supplyCart.add(webSession, request).code).isEqualTo(Code.ALREADY_ADDED);
      session.clearCache();
      assertThat(mapper.getSupplyCatalogItem(item.itemId).inventoryQuantity).isEqualTo(item.inventoryQuantity);
    }
  }
}
