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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper;
import org.mybatis.jpetstore.mapper.AdoptionDataMapper.SupplyListingRow;
import org.mybatis.jpetstore.mapper.ItemMapper;

class SupplyCatalogPhotoTest {

  @Test
  void suppliesWithoutProductImagesUseBundledReferencePhotos() {
    SupplyListingRow row = row("water_bowl");
    assertThat(listing(row).getImage()).isEqualTo("/images/supply-water-bowl.jpg");
    row.itemId = "demo-item";
    row.saleProductId = "demo-product";
    row.productDescription = "가상 상품";
    assertThat(listing(row).getImage()).isEqualTo("/images/supply-water-bowl.jpg");
  }

  @Test
  void anExplicitLocalProductImageTakesPriority() {
    SupplyListingRow row = row("food");
    row.itemId = "real-item";
    row.saleProductId = "real-product";
    row.productDescription = "<img src=\"/jpetstore/images/actual-food.jpg\">실제 상품";
    assertThat(listing(row).getImage()).isEqualTo("/images/actual-food.jpg");
    assertThat(listing(row).getImageNote()).isNull();
    row.productDescription = "<img src=\"https://example.com/tracker.jpg\">";
    assertThat(listing(row).getImage()).isNull();
  }

  @Test
  void unknownOrUnsafeSupplyIdsDoNotConstructImagePaths() {
    assertThat(listing(row("unknown")).getImage()).isNull();
    assertThat(listing(row("../../private")).getImage()).isNull();
    assertThat(listing(row(null)).getImage()).isNull();
    assertThat(listing(row(null)).getImageNote()).isNull();
    assertThat(listing(row("uvb")).getImageNote()).contains("실제 제품 사진 준비 중");
    assertThat(listing(row("wet_hide")).getImageNote()).contains("습도 성능 미확인");
  }

  @Test
  void unverifiedReferencePhotosAreHiddenUntilAnActualProductImageIsProvided() {
    for (String id : java.util.Arrays.asList("food", "food_bowl", "heater", "lighting", "thermostat", "uvb",
        "water_test")) {
      assertThat(listing(row(id)).getImage()).as(id).isNull();
      assertThat(listing(row(id)).getImageNote()).contains("실제 제품 사진 준비 중");
    }
  }

  private static SupplyListingRow row(String id) {
    SupplyListingRow row = new SupplyListingRow();
    row.supplyId = id;
    row.supplyName = "용품";
    row.animalCategory = "DOGS";
    return row;
  }

  private static SupplyCatalogService.Listing listing(SupplyListingRow row) {
    AdoptionDataMapper mapper = mock(AdoptionDataMapper.class);
    when(mapper.hasSupplyTables()).thenReturn(true);
    when(mapper.findSupplyListings(null)).thenReturn(Collections.singletonList(row));
    return new SupplyCatalogService(mapper, mock(ItemMapper.class), Optional.empty()).find("", "").get(0);
  }
}
