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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.servlet.http.HttpSession;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mybatis.jpetstore.domain.Account;
import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.domain.Order;
import org.mybatis.jpetstore.service.OrderService;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

/**
 * The Class OrderControllerTest.
 */
@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

  /** The order service. */
  @Mock
  private OrderService orderService;

  /** The order controller. */
  @InjectMocks
  private OrderController orderController;

  /**
   * List orders without auth returns error.
   */
  @Test
  void listOrdersWithoutAuthReturnsError() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    when(session.getAttribute("accountBean")).thenReturn(null);

    String view = orderController.listOrders(session, model);

    assertThat(view).isEqualTo("common/Error");
    assertThat(model.asMap()).containsKey("message");
  }

  /**
   * New order form without auth redirects.
   */
  @Test
  void newOrderFormWithoutAuthRedirects() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    when(session.getAttribute("accountBean")).thenReturn(null);

    String view = orderController.newOrderForm(session, model);

    assertThat(view).isEqualTo("redirect:/account");
  }

  /**
   * New order form with auth and cart returns new order view.
   */
  @Test
  void newOrderFormWithAuthAndCartReturnsNewOrderView() {
    MockHttpSession session = new MockHttpSession();
    Model model = new ExtendedModelMap();

    org.mybatis.jpetstore.domain.Account account = new org.mybatis.jpetstore.domain.Account();
    account.setUsername("j2ee");
    account.setFirstName("ABC");
    account.setLastName("Banner");
    account.setAddress1("901 San Antonio Road");
    account.setAddress2("MS UCUP02-207");
    account.setCity("Palo Alto");
    account.setState("CA");
    account.setZip("94303");
    account.setCountry("USA");
    AccountController.AccountSession accountSession = new AccountController.AccountSession(account, List.of(), true);
    session.setAttribute("accountBean", accountSession);

    Cart cart = new Cart();
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);

    String view = orderController.newOrderForm(session, model);

    assertThat(view).isEqualTo("order/NewOrderForm");
    assertThat(model.asMap().get("order")).isInstanceOf(org.mybatis.jpetstore.domain.Order.class);
    org.mybatis.jpetstore.domain.Order order = (org.mybatis.jpetstore.domain.Order) model.asMap().get("order");
    assertThat(order.getUsername()).isEqualTo("j2ee");
    assertThat(order.getShipAddress1()).isEqualTo("901 San Antonio Road");
    assertThat(model.asMap()).containsKey("creditCardTypes");
    assertThat(session.getAttribute("order")).isSameAs(order);
  }

  /**
   * List orders with auth returns order list.
   */
  @Test
  void listOrdersWithAuthReturnsOrderList() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    org.mybatis.jpetstore.domain.Account account = new org.mybatis.jpetstore.domain.Account();
    account.setUsername("j2ee");
    AccountController.AccountSession accountSession = new AccountController.AccountSession(account, List.of(), true);
    when(session.getAttribute("accountBean")).thenReturn(accountSession);
    when(orderService.getOrdersByUsername("j2ee")).thenReturn(List.of());

    String view = orderController.listOrders(session, model);

    assertThat(view).isEqualTo("order/ListOrders");
    assertThat(model.asMap()).containsKey("orderList");
  }

  /**
   * Confirm order uses billing address from session.
   */
  @Test
  void confirmOrderUsesBillingAddressFromSession() {
    // When the ConfirmOrder form is submitted it only posts confirmed=true.
    // The @ModelAttribute Order is therefore all-null. The controller must use
    // the session order (which has the full billing address) and must NOT
    // overwrite it with the null-filled model attribute.
    MockHttpSession session = new MockHttpSession();
    Model model = new ExtendedModelMap();

    org.mybatis.jpetstore.domain.Order sessionOrder = new org.mybatis.jpetstore.domain.Order();
    sessionOrder.setBillAddress1("901 San Antonio Road");
    sessionOrder.setBillCity("Palo Alto");
    sessionOrder.setBillState("CA");
    sessionOrder.setBillZip("94303");
    sessionOrder.setBillCountry("USA");
    sessionOrder.setBillToFirstName("ABC");
    sessionOrder.setBillToLastName("Banner");
    sessionOrder.setCreditCard("999 9999 9999 9999");
    sessionOrder.setExpiryDate("12/03");
    sessionOrder.setCardType("Visa");

    session.setAttribute("order", sessionOrder);
    Cart existing = new Cart();
    session.setAttribute(Cart.SESSION_ATTRIBUTE, existing);

    // Simulate ConfirmOrder POST: empty @ModelAttribute (all fields null), confirmed=true
    org.mybatis.jpetstore.domain.Order emptyOrder = new org.mybatis.jpetstore.domain.Order();
    String view = orderController.newOrder(emptyOrder, false, true, session, model);

    assertThat(view).isEqualTo("order/ViewOrder");
    assertThat(model.asMap()).containsEntry("message", "Thank you, your order has been submitted.");

    assertThat(orderController.newOrder(new Order(), false, true, session, new ExtendedModelMap()))
        .isEqualTo("common/Error");

    // Verify insertOrder was called exactly once
    verify(orderService, times(1)).insertOrder(any(org.mybatis.jpetstore.domain.Order.class));

    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isInstanceOf(Cart.class).isNotSameAs(existing);

    // The session order must NOT have been overwritten with null
    assertThat(sessionOrder.getBillAddress1()).isEqualTo("901 San Antonio Road");
    assertThat(sessionOrder.getBillCity()).isEqualTo("Palo Alto");
  }

  @Test
  void rejectsCheckoutWhenCartQuantityChangesAfterOrderWasPrepared() {
    MockHttpSession session = new MockHttpSession();
    Cart cart = new Cart();
    Item item = new Item();
    item.setItemId("EST-1");
    item.setListPrice(BigDecimal.TEN);
    cart.addItem(item, true);
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    Order order = new Order();
    order.initOrder(new Account(), cart);
    session.setAttribute("order", order);
    cart.incrementQuantityByItemId(item.getItemId());

    assertThat(orderController.newOrder(new Order(), false, true, session, new ExtendedModelMap()))
        .isEqualTo("common/Error");
    assertThat(session.getAttribute(Cart.SESSION_ATTRIBUTE)).isSameAs(cart);
    assertThat(cart.getItemById(item.getItemId()).getQuantity()).isEqualTo(2);
    verify(orderService, times(0)).insertOrder(any(Order.class));
  }

  @Test
  void concurrentConfirmationsSubmitOnlyOneOrder() throws Exception {
    MockHttpSession session = new MockHttpSession();
    Cart cart = new Cart();
    Item item = new Item();
    item.setItemId("EST-1");
    item.setListPrice(BigDecimal.TEN);
    cart.addItem(item, true);
    session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
    Order order = new Order();
    order.initOrder(new Account(), cart);
    session.setAttribute("order", order);

    CountDownLatch go = new CountDownLatch(1);
    ExecutorService threads = Executors.newFixedThreadPool(2);
    try {
      Callable<String> attempt = () -> {
        go.await();
        return orderController.newOrder(new Order(), false, true, session, new ExtendedModelMap());
      };
      Future<String> first = threads.submit(attempt);
      Future<String> second = threads.submit(attempt);
      go.countDown();
      assertThat(List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS)))
          .containsExactlyInAnyOrder("order/ViewOrder", "common/Error");
      verify(orderService).insertOrder(order);
    } finally {
      threads.shutdownNow();
    }
  }

  /**
   * Shipping form submission does not overwrite billing fields.
   */
  @Test
  void shippingFormSubmissionDoesNotOverwriteBillingFields() {
    // ShippingForm only posts shipping fields (shipToFirstName etc.) + confirmed=false.
    // The billing/payment fields in @ModelAttribute Order are null (not in the form).
    // The controller must NOT overwrite the billing address stored in the session
    // with these null values, or the subsequent insertOrder will fail with a
    // NOT NULL constraint violation on BILLADDR1.
    MockHttpSession session = new MockHttpSession();
    Model model = new ExtendedModelMap();

    org.mybatis.jpetstore.domain.Order sessionOrder = new org.mybatis.jpetstore.domain.Order();
    sessionOrder.setBillAddress1("901 San Antonio Road");
    sessionOrder.setBillCity("Palo Alto");
    sessionOrder.setBillState("CA");
    sessionOrder.setBillZip("94303");
    sessionOrder.setBillCountry("USA");
    sessionOrder.setBillToFirstName("ABC");
    sessionOrder.setBillToLastName("Banner");
    sessionOrder.setCreditCard("999 9999 9999 9999");
    sessionOrder.setExpiryDate("12/03");
    sessionOrder.setCardType("Visa");

    session.setAttribute("order", sessionOrder);

    // Simulate ShippingForm POST: only shipping fields present, billing all null
    org.mybatis.jpetstore.domain.Order shippingFormOrder = new org.mybatis.jpetstore.domain.Order();
    shippingFormOrder.setShipToFirstName("ABC");
    shippingFormOrder.setShipToLastName("Banner");
    shippingFormOrder.setShipAddress1("901 San Antonio Road");
    shippingFormOrder.setShipAddress2("MS UCUP02-207");
    shippingFormOrder.setShipCity("Palo Alto");
    shippingFormOrder.setShipState("CA");
    shippingFormOrder.setShipZip("94303");
    shippingFormOrder.setShipCountry("USA");
    // billing/payment fields left null (not submitted by ShippingForm)

    String view = orderController.newOrder(shippingFormOrder, false, false, session, model);

    assertThat(view).isEqualTo("order/ConfirmOrder");

    // Billing fields in the session order must still have their original values
    assertThat(sessionOrder.getBillAddress1()).isEqualTo("901 San Antonio Road");
    assertThat(sessionOrder.getBillCity()).isEqualTo("Palo Alto");
    assertThat(sessionOrder.getCreditCard()).isEqualTo("999 9999 9999 9999");
    assertThat(sessionOrder.getCardType()).isEqualTo("Visa");

    // Shipping fields must have been updated from the form
    assertThat(sessionOrder.getShipAddress2()).isEqualTo("MS UCUP02-207");
  }

  /**
   * View order without auth redirects.
   */
  @Test
  void viewOrderWithoutAuthRedirects() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    when(session.getAttribute("accountBean")).thenReturn(null);

    String view = orderController.viewOrder(1, session, model);

    assertThat(view).isEqualTo("redirect:/account");
  }

  @Test
  void missingOrderUsesTheSameErrorAsAnotherUsersOrder() {
    MockHttpSession session = new MockHttpSession();
    org.mybatis.jpetstore.domain.Account account = new org.mybatis.jpetstore.domain.Account();
    account.setUsername("j2ee");
    session.setAttribute("accountBean", new AccountController.AccountSession(account, List.of(), true));
    Model model = new ExtendedModelMap();

    assertThat(orderController.viewOrder(1, session, model)).isEqualTo("common/Error");
    assertThat(model.asMap()).containsEntry("message", "You may only view your own orders.").doesNotContainKey("order");
  }

  /**
   * View order with auth and matching username returns view order.
   */
  @Test
  void viewOrderWithAuthAndMatchingUsernameReturnsViewOrder() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    org.mybatis.jpetstore.domain.Account account = new org.mybatis.jpetstore.domain.Account();
    account.setUsername("j2ee");
    AccountController.AccountSession accountSession = new AccountController.AccountSession(account, List.of(), true);
    when(session.getAttribute("accountBean")).thenReturn(accountSession);

    org.mybatis.jpetstore.domain.Order order = new org.mybatis.jpetstore.domain.Order();
    order.setUsername("j2ee");
    when(orderService.getOrder(1)).thenReturn(order);

    String view = orderController.viewOrder(1, session, model);

    assertThat(view).isEqualTo("order/ViewOrder");
    assertThat(model.asMap()).containsEntry("order", order);
  }

  /**
   * View order with auth but different username returns error.
   */
  @Test
  void viewOrderWithAuthButDifferentUsernameReturnsError() {
    HttpSession session = mock(HttpSession.class);
    Model model = new ExtendedModelMap();
    org.mybatis.jpetstore.domain.Account account = new org.mybatis.jpetstore.domain.Account();
    account.setUsername("j2ee");
    AccountController.AccountSession accountSession = new AccountController.AccountSession(account, List.of(), true);
    when(session.getAttribute("accountBean")).thenReturn(accountSession);

    org.mybatis.jpetstore.domain.Order order = new org.mybatis.jpetstore.domain.Order();
    order.setUsername("someoneelse");
    when(orderService.getOrder(1)).thenReturn(order);

    String view = orderController.viewOrder(1, session, model);

    assertThat(view).isEqualTo("common/Error");
    assertThat(model.asMap()).containsEntry("message", "You may only view your own orders.");
  }
}
