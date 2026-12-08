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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;

import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.mybatis.jpetstore.domain.Order;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.service.AdoptionAiDispatcher;
import org.mybatis.jpetstore.service.AdoptionPhotoValidator;
import org.mybatis.jpetstore.service.ApprovedSupplies.Mapping;
import org.mybatis.jpetstore.service.ApprovedSupplies.Necessity;
import org.mybatis.jpetstore.service.ApprovedSupplies.Supply;
import org.mybatis.jpetstore.service.CarePlanClient;
import org.mybatis.jpetstore.service.CarePlanService;
import org.mybatis.jpetstore.service.CatalogService;
import org.mybatis.jpetstore.service.LivingConditionsService;
import org.mybatis.jpetstore.service.OrderService;
import org.mybatis.jpetstore.service.PhotoCompositeService;
import org.mybatis.jpetstore.service.PostgresqlVerifiedCareProfiles;
import org.mybatis.jpetstore.service.RecommendationExplanationClient.Explanation;
import org.mybatis.jpetstore.service.RecommendationExplanationStore;
import org.mybatis.jpetstore.service.RecommendationService;
import org.mybatis.jpetstore.service.SavedResultService;
import org.mybatis.jpetstore.service.SupplyCartService;
import org.mybatis.jpetstore.service.SupplyEstimateService;
import org.mybatis.jpetstore.web.controllers.AccountController.AccountSession;
import org.mybatis.jpetstore.web.controllers.AdoptionPhotoController;
import org.mybatis.jpetstore.web.controllers.CarePlanController;
import org.mybatis.jpetstore.web.controllers.LivingConditionsController;
import org.mybatis.jpetstore.web.controllers.OrderController;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockPart;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@EnabledIfEnvironmentVariable(named = "JPETSTORE_P0_DISPOSABLE_DB", matches = "true")
class AdoptionFlowPostgresqlIT {

  private static final String ANIMAL = "FI-SW-01";
  private static final String OTHER = "FI-FW-01";
  private static final String ITEM = "EST-1";
  private static final Map<String, String> SOURCES = Collections.singletonMap("fixture", "1");

  enum PhotoPath {
    SKIP, SUCCESS, FAILURE, RUNNING
  }

  @Test
  void skipsPhotoAndOrdersSelectedSupply() throws Exception {
    carriesOneSessionFromConditionsToCartAndOrder(PhotoPath.SKIP);
  }

  @Test
  void retainsUploadedPhotoOnFirstSelectionAndAcceptsFixtureComposite() throws Exception {
    carriesOneSessionFromConditionsToCartAndOrder(PhotoPath.SUCCESS);
  }

  @Test
  void proceedsToPlanAndCartAfterCompositeFailure() throws Exception {
    carriesOneSessionFromConditionsToCartAndOrder(PhotoPath.FAILURE);
  }

  @Test
  void pendingCompositeAllowsOnlyTextStorage() throws Exception {
    carriesOneSessionFromConditionsToCartAndOrder(PhotoPath.RUNNING);
  }

  private void carriesOneSessionFromConditionsToCartAndOrder(PhotoPath path) throws Exception {
    String url = System.getenv("JPETSTORE_DB_URL");
    assertThat(url).startsWith("jdbc:postgresql:");
    SqlSessionFactoryBean bean = new SqlSessionFactoryBean();
    bean.setDataSource(
        new DriverManagerDataSource(url, System.getenv("JPETSTORE_DB_USER"), System.getenv("JPETSTORE_DB_PASSWORD")));
    bean.setTransactionFactory(new JdbcTransactionFactory());
    bean.setTypeAliasesPackage("org.mybatis.jpetstore.domain");
    SqlSessionFactory factory = bean.getObject();
    for (Class<?> mapper : Arrays.asList(CategoryMapper.class, ProductMapper.class, CareProfileMapper.class,
        AccountMapper.class, ItemMapper.class, OrderMapper.class, SequenceMapper.class, LineItemMapper.class,
        SavedResultMapper.class)) {
      factory.getConfiguration().addMapper(mapper);
    }

    try (SqlSession db = factory.openSession(false)) {
      assertThat(db.getConnection().getAutoCommit()).isFalse();
      try {
        verifyFlow(path, db);
      } finally {
        db.rollback(true);
      }
    }
  }

  private void verifyFlow(PhotoPath path, SqlSession db) throws Exception {
    ItemMapper items = db.getMapper(ItemMapper.class);
    ProductMapper products = db.getMapper(ProductMapper.class);
    RecommendationService recommendations = new RecommendationService(products,
        Optional.of(new PostgresqlVerifiedCareProfiles(db.getMapper(CareProfileMapper.class))));
    LivingConditionsService conditionsService = new LivingConditionsService(
        new CatalogService(db.getMapper(CategoryMapper.class), items, products));
    AdoptionPhotoValidator validator = new AdoptionPhotoValidator("png", 4096, 100, 10);
    RecommendationExplanationStore explanations = mock(RecommendationExplanationStore.class);
    LivingConditionsController conditions = new LivingConditionsController(conditionsService, recommendations,
        validator, explanations);
    PhotoCompositeService composites = new PhotoCompositeService(recommendations, validator);
    AdoptionPhotoController photos = new AdoptionPhotoController(recommendations, validator, composites,
        mock(AdoptionAiDispatcher.class));
    CarePlanService plans = new CarePlanService(conditionsService, recommendations, Optional.of(id -> SOURCES));

    MockHttpSession session = new MockHttpSession();
    ExtendedModelMap form = new ExtendedModelMap();
    conditions.showConditions(session, form);
    String token = (String) form.get("csrfToken");
    byte[] png = image();
    saveConditions(conditions, session, token, path == PhotoPath.SUCCESS ? png : null);
    assertThat(recommendations.recommend(flow(session).getConditions()).getCandidates())
        .extracting(candidate -> candidate.getProduct().getProductId()).containsExactlyInAnyOrder(ANIMAL, OTHER);
    Explanation explanation = new Explanation(ANIMAL, "fixture reason", Collections.emptyList(), SOURCES);
    when(explanations.finishedExplanations(session, flow(session).getRevision()))
        .thenReturn(Collections.singletonMap(ANIMAL, explanation));
    select(conditions, session, token, ANIMAL);

    PhotoCompositeJob.Ticket ticket = null;
    if (path == PhotoPath.SKIP) {
      photos.skip(request(session, token), new RedirectAttributesModelMap());
      assertThat(flow(session).isPhotoSkipped()).isTrue();
    } else {
      if (path == PhotoPath.FAILURE || path == PhotoPath.RUNNING) {
        MockHttpServletRequest upload = request(session, token);
        upload.setContentType("multipart/form-data");
        upload.addPart(photoPart(png));
        photos.upload(upload, new RedirectAttributesModelMap());
      }
      assertThat(photoBytes(flow(session))).isEqualTo(png);
      MockHttpServletResponse denied = new MockHttpServletResponse();
      photos.original(flow(session).getPhoto().getId().toString(), new MockHttpServletRequest(), denied);
      assertThat(denied.getStatus()).isEqualTo(404);
      PhotoCompositeJob job = composites
          .start(session, flow(session).getRevision(), ANIMAL, flow(session).getPhoto().getId()).get();
      ticket = composites.claim(session, job.getTicket().jobId).get().ticket;
      assertThat(composites.find(new MockHttpSession(), ticket.jobId)).isEmpty();
      if (path == PhotoPath.SUCCESS) {
        assertThat(composites.complete(session, ticket, "image/png", png)).isTrue();
      } else if (path == PhotoPath.FAILURE) {
        assertThat(composites.fail(session, ticket)).isTrue();
        assertThat(photoBytes(flow(session))).isEqualTo(png);
        assertThat(flow(session).getSelectedAnimalId()).isEqualTo(ANIMAL);
      }
    }

    UUID revision = flow(session).getRevision();
    Supply buy = supply("buy", new Mapping(ITEM, ANIMAL));
    Supply owned = supply("owned", null);
    SupplyEstimateService estimates = new SupplyEstimateService(recommendations, items,
        Optional.of((id, input) -> Arrays.asList(buy, owned)));
    SavedResultService history = new SavedResultService(db.getMapper(SavedResultMapper.class), plans, estimates, items,
        "P"::equals);
    session.setAttribute("accountBean", new AccountSession(
        db.getMapper(AccountMapper.class).getAccountByUsername("j2ee"), Collections.emptyList(), true));
    assertThatThrownBy(() -> history.save(session, revision.toString(), "absent", null, false))
        .isInstanceOf(SavedResultService.InvalidResult.class);
    CarePlanClient.Request planRequest = plans.start(session, revision, ANIMAL).get();
    CarePlanController planPage = new CarePlanController(plans, mock(AdoptionAiDispatcher.class));
    ExtendedModelMap running = new ExtendedModelMap();
    assertThat(planPage.show(request(session, token), new MockHttpServletResponse(), running,
        new RedirectAttributesModelMap())).isEqualTo("adopt/CarePlan");
    assertThat(running).containsEntry("carePlanState", "RUNNING").doesNotContainKey("days");
    List<CarePlanClient.Day> days = IntStream.rangeClosed(1, 14)
        .mapToObj(day -> new CarePlanClient.Day(day, Arrays.asList("fixture action", "<b>fixture</b>")))
        .collect(Collectors.toList());
    CarePlanClient.Plan plan = new CarePlanClient.Plan(Collections.singletonList("fixture preparation"), days,
        Collections.emptyList(), SOURCES);
    CarePlanClient stub = input -> new CarePlanClient.Response(input.requestId, input.flowRevision, input.productId,
        plan);
    CarePlanClient.Response answer = stub.generate(planRequest);
    MockHttpSession foreign = new MockHttpSession();
    assertThat(plans.complete(foreign, answer)).isFalse();
    assertThat(plans.complete(session, answer)).isTrue();
    assertThat(plans.find(session, revision, ANIMAL).get().plan.days).hasSize(14);
    assertThat(plans.find(session, revision, ANIMAL).get().plan.preparation).containsExactly("fixture preparation");

    ExtendedModelMap published = new ExtendedModelMap();
    MockHttpServletResponse planPageResponse = new MockHttpServletResponse();
    assertThat(planPage.show(request(session, token), planPageResponse, published, new RedirectAttributesModelMap()))
        .isEqualTo("adopt/CarePlan");
    assertThat(planPageResponse.getHeader("Cache-Control")).isEqualTo("no-store");
    assertThat(published).containsEntry("carePlanState", "SUCCEEDED").containsEntry("days", days)
        .containsEntry("preparation", plan.preparation).containsEntry("professionalChecks", plan.professionalChecks)
        .containsEntry("sourceVersions", SOURCES).containsEntry("planId", planRequest.requestId);
    if (path == PhotoPath.SUCCESS) {
      assertThat(published).containsEntry("imageId", ticket.jobId);
    } else {
      assertThat(published).doesNotContainKey("imageId");
    }

    assertThat(estimates.estimate(foreign, revision, ANIMAL, Collections.emptySet())).isEmpty();
    SupplyEstimateService.Estimate estimate = estimates
        .estimate(session, revision, ANIMAL, Collections.singleton("owned")).get();
    assertThat(estimate.lines.get(0).purchaseQuantity).isEqualTo(2);
    assertThat(estimate.lines.get(1).purchaseQuantity).isZero();
    assertThat(estimate.completeTotal).isEqualByComparingTo("33.00");
    assertThat(estimates.estimate(session, revision, ANIMAL, Collections.emptySet()).get().completeTotal).isNull();

    String planId = planRequest.requestId.toString();
    boolean withImage = path == PhotoPath.SUCCESS;
    String imageId = withImage ? ticket.jobId.toString() : null;
    assertThatThrownBy(
        () -> history.save(session, revision.toString(), UUID.randomUUID().toString(), imageId, withImage))
            .isInstanceOf(SavedResultService.InvalidResult.class);
    assertThatThrownBy(() -> history.save(session, revision.toString(), planId, "outdated", true))
        .isInstanceOf(SavedResultService.InvalidResult.class);
    long saved = history.save(session, revision.toString(), planId, imageId, withImage);
    assertThat(history.save(session, revision.toString(), planId, imageId, withImage)).isEqualTo(saved);
    assertThat(history.list(session, 1)).extracting(row -> row.id).contains(saved);
    assertThat(history.detail(session, saved).snapshot).contains("fixture preparation", "fixture reason", ANIMAL);
    assertThat(history.content(history.detail(session, saved))).containsKeys("conditions", "recommendations", "plan",
        "supplies");
    if (withImage) {
      assertThat(history.image(session, saved).imageData).isEqualTo(png);
    } else {
      assertThatThrownBy(() -> history.image(session, saved)).isInstanceOf(SavedResultService.NotFound.class);
    }
    assertThatThrownBy(() -> history.detail(foreign, saved)).isInstanceOf(SavedResultService.SignInRequired.class);
    foreign.setAttribute("accountBean", new AccountSession(
        db.getMapper(AccountMapper.class).getAccountByUsername("ACID"), Collections.emptyList(), true));
    assertThat(history.list(foreign, 1)).isEmpty();
    assertThatThrownBy(() -> history.detail(foreign, saved)).isInstanceOf(SavedResultService.NotFound.class);
    assertThatThrownBy(() -> history.image(foreign, saved)).isInstanceOf(SavedResultService.NotFound.class);
    assertThatThrownBy(() -> history.delete(foreign, saved)).isInstanceOf(SavedResultService.NotFound.class);

    SupplyCartService carts = new SupplyCartService(estimates, items, Optional.of("P"::equals));
    SupplyCartService.Request add = new SupplyCartService.Request(UUID.randomUUID(), revision, ANIMAL, Collections
        .singletonList(new SupplyCartService.Selection("buy", ITEM, BigDecimal.ONE, new BigDecimal("16.50"))));
    int before = items.getInventoryQuantity(ITEM);
    assertThat(carts.add(foreign, add).code).isNotEqualTo(SupplyCartService.Code.ADDED);
    assertThat(carts.add(session, add).code).isEqualTo(SupplyCartService.Code.ADDED);
    assertThat(carts.add(session, add).code).isEqualTo(SupplyCartService.Code.ALREADY_ADDED);
    Cart cart = (Cart) session.getAttribute(Cart.SESSION_ATTRIBUTE);
    assertThat(cart.getSubTotal()).isEqualByComparingTo("16.50");
    assertThat(cart.getItemById(ITEM).getQuantity()).isEqualTo(1);
    assertThat(items.getInventoryQuantity(ITEM)).isEqualTo(before);

    if (path == PhotoPath.SKIP) {
      OrderService orders = new OrderService(items, db.getMapper(OrderMapper.class), db.getMapper(SequenceMapper.class),
          db.getMapper(LineItemMapper.class));
      Order order = new Order();
      order.initOrder(db.getMapper(AccountMapper.class).getAccountByUsername("j2ee"), cart);
      OrderController checkout = new OrderController();
      ReflectionTestUtils.setField(checkout, "orderService", orders);
      session.setAttribute("order", order);
      assertThat(checkout.newOrder(new Order(), false, true, session, new ExtendedModelMap()))
          .isEqualTo("order/ViewOrder");
      assertThat(checkout.newOrder(new Order(), false, true, session, new ExtendedModelMap()))
          .isEqualTo("common/Error");
      assertThat(orders.getOrder(order.getOrderId()).getLineItems()).hasSize(1);
      assertThat(items.getInventoryQuantity(ITEM)).isEqualTo(before - 1);
    }

    select(conditions, session, token, OTHER);
    assertThat(flow(session).getSelectedAnimalId()).isEqualTo(OTHER);
    assertThat(flow(session).getPhoto()).isNull();
    if (ticket != null) {
      assertThat(composites.find(session, ticket.jobId)).isEmpty();
      assertThat(composites.complete(session, ticket, "image/png", png)).isFalse();
    }
    assertThat(plans.find(session, revision, ANIMAL)).isEmpty();
    assertThat(plans.complete(session, answer)).isFalse();
    assertThat(estimates.estimate(session, revision, ANIMAL, Collections.emptySet())).isEmpty();
    assertThat(carts.add(session, add).code).isNotIn(SupplyCartService.Code.ADDED,
        SupplyCartService.Code.ALREADY_ADDED);
    assertThat(cart.getItemById(ITEM).getQuantity()).isEqualTo(1);

    UUID previous = flow(session).getRevision();
    saveConditions(conditions, session, token, null);
    assertThat(flow(session).getRevision()).isNotEqualTo(previous);
    assertThat(flow(session).getSelectedAnimalId()).isNull();
    assertThatThrownBy(() -> history.save(session, revision.toString(), planId, imageId, withImage))
        .isInstanceOf(SavedResultService.InvalidResult.class);
    String storedSnapshot = history.detail(session, saved).snapshot;
    try (java.sql.PreparedStatement update = db.getConnection()
        .prepareStatement("UPDATE item SET listprice=93.5, status='X' WHERE itemid=?")) {
      update.setString(1, ITEM);
      assertThat(update.executeUpdate()).isOne();
    }
    try (java.sql.PreparedStatement update = db.getConnection()
        .prepareStatement("UPDATE inventory SET qty=137 WHERE itemid=?")) {
      update.setString(1, ITEM);
      assertThat(update.executeUpdate()).isOne();
    }
    db.clearCache();
    Map<String, Object> refreshed = history.content(history.detail(session, saved));
    assertThat(refreshed.get("supplies").toString()).contains("93.5", "stock=137", "NOT_FOR_SALE");
    assertThat(history.detail(session, saved).snapshot).isEqualTo(storedSnapshot);
    MockHttpSession signedInAgain = new MockHttpSession();
    signedInAgain.setAttribute("accountBean", session.getAttribute("accountBean"));
    session.invalidate();
    assertThat(history.detail(signedInAgain, saved).snapshot).contains("fixture preparation");
    history.delete(signedInAgain, saved);
    assertThatThrownBy(() -> history.detail(signedInAgain, saved)).isInstanceOf(SavedResultService.NotFound.class);
    assertThatThrownBy(() -> history.image(signedInAgain, saved)).isInstanceOf(SavedResultService.NotFound.class);
    assertThatThrownBy(() -> history.delete(signedInAgain, saved)).isInstanceOf(SavedResultService.NotFound.class);
  }

  private static void saveConditions(LivingConditionsController controller, MockHttpSession session, String token,
      byte[] png) {
    LivingConditions input = new LivingConditions();
    input.setSpace("fixture room");
    input.setWidth(BigDecimal.ONE);
    input.setDepth(BigDecimal.ONE);
    input.setUnit("m");
    input.setCareHours(BigDecimal.ONE);
    input.setCanWalk(false);
    input.setHasPets(false);
    input.setHasAllergy(false);
    input.setHasYoungChild(false);
    input.setNeedsQuiet(false);
    MockHttpServletRequest request = request(session, token);
    if (png != null) {
      request.setContentType("multipart/form-data");
      request.addPart(photoPart(png));
    }
    assertThat(controller.saveConditions(input, new BeanPropertyBindingResult(input, "livingConditions"), token,
        request, new ExtendedModelMap(), new RedirectAttributesModelMap()))
            .isEqualTo("redirect:/adopt/recommendations");
  }

  private static void select(LivingConditionsController controller, MockHttpSession session, String token, String id) {
    controller.selectAnimal(id, flow(session).getRevision().toString(), token, request(session, token),
        new RedirectAttributesModelMap());
    assertThat(flow(session).getSelectedAnimalId()).isEqualTo(id);
  }

  private static MockHttpServletRequest request(MockHttpSession session, String token) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setSession(session);
    request.addParameter("csrfToken", token);
    if (flow(session) != null) {
      request.addParameter("revision", flow(session).getRevision().toString());
    }
    return request;
  }

  private static AdoptionFlow flow(MockHttpSession session) {
    return (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
  }

  private static Supply supply(String id, Mapping mapping) {
    return new Supply(id, ANIMAL, "fixture", null, true, "fixture", "1", Necessity.REQUIRED, 2, mapping);
  }

  private static MockPart photoPart(byte[] png) {
    MockPart part = new MockPart("photo", "fixture.png", png) {
      @Override
      public void delete() {
        // The fixture stores its contents in memory.
      }
    };
    part.getHeaders().setContentType(org.springframework.http.MediaType.IMAGE_PNG);
    return part;
  }

  private static byte[] photoBytes(AdoptionFlow flow) throws Exception {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    flow.getPhoto().writeTo(output);
    return output.toByteArray();
  }

  private static byte[] image() throws Exception {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", output);
    return output.toByteArray();
  }
}
