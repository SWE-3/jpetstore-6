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

import static com.codeborne.selenide.Browsers.CHROME;
import static com.codeborne.selenide.CollectionCondition.size;
import static com.codeborne.selenide.Condition.domAttribute;
import static com.codeborne.selenide.Condition.empty;
import static com.codeborne.selenide.Condition.exactText;
import static com.codeborne.selenide.Condition.exist;
import static com.codeborne.selenide.Condition.text;
import static com.codeborne.selenide.Condition.value;
import static com.codeborne.selenide.Condition.visible;
import static com.codeborne.selenide.Configuration.baseUrl;
import static com.codeborne.selenide.Configuration.browser;
import static com.codeborne.selenide.Configuration.headless;
import static com.codeborne.selenide.Configuration.timeout;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.$$;
import static com.codeborne.selenide.Selenide.executeJavaScript;
import static com.codeborne.selenide.Selenide.open;
import static com.codeborne.selenide.Selenide.title;
import static org.assertj.core.api.Assertions.assertThat;

import com.codeborne.selenide.SelenideElement;
import com.codeborne.selenide.junit5.ScreenShooterExtension;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.By;

/**
 * Integration tests for screen transition.
 */
@ExtendWith(ScreenShooterExtension.class)
class ScreenTransitionIT {

  /**
   * Setup selenide.
   */
  @BeforeAll
  static void setupSelenide() {
    browser = CHROME;
    headless = true;
    timeout = TimeUnit.SECONDS.toMillis(10);
    baseUrl = "http://127.0.0.1:8080/jpetstore";
  }

  /**
   * Logout.
   */
  @AfterEach
  void logout() {
    SelenideElement element = $(By.linkText("Sign Out"));
    if (element.exists()) {
      element.click();
    }
  }

  @Test
  void testAdoptionLivingConditions() {
    open("/catalog");
    $(By.linkText("JPetAIdopt")).click();
    $(By.cssSelector(".adopt-content h1")).shouldBe(text("생활 조건 입력"));
    $("input[name='excludedAnimalIds']").shouldNot(exist);
    $(".adopt-animal").shouldNot(exist);
    $("input[name='preferredCategoryIds'][value='FISH']").should(exist);
    $(By.id("space")).setValue("거실 한쪽");
    // Bypass the number input only to exercise the server's existing binding-error validation.
    executeJavaScript("arguments[0].type = 'text';", $(By.id("careHours")));
    $(By.id("careHours")).setValue("many");
    $(By.id("canWalk")).selectOptionByValue("true");
    $(By.id("hasPets")).selectOptionByValue("false");
    $(By.id("additionalConditions")).setValue("<b>낮에 재택근무</b>");
    $("input[name='preferredCategoryIds'][value='FISH']").setSelected(true);
    $(By.cssSelector(".adopt-content input[type='submit']")).click();

    $(By.id("careHours.errors")).shouldBe(text("0~24 사이의 숫자로 입력"));
    // Chrome sanitizes a nonnumeric number-input value; verify the server-rendered attribute.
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
    executeJavaScript("arguments[0].value = 'NO-ANIMAL';", invalidSelection);
    koi.$("button[type='submit']").click();
    $(".adopt-content [role='status']").shouldHave(text("현재 추천 목록을 확인한 후 다시 선택해 주세요."));
    $("a[href$='/adopt/photo']").shouldNot(exist);

    $("input[name='animalId'][value='FI-SW-01']").closest("form").$("button[type='submit']").click();
    angelfish.$("[role='status']").shouldHave(exactText("선택한 동물"));
    angelfish.$("a[href$='/adopt/photo']").click();
    $(".adopt-content").shouldHave(text("선택한 동물 · Angelfish"));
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
    // The previous animal's photo link can still exist until the selection redirect completes.
    koi.$("[role='status']").shouldHave(exactText("선택한 동물"));
    koi.$("a[href$='/adopt/photo']").click();
    $(".adopt-content").shouldHave(text("선택한 동물 · Koi"));
    $(".adopt-content img[src*='/adopt/photo/original/']").shouldNot(exist);
  }

  /**
   * Test order.
   */
  @Test
  void testOrder() {

    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");
    $(By.cssSelector("#Content h2")).shouldBe(text("Welcome to JPetStore 6"));

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to sign in page & sign
    $(By.linkText("Sign In")).click();
    $(By.name("username")).setValue("j2ee");
    $(By.name("password")).setValue("j2ee");
    $(By.name("signon")).click();
    $(By.id("WelcomeContent")).shouldBe(text("Welcome ABC!"));

    // Search items
    $(By.name("keyword")).setValue("fish");
    $(By.name("searchProducts")).click();
    $$(By.cssSelector("#Catalog table tr")).shouldHave(size(4));

    // Select item
    $(By.linkText("Fresh Water fish from China")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Goldfish"));

    // Add a item to the cart
    $(By.linkText("Add to Cart")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Shopping Cart"));

    // Add a item to the cart
    $(By.cssSelector("#QuickLinks a:nth-of-type(5)")).click();
    $(By.linkText("AV-CB-01")).click();
    $(By.linkText("EST-18")).click();
    $(By.linkText("Add to Cart")).click();
    $(By.cssSelector("#Cart tr:nth-of-type(4) td")).shouldBe(text("Sub Total: $199.00"));

    // Update quantity
    $(By.name("EST-20")).setValue("10");
    $(By.name("updateCartQuantities")).click();
    $(By.cssSelector("#Catalog tr td:nth-of-type(7)")).shouldBe(text("$55.00"));
    $(By.cssSelector("#Cart tr:nth-of-type(4) td")).shouldBe(text("Sub Total: $248.50"));

    // Remove item
    $(By.cssSelector("#Cart tr:nth-of-type(3) td:nth-of-type(8) a")).click();
    $(By.cssSelector("#Cart tr:nth-of-type(3) td")).shouldBe(text("Sub Total: $55.00"));

    // Checkout cart items
    $(By.linkText("Proceed to Checkout")).click();
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Changing shipping address
    $(By.name("shippingAddressRequired")).click();
    $(By.name("newOrder")).click();
    $(By.cssSelector("#Catalog tr th")).shouldBe(text("Shipping Address"));
    $(By.name("shipAddress2")).setValue("MS UCUP02-207");

    // Confirm order information
    $(By.name("newOrder")).click();
    $(By.cssSelector("#Catalog")).shouldBe(text("Please confirm the information below and then press continue..."));

    // Submit order
    $(By.cssSelector("input.Button[value='Confirm']")).click();
    $(By.cssSelector(".messages li")).shouldBe(text("Thank you, your order has been submitted."));
    String orderId = extractOrderId($(By.cssSelector("#Catalog table tr")).text());

    // Show profile page
    $(By.linkText("My Account")).click();
    $(By.cssSelector("#Catalog h3")).shouldBe(text("User Information"));

    // Show orders
    $(By.linkText("My Orders")).click();
    $(By.cssSelector("#Content h2")).shouldBe(text("My Orders"));

    // Show order detail
    $(By.linkText(orderId)).click();
    assertThat(extractOrderId($(By.cssSelector("#Catalog table tr")).text())).isEqualTo(orderId);

    // Sign out
    $(By.linkText("Sign Out")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

  }

  /**
   * Test update profile.
   */
  @Test
  void testUpdateProfile() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to sign in page & sign
    $(By.linkText("Sign In")).click();
    $(By.name("username")).setValue("j2ee");
    $(By.name("password")).setValue("j2ee");
    $(By.name("signon")).click();
    $(By.id("WelcomeContent")).shouldBe(text("Welcome ABC!"));

    // Show profile page
    $(By.linkText("My Account")).click();
    $(By.cssSelector("#Catalog h3")).shouldBe(text("User Information"));
    $$(By.cssSelector("#Catalog table td")).get(1).shouldBe(text("j2ee"));

    // Edit account
    $(By.name("phone")).setValue("555-555-5556");
    $(By.name("editAccount")).click();
    $(By.cssSelector("#Catalog h3")).shouldBe(text("User Information"));
    $$(By.cssSelector("#Catalog table td")).get(1).shouldBe(text("j2ee"));
    $(By.name("phone")).shouldBe(value("555-555-5556"));
  }

  /**
   * Test registration user.
   */
  @Test
  void testRegistrationUser() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to sign in page & sign
    $(By.linkText("Sign In")).click();
    $(By.cssSelector("#Catalog p")).shouldBe(text("Please enter your username and password."));

    // Move to use registration page
    $(By.linkText("Register Now!")).click();
    $(By.cssSelector("#Catalog h3")).shouldBe(text("User Information"));

    // Create a new user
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
    $(By.name("favouriteCategoryId")).selectOption("CATS");
    $(By.name("listOption")).setSelected(true);
    $(By.name("bannerOption")).setSelected(true);
    $(By.name("newAccount")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to sign in page & sign
    $(By.linkText("Sign In")).click();
    $(By.name("username")).setValue(userId);
    $(By.name("password")).setValue("password");
    $(By.name("signon")).click();
    $(By.id("WelcomeContent")).shouldBe(text("Welcome Jon!"));

  }

  /**
   * Test select items.
   */
  @Test
  void testSelectItems() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to category
    $(By.cssSelector("#SidebarContent a")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Fish"));

    // Move to items
    $(By.linkText("FI-SW-01")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Angelfish"));

    // Move to item detail
    $(By.linkText("EST-1")).click();
    $$(By.cssSelector("#Catalog table tr td")).get(2).shouldBe(text("Large Angelfish"));

    // Back to items
    $(By.linkText("Return to FI-SW-01")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Angelfish"));

    // Back to category
    $(By.linkText("Return to FISH")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Fish"));

    // Back to the top page
    $(By.linkText("Return to Main Menu")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

  }

  /**
   * Test view cart.
   */
  @Test
  void testViewCart() {

    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to cart
    $(By.name("img_cart")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Shopping Cart"));

  }

  /**
   * Test view help.
   */
  @Test
  void testViewHelp() {

    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to help
    $(By.linkText("?")).click();
    $(By.cssSelector("#Content h1")).shouldBe(text("JPetStore Demo"));

  }

  /**
   * Test sidebar content on top page.
   */
  @Test
  void testSidebarContentOnTopPage() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to Fish category
    $(By.cssSelector("#SidebarContent a:nth-of-type(1)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Fish"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Dogs category
    $(By.cssSelector("#SidebarContent a:nth-of-type(2)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Dogs"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Cats category
    $(By.cssSelector("#SidebarContent a:nth-of-type(3)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Cats"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Reptiles category
    $(By.cssSelector("#SidebarContent a:nth-of-type(4)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Reptiles"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Birds category
    $(By.cssSelector("#SidebarContent a:nth-of-type(5)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Birds"));
    $(By.linkText("Return to Main Menu")).click();
  }

  /**
   * Test quick links.
   */
  @Test
  void testQuickLinks() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to Fish category
    $(By.cssSelector("#QuickLinks a:nth-of-type(1)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Fish"));

    // Move to Dogs category
    $(By.cssSelector("#QuickLinks a:nth-of-type(2)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Dogs"));

    // Move to Reptiles category
    $(By.cssSelector("#QuickLinks a:nth-of-type(3)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Reptiles"));

    // Move to Cats category
    $(By.cssSelector("#QuickLinks a:nth-of-type(4)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Cats"));

    // Move to Birds category
    $(By.cssSelector("#QuickLinks a:nth-of-type(5)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Birds"));
  }

  /**
   * Test main image content on top page.
   */
  @Test
  void testMainImageContentOnTopPage() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to Birds category
    $(By.cssSelector("#MainImageContent area:nth-of-type(1)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Birds"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Fish category
    $(By.cssSelector("#MainImageContent area:nth-of-type(2)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Fish"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Dogs category
    $(By.cssSelector("#MainImageContent area:nth-of-type(3)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Dogs"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Reptiles category
    $(By.cssSelector("#MainImageContent area:nth-of-type(4)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Reptiles"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Cats category
    $(By.cssSelector("#MainImageContent area:nth-of-type(5)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Cats"));
    $(By.linkText("Return to Main Menu")).click();

    // Move to Birds category
    $(By.cssSelector("#MainImageContent area:nth-of-type(6)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Birds"));
    $(By.linkText("Return to Main Menu")).click();
  }

  /**
   * Test logo content.
   */
  @Test
  void testLogoContent() {
    // Open the home page
    open("/");
    assertThat(title()).isEqualTo("JPetStore Demo");

    // Move to the top page
    $(By.linkText("Enter the Store")).click();
    $(By.id("WelcomeContent")).shouldBe(empty);

    // Move to Birds category
    $(By.cssSelector("#MainImageContent area:nth-of-type(1)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Birds"));

    // Move to top by clicking logo
    $(By.cssSelector("#LogoContent a")).click();

    // Move to Cats category
    $(By.cssSelector("#MainImageContent area:nth-of-type(5)")).click();
    $(By.cssSelector("#Catalog h2")).shouldBe(text("Cats"));
  }

  /**
   * Extract order id.
   *
   * @param target
   *          the target
   *
   * @return the string
   */
  private static String extractOrderId(String target) {
    Matcher matcher = Pattern.compile("Order #(\\d{4}) .*").matcher(target);
    String orderId = "";
    if (matcher.find()) {
      orderId = matcher.group(1);
    }
    return orderId;
  }

}
