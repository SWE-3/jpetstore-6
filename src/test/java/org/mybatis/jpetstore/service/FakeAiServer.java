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

/*
 * 파일 개요
 *
 * 책임: FastAPI 어댑터 테스트용 가짜 AI 서버.
 * - 127.0.0.1의 임의 포트에 HttpServer를 띄우고 지정한 상태 코드·본문으로 응답
 * - 마지막으로 받은 요청의 메서드·경로·Content-Type·본문을 기록해 테스트가 요청 형식을 검증하게 함
 * - 실제 FastAPI 없이 어댑터의 직렬화·파싱·오류 처리를 검증하기 위한 도구
 */
package org.mybatis.jpetstore.service;

import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.springframework.mock.env.MockEnvironment;

final class FakeAiServer implements AutoCloseable {

  private final HttpServer server;
  volatile int status = 200;
  volatile byte[] response = new byte[0];
  volatile String method;
  volatile String path;
  volatile String contentType;
  volatile byte[] requestBody;

  FakeAiServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      // 요청 내용을 기록한 뒤 미리 정해 둔 응답을 돌려준다.
      method = exchange.getRequestMethod();
      path = exchange.getRequestURI().getPath();
      contentType = exchange.getRequestHeaders().getFirst("Content-Type");
      requestBody = readAll(exchange.getRequestBody());
      exchange.sendResponseHeaders(status, response.length == 0 ? -1 : response.length);
      if (response.length > 0) {
        exchange.getResponseBody().write(response);
      }
      exchange.close();
    });
    server.start();
  }

  FakeAiServer respond(int httpStatus, String json) {
    this.status = httpStatus;
    this.response = json.getBytes(StandardCharsets.UTF_8);
    return this;
  }

  /** 이 서버를 가리키는 AI 전송 계층을 만든다(제한 시간·응답 한도는 테스트에 충분한 값). */
  AiHttpTransport transport() {
    return new AiHttpTransport(new MockEnvironment()
        .withProperty("JPETSTORE_AI_BASE_URL", "http://127.0.0.1:" + server.getAddress().getPort())
        .withProperty("JPETSTORE_AI_CONNECT_TIMEOUT_MS", "1000").withProperty("JPETSTORE_AI_READ_TIMEOUT_MS", "3000")
        .withProperty("JPETSTORE_AI_MAX_RESPONSE_BYTES", "1048576"));
  }

  String requestJson() {
    return new String(requestBody, StandardCharsets.UTF_8);
  }

  @Override
  public void close() {
    server.stop(0);
  }

  private static byte[] readAll(InputStream input) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[4096];
    int count;
    while ((count = input.read(buffer)) != -1) {
      out.write(buffer, 0, count);
    }
    return out.toByteArray();
  }
}
