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
package org.mybatis.jpetstore.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.Cart;
import org.mybatis.jpetstore.domain.CartItem;
import org.mybatis.jpetstore.domain.Item;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper.SupplyListingRow;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCartService.Selection;
import org.springframework.stereotype.Service;
import org.springframework.web.util.WebUtils;

@Service
public class SupplyCatalogService {

  private static final Pattern LOCAL_IMAGE = Pattern.compile(
      "<(?:img|image)\\s+src=[\"'](?:/jpetstore)?/images/([a-zA-Z0-9_-]+\\.(?:gif|png|jpg|webp))[\"']",
      Pattern.CASE_INSENSITIVE);
  private static final List<String> ANIMAL_CATEGORIES = Arrays.asList("FISH", "DOGS", "REPTILES", "CATS", "BIRDS");
  private static final Set<String> REFERENCE_PHOTOS = Collections.unmodifiableSet(new LinkedHashSet<>(
      Arrays.asList("bed", "branches", "brush", "cage", "carrier", "cleaning", "enclosure", "filter", "food",
          "food_bowl", "harness", "heat_guard", "heater", "hide", "hygrometer", "lead", "lid", "lighting", "litter",
          "litter_box", "oxygen", "perches", "pump", "quarantine_tank", "salinity", "scratcher", "siphon", "tank",
          "thermometer", "thermostat", "uvb", "water_bowl", "water_test", "water_treatment", "wet_hide")));
  // 종별 제품·성능을 확인하지 못한 참고 사진은 실제 용품 사진처럼 표시하지 않는다.
  private static final Set<String> UNVERIFIED_PHOTOS = new LinkedHashSet<>(
      Arrays.asList("food", "food_bowl", "heater", "lighting", "thermostat", "uvb", "water_test"));

  private final AdoptionDataMapper data;
  private final ItemMapper items;
  private final Optional<ItemSalePolicy> salePolicy;

  public SupplyCatalogService(AdoptionDataMapper data, ItemMapper items, Optional<ItemSalePolicy> salePolicy) {
    this.data = data;
    this.items = items;
    this.salePolicy = salePolicy;
  }

  public List<Listing> find(String category, String search) {
    Map<String, Listing> listings = new LinkedHashMap<>();
    String keyword = search.toLowerCase(Locale.ROOT);
    for (SupplyListingRow row : approvedRows(null)) {
      String key = row.itemId == null ? "supply:" + row.supplyId : "item:" + row.itemId;
      Listing listing = listings.computeIfAbsent(key, ignored -> new Listing(row));
      listing.animalCategories.add(row.animalCategory);
      if (row.specification != null && (category.isEmpty() || category.equals(row.animalCategory))) {
        listing.specifications.add(row.specification);
      }
      listing.matchesSearch |= matches(row.supplyName, keyword) || matches(row.productName, keyword);
    }
    List<Listing> result = new ArrayList<>();
    for (Listing listing : listings.values()) {
      if (listing.matchesSearch && (category.isEmpty() || listing.animalCategories.contains(category))) {
        if (listing.getItemId() != null) {
          SupplyCatalogItem current = items.getSupplyCatalogItem(listing.getItemId());
          listing.failure = validate(listing, current, current == null ? null : current.listPrice, null, 1);
          if (current != null && listing.getProductId().equals(current.productId)) {
            listing.price = current.listPrice != null && current.listPrice.signum() >= 0 ? current.listPrice : null;
            listing.stock = current.inventoryQuantity;
          }
        }
        result.add(listing);
      }
    }
    return result;
  }

  public Code add(HttpSession session, String itemId, String productId, BigDecimal confirmedPrice, int quantity) {
    if (quantity < 1) {
      return Code.INVALID_QUANTITY;
    }
    synchronized (WebUtils.getSessionMutex(session)) {
      SupplyListingRow row = approvedRows(itemId).stream()
          .filter(candidate -> productId.equals(candidate.saleProductId)).findFirst().orElse(null);
      if (row == null) {
        return Code.UNAPPROVED_ITEM;
      }
      SupplyCatalogItem current = items.getSupplyCatalogItem(itemId);
      Cart existing = (Cart) session.getAttribute(Cart.SESSION_ATTRIBUTE);
      Cart cart = existing == null ? new Cart() : existing;
      CartItem inCart = cart.getItemById(itemId);
      long combined = (inCart == null ? 0L : inCart.getQuantity()) + quantity;
      Code failure = validate(new Listing(row), current, confirmedPrice, inCart, combined);
      if (failure != null) {
        return failure;
      }
      if (inCart == null) {
        Item detail = items.getCurrentCartItem(itemId);
        if (!SupplyCartService.sameCatalogItem(detail, current)) {
          return Code.ITEM_CHANGED;
        }
        cart.addItem(detail, true);
      }
      cart.setQuantityByItemId(itemId, (int) combined);
      cart.getItemById(itemId).setInStock(true);
      if (existing == null) {
        session.setAttribute(Cart.SESSION_ATTRIBUTE, cart);
      }
      return Code.ADDED;
    }
  }

  private List<SupplyListingRow> approvedRows(String itemId) {
    return data.hasSupplyTables() ? data.findSupplyListings(itemId) : Collections.emptyList();
  }

  public boolean requiresSupplyValidation(Item item) {
    if (item == null || item.getProduct() == null || item.getProduct().getCategoryId() == null) {
      return false;
    }
    String category = item.getProduct().getCategoryId();
    return "DEMO-SUP".equals(category)
        || (!ANIMAL_CATEGORIES.contains(category) && data.hasSupplyTables() && data.hasSupplyMapping(item.getItemId()));
  }

  public Code validateIncrease(CartItem existing, int quantity) {
    Item item = existing.getItem();
    String itemId = item.getItemId();
    String productId = item.getProduct().getProductId();
    SupplyListingRow row = approvedRows(itemId).stream().filter(candidate -> productId.equals(candidate.saleProductId))
        .findFirst().orElse(null);
    return row == null ? Code.UNAPPROVED_ITEM
        : validate(new Listing(row), items.getSupplyCatalogItem(itemId), item.getListPrice(), existing, quantity);
  }

  private Code validate(Listing listing, SupplyCatalogItem current, BigDecimal confirmedPrice, CartItem inCart,
      long combined) {
    return SupplyCartService.validateCurrent(listing.getProductId(), current,
        new Selection(listing.row.supplyId, listing.getItemId(), null, confirmedPrice), inCart, combined, salePolicy);
  }

  private static boolean matches(String name, String keyword) {
    return name != null && name.toLowerCase(Locale.ROOT).contains(keyword);
  }

  public static final class Listing {
    private final SupplyListingRow row;
    private final Set<String> animalCategories = new LinkedHashSet<>();
    private final Set<String> specifications = new LinkedHashSet<>();
    private boolean matchesSearch;
    private BigDecimal price;
    private Integer stock;
    private Code failure = Code.UNAPPROVED_ITEM;

    private Listing(SupplyListingRow row) {
      this.row = row;
    }

    public String getItemId() {
      return row.itemId;
    }

    public String getProductId() {
      return row.saleProductId;
    }

    public String getName() {
      return row.itemId == null || row.productName == null ? row.supplyName : row.productName;
    }

    public String getCategory() {
      return row.supplyCategory;
    }

    public Set<String> getAnimalCategories() {
      return animalCategories;
    }

    public Set<String> getSpecifications() {
      return specifications;
    }

    public String getDescription() {
      String description = row.itemId == null ? null : row.productDescription;
      return description == null ? null : description.replaceAll("<[^>]*>", "").trim();
    }

    public String getImage() {
      if (row.itemId != null && row.productDescription != null) {
        Matcher image = LOCAL_IMAGE.matcher(row.productDescription);
        if (image.find()) {
          return "/images/" + image.group(1);
        }
      }
      return REFERENCE_PHOTOS.contains(row.supplyId) && !UNVERIFIED_PHOTOS.contains(row.supplyId)
          ? "/images/supply-" + row.supplyId.replace('_', '-') + ".jpg" : null;
    }

    public String getImageNote() {
      String image = getImage();
      if (image == null && UNVERIFIED_PHOTOS.contains(row.supplyId)) {
        return "종별 실제 제품 사진 준비 중 · 설명의 용도와 규격을 확인해 주세요";
      }
      if (!REFERENCE_PHOTOS.contains(row.supplyId) || image == null
          || !image.equals("/images/supply-" + row.supplyId.replace('_', '-') + ".jpg")) {
        return null;
      }
      if ("wet_hide".equals(row.supplyId)) {
        return "덮개형 은신처 설치 예시 · 습도 성능 미확인";
      }
      if (Arrays.asList("branches", "hide", "heat_guard", "lid", "lighting", "perches").contains(row.supplyId)) {
        return "용품 설치 환경 참고 사진";
      }
      return "용품 종류 참고 사진 · 실제 판매품과 다를 수 있음";
    }

    public BigDecimal getPrice() {
      return price;
    }

    public Integer getStock() {
      return stock;
    }

    public Code getFailure() {
      return failure;
    }

    public boolean isPurchasable() {
      return failure == null;
    }

    public boolean isDemo() {
      return "DEMO-SUP".equals(row.productCategory) && row.itemId != null;
    }
  }
}
