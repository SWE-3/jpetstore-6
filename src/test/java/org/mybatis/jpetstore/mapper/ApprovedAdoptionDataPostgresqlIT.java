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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Statement;
import java.util.Collections;
import java.util.Map;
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
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.ItemSalePolicy.Status;
import org.mybatis.jpetstore.service.PostgresqlApprovedCarePlanSources;
import org.mybatis.jpetstore.service.PostgresqlApprovedSupplies;
import org.mybatis.jpetstore.service.PostgresqlItemSalePolicy;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.RecommendationService.Result;
import org.mybatis.jpetstore.service.SupplyCartService;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCartService.Request;
import org.mybatis.jpetstore.service.SupplyCartService.Selection;
import org.mybatis.jpetstore.service.SupplyCatalogService;
import org.mybatis.jpetstore.service.SupplyCatalogService.Listing;
import org.mybatis.jpetstore.service.SupplyEstimateService;
import org.mybatis.jpetstore.service.SupplyEstimateService.Estimate;
import org.mybatis.jpetstore.web.controllers.SupplyCatalogController;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@EnabledIfEnvironmentVariable(named = "JPETSTORE_P0_DISPOSABLE_DB", matches = "true")
class ApprovedAdoptionDataPostgresqlIT {

  private static final String ANIMAL = "FI-FW-02";
  private SqlSession session;
  private AdoptionDataMapper mapper;

  @BeforeEach
  void connectToExplicitlyDisposableDatabase() throws Exception {
    String url = System.getenv("JPETSTORE_DB_URL");
    assertThat(url).startsWith("jdbc:postgresql:");
    DriverManagerDataSource db = new DriverManagerDataSource(url, System.getenv("JPETSTORE_DB_USER"),
        System.getenv("JPETSTORE_DB_PASSWORD"));
    SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
    factory.setDataSource(db);
    factory.setTransactionFactory(new JdbcTransactionFactory());
    factory.setTypeAliasesPackage("org.mybatis.jpetstore.domain");
    factory.afterPropertiesSet();
    factory.getObject().getConfiguration().addMapper(AdoptionDataMapper.class);
    factory.getObject().getConfiguration().addMapper(ItemMapper.class);
    session = factory.getObject().openSession(false);
    mapper = session.getMapper(AdoptionDataMapper.class);
  }

  @AfterEach
  void rollback() {
    if (session != null) {
      session.rollback(true);
      session.close();
    }
  }

  @Test
  void changingAnApprovedCareCriterionAlsoRequiresFreshApproval() throws Exception {
    execute("UPDATE public.adopt_care_profile SET minimum_care_minutes=45,requires_walking=false,"
        + "requires_pet_free_home=false,conditions_supported=true,source_id='fixture',source_version='v1',"
        + "evidence_summary='fixture',caution='fixture' WHERE productid='" + ANIMAL + "'");
    execute("UPDATE public.adopt_care_profile SET active=true,approved_at=CURRENT_TIMESTAMP WHERE productid='" + ANIMAL
        + "'");
    try (Statement statement = session.getConnection().createStatement()) {
      try (java.sql.ResultSet result = statement
          .executeQuery("SELECT active AND approved_at IS NOT NULL FROM public.adopt_care_profile WHERE productid='"
              + ANIMAL + "'")) {
        assertThat(result.next()).isTrue();
        assertThat(result.getBoolean(1)).isTrue();
      }
    }
    execute("UPDATE public.adopt_care_profile SET minimum_care_minutes=60,active=true,approved_at=CURRENT_TIMESTAMP "
        + "WHERE productid='" + ANIMAL + "'");
    try (Statement statement = session.getConnection().createStatement()) {
      try (java.sql.ResultSet result = statement
          .executeQuery("SELECT NOT active AND approved_at IS NULL FROM public.adopt_care_profile WHERE productid='"
              + ANIMAL + "'")) {
        assertThat(result.next()).isTrue();
        assertThat(result.getBoolean(1)).isTrue();
      }
    }
  }

  @Test
  void draftKnowledgeIsUnavailableUntilTheCompleteExactVersionIsApproved() throws Exception {
    PostgresqlApprovedCarePlanSources sources = new PostgresqlApprovedCarePlanSources(mapper);
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).isEmpty();
    execute("UPDATE public.adopt_care_source SET active=true, approved_at=CURRENT_TIMESTAMP, approved_by='fixture' "
        + "WHERE productid='" + ANIMAL + "' AND care_flow_status='available'");
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).hasSize(20);
    execute("UPDATE public.adopt_care_source SET active=false WHERE document_id='FI-FW-02:first14:day-14'");
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).isEmpty();
    execute("UPDATE public.adopt_care_source SET active=true WHERE document_id='FI-FW-02:first14:day-14'");
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).hasSize(20);
    execute("UPDATE demo_rag.document SET content=content || ' fixture changed' WHERE id='FI-FW-02:first14:day-14'");
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).isEmpty();
  }

  @Test
  void knowledgeMetadataChangesAndSpeciesGatesCannotBypassTheReviewedSnapshot() throws Exception {
    PostgresqlApprovedCarePlanSources sources = new PostgresqlApprovedCarePlanSources(mapper);
    execute("UPDATE public.adopt_care_source SET active=true, approved_at=CURRENT_TIMESTAMP, approved_by='fixture'");
    assertThat(sources.findApprovedSourceVersions("FI-SW-01")).isEmpty();
    assertThat(sources.findApprovedSourceVersions("FI-SW-02")).isEmpty();
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).hasSize(20);
    execute("UPDATE demo_rag.document SET metadata=jsonb_set(metadata,'{day}','13'::jsonb) "
        + "WHERE id='FI-FW-02:first14:day-14'");
    assertThat(sources.findApprovedSourceVersions(ANIMAL)).isEmpty();
  }

  @Test
  void approvedSuppliesCanRemainUnpricedAndMappingChangesRequireNewApproval() throws Exception {
    PostgresqlApprovedSupplies supplies = new PostgresqlApprovedSupplies(mapper);
    assertThat(supplies.findForAnimal(ANIMAL, new LivingConditions())).isEmpty();
    approveTank();
    Supply tank = supplies.findForAnimal(ANIMAL, new LivingConditions()).get(0);
    assertThat(tank.id).isEqualTo("tank");
    assertThat(tank.mapping).isNull();
    assertThat(tank.baseQuantity).isNull();
    execute("UPDATE public.adopt_animal_supply SET itemid='EST-1',sale_productid='FI-SW-01' " + "WHERE productid='"
        + ANIMAL + "' AND supplyid='tank'");
    assertThat(supplies.findForAnimal(ANIMAL, new LivingConditions())).isEmpty();
    approveTank();
    assertThat(supplies.findForAnimal(ANIMAL, new LivingConditions()).get(0).mapping.itemId).isEqualTo("EST-1");
    execute("UPDATE public.adopt_supply SET name=name || ' changed' WHERE supplyid='tank'");
    assertThat(supplies.findForAnimal(ANIMAL, new LivingConditions())).isEmpty();
  }

  @Test
  void saleCodesDistinguishUnknownFromApprovedAllowedOrDeniedAndInvalidateOnEdit() throws Exception {
    PostgresqlItemSalePolicy sales = new PostgresqlItemSalePolicy(mapper);
    assertThat(sales.statusOf("P")).isEqualTo(Status.UNCONFIRMED);
    execute("UPDATE public.adopt_item_sale_status SET can_sell=true WHERE status_code='P'");
    approveSale();
    assertThat(sales.statusOf("P")).isEqualTo(Status.SELLABLE);
    execute("UPDATE public.adopt_item_sale_status SET can_sell=false,active=true,approved_at=CURRENT_TIMESTAMP,"
        + "approved_by='fixture' WHERE status_code='P'");
    assertThat(sales.statusOf("P")).isEqualTo(Status.UNCONFIRMED);
    approveSale();
    assertThat(sales.statusOf("P")).isEqualTo(Status.NOT_FOR_SALE);
  }

  @Test
  void approvedDatabaseMappingFeedsUnitTotalsAndExplicitCartAdditionWithoutChangingInventory() throws Exception {
    execute("UPDATE public.adopt_animal_supply SET itemid='EST-1',sale_productid='FI-SW-01' " + "WHERE productid='"
        + ANIMAL + "' AND supplyid='tank'");
    approveTank();
    execute("UPDATE public.adopt_item_sale_status SET can_sell=true WHERE status_code='P'");
    approveSale();
    RecommendationService recommendations = mock(RecommendationService.class);
    Result eligible = mock(Result.class);
    when(eligible.contains(ANIMAL)).thenReturn(true);
    when(recommendations.recommend(any())).thenReturn(eligible);
    ItemMapper items = session.getMapper(ItemMapper.class);
    int stock = items.getInventoryQuantity("EST-1");
    SupplyEstimateService estimates = new SupplyEstimateService(recommendations, items,
        Optional.of(new PostgresqlApprovedSupplies(mapper)));
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions()).withSelectedAnimal(ANIMAL);
    MockHttpSession webSession = new MockHttpSession();
    webSession.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    Estimate quote = estimates.quoteUnitPrices(webSession, flow.getRevision(), ANIMAL, Collections.emptySet(),
        Collections.singletonMap("tank", 2)).get();
    assertThat(quote.getCompleteTotal()).isEqualByComparingTo("49.50");
    assertThat(webSession.getAttribute(Cart.SESSION_ATTRIBUTE)).isNull();
    SupplyCartService carts = new SupplyCartService(estimates, items,
        Optional.of(new PostgresqlItemSalePolicy(mapper)));
    Request request = new Request(UUID.randomUUID(), flow.getRevision(), ANIMAL,
        Collections.singletonList(new Selection("tank", "EST-1", new BigDecimal("3"), new BigDecimal("16.50"))));
    assertThat(carts.add(webSession, request).code).isEqualTo(Code.ADDED);
    assertThat(carts.add(webSession, request).code).isEqualTo(Code.ALREADY_ADDED);
    assertThat(((Cart) webSession.getAttribute(Cart.SESSION_ATTRIBUTE)).getSubTotal()).isEqualByComparingTo("49.50");
    session.clearCache();
    assertThat(items.getInventoryQuantity("EST-1")).isEqualTo(stock);
  }

  @Test
  void missingOptionalTablesDoNotCrashProviders() throws Exception {
    execute("ALTER TABLE public.adopt_supply RENAME TO hidden_adopt_supply");
    assertThat(new PostgresqlApprovedSupplies(mapper).findForAnimal(ANIMAL, new LivingConditions())).isEmpty();
    assertThat(independentCatalog().find("", "")).isEmpty();
    execute("ALTER TABLE public.adopt_care_source RENAME TO hidden_adopt_care_source");
    assertThat(new PostgresqlApprovedCarePlanSources(mapper).findApprovedSourceVersions(ANIMAL)).isEmpty();
    execute("ALTER TABLE public.adopt_item_sale_status RENAME TO hidden_adopt_sale_status");
    assertThat(new PostgresqlItemSalePolicy(mapper).statusOf("P")).isEqualTo(Status.UNCONFIRMED);
  }

  @Test
  void catalogDistinguishesDraftsUnmappedAnimalsMissingPricesAndApprovedStock() throws Exception {
    SupplyCatalogService catalog = independentCatalog();
    assertThat(catalog.find("", "")).isEmpty();
    approveTank();
    assertThat(catalog.find("FISH", "수조")).singleElement().satisfies(listing -> {
      assertThat(listing.getItemId()).isNull();
      assertThat(listing.isPurchasable()).isFalse();
    });
    execute("UPDATE adopt_animal_supply SET itemid='EST-1', sale_productid='FI-SW-01' WHERE productid='FI-FW-02'"
        + " AND supplyid='tank'");
    approveTank();
    assertThat(catalog.find("FISH", "수조")).extracting(Listing::getItemId).containsExactly((String) null);

    mapTankToSupply();
    assertThat(catalog.find("DOGS", "검증")).isEmpty();
    assertThat(catalog.find("FISH", "없는이름")).isEmpty();
    assertThat(catalog.find("FISH", "검증")).extracting(Listing::getFailure)
        .containsExactly(Code.SALE_POLICY_UNCONFIRMED);
    execute("UPDATE item SET listprice=NULL WHERE itemid='S-TEST-I'");
    assertThat(catalog.find("", "")).extracting(Listing::getFailure).containsExactly(Code.INVALID_PRICE);
    execute("UPDATE item SET listprice=7.50 WHERE itemid='S-TEST-I'");
    execute("UPDATE inventory SET qty=0 WHERE itemid='S-TEST-I'");
    assertThat(catalog.find("", "")).extracting(Listing::getFailure).containsExactly(Code.OUT_OF_STOCK);
  }

  @Test
  void catalogPostUsesSessionOfferAndKeepsCartInventoryAndAdoptionStateConsistent() throws Exception {
    mapTankToSupply();
    execute("UPDATE adopt_item_sale_status SET can_sell=true WHERE status_code='P'");
    approveSale();
    MockMvc mvc = MockMvcBuilders.standaloneSetup(new SupplyCatalogController(independentCatalog())).build();
    MockHttpSession web = new MockHttpSession();
    AdoptionFlow flow = new AdoptionFlow(new LivingConditions());
    web.setAttribute(AdoptionFlow.SESSION_ATTRIBUTE, flow);
    ItemMapper items = session.getMapper(ItemMapper.class);
    Cart cart = new Cart();
    cart.addItem(items.getCurrentCartItem("EST-1"), true);
    BigDecimal originalTotal = cart.getSubTotal();
    web.setAttribute(Cart.SESSION_ATTRIBUTE, cart);

    String token = catalogOffer(mvc, web);
    assertThat((Map<String, Object>) mvc.perform(post("/catalog/supplies/add").session(new MockHttpSession())
        .param("offerToken", token).param("itemId", "S-TEST-I").param("quantity", "2")).andReturn().getFlashMap())
            .containsEntry("cartFeedback", "상품 정보를 확인할 수 없습니다.");
    for (String invalid : new String[] { "0", "-1", "2147483648", "1.5" }) {
      assertThat((Map<String, Object>) mvc.perform(post("/catalog/supplies/add").session(web).param("offerToken", token)
          .param("itemId", "S-TEST-I").param("quantity", invalid)).andReturn().getFlashMap())
              .containsEntry("cartFeedback", "구매 수량을 다시 확인해 주세요.");
    }
    execute("UPDATE item SET listprice=8.00 WHERE itemid='S-TEST-I'");
    assertThat((Map<String, Object>) mvc.perform(post("/catalog/supplies/add").session(web).param("offerToken", token)
        .param("itemId", "S-TEST-I").param("quantity", "2").param("price", "8.00")).andReturn().getFlashMap())
            .containsEntry("cartFeedback", "상품 가격이 변경되었습니다. 다시 확인해 주세요.");
    execute("UPDATE item SET listprice=7.50 WHERE itemid='S-TEST-I'");
    for (int attempt = 0; attempt < 2; attempt++) {
      assertThat((Map<String, Object>) mvc.perform(post("/catalog/supplies/add").session(web).param("offerToken", token)
          .param("itemId", "S-TEST-I").param("quantity", "2")).andReturn().getFlashMap()).containsEntry("cartAdded",
              true);
    }
    assertThat((Map<String, Object>) mvc.perform(post("/catalog/supplies/add").session(web)
        .param("offerToken", catalogOffer(mvc, web)).param("itemId", "S-TEST-I").param("quantity", "2")).andReturn()
        .getFlashMap()).containsEntry("cartFeedback", "재고가 부족합니다.");
    assertThat(cart.getItemById("S-TEST-I").getQuantity()).isEqualTo(2);
    assertThat(cart.getSubTotal()).isEqualByComparingTo(originalTotal.add(new BigDecimal("15.00")));
    assertThat(items.getInventoryQuantity("S-TEST-I")).isEqualTo(3);
    assertThat(web.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE)).isSameAs(flow);
  }

  private static String catalogOffer(MockMvc mvc, MockHttpSession web) throws Exception {
    return (String) mvc.perform(get("/catalog/supplies").session(web)).andExpect(status().isOk()).andReturn()
        .getModelAndView().getModel().get("offerToken");
  }

  private SupplyCatalogService independentCatalog() {
    return new SupplyCatalogService(mapper, session.getMapper(ItemMapper.class),
        Optional.of(new PostgresqlItemSalePolicy(mapper)));
  }

  private void mapTankToSupply() throws Exception {
    execute("INSERT INTO category (catid) VALUES ('SUP-TEST')");
    execute("INSERT INTO product (productid, category, name) VALUES ('S-TEST-P','SUP-TEST','검증 용품')");
    execute("INSERT INTO item (itemid, productid, listprice, status) VALUES ('S-TEST-I','S-TEST-P',7.50,'P')");
    execute("INSERT INTO inventory VALUES ('S-TEST-I',3)");
    execute("UPDATE adopt_animal_supply SET itemid='S-TEST-I', sale_productid='S-TEST-P' "
        + "WHERE productid IN ('FI-FW-01','FI-FW-02') AND supplyid='tank'");
    execute("UPDATE adopt_animal_supply SET active=true,approved_at=CURRENT_TIMESTAMP,approved_by='fixture' "
        + "WHERE productid IN ('FI-FW-01','FI-FW-02') AND supplyid='tank'");
  }

  private void approveTank() throws Exception {
    execute("UPDATE public.adopt_animal_supply SET active=true,approved_at=CURRENT_TIMESTAMP,approved_by='fixture' "
        + "WHERE productid='" + ANIMAL + "' AND supplyid='tank'");
  }

  private void approveSale() throws Exception {
    execute("UPDATE public.adopt_item_sale_status SET active=true,approved_at=CURRENT_TIMESTAMP,approved_by='fixture' "
        + "WHERE status_code='P'");
  }

  private void execute(String sql) throws Exception {
    try (Statement statement = session.getConnection().createStatement()) {
      statement.execute(sql);
    }
  }
}
