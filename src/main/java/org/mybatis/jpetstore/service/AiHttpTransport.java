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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Shared transport for API adapters. Payload formats and paths belong to each adapter. */
@Component
public class AiHttpTransport {

  private final Environment environment;

  public AiHttpTransport(Environment environment) {
    this.environment = environment;
  }

  public byte[] exchange(String method, String path, String contentType, byte[] body) throws IOException {
    URI target;
    int connectTimeout;
    int readTimeout;
    int responseLimit;
    try {
      URI origin = URI.create(environment.getProperty("JPETSTORE_AI_BASE_URL", ""));
      URI endpoint = URI.create(path);
      if (origin.getHost() == null
          || !("http".equalsIgnoreCase(origin.getScheme()) || "https".equalsIgnoreCase(origin.getScheme()))
          || origin.getRawUserInfo() != null || origin.getRawQuery() != null || origin.getRawFragment() != null
          || !("".equals(origin.getRawPath()) || "/".equals(origin.getRawPath())) || !path.startsWith("/")
          || path.startsWith("//") || endpoint.isAbsolute() || endpoint.getRawAuthority() != null
          || endpoint.getRawFragment() != null) {
        throw new IllegalArgumentException();
      }
      target = origin.resolve(endpoint);
      connectTimeout = positiveSetting("JPETSTORE_AI_CONNECT_TIMEOUT_MS");
      readTimeout = positiveSetting("JPETSTORE_AI_READ_TIMEOUT_MS");
      responseLimit = positiveSetting("JPETSTORE_AI_MAX_RESPONSE_BYTES");
    } catch (IllegalArgumentException e) {
      throw new IOException("AI transport configuration is missing or invalid");
    }
    HttpURLConnection connection = (HttpURLConnection) target.toURL().openConnection();
    try {
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(connectTimeout);
      connection.setReadTimeout(readTimeout);
      connection.setRequestMethod(method);
      if (body != null) {
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", contentType);
        connection.setFixedLengthStreamingMode((long) body.length);
        try (OutputStream out = connection.getOutputStream()) {
          out.write(body);
        }
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        throw new IOException("AI HTTP status " + status);
      }
      try (InputStream input = connection.getInputStream()) {
        return readLimited(input, responseLimit);
      }
    } finally {
      connection.disconnect();
    }
  }

  private int positiveSetting(String key) {
    int value = Integer.parseInt(environment.getProperty(key, ""));
    if (value <= 0) {
      throw new IllegalArgumentException();
    }
    return value;
  }

  private static byte[] readLimited(InputStream input, int limit) throws IOException {
    ByteArrayOutputStream result = new ByteArrayOutputStream();
    byte[] buffer = new byte[8192];
    int count;
    while ((count = input.read(buffer)) != -1) {
      if (count > limit - result.size()) {
        throw new IOException("AI response exceeded the configured limit");
      }
      result.write(buffer, 0, count);
    }
    return result.toByteArray();
  }
}
