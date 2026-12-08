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

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.servlet.http.Part;

import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdoptionPhotoValidator {

  private final Set<String> formats = new HashSet<>();
  private final int maxBytes;
  private final long maxPixels;
  private final int maxEdge;

  public AdoptionPhotoValidator(@Value("${JPETSTORE_PHOTO_FORMATS:jpeg,png}") String allowedFormats,
      @Value("${JPETSTORE_PHOTO_MAX_BYTES:10485760}") int maxBytes,
      @Value("${JPETSTORE_PHOTO_MAX_PIXELS:25000000}") long maxPixels,
      @Value("${JPETSTORE_PHOTO_MAX_EDGE:6000}") int maxEdge) {
    for (String value : allowedFormats.split(",")) {
      String format = value.trim().toLowerCase(Locale.ROOT);
      if (!"jpeg".equals(format) && !"png".equals(format)) {
        throw new IllegalArgumentException("Unsupported photo format configuration");
      }
      formats.add(format);
    }
    if (formats.isEmpty() || maxBytes < 1 || maxBytes > 16777216 || maxPixels < 1 || maxEdge < 1) {
      throw new IllegalArgumentException("Invalid photo limits");
    }
    this.maxBytes = maxBytes;
    this.maxPixels = maxPixels;
    this.maxEdge = maxEdge;
  }

  public String getAcceptedTypes() {
    return formats.contains("jpeg") && formats.contains("png") ? "image/jpeg,image/png"
        : "image/" + formats.iterator().next();
  }

  public int getMaxBytes() {
    return maxBytes;
  }

  public AdoptionPhoto validate(Part part) throws IOException {
    if (part == null || part.getSize() == 0) {
      throw new InvalidPhotoException("사진을 선택해 주세요.");
    }
    if (part.getSize() > maxBytes) {
      throw new InvalidPhotoException("사진 용량이 제한을 초과했습니다.");
    }
    String name = part.getSubmittedFileName();
    String extension = name == null ? "" : name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    if (name == null || name.lastIndexOf('.') < 1 || !extension.matches("jpg|jpeg|png")) {
      throw new InvalidPhotoException("허용된 확장자의 사진을 선택해 주세요.");
    }
    String format = "jpg".equals(extension) ? "jpeg" : extension;
    String contentType = "image/" + format;
    if (!formats.contains(format) || !contentType.equalsIgnoreCase(part.getContentType())) {
      throw new InvalidPhotoException("사진 확장자와 파일 형식을 확인해 주세요.");
    }
    return validateImage(readBounded(part), format);
  }

  AdoptionPhoto validateComposite(String contentType, byte[] bytes) throws IOException {
    String format = "image/png".equalsIgnoreCase(contentType) ? "png" : "jpeg";
    if (bytes == null || bytes.length > maxBytes || !formats.contains(format)
        || !("image/" + format).equalsIgnoreCase(contentType)) {
      throw invalidImage();
    }
    return validateImage(bytes, format);
  }

  private AdoptionPhoto validateImage(byte[] bytes, String format) throws IOException {
    if (!hasCompleteContainer(bytes, format)) {
      throw invalidImage();
    }
    try (MemoryCacheImageInputStream image = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
      Iterator<ImageReader> readers = ImageIO.getImageReaders(image);
      if (!readers.hasNext()) {
        throw invalidImage();
      }
      ImageReader reader = readers.next();
      try {
        if (!format.equalsIgnoreCase(reader.getFormatName())) {
          throw invalidImage();
        }
        AtomicBoolean warning = new AtomicBoolean();
        reader.addIIOReadWarningListener((source, message) -> warning.set(true));
        reader.setInput(image, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width < 1 || height < 1 || width > maxEdge || height > maxEdge || (long) width * height > maxPixels) {
          throw new InvalidPhotoException("사진의 픽셀 크기가 제한을 초과했습니다.");
        }
        BufferedImage decoded = reader.read(0);
        if (decoded == null || warning.get()) {
          throw invalidImage();
        }
      } catch (IOException | IndexOutOfBoundsException e) {
        throw invalidImage();
      } finally {
        reader.dispose();
      }
    }
    return new AdoptionPhoto("image/" + format, bytes);
  }

  private byte[] readBounded(Part part) throws IOException {
    try (InputStream input = part.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int count;
      while ((count = input.read(buffer)) != -1) {
        if (count > maxBytes - output.size()) {
          throw new InvalidPhotoException("사진 용량이 제한을 초과했습니다.");
        }
        output.write(buffer, 0, count);
      }
      return output.toByteArray();
    }
  }

  private static boolean hasCompleteContainer(byte[] bytes, String format) {
    if ("jpeg".equals(format)) {
      return bytes.length > 4 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216
          && (bytes[bytes.length - 2] & 255) == 255 && (bytes[bytes.length - 1] & 255) == 217;
    }
    if (bytes.length < 20 || uint32(bytes, 0) != 0x89504e47L || uint32(bytes, 4) != 0x0d0a1a0aL) {
      return false;
    }
    int offset = 8;
    while (offset <= bytes.length - 12) {
      long length = uint32(bytes, offset);
      if (length > bytes.length - offset - 12) {
        return false;
      }
      int chunkSize = (int) length + 4;
      int crcOffset = offset + 4 + chunkSize;
      CRC32 crc = new CRC32();
      crc.update(bytes, offset + 4, chunkSize);
      if (crc.getValue() != uint32(bytes, crcOffset)) {
        return false;
      }
      if (uint32(bytes, offset + 4) == 0x49454e44L) {
        return length == 0 && crcOffset + 4 == bytes.length;
      }
      offset = crcOffset + 4;
    }
    return false;
  }

  private static long uint32(byte[] bytes, int offset) {
    return ((bytes[offset] & 255L) << 24) | ((bytes[offset + 1] & 255L) << 16) | ((bytes[offset + 2] & 255L) << 8)
        | (bytes[offset + 3] & 255L);
  }

  private static InvalidPhotoException invalidImage() {
    return new InvalidPhotoException("손상되었거나 파일 내용이 사진 형식과 일치하지 않습니다.");
  }

  public static final class InvalidPhotoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidPhotoException(String message) {
      super(message);
    }
  }
}
