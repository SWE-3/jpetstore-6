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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.service.SupplyCartService.Code;
import org.mybatis.jpetstore.service.SupplyCatalogService;
import org.mybatis.jpetstore.service.SupplyCatalogService.Listing;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

class SupplyCatalogControllerTest {
  @Test
  void catalogOfferSurvivesSessionSerializationAndCanStillBeSubmitted() throws Exception {
    SupplyCatalogService service = mock(SupplyCatalogService.class);
    Listing listing = mock(Listing.class);
    when(listing.isPurchasable()).thenReturn(true);
    when(listing.getItemId()).thenReturn("UI-SUP-I");
    when(listing.getProductId()).thenReturn("UI-SUP-P");
    when(listing.getPrice()).thenReturn(new BigDecimal("7.50"));
    when(service.find("DOGS", "")).thenReturn(List.of(listing));
    SupplyCatalogController controller = new SupplyCatalogController(service);
    MockHttpSession original = new MockHttpSession();
    ExtendedModelMap model = new ExtendedModelMap();
    controller.view("DOGS", "", original, new MockHttpServletResponse(), model);
    MockHttpSession restored = new MockHttpSession();
    for (String name : Collections.list(original.getAttributeNames())) {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
        output.writeObject(original.getAttribute(name));
      }
      try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
        restored.setAttribute(name, input.readObject());
      }
    }
    when(service.add(restored, "UI-SUP-I", "UI-SUP-P", new BigDecimal("7.50"), 2)).thenReturn(Code.ADDED);
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
    controller.add((String) model.get("offerToken"), "UI-SUP-I", "2", restored, redirect);
    assertThat(redirect.getFlashAttributes().get("cartAdded")).isEqualTo(true);
    verify(service).add(restored, "UI-SUP-I", "UI-SUP-P", new BigDecimal("7.50"), 2);
  }
}
