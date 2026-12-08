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

import static com.codeborne.selenide.Condition.domAttribute;
import static com.codeborne.selenide.Condition.exactText;
import static com.codeborne.selenide.Condition.text;
import static com.codeborne.selenide.Condition.value;
import static com.codeborne.selenide.Condition.visible;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.closeWebDriver;
import static com.codeborne.selenide.Selenide.open;
import static org.mybatis.jpetstore.UiRegressionSupport.cartLine;
import static org.mybatis.jpetstore.UiRegressionSupport.configureBrowser;
import static org.mybatis.jpetstore.UiRegressionSupport.connection;
import static org.mybatis.jpetstore.UiRegressionSupport.money;
import static org.mybatis.jpetstore.UiRegressionSupport.price;
import static org.mybatis.jpetstore.UiRegressionSupport.scalar;

import com.codeborne.selenide.SelenideElement;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 실제 판매 승인이 아닌 명시적 격리 fixture의 용품 화면·장바구니 연결 검사. */
class SupplyCatalogRegressionIT {
  @BeforeAll
  static void setup() {
    configureBrowser();
  }

  @AfterEach
  void closeBrowser() throws Exception {
    closeWebDriver();
    try (Connection db = connection(); Statement sql = db.createStatement()) {
      db.setAutoCommit(false);
      sql.execute("DELETE FROM adopt_animal_supply WHERE supplyid='ui-regression'");
      sql.execute("DELETE FROM adopt_supply WHERE supplyid='ui-regression'");
      sql.execute("DELETE FROM adopt_item_sale_status WHERE status_code='UT'");
      sql.execute("DELETE FROM inventory WHERE itemid='UI-SUP-I'");
      sql.execute("DELETE FROM item WHERE itemid='UI-SUP-I'");
      sql.execute("DELETE FROM product WHERE productid='UI-SUP-P'");
      sql.execute("DELETE FROM category WHERE catid='UI-SUP'");
      db.commit();
    }
  }

  @Test
  void fixtureSuppliesFilterPriceStockAndExplicitCart() throws Exception {
    // 격리 DB에만 독립 fixture를 만들고 검사 종료 시 해당 행만 삭제한다.
    try (Connection db = connection(); Statement sql = db.createStatement()) {
      db.setAutoCommit(false);
      sql.execute("INSERT INTO category(catid) VALUES ('UI-SUP')");
      sql.execute("INSERT INTO product(productid,category,name) VALUES ('UI-SUP-P','UI-SUP','회귀 검증 용품')");
      sql.execute("INSERT INTO item(itemid,productid,listprice,status) VALUES ('UI-SUP-I','UI-SUP-P',27.50,'UT')");
      sql.execute("INSERT INTO inventory(itemid,qty) VALUES ('UI-SUP-I',10)");
      sql.execute("INSERT INTO adopt_supply(supplyid,name,category) VALUES ('ui-regression','회귀 검증 용품','food')");
      sql.execute(
          "INSERT INTO adopt_animal_supply(productid,supplyid,required,base_quantity,source_id,source_version,evidence_text,requires_species_confirmation,sale_productid,itemid,active,approved_at,approved_by) VALUES ('K9-BD-01','ui-regression',true,1,'fixture','1','격리 테스트 전용',false,'UI-SUP-P','UI-SUP-I',true,CURRENT_TIMESTAMP,'fixture')");
      sql.execute(
          "INSERT INTO adopt_animal_supply(productid,supplyid,required,base_quantity,source_id,source_version,evidence_text,requires_species_confirmation,sale_productid,itemid,active,approved_at,approved_by) VALUES ('FI-SW-01','ui-regression',true,1,'fixture','1','격리 테스트 전용',false,'UI-SUP-P','UI-SUP-I',true,CURRENT_TIMESTAMP,'fixture')");
      sql.execute(
          "INSERT INTO adopt_item_sale_status(status_code,can_sell,active,approved_at,approved_by) VALUES ('UT',true,true,CURRENT_TIMESTAMP,'fixture')");
      db.commit();
    }
    open("/catalog/supplies");
    $("#supplies-title").shouldHave(exactText("반려동물 용품"));
    $(".supply-filters a[href*='category=DOGS']").click();
    $(".supply-filters a[href*='category=DOGS']").shouldHave(domAttribute("aria-current", "true"));
    SelenideElement form = $("form.supply-add:has(input[name='itemId'][value='UI-SUP-I'])");
    SelenideElement card = form.closest("article");
    BigDecimal unit = price("UI-SUP-I");
    card.$(".supply-price").shouldHave(exactText(money(unit)));
    card.shouldHave(text("회귀 검증 용품"), text(scalar("SELECT qty FROM inventory WHERE itemid='UI-SUP-I'")));
    card.$(".supply-image").shouldHave(text("이미지 준비 중"));
    form.$("input[name='quantity']").setValue("3");
    form.$("button[type='submit']").click();
    $("[role='status']").shouldHave(text("장바구니"));
    $("a[href$='/cart']").click();
    cartLine("UI-SUP-I").$("input[name='UI-SUP-I']").shouldHave(value("3"));
    cartLine("UI-SUP-I").shouldHave(text(money(unit)), text(money(unit.multiply(new BigDecimal("3")))));
    $("#cart-subtotal").shouldHave(exactText(money(unit.multiply(new BigDecimal("3")))));
    cartLine("UI-SUP-I").$("a[href*='/cart/removeItem']").click();
    $("#empty-cart-title").shouldBe(visible);
    open("/adopt/conditions");
    $("#space").setValue("격리 검증 공간");
    $("#careHours").setValue("1");
    $("#width").setValue("0.5");
    $("#depth").setValue("0.4");
    $("#canWalk").selectOptionByValue("false");
    $("#hasPets").selectOptionByValue("false");
    $("input[name='preferredCategoryIds'][value='FISH']").setSelected(true);
    $(".adopt-content input[type='submit']").click();
    $("input[name='animalId'][value='FI-SW-01']").closest("form").$("button").click();
    $("a[href$='/adopt/photo']").click();
    $("a[href$='/adopt/supplies']").click();
    $("#supplyEstimateForm").shouldHave(text("회귀 검증 용품"), text(money(unit)));
    open("/cart");
    $("#empty-cart-title").shouldBe(visible);
    open("/adopt/supplies");
    $("input[name='additionalQuantity.ui-regression']").setValue("2");
    $("#supplyEstimateForm > button[type='submit']").click();
    $("input[name='additionalQuantity.ui-regression']").shouldHave(value("2"));
    $("#supplyEstimateForm").shouldHave(text(money(unit.multiply(new BigDecimal("3")))));
    $("input[name='cartSupplyIds'][value='ui-regression']").setSelected(true);
    $("#addSelectedSupplies").click();
    $("#Cart h1").shouldHave(exactText("장바구니"));
    cartLine("UI-SUP-I").$("input[name='UI-SUP-I']").shouldHave(value("3"));
    $("#cart-subtotal").shouldHave(exactText(money(unit.multiply(new BigDecimal("3")))));

  }
}
