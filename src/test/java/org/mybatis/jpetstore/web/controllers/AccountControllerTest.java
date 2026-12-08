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
package org.mybatis.jpetstore.web.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import javax.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mybatis.jpetstore.domain.Account;
import org.mybatis.jpetstore.service.AccountService;
import org.mybatis.jpetstore.service.CatalogService;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

/**
 * The Class AccountControllerTest.
 */
@ExtendWith(MockitoExtension.class)
class AccountControllerTest {

  /** The account service. */
  @Mock
  private AccountService accountService;
  /** The catalog service. */
  @Mock
  private CatalogService catalogService;

  /** The account controller. */
  @InjectMocks
  private AccountController accountController;

  /**
   * Signon form returns signon view.
   */
  @Test
  void signonFormReturnsSignonView() {
    assertThat(accountController.signonForm()).isEqualTo("account/SignonForm");
  }

  /**
   * Signon with invalid credentials returns signon view.
   */
  @Test
  void signonWithInvalidCredentialsReturnsSignonView() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    when(accountService.getAccount("bad", "bad")).thenReturn(null);

    String view = accountController.signon("bad", "bad", session, model);

    assertThat(view).isEqualTo("account/SignonForm");
    assertThat(model.asMap()).containsKey("message");
  }

  /**
   * Signon with valid credentials redirects.
   */
  @Test
  void signonWithValidCredentialsRedirects() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    Account account = new Account();
    account.setUsername("j2ee");
    account.setFavouriteCategoryId("FISH");
    when(accountService.getAccount("j2ee", "j2ee")).thenReturn(account);
    when(catalogService.getProductListByCategory("FISH")).thenReturn(List.of());

    String view = accountController.signon("j2ee", "j2ee", session, model);

    assertThat(view).isEqualTo("redirect:/catalog");
  }

  /**
   * New account form returns new account view.
   */
  @Test
  void newAccountFormReturnsNewAccountView() {
    Model model = new ExtendedModelMap();
    String view = accountController.newAccountForm(model);
    assertThat(view).isEqualTo("account/NewAccountForm");
    assertThat(model.asMap()).containsKey("languages");
    assertThat(model.asMap()).containsKey("categories");
  }

  /**
   * Signoff invalidates session and redirects to catalog.
   */
  @Test
  void signoffInvalidatesSessionAndRedirectsToCatalog() {
    HttpSession session = mock(HttpSession.class);

    String view = accountController.signoff(session);

    assertThat(view).isEqualTo("redirect:/catalog");
    verify(session, times(1)).invalidate();
  }

  /**
   * Account session is authenticated with valid account.
   */
  @Test
  void accountSessionIsAuthenticatedWithValidAccount() {
    Account account = new Account();
    account.setUsername("j2ee");
    AccountController.AccountSession session = new AccountController.AccountSession(account, List.of(), true);
    assertThat(session.isAuthenticated()).isTrue();
  }

  /**
   * Account session is not authenticated with null account.
   */
  @Test
  void accountSessionIsNotAuthenticatedWithNullAccount() {
    AccountController.AccountSession session = new AccountController.AccountSession(null, List.of(), true);
    assertThat(session.isAuthenticated()).isFalse();
  }

  /**
   * New account redirects to catalog without logging in.
   */
  @Test
  void newAccountRedirectsToCatalogWithoutLoggingIn() {
    // 가입 후에는 기존 흐름대로 사용자가 직접 로그인한다.
    Account account = validAccount();
    String view = accountController.newAccount(account, account.getPassword(), new ExtendedModelMap());

    assertThat(view).isEqualTo("redirect:/catalog");
  }

  /**
   * Edit account redirects to edit page not catalog.
   */
  @Test
  void editAccountRedirectsToEditPageNotCatalog() {
    // 인증된 회원 자신의 저장 후 수정 화면으로 돌아간다.
    HttpSession session = mock(HttpSession.class);
    Account account = validAccount();
    account.setUsername("j2ee");
    when(session.getAttribute("accountBean"))
        .thenReturn(new AccountController.AccountSession(account, List.of(), true));
    when(accountService.getAccount("j2ee")).thenReturn(account);
    when(catalogService.getProductListByCategory("FISH")).thenReturn(List.of());

    String view = accountController.editAccount(account, account.getPassword(), session, new ExtendedModelMap(),
        new MockHttpServletResponse());

    assertThat(view).isEqualTo("redirect:/account/edit");
  }

  /**
   * Edit account form with session returns edit account view with account.
   */
  @Test
  void editAccountFormWithSessionReturnsEditAccountViewWithAccount() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    Account account = new Account();
    account.setUsername("j2ee");
    AccountController.AccountSession accountSession = new AccountController.AccountSession(account, List.of(), true);
    when(session.getAttribute("accountBean")).thenReturn(accountSession);

    String view = accountController.editAccountForm(session, model);

    assertThat(view).isEqualTo("account/EditAccountForm");
    assertThat(model.asMap().get("account")).isSameAs(account);
    assertThat(model.asMap()).containsKey("languages");
    assertThat(model.asMap()).containsKey("categories");
  }

  /**
   * Edit account form without session returns edit account view without account.
   */
  @Test
  void editAccountFormWithoutSessionRequiresLogin() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    when(session.getAttribute("accountBean")).thenReturn(null);

    String view = accountController.editAccountForm(session, model);

    assertThat(view).isEqualTo("redirect:/account");
    assertThat(model.asMap()).doesNotContainKey("account");
  }

  @Test
  void registrationRejectsEachMissingField() {
    for (String field : List.of("username", "email", "firstName", "lastName", "address1", "city", "state", "zip",
        "country", "phone", "password")) {
      Account account = validAccount();
      new BeanWrapperImpl(account).setPropertyValue(field, " ");
      Model model = new ExtendedModelMap();
      assertThat(accountController.newAccount(account, "fixture-password", model)).as(field)
          .isEqualTo("account/NewAccountForm");
      assertThat(model.asMap()).containsKey("message");
      assertThat(account.getPassword()).isNull();
      verify(accountService, never()).insertAccount(any());
    }
  }

  @Test
  void registrationRejectsValuesLongerThanDatabaseColumns() {
    for (String column : List.of("username:25", "email:80", "firstName:80", "lastName:80", "address1:80", "address2:40",
        "city:80", "state:80", "zip:20", "country:20", "phone:80", "password:25")) {
      String[] spec = column.split(":");
      Account account = validAccount();
      new BeanWrapperImpl(account).setPropertyValue(spec[0], "x".repeat(Integer.parseInt(spec[1]) + 1));
      assertThat(accountController.newAccount(account, account.getPassword(), new ExtendedModelMap())).as(column)
          .isEqualTo("account/NewAccountForm");
      verify(accountService, never()).insertAccount(any());
    }
  }

  @Test
  void registrationRejectsInvalidEmail() {
    for (String email : List.of("invalid", "a@b", "a b@example.com", "a@example.com\n")) {
      Account account = validAccount();
      account.setEmail(email);
      assertThat(accountController.newAccount(account, account.getPassword(), new ExtendedModelMap())).as(email)
          .isEqualTo("account/NewAccountForm");
      verify(accountService, never()).insertAccount(any());
    }
  }

  @Test
  void registrationRejectsPasswordMismatchAndUnknownPreferences() {
    Account account = validAccount();
    assertThat(accountController.newAccount(account, "different", new ExtendedModelMap()))
        .isEqualTo("account/NewAccountForm");
    account = validAccount();
    account.setFavouriteCategoryId("UNKNOWN");
    assertThat(accountController.newAccount(account, account.getPassword(), new ExtendedModelMap()))
        .isEqualTo("account/NewAccountForm");
    account = validAccount();
    account.setLanguagePreference("unknown");
    assertThat(accountController.newAccount(account, account.getPassword(), new ExtendedModelMap()))
        .isEqualTo("account/NewAccountForm");
    verify(accountService, never()).insertAccount(any());
  }

  @Test
  void duplicateRegistrationIsAnInputErrorIncludingConcurrentInsert() {
    Account account = validAccount();
    when(accountService.getAccount(account.getUsername())).thenReturn(account);
    assertThat(accountController.newAccount(account, account.getPassword(), new ExtendedModelMap()))
        .isEqualTo("account/NewAccountForm");
    verify(accountService, never()).insertAccount(any());
    when(accountService.getAccount(account.getUsername())).thenReturn(null);
    account = validAccount();
    doThrow(new DuplicateKeyException("fixture duplicate")).when(accountService).insertAccount(account);
    assertThat(accountController.newAccount(account, account.getPassword(), new ExtendedModelMap()))
        .isEqualTo("account/NewAccountForm");
  }

  @Test
  void editRejectsGuestAndAnotherMembersIdentifier() {
    HttpSession session = mock(HttpSession.class);
    Account account = validAccount();
    assertThat(accountController.editAccount(account, account.getPassword(), session, new ExtendedModelMap(),
        new MockHttpServletResponse())).isEqualTo("redirect:/account");
    Account owner = validAccount();
    owner.setUsername("owner");
    when(session.getAttribute("accountBean")).thenReturn(new AccountController.AccountSession(owner, List.of(), true));
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertThat(accountController.editAccount(account, account.getPassword(), session, new ExtendedModelMap(), response))
        .isEqualTo("common/Error");
    assertThat(response.getStatus()).isEqualTo(403);
    verify(accountService, never()).updateAccount(any());
  }

  @Test
  void editRequiresMatchingNewPasswordAndKeepsStatusFromSession() {
    HttpSession session = mock(HttpSession.class);
    Account owner = validAccount();
    owner.setStatus("OK");
    when(session.getAttribute("accountBean")).thenReturn(new AccountController.AccountSession(owner, List.of(), true));
    Account invalid = validAccount();
    assertThat(accountController.editAccount(invalid, "different", session, new ExtendedModelMap(),
        new MockHttpServletResponse())).isEqualTo("account/EditAccountForm");
    verify(accountService, never()).updateAccount(any());
    Account account = validAccount();
    account.setPassword("");
    account.setStatus("XX");
    when(accountService.getAccount(account.getUsername())).thenReturn(owner);
    when(catalogService.getProductListByCategory("FISH")).thenReturn(List.of());
    assertThat(
        accountController.editAccount(account, "", session, new ExtendedModelMap(), new MockHttpServletResponse()))
            .isEqualTo("redirect:/account/edit");
    assertThat(account.getStatus()).isEqualTo("OK");
    verify(accountService).updateAccount(account);
  }

  private static Account validAccount() {
    Account account = new Account();
    account.setUsername("newuser");
    account.setPassword("fixture-password");
    account.setEmail("fixture@example.invalid");
    account.setFirstName("fixture");
    account.setLastName("fixture");
    account.setAddress1("fixture");
    account.setCity("fixture");
    account.setState("fixture");
    account.setZip("00000");
    account.setCountry("fixture");
    account.setPhone("0000000000");
    account.setLanguagePreference("english");
    account.setFavouriteCategoryId("FISH");
    return account;
  }

}
