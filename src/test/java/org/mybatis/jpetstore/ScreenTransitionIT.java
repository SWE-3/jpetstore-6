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

import static com.codeborne.selenide.CollectionCondition.size;
import static com.codeborne.selenide.Condition.domAttribute;
import static com.codeborne.selenide.Condition.empty;
import static com.codeborne.selenide.Condition.exactText;
import static com.codeborne.selenide.Condition.exist;
import static com.codeborne.selenide.Condition.text;
import static com.codeborne.selenide.Condition.value;
import static com.codeborne.selenide.Condition.visible;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.$$;
import static com.codeborne.selenide.Selenide.executeJavaScript;
import static com.codeborne.selenide.Selenide.open;
import static com.codeborne.selenide.Selenide.title;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mybatis.jpetstore.UiRegressionSupport.cartLine;
import static org.mybatis.jpetstore.UiRegressionSupport.headerLink;
import static org.mybatis.jpetstore.UiRegressionSupport.money;
import static org.mybatis.jpetstore.UiRegressionSupport.price;
import static org.mybatis.jpetstore.UiRegressionSupport.scalar;
import static org.mybatis.jpetstore.UiRegressionSupport.values;

import com.codeborne.selenide.SelenideElement;
import com.codeborne.selenide.WebDriverRunner;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.By;

/** 격리 Chrome 사용자 흐름 회귀 검사. */
class ScreenTransitionIT {

  @BeforeAll
  static void setupSelenide() {
    UiRegressionSupport.configureBrowser();
  }

  @AfterEach
  void logout() {
    if (WebDriverRunner.hasWebDriverStarted()) {
      SelenideElement element = headerLink("/account/signoff");
      if (element.exists()) {
        element.click();
      }
      com.codeborne.selenide.Selenide.closeWebDriver();
    }
  }

  @Test
  void testAdoptionLivingConditions() {
    open("/catalog");
    $(".site-navigation-inner a[href$='/adopt/conditions']").click();
    $(By.cssSelector(".adopt-content h1")).shouldBe(exactText("나에게 맞는 반려동물 찾기"));
    $("input[name='excludedAnimalIds']").shouldNot(exist);
    $(".adopt-animal").shouldNot(exist);
    $("input[name='preferredCategoryIds'][value='FISH']").should(exist);
    $(By.id("space")).setValue("거실 한쪽");
    // 숫자 필드의 브라우저 정제를 우회해 기존 서버 바인딩 오류를 확인한다.
    executeJavaScript("arguments[0].type = 'text';", $(By.id("careHours")));
    $(By.id("careHours")).setValue("many");
    $(By.id("canWalk")).selectOptionByValue("true");
    $(By.id("hasPets")).selectOptionByValue("false");
    $(By.id("additionalConditions")).setValue("<b>낮에 재택근무</b>");
    $("input[name='preferredCategoryIds'][value='FISH']").setSelected(true);
    $(By.cssSelector(".adopt-content input[type='submit']")).click();

    $(By.id("careHours.errors")).shouldBe(text("0~24 사이의 숫자로 입력"));
    // Chrome이 표시값을 정제하므로 서버가 복원한 HTML 속성도 확인한다.
    $(By.id("careHours")).shouldHave(domAttribute("value", "many")).setValue("0.75");
    $(By.id("space")).shouldHave(value("거실 한쪽"));
    $(By.cssSelector(".adopt-content input[type='submit']")).click();

    $(By.cssSelector(".adopt-content h1")).shouldBe(text("동물 추천"));
    $(By.cssSelector(".adopt-content h2")).shouldBe(text("추천할 수 있는 동물이 없습니다"));
    $$(".adopt-content li").findBy(text("검증된 필수 사육 조건")).should(exist);
    $(By.linkText("생활 조건 수정")).click();
    $(By.id("space")).shouldHave(value("거실 한쪽"));
    $(By.id("careHours")).shouldHave(value("0.75"));
    $(By.id("additionalConditions")).shouldHave(value("<b>낮에 재택근무</b>"));
    assertThat($("input[name='preferredCategoryIds'][value='FISH']").isSelected()).isTrue();
  }

  @Test
  void selectsOnlyEligiblePostgresqlCandidatesAndClearsPhotoAfterChangingAnimal(@TempDir Path temp) throws IOException {
    open("/adopt/conditions");
    $(By.id("space")).setValue("Test room");
    $(By.id("width")).setValue("0.5");
    $(By.id("depth")).setValue("0.4");
    $(By.id("unit")).shouldHave(domAttribute("type", "hidden"), value("m"));
    $(By.id("careHours")).setValue("1");
    $(By.id("canWalk")).selectOptionByValue("false");
    $(By.id("hasPets")).selectOptionByValue("false");
    $("input[name='preferredCategoryIds'][value='FISH']").setSelected(true);
    Path image = temp.resolve("test-room.png");
    ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", image.toFile());
    $("#conditionPhoto").uploadFile(image.toFile());
    $("#conditionPhotoPreview").shouldBe(visible);
    $("#photo-status").shouldHave(text("사진을 선택했습니다. 조건 저장 시 업로드됩니다."));
    $(".adopt-content input[type='submit']").click();

    $(By.linkText("생활 조건 수정")).click();
    $(By.id("width")).shouldHave(value("0.5"));
    $(By.id("depth")).shouldHave(value("0.4"));
    $(By.id("unit")).shouldHave(value("m"));
    $(By.id("careHours")).shouldHave(value("1"));
    assertThat($("input[name='preferredCategoryIds'][value='FISH']").isSelected()).isTrue();
    String originalPhoto = $("#conditionPhotoPreview[src*='/adopt/photo/original/']").shouldBe(visible)
        .getDomAttribute("src");
    $(".adopt-content input[type='submit']").click();

    $$(".adopt-content article").shouldHave(size(2));
    $(".adopt-content article", 0).shouldHave(text("Koi"));
    $(".adopt-content article", 1).shouldHave(text("Angelfish"), text("하루 돌봄 시간"), text("사육 공간 치수"));
    SelenideElement invalidSelection = $("input[name='animalId'][value='FI-FW-01']");
    SelenideElement koi = $$(".adopt-content article h2").findBy(exactText("Koi")).closest("article");
    SelenideElement angelfish = $$(".adopt-content article h2").findBy(exactText("Angelfish")).closest("article");
    koi.shouldHave(text("DB 추천 이유"), text("DB 주의사항 및 추가 확인"));
    angelfish.shouldHave(text("DB 추천 이유"), text("DB 주의사항 및 추가 확인"));
    $$(".adopt-recommendation-explanation").shouldHave(size(0));
    executeJavaScript("arguments[0].value = 'NO-ANIMAL';", invalidSelection);
    koi.$("button[type='submit']").click();
    $(".adopt-content [role='status']").shouldHave(text("현재 추천 목록을 확인한 후 다시 선택해 주세요."));
    $("a[href$='/adopt/photo']").shouldNot(exist);

    $("input[name='animalId'][value='FI-SW-01']").closest("form").$("button[type='submit']").click();
    angelfish.$("[role='status']").shouldHave(exactText("선택한 동물"));
    angelfish.$("a[href$='/adopt/photo']").click();
    $(".adopt-content").shouldHave(text("선택한 동물 · Angelfish"));
    $("#compositeHeading").shouldBe(visible);
    $(".adopt-content section").shouldHave(text("원본 사진이 준비되었습니다."), text("합성 요청"));
    $(".adopt-content img[src^='data:']").shouldNot(exist);
    $(".adopt-content a[href$='/adopt/care-plan']").click();
    $(".care-plan").shouldHave(text("Angelfish"), text("아직 생성된 양육 계획이 없습니다."));
    $(".care-plan a[href$='/adopt/supplies']").click();
    $(".adopt-content").shouldHave(text("Angelfish"));
    $(".adopt-content a[href$='/adopt/care-plan']").click();
    $(".care-plan a[href$='/adopt/photo']").click();
    $(".adopt-content img[src*='/adopt/photo/original/']").shouldBe(visible)
        .shouldHave(domAttribute("src", originalPhoto));
    $("#devicePhoto").uploadFile(image.toFile());
    $("#devicePhoto").closest("form").$("button[type='submit']").click();
    String replacementPhoto = $(".adopt-content img[src*='/adopt/photo/original/']").shouldBe(visible)
        .shouldNotHave(domAttribute("src", originalPhoto)).getDomAttribute("src");

    $("a[href$='/adopt/recommendations']").click();
    angelfish.$("[role='status']").shouldHave(exactText("선택한 동물"));
    angelfish.$("a[href$='/adopt/photo']").click();
    $(".adopt-content img[src*='/adopt/photo/original/']").shouldBe(visible)
        .shouldHave(domAttribute("src", replacementPhoto));

    $("a[href$='/adopt/recommendations']").click();
    $("input[name='animalId'][value='FI-FW-01']").closest("form").$("button[type='submit']").click();
    // 선택 리다이렉트 완료를 기다린 뒤 해당 동물의 사진 단계로 이동한다.
    koi.$("[role='status']").shouldHave(exactText("선택한 동물"));
    koi.$("a[href$='/adopt/photo']").click();
    $(".adopt-content").shouldHave(text("선택한 동물 · Koi"));
    $(".adopt-content img[src*='/adopt/photo/original/']").shouldNot(exist);
    $("form[action$='/adopt/photo/skip'] button").click();
    $(".adopt-content").shouldHave(text("사진과 이미지 합성을 건너뛰었습니다."));
    $(".adopt-content a[href$='/adopt/care-plan']").click();
    $(".care-plan").shouldHave(text("Koi"), text("현재 양육 계획을 생성할 수 없습니다."));
  }

  @Test
  void testOrder() throws Exception {
    enterCatalogAsGuest();
    loginSeedAccount();
    BigDecimal fishPrice = price("EST-20");
    BigDecimal birdPrice = price("EST-18");
    $(By.name("keyword")).setValue("fish");
    $(By.name("searchProducts")).click();
    $$(".search-results a")
        .shouldHave(size(values("SELECT productid FROM product WHERE lower(name) LIKE ?", "%fish%").size()));
    $(".search-results a[href$='productId=FI-FW-02']").click();
    $("#Catalog h1").shouldHave(exactText("금붕어"));
    $("a[href$='/cart/addItem?workingItemId=EST-20']").click();
    $("#Cart h1").shouldHave(exactText("장바구니"));
    animalBrowseLink().click();
    homeCategoryLink("BIRDS").click();
    $("[data-product-id='AV-CB-01']").click();
    $("a[href$='/catalog/viewItem?itemId=EST-18']").click();
    $("a[href$='/cart/addItem?workingItemId=EST-18']").click();
    $("#cart-subtotal").shouldHave(exactText(money(fishPrice.add(birdPrice))));
    $(By.name("EST-20")).setValue("10");
    $(By.name("updateCartQuantities")).click();
    BigDecimal fishTotal = fishPrice.multiply(BigDecimal.TEN);
    cartLine("EST-20").$$("dt").findBy(exactText("상품 합계")).parent().$("dd").shouldHave(exactText(money(fishTotal)));
    $("#cart-subtotal").shouldHave(exactText(money(fishTotal.add(birdPrice))));
    cartLine("EST-18").$("a[href$='/cart/removeItem?workingItemId=EST-18']").click();
    cartLine("EST-18").shouldNot(exist);
    $("#cart-subtotal").shouldHave(exactText(money(fishTotal)));
    $("a[href$='/order/new']").click();
    $("#Catalog h1").shouldHave(exactText("주문 정보"));
    $("#order-demo").shouldHave(text("실제 결제가 이루어지지 않습니다"));
    $(By.name("shippingAddressRequired")).setSelected(true);
    $(By.name("newOrder")).click();
    $("#Catalog h1").shouldHave(exactText("배송지 입력"));
    $(By.name("shipAddress2")).setValue("회귀 검증 배송지");
    $(By.name("newOrder")).click();
    $("#Catalog h1").shouldHave(exactText("주문 확인"));
    $(".order-total strong").shouldHave(exactText(money(fishTotal)));
    $("form:has(input[name='confirmed'][value='true']) button[type='submit']").click();
    $("#Catalog h1").shouldHave(exactText("주문 완료"));
    $(".order-success").shouldHave(exactText("주문이 정상적으로 접수되었습니다."));
    String orderId = extractOrderId($$("#Catalog p strong").findBy(text("주문 번호")).text());
    assertThat(orderId).isNotEmpty();
    assertThat(new BigDecimal(scalar("SELECT totalprice FROM orders WHERE orderid=?", Integer.valueOf(orderId))))
        .isEqualByComparingTo(fishTotal);
    assertThat(scalar("SELECT shipaddr2 FROM orders WHERE orderid=?", Integer.valueOf(orderId))).isEqualTo("회귀 검증 배송지");
    assertThat(scalar("SELECT quantity FROM lineitem WHERE orderid=? AND itemid='EST-20'", Integer.valueOf(orderId)))
        .isEqualTo("10");
    headerLink("/account/edit").click();
    $("#Catalog h1").shouldHave(exactText("회원 정보 수정"));
    $("a[href$='/order/list']").click();
    $("#Content h1").shouldHave(exactText("주문 내역"));
    $("a[href$='/order/view?orderId=" + orderId + "']").click();
    $("#Catalog h1").shouldHave(exactText("주문 상세"));
    assertThat(extractOrderId($$("#Catalog p strong").findBy(text("주문 번호")).text())).isEqualTo(orderId);
    $(".order-total strong").shouldHave(exactText(money(fishTotal)));
    headerLink("/account/signoff").click();
    $("#WelcomeContent").shouldBe(empty);
  }

  @Test
  void testUpdateProfile() throws Exception {
    enterCatalogAsGuest();
    loginSeedAccount();
    headerLink("/account/edit").click();
    $("#Catalog h1").shouldHave(exactText("회원 정보 수정"));
    $("input[name='username']").shouldHave(value("j2ee"));
    $(By.name("phone")).setValue("555-555-5556");
    $(By.name("editAccount")).click();
    $("#Catalog h1").shouldHave(exactText("회원 정보 수정"));
    $("input[name='username']").shouldHave(value("j2ee"));
    $(By.name("phone")).shouldHave(value("555-555-5556"));
    assertThat(scalar("SELECT phone FROM account WHERE userid=?", "j2ee")).isEqualTo("555-555-5556");
  }

  @Test
  void testRegistrationUser() {
    enterCatalogAsGuest();

    // 로그인 화면에서 격리 테스트 계정으로 로그인한다.
    headerLink("/account").click();
    $(".signin-form p").shouldHave(exactText("아이디와 비밀번호를 입력해 주세요."));

    // 회원가입 화면으로 이동한다.
    $("a[href$='/account/new']").click();
    $("#Catalog h1").shouldHave(exactText("회원가입"));

    // 격리 DB에만 새 테스트 회원을 생성한다.
    String userId = String.valueOf(System.currentTimeMillis());
    $(By.name("username")).setValue(userId);
    $(By.name("password")).setValue("password");
    $(By.name("repeatedPassword")).setValue("password");
    $(By.name("firstName")).setValue("Jon");
    $(By.name("lastName")).setValue("MyBatis");
    $(By.name("email")).setValue("jon.mybatis@test.com");
    $(By.name("phone")).setValue("09012345678");
    $(By.name("address1")).setValue("Address1");
    $(By.name("address2")).setValue("Address2");
    $(By.name("city")).setValue("Minato-Ku");
    $(By.name("state")).setValue("Tokyo");
    $(By.name("zip")).setValue("0001234");
    $(By.name("country")).setValue("Japan");
    $(By.name("languagePreference")).selectOption("japanese");
    $(By.name("favouriteCategoryId")).selectOptionByValue("CATS");
    $(By.name("listOption")).setSelected(true);
    $(By.name("bannerOption")).setSelected(true);
    $(By.name("newAccount")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // 로그인 화면에서 격리 테스트 계정으로 로그인한다.
    headerLink("/account").click();
    $(By.name("username")).setValue(userId);
    $(By.name("password")).setValue("password");
    $(By.name("signon")).click();
    $(By.id("WelcomeContent")).shouldBe(text("Welcome Jon!"));

  }

  @Test
  void testSelectItems() {
    enterCatalogAsGuest();
    homeCategoryLink("FISH").click();
    $("#Catalog h1").shouldHave(exactText("어류 둘러보기"));
    $("[data-product-id='FI-SW-01']").click();
    $("#Catalog h1").shouldHave(exactText("엔젤피시"));
    $("a[href$='/catalog/viewItem?itemId=EST-1']").click();
    $("#Catalog h1").shouldHave(exactText("엔젤피시"));
    $(".shop-meta").shouldHave(text("EST-1"), text("FI-SW-01"));
    $(".shop-item-attributes").shouldHave(text("Large"));
    $(".shop-path a[href$='/catalog/viewProduct?productId=FI-SW-01']").click();
    $("#Catalog h1").shouldHave(exactText("엔젤피시"));
    $(".shop-path a[href$='/catalog/viewCategory?categoryId=FISH']").click();
    $("#Catalog h1").shouldHave(exactText("어류 둘러보기"));
    $("#LogoContent a").click();
    $("#home-title").shouldBe(visible);
    $("#WelcomeContent").shouldBe(empty);
  }

  @Test
  void testViewCart() {

    enterCatalogAsGuest();

    // 헤더의 실제 장바구니 링크를 누른다.
    $("#MenuContent a.cart-link").shouldHave(exactText("장바구니")).click();
    $("#Cart h1").shouldHave(exactText("장바구니"));
    $("#empty-cart-title").shouldHave(exactText("장바구니가 비어 있습니다."));

  }

  @Test
  void testViewHelp() {

    enterCatalogAsGuest();

    // 헤더의 실제 도움말 링크를 누른다.
    $("#MenuContent a.help-link").shouldHave(domAttribute("aria-label", "도움말"), exactText("도움말")).click();
    $("main h1").shouldHave(exactText("도움말"));

  }

  @Test
  void testCategoryCardsOnCatalogHome() {
    enterCatalogAsGuest();

    $("#category-title").shouldHave(exactText("어떤 반려동물을 만나고 싶으신가요?"));
    verifyCategoryAndReturn(homeCategoryLink("FISH").shouldHave(exactText("어류 →")), "어류 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("DOGS").shouldHave(exactText("강아지 →")), "강아지 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("CATS").shouldHave(exactText("고양이 →")), "고양이 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("REPTILES").shouldHave(exactText("파충류 →")), "파충류 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("BIRDS").shouldHave(exactText("조류 →")), "조류 둘러보기");
  }

  @Test
  void testCatalogNavigation() {
    enterCatalogAsGuest();

    $$(".site-navigation-inner a").shouldHave(size(3));
    animalBrowseLink().shouldHave(domAttribute("href", "#animal-categories")).click();
    com.codeborne.selenide.Selenide.Wait().until(driver -> Boolean.TRUE
        .equals(executeJavaScript("return location.hash === '#animal-categories' && window.scrollY > 0")));
    $(By.linkText("동물 용품")).click();
    $("#supplies-title").shouldHave(exactText("반려동물 용품"));
    $(".supply-filters a[href*='category=DOGS']").shouldBe(visible).click();
    $(".supply-filters a[href*='category=DOGS']").shouldHave(domAttribute("aria-current", "true"));
    $(".supply-search input[type=search]").setValue("검색결과가없는용품");
    $(".supply-search button").click();
    $(".supply-empty").shouldHave(exactText("조건에 맞는 용품이 없습니다."));
    animalBrowseLink().click();
    $("#animal-categories").shouldBe(visible);
    homeCategoryLink("FISH").click();
    $("#Catalog h1").shouldHave(exactText("어류 둘러보기"));
  }

  @Test
  void testCategoryCardImagesOnCatalogHome() {
    enterCatalogAsGuest();

    verifyCategoryAndReturn(homeCategoryLink("BIRDS").$("img"), "조류 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("FISH").$("img"), "어류 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("DOGS").$("img"), "강아지 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("REPTILES").$("img"), "파충류 둘러보기");
    verifyCategoryAndReturn(homeCategoryLink("CATS").$("img"), "고양이 둘러보기");
  }

  @Test
  void testLogoContent() {
    enterCatalogAsGuest();

    homeCategoryLink("BIRDS").click();
    $("#Catalog h1").shouldHave(exactText("조류 둘러보기"));

    $("#LogoContent a").shouldHave(domAttribute("aria-label", "JPetAIdopt 홈")).click();
    $("#home-title").shouldBe(visible);

    homeCategoryLink("CATS").click();
    $("#Catalog h1").shouldHave(exactText("고양이 둘러보기"));
  }

  private static void loginSeedAccount() {
    headerLink("/account").click();
    $(By.name("username")).setValue("j2ee");
    $(By.name("password")).setValue("j2ee");
    $(By.name("signon")).click();
    $("#WelcomeContent").shouldHave(exactText("Welcome ABC!"));
  }

  private static void enterCatalogAsGuest() {
    open("/");
    $("#entry-title").shouldHave(exactText("반려동물과 함께하는 따뜻한 일상"));
    assertThat(title()).isEqualTo("JPetAIdopt");
    $("#store-entry").shouldHave(exactText("JPetAIdopt 시작하기 →")).click();

    $("#home-title").shouldBe(visible);
    $("#WelcomeContent").shouldBe(empty);
  }

  private static SelenideElement homeCategoryLink(String categoryId) {
    return $(".home-categories a[href*='/catalog/viewCategory'][href$='categoryId=" + categoryId + "']");
  }

  private static SelenideElement animalBrowseLink() {
    return $(".site-navigation-inner a[href$='#animal-categories']");
  }

  private static void verifyCategoryAndReturn(SelenideElement link, String categoryName) {
    link.click();
    $("#Catalog h1").shouldHave(exactText(categoryName));
    $("#LogoContent a").click();
    $("#home-title").shouldBe(visible);
  }

  private static String extractOrderId(String target) {
    Matcher matcher = Pattern.compile("주문 번호\\s+(\\d+)").matcher(target);
    assertThat(matcher.find()).as("화면에 주문 번호가 표시돼야 합니다").isTrue();
    return matcher.group(1);
  }

}
