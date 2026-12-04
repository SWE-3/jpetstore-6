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

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.LivingConditions;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;
import org.springframework.web.bind.ServletRequestDataBinder;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;

class MultipartBindingTest {

  @Test
  void configuredResolverKeepsTextPartsAsFormValues() {
    DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
    new XmlBeanDefinitionReader(beans)
        .loadBeanDefinitions(new FileSystemResource("src/main/webapp/WEB-INF/spring-mvc.xml"));
    MultipartResolver resolver = beans.getBean("multipartResolver", MultipartResolver.class);

    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/adopt/conditions");
    request.setContentType("multipart/form-data; boundary=test");
    addTextPart(request, "space", "거실");
    addTextPart(request, "unit", "m");
    addTextPart(request, "width", "2");
    addTextPart(request, "careHours", "1.5");
    addTextPart(request, "canWalk", "true");
    addTextPart(request, "preferredCategoryIds", "DOGS");

    MultipartHttpServletRequest resolved = resolver.resolveMultipart(request);
    try {
      LivingConditions conditions = new LivingConditions();
      ServletRequestDataBinder binder = new ServletRequestDataBinder(conditions);
      binder.bind(resolved);

      assertThat(binder.getBindingResult().hasErrors()).isFalse();
      assertThat(conditions.getSpace()).isEqualTo("거실");
      assertThat(conditions.getWidth()).isEqualByComparingTo("2");
      assertThat(conditions.getCareMinutes()).isEqualTo(90);
      assertThat(conditions.getCanWalk()).isTrue();
      assertThat(conditions.getPreferredCategoryIds()).containsExactly("DOGS");
    } finally {
      resolver.cleanupMultipart(resolved);
    }
  }

  private static void addTextPart(MockHttpServletRequest request, String name, String value) {
    request.addPart(new MockPart(name, value.getBytes(StandardCharsets.UTF_8)));
    // A servlet container exposes text parts through both getParts and getParameterMap.
    request.addParameter(name, value);
  }
}
