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
 * 책임: FastAPI 응답이 API 명세(JSON 구조·필드·형식)와 맞지 않을 때 쓰는 예외.
 * - 연결·시간 초과 같은 전송 실패와 구분해, 호출부가 "응답 형식 오류"(INVALID_RESPONSE)로 기록하게 함
 * - 기존 호출부가 IOException으로 처리해도 동작하도록 IOException을 상속
 */
package org.mybatis.jpetstore.service;

import java.io.IOException;

final class AiContractException extends IOException {

  private static final long serialVersionUID = 1L;

  AiContractException(String message) {
    super(message);
  }
}
