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

import java.util.ArrayList;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.CartItem;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.service.CatalogService;
import org.mybatis.jpetstore.service.SupplyCatalogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.WebUtils;

/**
 * The Class CartController.
 */
@Controller
@RequestMapping("/cart")
public class CartController {

  /** The error view. */
  private static final String ERROR_VIEW = "common/Error";

  /** The catalog service. */
  @Autowired
  private CatalogService catalogService;

  @Autowired
  private SupplyCatalogService supplies;

  /**
   * Get cart.
   *
   * @param session
   *          the session
   *
   * @return the cart
   */
  private Cart getCart(HttpSession session) {
    synchronized (WebUtils.getSessionMutex(session)) {
      Cart cart = (Cart) session.getAttribute(Cart.SESSION_ATTRIBUTE);
      if (cart == null) {
        cart = new Cart();
        session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
      }
      return cart;
    }
  }

  /**
   * View cart.
   *
   * @param session
   *          the session
   * @param model
   *          the model
   *
   * @return the string
   */
  @GetMapping({ "", "/" })
  public String viewCart(HttpSession session, Model model) {
    model.addAttribute("cart", getCart(session));
    return "cart/Cart";
  }

  /**
   * Add item to cart.
   *
   * @param workingItemId
   *          the working item id
   * @param session
   *          the session
   * @param model
   *          the model
   *
   * @return the string
   */
  @GetMapping("/addItem")
  public String addItemToCart(@RequestParam(value = "workingItemId", required = false) String workingItemId,
      HttpSession session, Model model) {
    if (workingItemId == null || workingItemId.trim().isEmpty()) {
      model.addAttribute("message", "Invalid item ID: cannot add item to cart.");
      return ERROR_VIEW;
    }
    synchronized (WebUtils.getSessionMutex(session)) {
      Cart cart = getCart(session);
      CartItem existing = cart.getItemById(workingItemId);
      Item item = existing == null ? catalogService.getItem(workingItemId) : existing.getItem();
      if (item == null) {
        model.addAttribute("message", "상품 정보를 확인할 수 없습니다.");
        return ERROR_VIEW;
      }
      if (supplies.requiresSupplyValidation(item)) {
        return "redirect:/catalog/supplies";
      }
      if (existing != null) {
        cart.incrementQuantityByItemId(workingItemId);
      } else {
        boolean isInStock = catalogService.isItemInStock(workingItemId);
        cart.addItem(item, isInStock);
      }
      model.addAttribute("cart", cart);
      return "cart/Cart";
    }
  }

  /**
   * Remove item from cart.
   *
   * @param workingItemId
   *          the working item id
   * @param session
   *          the session
   * @param model
   *          the model
   *
   * @return the string
   */
  @GetMapping("/removeItem")
  public String removeItemFromCart(@RequestParam(value = "workingItemId", required = false) String workingItemId,
      HttpSession session, Model model) {
    if (workingItemId == null || workingItemId.trim().isEmpty()) {
      model.addAttribute("message", "Invalid item ID: cannot remove item from cart.");
      return ERROR_VIEW;
    }
    synchronized (WebUtils.getSessionMutex(session)) {
      Cart cart = getCart(session);
      Item item = cart.removeItemById(workingItemId);
      if (item == null) {
        model.addAttribute("message", "Attempted to remove null CartItem from Cart.");
        return ERROR_VIEW;
      }
      model.addAttribute("cart", cart);
      return "cart/Cart";
    }
  }

  /**
   * Update cart quantities.
   *
   * @param request
   *          the request
   * @param session
   *          the session
   * @param model
   *          the model
   *
   * @return the string
   */
  @PostMapping("/update")
  public String updateCartQuantities(HttpServletRequest request, HttpSession session, Model model) {
    synchronized (WebUtils.getSessionMutex(session)) {
      Cart cart = getCart(session);
      for (CartItem cartItem : new ArrayList<>(cart.getCartItemList())) {
        String itemId = cartItem.getItem().getItemId();
        try {
          int quantity = Integer.parseInt(request.getParameter(itemId));
          if (quantity < 1) {
            cart.removeItemById(itemId);
          } else if (quantity > cartItem.getQuantity() && supplies.requiresSupplyValidation(cartItem.getItem())
              && supplies.validateIncrease(cartItem, quantity) != null) {
            model.addAttribute("message", "현재 가격과 재고로 용품 수량을 늘릴 수 없습니다. 용품 목록에서 다시 확인해 주세요.");
          } else {
            cart.setQuantityByItemId(itemId, quantity);
          }
        } catch (NumberFormatException e) {
          // ignore invalid numeric input on purpose
        }
      }
      model.addAttribute("cart", cart);
      return "cart/Cart";
    }
  }

  /**
   * Check out.
   *
   * @param session
   *          the session
   * @param model
   *          the model
   *
   * @return the string
   */
  @GetMapping("/checkout")
  public String checkOut(HttpSession session, Model model) {
    model.addAttribute("cart", getCart(session));
    return "cart/Checkout";
  }

}
