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
 * 책임: FR-04 사진 합성 외부 호출의 Java 내부 인터페이스.
 * - 구현체(FastApiPhotoCompositeClient)가 원본 사진과 작업 식별자를 외부 서비스에 전달
 * - 반환값은 검증 전 원시 이미지, 형식·크기 검증은 PhotoCompositeService.complete가 담당
 */
package org.mybatis.jpetstore.service;

import java.io.IOException;

/** 사진 합성 외부 서비스 호출. 결과는 가상 체험용 미리보기이며 사육 적합성 판정에 쓰지 않는다. */
public interface PhotoCompositeClient {

  Result compose(PhotoCompositeService.Request request) throws IOException;

  /** 서비스가 반환한 원시 이미지. 사용 전에 {@link PhotoCompositeService#complete}가 검증한다. */
  final class Result {
    public final String contentType;
    public final byte[] image;

    public Result(String contentType, byte[] image) {
      this.contentType = contentType;
      this.image = image;
    }
  }
}
