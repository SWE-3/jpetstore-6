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
package org.mybatis.jpetstore;

import static com.codeborne.selenide.Condition.checked;
import static com.codeborne.selenide.Condition.disabled;
import static com.codeborne.selenide.Condition.domAttribute;
import static com.codeborne.selenide.Condition.enabled;
import static com.codeborne.selenide.Condition.exactText;
import static com.codeborne.selenide.Condition.exactValue;
import static com.codeborne.selenide.Condition.exist;
import static com.codeborne.selenide.Condition.text;
import static com.codeborne.selenide.Condition.value;
import static com.codeborne.selenide.Condition.visible;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.$$;
import static com.codeborne.selenide.Selenide.Wait;
import static com.codeborne.selenide.Selenide.closeWebDriver;
import static com.codeborne.selenide.Selenide.executeJavaScript;
import static com.codeborne.selenide.Selenide.open;
import static com.codeborne.selenide.Selenide.refresh;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mybatis.jpetstore.UiRegressionSupport.cartLine;
import static org.mybatis.jpetstore.UiRegressionSupport.configureBrowser;
import static org.mybatis.jpetstore.UiRegressionSupport.connection;
import static org.mybatis.jpetstore.UiRegressionSupport.headerLink;
import static org.mybatis.jpetstore.UiRegressionSupport.money;
import static org.mybatis.jpetstore.UiRegressionSupport.price;
import static org.mybatis.jpetstore.UiRegressionSupport.scalar;
import static org.mybatis.jpetstore.UiRegressionSupport.values;

import com.codeborne.selenide.SelenideElement;

import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.Keys;
import org.openqa.selenium.chrome.ChromeDriver;

/** 최신 화면의 실제 사용자 동작과 격리 PostgreSQL 저장 결과를 함께 확인한다. */
class ServiceRegressionIT {
  @BeforeAll
  static void setup() {
    configureBrowser();
  }

  @AfterEach
  void closeBrowser() {
    closeWebDriver();
  }

  @Test
  void allAnimalCardsImagesItemsPricesAndStockMatchDatabase() throws Exception {
    int products = 0;
    int items = 0;
    for (String category : List.of("FISH", "DOGS", "REPTILES", "CATS", "BIRDS")) {
      open("/catalog/viewCategory?categoryId=" + category);
      List<String> ids = values("SELECT productid FROM product WHERE category=? ORDER BY productid", category);
      assertThat($$("[data-product-id]").attributes("data-product-id")).containsExactlyInAnyOrderElementsOf(ids);
      for (String product : ids) {
        SelenideElement card = $("[data-product-id='" + product + "']");
        loadedImage(card.$("img"));
        card.click();
        $("#Catalog h1").shouldBe(visible);
        List<String> itemIds = values("SELECT itemid FROM item WHERE productid=? ORDER BY itemid", product);
        for (String item : itemIds) {
          $("a[href$='itemId=" + item + "']").click();
          $(".shop-meta").shouldHave(text(product), text(item));
          $(".shop-price").shouldHave(exactText(money(price(item))));
          String quantity = scalar("SELECT qty FROM inventory WHERE itemid=?", item);
          $(".shop-stock").shouldHave(text(quantity));
          loadedImage($(".breed-photo img"));
          items++;
          open("/catalog/viewProduct?productId=" + product);
        }
        products++;
        open("/catalog/viewCategory?categoryId=" + category);
      }
    }
    assertThat(products).isEqualTo(26);
    assertThat(items).isEqualTo(Integer.parseInt(scalar(
        "SELECT count(*) FROM item i JOIN product p ON i.productid=p.productid WHERE p.category IN ('FISH','DOGS','REPTILES','CATS','BIRDS')")));
  }

  @Test
  void searchResultsAndEmptyStateUseActualCatalog() throws Exception {
    open("/catalog");
    $("input[name='keyword']").setValue("fish");
    $("[name='searchProducts']").click();
    $$(".search-results a").shouldHave(com.codeborne.selenide.CollectionCondition
        .size(values("SELECT productid FROM product WHERE lower(name) LIKE '%fish%'").size()));
    SelenideElement goldfish = $(".search-results a[href*='productId=FI-FW-02']");
    goldfish.$("strong").shouldHave(exactText("금붕어"));
    goldfish.$(".search-description").shouldHave(text("담수"));
    for (SelenideElement image : $$(".search-results img"))
      loadedImage(image);
    $("body").shouldNotHave(text("loading=\"lazy\" />"));
    $("input[name='keyword']").setValue("regression-no-result-20261208");
    $("[name='searchProducts']").click();
    $(".search-results").shouldNot(exist);
    $("#Catalog").shouldHave(text("검색 결과가 없습니다"));
  }

  @Test
  void cartQuantitySameItemRemovalAndRefreshPreserveCalculatedAmounts() throws Exception {
    open("/cart");
    $("#empty-cart-title").shouldBe(visible);
    open("/catalog/viewItem?itemId=EST-1");
    $("a[href$='/cart/addItem?workingItemId=EST-1']").click();
    open("/catalog/viewItem?itemId=EST-1");
    $("a[href$='/cart/addItem?workingItemId=EST-1']").click();
    cartLine("EST-1").$("input[name='EST-1']").shouldHave(value("2"));
    open("/catalog/viewItem?itemId=EST-2");
    $("a[href$='/cart/addItem?workingItemId=EST-2']").click();
    cartLine("EST-1").$("input").setValue("3");
    $("[name='updateCartQuantities']").click();
    BigDecimal total = price("EST-1").multiply(new BigDecimal("3")).add(price("EST-2"));
    $("#cart-subtotal").shouldHave(exactText(money(total)));
    refresh();
    $("#cart-subtotal").shouldHave(exactText(money(total)));
    cartLine("EST-1").$("input").shouldHave(value("3"));
    cartLine("EST-1").$("a[href*='/cart/removeItem']").click();
    $("#cart-subtotal").shouldHave(exactText(money(price("EST-2"))));
    cartLine("EST-2").$("a[href*='/cart/removeItem']").click();
    $("#empty-cart-title").shouldBe(visible);
  }

  @Test
  void accountRegistrationKoreanPersistencePasswordAndSameAddressOrder() throws Exception {
    String user = "ui" + System.currentTimeMillis();
    String oldPassword = java.util.UUID.randomUUID().toString().substring(0, 24);
    String newPassword = java.util.UUID.randomUUID().toString().substring(0, 24);
    open("/account/new");
    field("username", user);
    field("password", oldPassword);
    field("repeatedPassword", oldPassword);
    field("firstName", "회귀");
    field("lastName", "검증");
    field("email", "ui@example.invalid");
    field("phone", "010-0000-0000");
    field("address1", "서울 테스트로");
    field("address2", "격리 주소");
    field("city", "서울");
    field("state", "서울");
    field("zip", "00000");
    field("country", "대한민국");
    $("[name='favouriteCategoryId']").selectOptionByValue("CATS");
    $("[name='newAccount']").click();
    $("#home-title").shouldBe(visible);
    assertThat(scalar("SELECT firstname FROM account WHERE userid=?", user)).isEqualTo("회귀");
    login(user, "invalid");
    $(".messages").shouldBe(visible);
    login(user, oldPassword);
    headerLink("/account/edit").shouldHave(exactText("내 정보")).click();
    field("firstName", "수정한 이름");
    field("phone", "010-1111-2222");
    field("address2", "변경한 상세 주소");
    $("[name='favouriteCategoryId']").selectOptionByValue("DOGS");
    $("[name='languagePreference']").selectOptionByValue("japanese");
    $("[name='listOption']").setSelected(true);
    $("[name='bannerOption']").setSelected(true);
    submitAndWait($("[name='editAccount']"));
    assertThat(scalar("SELECT firstname FROM account WHERE userid=?", user)).isEqualTo("수정한 이름");
    assertThat(scalar("SELECT addr2 FROM account WHERE userid=?", user)).isEqualTo("변경한 상세 주소");
    assertThat(scalar("SELECT favcategory FROM profile WHERE userid=?", user)).isEqualTo("DOGS");
    headerLink("/account/signoff").click();
    login(user, oldPassword);
    headerLink("/account/edit").click();
    $("[name='firstName']").shouldHave(value("수정한 이름"));
    field("password", newPassword);
    field("repeatedPassword", newPassword);
    submitAndWait($("[name='editAccount']"));
    headerLink("/account/signoff").click();
    login(user, oldPassword);
    $(".messages").shouldBe(visible);
    login(user, newPassword);
    headerLink("/account/edit").shouldBe(visible);
    open("/catalog/viewItem?itemId=EST-1");
    $("a[href$='/cart/addItem?workingItemId=EST-1']").click();
    $("a[href$='/order/new']").click();
    $("[name='shippingAddressRequired']").setSelected(false);
    field("creditCard", "4111111111111111");
    field("expiryDate", "12/2030");
    $("[name='newOrder']").click();
    $("#Catalog h1").shouldHave(exactText("주문 확인"));
    $("input[name='confirmed']").shouldHave(value("true"));
    $("form:has(input[name='confirmed']) button").click();
    $(".order-success").shouldBe(visible);
    String id = scalar("SELECT orderid FROM orders WHERE userid=?", user);
    assertThat(scalar("SELECT shipaddr2 FROM orders WHERE orderid=?", Integer.valueOf(id))).isEqualTo("변경한 상세 주소");
    assertThat(scalar("SELECT billaddr2 FROM orders WHERE orderid=?", Integer.valueOf(id))).isEqualTo("변경한 상세 주소");
    assertThat(new BigDecimal(scalar("SELECT totalprice FROM orders WHERE orderid=?", Integer.valueOf(id))))
        .isEqualByComparingTo(price("EST-1"));
    assertThat(scalar("SELECT itemid FROM lineitem WHERE orderid=?", Integer.valueOf(id))).isEqualTo("EST-1");
    open("/order/list");
    $("a[href$='orderId=" + id + "']").click();
    $("#Catalog").shouldHave(text("주문 번호 " + id), text("EST-1"));
    headerLink("/account/signoff").shouldHave(exactText("로그아웃")).click();
    open("/order/list");
    $(".shop-empty h1").shouldHave(exactText("요청을 완료할 수 없습니다"));
    $("a[href$='orderId=" + id + "']").shouldNot(exist);
    open("/order/new");
    $("#signin-title").shouldHave(exactText("로그인"));
  }

  @Test
  void preferenceCardsSupportKeyboardMultipleValuesAndPhotoValidation(@TempDir Path temp) throws Exception {
    open("/adopt/conditions");
    $("input[value='FISH'][name='preferredCategoryIds']").closest("label").click();
    SelenideElement dogs = $("input[value='DOGS'][name='preferredCategoryIds']");
    dogs.sendKeys(Keys.SPACE);
    dogs.shouldBe(checked);
    $("#category-status").shouldHave(text("어류"), text("강아지"));
    dogs.sendKeys(Keys.SPACE);
    dogs.shouldNotBe(checked);
    $("#category-status").shouldNotHave(text("강아지"));
    $("#hasPets").selectOptionByValue("true");
    $("#petKinds").shouldBe(enabled).shouldHave(domAttribute("required"));
    $("#hasPets").selectOptionByValue("false");
    $("#petKinds").shouldBe(disabled);
    Path textFile = temp.resolve("invalid.txt");
    Files.writeString(textFile, "not a photo");
    $("#conditionPhoto").uploadFile(textFile.toFile());
    $("#photo-status").shouldHave(text("허용 형식과 최대 용량"));
    Path empty = temp.resolve("empty.png");
    Files.write(empty, new byte[0]);
    $("#conditionPhoto").uploadFile(empty.toFile());
    $("#photo-status").shouldHave(text("사진을 읽을 수 없습니다"));
    Path oversized = temp.resolve("large.png");
    int max = Integer.parseInt($("#conditionPhoto").getAttribute("data-max-bytes"));
    try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(oversized.toFile(), "rw")) {
      file.setLength(max + 1L);
    }
    $("#conditionPhoto").uploadFile(oversized.toFile());
    $("#photo-status").shouldHave(text("허용 형식과 최대 용량"));
    Path image = temp.resolve("room.png");
    ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", image.toFile());
    $("#conditionPhoto").uploadFile(image.toFile());
    loadedImage($("#conditionPhotoPreview"));
    $("#removeConditionPhoto").setSelected(true);
    $("#conditionPhotoPreview").shouldNotBe(visible);
    $("#removeConditionPhoto").setSelected(false);
    $("#photo-status").shouldHave(text("사진 삭제를 취소"));
    field("space", "거실");
    field("careHours", "1");
    field("width", "0.5");
    field("depth", "0.4");
    $("#canWalk").selectOptionByValue("false");
    $(".adopt-content input[type='submit']").click();
    $("body").shouldNotHave(text("loading=\"lazy\" />"));
    $("input[name='animalId'][value='FI-SW-01']").closest("form").$("button").click();
    $("a[href$='/adopt/photo']").click();
    $("#cameraPhoto").shouldHave(domAttribute("capture", "environment"));
    $("#devicePhoto").uploadFile(image.toFile());
    $("#devicePhoto").closest("form").$("button[type='reset']").click();
    $("#devicePhoto").shouldHave(exactValue(""));
    $("#devicePhoto").uploadFile(textFile.toFile());
    $("#devicePhoto").closest("form").$("button[type='submit']").click();
    $(".adopt-content [role='status']").shouldBe(visible);
    $(".adopt-content img[src*='/adopt/photo/original/']").shouldNot(exist);
    $("#devicePhoto").uploadFile(image.toFile());
    $("#devicePhoto").closest("form").$("button[type='submit']").click();
    loadedImage($("img[src*='/adopt/photo/original/']"));
    $("#openConsent").click();
    $("#consentDialog").shouldBe(visible);
    $("#closeConsent").click();
    $("#consentDialog").shouldNotBe(visible);
    $("#openConsent").click();
    $("#consentDialog input[name='consent']").setSelected(true);
    $("#consentDialog button[type='submit']").click();
    Wait().until(driver -> {
      refresh();
      return $(".adopt-content").text().contains("합성에 실패했습니다");
    });
    loadedImage($("img[src*='/adopt/photo/original/']"));
    $("form[action$='/adopt/photo/cancel'] button").click();
    $("img[src*='/adopt/photo/original/']").shouldNot(exist);
    $("form[action$='/adopt/photo/skip'] button").click();
    $(".adopt-content").shouldHave(text("사진과 이미지 합성을 건너뛰었습니다"));
  }

  @Test
  void majorPagesRemainUsableAtFiveViewportWidths() {
    login("j2ee", "j2ee");
    headerLink("/account/edit").shouldBe(visible);
    open("/catalog/viewItem?itemId=EST-1");
    $("a[href$='/cart/addItem?workingItemId=EST-1']").click();
    open("/adopt/conditions");
    field("space", "반응형 검증 공간");
    field("careHours", "1");
    field("width", "0.5");
    field("depth", "0.4");
    $("#canWalk").selectOptionByValue("false");
    $("#hasPets").selectOptionByValue("false");
    $("input[name='preferredCategoryIds'][value='FISH']").setSelected(true);
    $(".adopt-content input[type='submit']").click();
    $("input[name='animalId'][value='FI-SW-01']").closest("form").$("button").click();
    $("a[href$='/adopt/photo']").shouldBe(visible);
    for (int width : List.of(1920, 1440, 1280, 768, 390)) {
      ((ChromeDriver) com.codeborne.selenide.WebDriverRunner.getWebDriver()).executeCdpCommand(
          "Emulation.setDeviceMetricsOverride",
          Map.of("width", width, "height", 1100, "deviceScaleFactor", 1, "mobile", false));
      for (String page : List.of("/", "/catalog", "/catalog/viewCategory?categoryId=DOGS",
          "/catalog/viewProduct?productId=K9-BD-01", "/catalog/viewItem?itemId=EST-6", "/catalog/supplies", "/cart",
          "/account", "/account/new", "/account/edit", "/order/new", "/adopt/conditions", "/adopt/recommendations",
          "/adopt/photo", "/adopt/care-plan", "/adopt/supplies", "/help.html")) {
        open(page);
        assertThat(((Number) executeJavaScript("return innerWidth")).intValue()).isEqualTo(width);
        assertThat((Boolean) executeJavaScript(
            "const controls=[...document.querySelectorAll('button,input:not([type=hidden]):not([type=checkbox]):not([type=radio]),select,textarea')].filter(e=>e.getClientRects().length).map(e=>e.getBoundingClientRect());return !controls.some((a,i)=>controls.some((b,j)=>i<j && Math.min(a.right,b.right)-Math.max(a.left,b.left)>2 && Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top)>2))"))
                .as("%s / %dpx 입력창과 버튼 겹침", page, width).isTrue();
        assertThat((Boolean) executeJavaScript("return document.documentElement.scrollWidth <= innerWidth + 1"))
            .as("%s / %dpx 문서 가로 넘침", page, width).isTrue();
        for (SelenideElement image : $$("img"))
          if (image.isDisplayed())
            loadedImage(image);
        for (SelenideElement input : $$(
            "input:not([type=hidden]):not([type=checkbox]):not([type=radio]),select,textarea")) {
          if (input.isDisplayed()) {
            input.scrollIntoView(false);
            assertThat((Boolean) executeJavaScript(
                "const r=arguments[0].getBoundingClientRect();return r.left>=-1 && r.right<=innerWidth+1", input))
                    .as("%s / %dpx 입력창 접근", page, width).isTrue();
          }
        }
        if (page.equals("/adopt/conditions")) {
          $("#space").sendKeys("접근성");
          assertThat(executeJavaScript("return document.activeElement.id").toString()).isEqualTo("space");
          assertThat(executeJavaScript("return getComputedStyle(document.activeElement).outlineStyle").toString())
              .isNotEqualTo("none");
        }
      }
    }
  }

  @Test
  void approvedFixturePlanUsesRagOrShowsUnavailableWithoutAiConfiguration() throws Exception {
    // 실제 승인 데이터와 구분되는 격리 fixture만 임시 승인한다.
    try (java.sql.Connection db = connection(); java.sql.Statement sql = db.createStatement()) {
      sql.execute("UPDATE adopt_care_profile SET approved_at=CURRENT_TIMESTAMP WHERE productid='K9-BD-01'");
      sql.execute(
          "UPDATE adopt_care_source SET active=true,approved_at=CURRENT_TIMESTAMP,approved_by='ui-fixture' WHERE productid='K9-BD-01' AND care_flow_status='available'");
    }
    try {
      open("/adopt/conditions");
      field("space", "격리 검증 공간");
      field("careHours", "1");
      $("#canWalk").selectOptionByValue("false");
      $("#hasPets").selectOptionByValue("false");
      $("input[name='preferredCategoryIds'][value='DOGS']").setSelected(true);
      $(".adopt-content input[type='submit']").click();
      $("input[name='animalId'][value='K9-BD-01']").closest("form").$("button").click();
      $("a[href$='/adopt/photo']").click();
      $("a[href$='/adopt/care-plan']").click();
      $("form[action$='/adopt/care-plan/generate'] button").click();
      if (System.getenv("JPETSTORE_AI_BASE_URL") != null) {
        Wait().until(driver -> {
          refresh();
          return $$(".care-plan-day").size() == 14;
        });
        $$(".care-plan-day h3").shouldHave(com.codeborne.selenide.CollectionCondition.size(14));
        $(".care-plan-day h3").shouldHave(exactText("1일차"));
        $$(".care-plan-day h3").last().shouldHave(exactText("14일차"));
        $(".care-plan").shouldHave(text("Bulldog"));
      } else {
        Wait().until(driver -> {
          refresh();
          return $(".care-plan").text().contains("현재 승인된 근거로 양육 계획을 제공할 수 없습니다");
        });
        $(".care-plan-day").shouldNot(exist);
      }
    } finally {
      try (java.sql.Connection db = connection(); java.sql.Statement sql = db.createStatement()) {
        sql.execute("UPDATE adopt_care_profile SET approved_at=NULL WHERE productid='K9-BD-01'");
        sql.execute(
            "UPDATE adopt_care_source SET active=false,approved_at=NULL,approved_by=NULL WHERE productid='K9-BD-01' AND approved_by='ui-fixture'");
      }
    }
  }

  private static void field(String name, String value) {
    $("[name='" + name + "']").setValue(value);
  }

  private static void login(String user, String password) {
    open("/account");
    field("username", user);
    field("password", password);
    submitAndWait($("[name='signon']"));
  }

  private static void submitAndWait(SelenideElement button) {
    org.openqa.selenium.WebElement previousPage = $("html").toWebElement();
    button.click();
    Wait().until(org.openqa.selenium.support.ui.ExpectedConditions.stalenessOf(previousPage));
  }

  private static void loadedImage(SelenideElement image) {
    image.shouldBe(visible).scrollIntoView(false);
    Wait().until(driver -> Boolean.TRUE
        .equals(executeJavaScript("return arguments[0].complete && arguments[0].naturalWidth > 0", image)));
  }
}
