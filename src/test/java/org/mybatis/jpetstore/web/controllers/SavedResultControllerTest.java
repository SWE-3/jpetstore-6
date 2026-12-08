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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.SavedResult;
import org.mybatis.jpetstore.service.SavedResultService;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

class SavedResultControllerTest {
  private final SavedResultService history = mock(SavedResultService.class);
  private final SavedResultController controller = new SavedResultController(history);
  private final MockHttpServletRequest request = new MockHttpServletRequest();
  private final MockHttpSession session = new MockHttpSession();

  @Test
  void postRequiresLoginAndSessionToken() {
    assertThatThrownBy(() -> controller.save(request, new RedirectAttributesModelMap()))
        .isInstanceOf(SavedResultService.SignInRequired.class);
    request.setSession(session);
    session.setAttribute("accountBean", new Object());
    session.setAttribute(LivingConditionsController.CSRF_ATTRIBUTE, "expected");
    request.addParameter("csrfToken", "different");
    assertThatThrownBy(() -> controller.delete(request, "5", new RedirectAttributesModelMap())).satisfies(ex -> {
      MockHttpServletResponse response = new MockHttpServletResponse();
      controller.failure((Exception) ex, response, new ExtendedModelMap());
      assertThat(response.getStatus()).isEqualTo(403);
    });
    verifyNoInteractions(history);
  }

  @Test
  void invalidIdsNeverReachPersistence() {
    for (String key : new String[] { "-1", "0", "bad", "9223372036854775808" }) {
      assertThatThrownBy(() -> controller.show(request, key, new ExtendedModelMap()))
          .isInstanceOf(SavedResultService.NotFound.class);
    }
    verifyNoInteractions(history);
  }

  @Test
  void imageUsesPrivateResponseAndExactBytes() throws Exception {
    request.setSession(session);
    SavedResult row = new SavedResult();
    row.imageType = "image/png";
    row.imageData = new byte[] { 1, 2, 3 };
    when(history.image(session, 4)).thenReturn(row);
    MockHttpServletResponse response = new MockHttpServletResponse();
    controller.privatePage(response);
    controller.image(request, "4", response);
    assertThat(response.getHeader("Cache-Control")).contains("private", "no-store");
    assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(response.getContentType()).isEqualTo("image/png");
    assertThat(response.getContentAsByteArray()).isEqualTo(row.imageData);
  }
}
