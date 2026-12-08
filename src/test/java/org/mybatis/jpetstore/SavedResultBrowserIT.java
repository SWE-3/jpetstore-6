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

import static com.codeborne.selenide.Condition.exist;
import static com.codeborne.selenide.Condition.text;
import static com.codeborne.selenide.Condition.visible;
import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.closeWebDriver;
import static com.codeborne.selenide.Selenide.open;
import static com.codeborne.selenide.Selenide.refresh;
import static com.codeborne.selenide.Selenide.sleep;
import static org.assertj.core.api.Assertions.assertThat;

import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.WebDriverRunner;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Requires the isolated approved FI-FW-02 fixture and local FastAPI stub described in the FR-08 handoff. */
@EnabledIfEnvironmentVariable(named = "JPETSTORE_FR08_BROWSER", matches = "true")
class SavedResultBrowserIT {
  @Test
  void savesThenReopensAfterSignInAndDeletes() {
    Configuration.headless = true;
    Configuration.browser = "chrome";
    Configuration.baseUrl = System.getProperty("jpetstore.test.baseUrl", "http://127.0.0.1:8080/jpetstore");
    try {
      login();
      open("/adopt/conditions");
      $("#space").setValue("FR08 isolated room");
      $("#width").setValue("2");
      $("#depth").setValue("2");
      $("#careHours").setValue("2");
      $("#canWalk").selectOptionByValue("false");
      $("#hasPets").selectOptionByValue("false");
      $(".adopt-content input[type=submit]").click();
      $("input[name=animalId][value=FI-FW-02]").closest("form").$("button").click();
      $("a[href$='/adopt/photo']").shouldBe(visible).click();
      $("a[href$='/adopt/care-plan']").shouldBe(visible).click();
      $("form[action$='/generate'] button").click();
      for (int attempt = 0; attempt < 12 && !$("form[action$='/history']").exists(); attempt++) {
        sleep(500);
        refresh();
      }
      $("form[action$='/history'] button").shouldBe(visible, Duration.ofSeconds(10)).click();
      $("main").shouldHave(text("FR08 isolated room"), text("14일차"));
      String savedUrl = WebDriverRunner.url();
      assertThat(savedUrl).matches(".*/adopt/history/[0-9]+");
      open("/account/signoff");
      open(savedUrl);
      $("[name=signon]").should(exist);
      login();
      open("/account/edit");
      $("a[href$='/adopt/history']").click();
      $("a[href$='" + savedUrl.substring(savedUrl.lastIndexOf("/adopt")) + "']").click();
      $("main").shouldHave(text("FR08 isolated room"), text("14일차"));
      $("details summary").click();
      $("form[action$='/delete'] button").click();
      $("main").shouldHave(text("저장 결과를 삭제했습니다."));
      open(savedUrl);
      $("main").shouldHave(text("저장 결과를 찾을 수 없습니다."));
    } finally {
      closeWebDriver();
    }
  }

  private static void login() {
    open("/account/");
    $("input[name=username]").setValue(System.getenv("JPETSTORE_FR08_TEST_USER"));
    $("input[name=password]").setValue(System.getenv("JPETSTORE_FR08_TEST_PASSWORD"));
    $("[name=signon]").click();
    $("a[href$='/account/edit']").should(exist);
  }
}
