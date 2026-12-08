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

import static com.codeborne.selenide.Selenide.$;
import static org.assertj.core.api.Assertions.assertThat;

import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.SelenideElement;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 격리 DB와 실제 화면을 비교하는 Chrome 회귀 테스트의 공통 준비. */
final class UiRegressionSupport {

  private UiRegressionSupport() {
  }

  static void configureBrowser() {
    assertThat(System.getenv("JPETSTORE_P0_DISPOSABLE_DB")).as("회원·주문을 쓰는 화면 검사는 명시적으로 지정한 격리 DB에서만 실행합니다")
        .isEqualTo("true");
    assertThat(System.getenv("JPETSTORE_DB_URL")).startsWith("jdbc:postgresql:");
    Configuration.browser = "chrome";
    Configuration.headless = true;
    Configuration.timeout = 10000;
    Configuration.screenshots = false;
    Configuration.savePageSource = false;
    Configuration.baseUrl = System.getProperty("jpetstore.test.baseUrl",
        "http://127.0.0.1:" + System.getProperty("cargo.servlet.port", "8080") + "/jpetstore");
  }

  static Connection connection() throws Exception {
    assertThat(System.getenv("JPETSTORE_P0_DISPOSABLE_DB")).isEqualTo("true");
    return DriverManager.getConnection(System.getenv("JPETSTORE_DB_URL"), System.getenv("JPETSTORE_DB_USER"),
        System.getenv("JPETSTORE_DB_PASSWORD"));
  }

  static List<String> values(String sql, Object... parameters) throws Exception {
    try (Connection db = connection()) {
      db.setReadOnly(true);
      try (PreparedStatement query = db.prepareStatement(sql)) {
        for (int i = 0; i < parameters.length; i++) {
          query.setObject(i + 1, parameters[i]);
        }
        try (ResultSet result = query.executeQuery()) {
          List<String> values = new ArrayList<>();
          while (result.next()) {
            values.add(result.getString(1));
          }
          return values;
        }
      }
    }
  }

  static String scalar(String sql, Object... parameters) throws Exception {
    List<String> result = values(sql, parameters);
    assertThat(result).as("DB 조회 결과는 한 행이어야 합니다").hasSize(1);
    return result.get(0);
  }

  static BigDecimal price(String itemId) throws Exception {
    return new BigDecimal(scalar("SELECT listprice FROM item WHERE itemid=?", itemId));
  }

  static String money(BigDecimal amount) {
    return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
  }

  static SelenideElement headerLink(String suffix) {
    return $("#MenuContent a[href$='" + suffix + "']");
  }

  static SelenideElement cartLine(String itemId) {
    return $("[data-item-id='" + itemId + "']");
  }
}
