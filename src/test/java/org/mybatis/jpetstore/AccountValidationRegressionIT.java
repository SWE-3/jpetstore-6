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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mybatis.jpetstore.UiRegressionSupport.configureBrowser;
import static org.mybatis.jpetstore.UiRegressionSupport.scalar;

import com.codeborne.selenide.Configuration;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 정상 상태를 기대하며, 실제 서버의 입력 검증·인증 결함을 실패로 드러내는 격리 검사. */
class AccountValidationRegressionIT {
  @BeforeAll
  static void setup() {
    configureBrowser();
  }

  @Test
  void registrationRejectsEmptyRequiredFields() throws Exception {
    Map<String, String> form = validForm();
    for (String field : new String[] { "firstName", "lastName", "email", "phone", "address1", "city", "state", "zip",
        "country" })
      form.put(field, "");
    post("/account/new", form);
    assertThat(scalar("SELECT count(*) FROM account WHERE userid=?", form.get("username")))
        .as("필수 정보가 빈 계정은 저장되면 안 됩니다").isEqualTo("0");
  }

  @Test
  void registrationRejectsInvalidEmailAndPasswordMismatch() throws Exception {
    Map<String, String> form = validForm();
    form.put("email", "invalid-email");
    form.put("repeatedPassword", "different");
    post("/account/new", form);
    assertThat(scalar("SELECT count(*) FROM account WHERE userid=?", form.get("username")))
        .as("잘못된 이메일·비밀번호 확인 불일치는 저장되면 안 됩니다").isEqualTo("0");
  }

  @Test
  void duplicateRegistrationReturnsValidationInsteadOfServerError() throws Exception {
    Map<String, String> form = validForm();
    assertThat(post("/account/new", form).statusCode()).isEqualTo(302);
    assertThat(post("/account/new", form).statusCode()).as("중복 계정은 사용자 입력 오류로 안내하고 내부 서버 오류를 반환하면 안 됩니다")
        .isLessThan(500);
  }

  @Test
  void unauthenticatedUpdateCannotChangeAnExistingAccount() throws Exception {
    Map<String, String> form = validForm();
    assertThat(post("/account/new", form).statusCode()).isEqualTo(302);
    form.put("firstName", "unauthorized-change");
    post("/account/edit", form);
    assertThat(scalar("SELECT firstname FROM account WHERE userid=?", form.get("username")))
        .as("인증 세션이 없는 요청은 회원 정보를 변경하면 안 됩니다").isEqualTo("fixture");
  }

  @Test
  void authenticatedMemberCannotModifyAnotherMembersAccount() throws Exception {
    Map<String, String> owner = validForm();
    Map<String, String> victim = validForm();
    assertThat(post("/account/new", owner).statusCode()).isEqualTo(302);
    assertThat(post("/account/new", victim).statusCode()).isEqualTo(302);
    HttpClient client = HttpClient.newBuilder().cookieHandler(new java.net.CookieManager()).build();
    assertThat(post(client, "/account/signon", owner).statusCode()).isEqualTo(302);
    victim.put("firstName", "unauthorized-change");
    assertThat(post(client, "/account/edit", victim).statusCode()).isEqualTo(403);
    assertThat(scalar("SELECT firstname FROM account WHERE userid=?", victim.get("username"))).isEqualTo("fixture");
    assertThat(scalar("SELECT firstname FROM account WHERE userid=?", owner.get("username"))).isEqualTo("fixture");
  }

  @Test
  void invalidMemberEditKeepsSavedProfileAndPassword() throws Exception {
    Map<String, String> form = validForm();
    assertThat(post("/account/new", form).statusCode()).isEqualTo(302);
    HttpClient client = HttpClient.newBuilder().cookieHandler(new java.net.CookieManager()).build();
    assertThat(post(client, "/account/signon", form).statusCode()).isEqualTo(302);
    Map<String, String> invalid = new LinkedHashMap<>(form);
    invalid.put("firstName", "invalid-change");
    invalid.put("email", "invalid");
    invalid.put("password", "changed-fixture");
    invalid.put("repeatedPassword", "mismatch");
    assertThat(post(client, "/account/edit", invalid).statusCode()).isEqualTo(200);
    assertThat(scalar("SELECT firstname FROM account WHERE userid=?", form.get("username"))).isEqualTo("fixture");
    assertThat(post("/account/signon", form).statusCode()).isEqualTo(302);
    assertThat(post("/account/signon", invalid).statusCode()).isEqualTo(200);
  }

  private static Map<String, String> validForm() {
    Map<String, String> form = new LinkedHashMap<>();
    form.put("username", "neg" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
    String password = UUID.randomUUID().toString().substring(0, 24);
    form.put("password", password);
    form.put("repeatedPassword", password);
    form.put("firstName", "fixture");
    form.put("lastName", "fixture");
    form.put("email", "fixture@example.invalid");
    form.put("phone", "0000000000");
    form.put("address1", "fixture");
    form.put("address2", "fixture");
    form.put("city", "fixture");
    form.put("state", "fixture");
    form.put("zip", "00000");
    form.put("country", "fixture");
    form.put("languagePreference", "english");
    form.put("favouriteCategoryId", "CATS");
    return form;
  }

  private static HttpResponse<Void> post(String path, Map<String, String> form) throws Exception {
    return post(HttpClient.newHttpClient(), path, form);
  }

  private static HttpResponse<Void> post(HttpClient client, String path, Map<String, String> form) throws Exception {
    String body = form.entrySet().stream().map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
    HttpRequest request = HttpRequest.newBuilder(URI.create(Configuration.baseUrl + path))
        .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        .POST(HttpRequest.BodyPublishers.ofString(body)).build();
    return client.send(request, HttpResponse.BodyHandlers.discarding());
  }
}
