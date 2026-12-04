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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class AiHttpTransportTest {

  @Test
  void handlesSuccessRedirectErrorOversizeAndConnectionFailure() throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    byte[] ok = "valid".getBytes(StandardCharsets.UTF_8);
    server.createContext("/ok", exchange -> {
      exchange.sendResponseHeaders(200, ok.length);
      exchange.getResponseBody().write(ok);
      exchange.close();
    });
    server.createContext("/redirect", exchange -> {
      exchange.getResponseHeaders().add("Location", "/ok");
      exchange.sendResponseHeaders(302, -1);
      exchange.close();
    });
    server.createContext("/error", exchange -> {
      exchange.sendResponseHeaders(503, -1);
      exchange.close();
    });
    MockEnvironment config = settings(server);
    AiHttpTransport transport = new AiHttpTransport(config);
    server.start();
    try {
      assertThat(transport.exchange("POST", "/ok", "application/json", new byte[0])).isEqualTo(ok);
      assertThatThrownBy(() -> transport.exchange("GET", "/redirect", null, null)).hasMessage("AI HTTP status 302");
      assertThatThrownBy(() -> transport.exchange("GET", "/error", null, null)).hasMessage("AI HTTP status 503");
      assertThatThrownBy(() -> transport.exchange("GET", "//other.example/ok", null, null))
          .isInstanceOf(IOException.class);
      config.setProperty("JPETSTORE_AI_MAX_RESPONSE_BYTES", "2");
      assertThatThrownBy(() -> transport.exchange("GET", "/ok", null, null)).hasMessageContaining("exceeded");
    } finally {
      server.stop(0);
    }
    assertThatThrownBy(() -> transport.exchange("GET", "/ok", null, null)).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> new AiHttpTransport(new MockEnvironment()).exchange("GET", "/ok", null, null))
        .hasMessageContaining("configuration");
  }

  @Test
  void timesOutWhileWaitingForResponse() throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    CountDownLatch release = new CountDownLatch(1);
    server.createContext("/slow", exchange -> {
      try {
        release.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } finally {
        exchange.close();
      }
    });
    MockEnvironment config = settings(server);
    config.setProperty("JPETSTORE_AI_READ_TIMEOUT_MS", "100");
    server.start();
    try {
      assertThatThrownBy(() -> new AiHttpTransport(config).exchange("GET", "/slow", null, null))
          .isInstanceOf(SocketTimeoutException.class);
    } finally {
      release.countDown();
      server.stop(0);
    }
  }

  private static MockEnvironment settings(HttpServer server) {
    return new MockEnvironment()
        .withProperty("JPETSTORE_AI_BASE_URL", "http://127.0.0.1:" + server.getAddress().getPort())
        .withProperty("JPETSTORE_AI_CONNECT_TIMEOUT_MS", "1000").withProperty("JPETSTORE_AI_READ_TIMEOUT_MS", "2000")
        .withProperty("JPETSTORE_AI_MAX_RESPONSE_BYTES", "16");
  }
}
