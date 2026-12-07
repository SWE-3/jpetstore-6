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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.service.CatalogService;
import org.mybatis.jpetstore.service.LivingConditionsService;
import org.mybatis.jpetstore.service.PostgresqlApprovedSupplies;
import org.mybatis.jpetstore.service.PostgresqlItemSalePolicy;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.SupplyCartService;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCartService.Request;
import org.mybatis.jpetstore.service.SupplyCartService.Selection;
import org.mybatis.jpetstore.service.SupplyEstimateService;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;

@EnabledIfEnvironmentVariable(named = "JPETSTORE_P0_DISPOSABLE_DB", matches = "true")
class DemoSupplyCatalogPostgresqlIT {

  private SqlSession session;

  @BeforeEach
  void connectToDisposableDatabase() throws Exception {
    DriverManagerDataSource db = new DriverManagerDataSource(System.getenv("JPETSTORE_DB_URL"),
        System.getenv("JPETSTORE_DB_USER"), System.getenv("JPETSTORE_DB_PASSWORD"));
    SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
    factory.setDataSource(db);
    factory.setTransactionFactory(new JdbcTransactionFactory());
    factory.setTypeAliasesPackage("org.mybatis.jpetstore.domain");
    factory.afterPropertiesSet();
    for (Class<?> mapper : new Class<?>[] { AdoptionDataMapper.class, ItemMapper.class, ProductMapper.class,
        CategoryMapper.class }) {
      factory.getObject().getConfiguration().addMapper(mapper);
    }
    session = factory.getObject().openSession(false);
  }

  @AfterEach
  void rollback() {
    if (session != null) {
      session.rollback(true);
      session.close();
    }
  }

  @Test
  void requiresExplicitDemoOptIn() {
    assertThatThrownBy(this::loadDemo).hasMessageContaining("authorized demo database");
  }

  @Test
  void demoCatalogConnectsAllDraftsAndFeedsRealPriceCalculationAndExplicitCart() throws Exception {
    String original = originalSnapshot();
    execute("SET LOCAL jpetstore.allow_demo_supplies='on'");
    loadDemo();
    assertThat(originalSnapshot()).isEqualTo(original);
    assertThat(scalar("SELECT count(*) FROM product WHERE category='DEMO-SUP'")).isEqualTo("35");
    assertThat(scalar("SELECT count(*) FROM adopt_animal_supply WHERE active AND itemid IS NOT NULL")).isEqualTo("184");
    assertThat(scalar("SELECT count(*) FROM adopt_care_profile WHERE active")).isEqualTo("0");
    assertThat(scalar("SELECT count(*) FROM adopt_care_source WHERE active")).isEqualTo("0");
    ProductMapper products = session.getMapper(ProductMapper.class);
    assertThat(products.getAdoptionProducts()).hasSize(26);
    ItemMapper items = session.getMapper(ItemMapper.class);
    LivingConditionsService conditions = new LivingConditionsService(
        new CatalogService(session.getMapper(CategoryMapper.class), items, products));
    assertThat(conditions.getAnimalOptions().keySet()).allMatch(c -> !"DEMO-SUP".equals(c.getCategoryId()));
    PostgresqlApprovedSupplies supplies = new PostgresqlApprovedSupplies(session.getMapper(AdoptionDataMapper.class));
    assertThat(supplies.findForAnimal("FI-SW-01", new LivingConditions())).isEmpty();
    String animal = "K9-BD-01";
    RecommendationService recommendations = mock(RecommendationService.class);
    RecommendationService.Result eligible = mock(RecommendationService.Result.class);
    when(eligible.contains(animal)).thenReturn(true);
    when(recommendations.recommend(any())).thenReturn(eligible);
    SupplyEstimateService estimates = new SupplyEstimateService(recommendations, items, Optional.of(supplies));
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal(animal);
    MockHttpSession web = new MockHttpSession();
    web.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    Estimate baseline = estimates
        .quoteUnitPrices(web, flow.getRevision(), animal, Collections.emptySet(), Collections.emptyMap()).get();
    assertThat(baseline.getLines()).isNotEmpty().allMatch(l -> l.getUnitPrice() != null);
    Estimate added = estimates
        .quoteUnitPrices(web, flow.getRevision(), animal, Collections.emptySet(), Collections.singletonMap("food", 2))
        .get();
    BigDecimal foodPrice = new BigDecimal("27.50");
    assertThat(added.getCompleteTotal())
        .isEqualByComparingTo(baseline.getCompleteTotal().add(foodPrice.multiply(new BigDecimal("2"))));
    Estimate owned = estimates
        .quoteUnitPrices(web, flow.getRevision(), animal, Collections.singleton("food"), Collections.emptyMap()).get();
    assertThat(owned.getCompleteTotal()).isEqualByComparingTo(baseline.getCompleteTotal().subtract(foodPrice));
    assertThat(web.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();
    SupplyCartService carts = new SupplyCartService(estimates, items,
        Optional.of(new PostgresqlItemSalePolicy(session.getMapper(AdoptionDataMapper.class))));
    Request request = new Request(UUID.randomUUID(), flow.getRevision(), animal,
        Collections.singletonList(new Selection("food", "DMI-009", new BigDecimal("3"), foodPrice)));
    assertThat(carts.add(web, request).code).isEqualTo(Code.ADDED);
    assertThat(carts.add(web, request).code).isEqualTo(Code.ALREADY_ADDED);
    assertThat(((Cart) web.getAttribute(Cart.SESSION_ATTRIBUTE)).getSubTotal()).isEqualByComparingTo("82.50");
    assertThat(items.getInventoryQuantity("DMI-009")).isEqualTo(1000);
  }

  @Test
  void reapplyingPreservesEditedPricesStockMappingsAndRevokedApproval() throws Exception {
    execute("SET LOCAL jpetstore.allow_demo_supplies='on'");
    loadDemo();
    execute("UPDATE item SET listprice=9.25 WHERE itemid='DMI-009'");
    execute("UPDATE inventory SET qty=7 WHERE itemid='DMI-009'");
    execute("UPDATE adopt_animal_supply SET active=false WHERE productid='K9-BD-01' AND supplyid='food'");
    execute("UPDATE adopt_animal_supply SET itemid='EST-1',sale_productid='FI-SW-01' "
        + "WHERE productid='K9-BD-01' AND supplyid='bed'");
    String before = scalar(
        "SELECT md5(jsonb_agg(to_jsonb(a) ORDER BY productid,supplyid)::text) FROM adopt_animal_supply a");
    loadDemo();
    assertThat(scalar("SELECT listprice FROM item WHERE itemid='DMI-009'")).isEqualTo("9.25");
    assertThat(scalar("SELECT qty FROM inventory WHERE itemid='DMI-009'")).isEqualTo("7");
    assertThat(
        scalar("SELECT md5(jsonb_agg(to_jsonb(a) ORDER BY productid,supplyid)::text) FROM adopt_animal_supply a"))
            .isEqualTo(before);
  }

  private void loadDemo() throws Exception {
    // Keep the entire opt-in seed inside the test transaction so every test rolls back.
    String sql = Files.readString(Paths.get("src/main/resources/database/jpetstore-postgresql-demo-supplies.sql"),
        StandardCharsets.UTF_8).replace("\nBEGIN;\n", "\n").replace("\nCOMMIT;\n", "\n");
    execute(sql);
    session.clearCache();
  }

  private String originalSnapshot() throws Exception {
    return scalar("SELECT md5(jsonb_build_object('products',(SELECT jsonb_agg(to_jsonb(p) ORDER BY productid) "
        + "FROM product p WHERE category <> 'DEMO-SUP'),'items',(SELECT jsonb_agg(to_jsonb(i) ORDER BY itemid) "
        + "FROM item i WHERE itemid NOT LIKE 'DMI-%'),'inventory',(SELECT jsonb_agg(to_jsonb(v) ORDER BY itemid) "
        + "FROM inventory v WHERE itemid NOT LIKE 'DMI-%'),'profiles',(SELECT jsonb_agg(to_jsonb(c) ORDER BY productid) "
        + "FROM adopt_care_profile c),'sale',(SELECT jsonb_agg(to_jsonb(s) ORDER BY status_code) "
        + "FROM adopt_item_sale_status s WHERE status_code <> 'DM'))::text)");
  }

  private String scalar(String sql) throws Exception {
    try (Statement statement = session.getConnection().createStatement();
        ResultSet result = statement.executeQuery(sql)) {
      assertThat(result.next()).isTrue();
      return result.getString(1);
    }
  }

  private void execute(String sql) throws Exception {
    try (Statement statement = session.getConnection().createStatement()) {
      statement.execute(sql);
    }
  }
}
