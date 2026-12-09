# JPetAIdopt Java ↔ FastAPI 외부 API 명세 (v1.0)

| 항목 | 내용 |
| --- | --- |
| 상태 | **AI 담당(김현지) 확정.** FastAPI 측 계약은 AI 담당이 결정하며, Java 운영 어댑터는 이 명세에 맞춰 구현한다. §8의 타 담당 협의 항목은 미확정이다. |
| 기준 | [TRD v0.2](JPetAIdopt_TRD_v0.2.md) §7, [FR-02 초안](FR-02_FASTAPI_DRAFT.md), [FR-04](FR-04_COMPOSITE_JAVA.md), [FR-05](FR-05_CARE_PLAN_JAVA.md), Java 내부 DTO(`RecommendationExplanationClient`, `CarePlanClient`, `PhotoCompositeService.Request`) |
| 호출 방향 | 브라우저 → Spring MVC → **FastAPI** (브라우저가 FastAPI를 직접 호출하지 않는다) |

## 1. 설계 원칙

1. **FastAPI는 DB에 접근하지 않는다.** 후보·근거·조건은 모두 요청 본문으로 받는다. 후보 판정과 선택 권한은 Java(PostgreSQL)가 가진다.
2. **FastAPI는 판정하지 않는다.** 후보 추가·제외, 조건 충족 판정, 가격·재고, 장바구니 변경을 응답에 담지 않는다. 응답에 넣어도 Java가 폐기한다.
3. **무상태.** 요청 하나로 응답이 결정된다. 세션·사용자 식별 정보는 받지 않는다(계정 ID, 이름, 사진 외 개인정보 없음). 예외로 사용자의 추가 조건 메모 `additionalConditions`만 받는다(2026-12-09 결정).
4. **상관 ID 에코.** 모든 응답은 요청의 `requestId`, `flowRevision` 등 식별자를 그대로 돌려준다. Java는 하나라도 다르면 응답 전체를 폐기한다.
5. **근거는 허용 목록 안에서만.** 응답의 `sourceId`/버전은 요청이 준 승인 근거에 있어야 한다. 출처를 연결할 수 없는 설명은 표시되지 않는다.
6. **실패해도 웹은 동작한다.** 어떤 실패든 Java는 DB 기반 화면과 선택을 유지한다.

## 2. 공통 규약

| 항목 | 값 | 비고 |
| --- | --- | --- |
| 주소 | `JPETSTORE_AI_BASE_URL` | 경로 없는 http(s) 오리진만 허용. 리다이렉트를 따르지 않으므로 FastAPI는 3xx를 반환하지 않는다. |
| 경로 접두사 | `/v1` | 호환되지 않는 변경은 `/v2`로 올린다. |
| 형식 | `application/json; charset=utf-8` | 모든 요청·응답. 필드명은 **camelCase**. |
| 성공 | HTTP `200` | 2xx 외는 Java에서 모두 IOException으로 처리된다. |
| UUID | 소문자 하이픈 형식 문자열 | |
| 숫자 | 돌봄 시간 `careMinutes` 정수(분), 치수 `widthCm`·`depthCm` 십진수(cm) | 내부 단위는 분·cm. |
| 알 수 없는 필드 | 요청: FastAPI가 무시, 응답: Java가 **거부** | 응답에 명세 밖 필드를 넣지 않는다. |
| 타임아웃 | Java 설정 `JPETSTORE_AI_CONNECT_TIMEOUT_MS`, `JPETSTORE_AI_READ_TIMEOUT_MS` | 제안값은 §8 |
| 응답 한도 | `JPETSTORE_AI_MAX_RESPONSE_BYTES` | 합성 응답(base64 포함)을 고려해 설정 |

### 2.1 오류 응답

FastAPI는 오류 시 아래 본문과 HTTP 상태를 반환한다. 현재 `AiHttpTransport`는 상태 코드만 IOException으로 알리고 본문을 읽지 않으므로 Java에서는 모두 "실패"로 처리된다(`UNAVAILABLE`). 오류 코드는 로그와 향후 재시도 정책 구분용이다.

```json
{ "requestId": "uuid", "errorCode": "INVALID_REQUEST", "retryable": false }
```

| HTTP | errorCode | 의미 | retryable |
| --- | --- | --- | --- |
| 400 | `INVALID_REQUEST` | 스키마 위반, 필수 누락, 한도 초과 | false |
| 401/403 | `UNAUTHORIZED` | 인증 실패(§7) | false |
| 413 | `PAYLOAD_TOO_LARGE` | 본문 한도 초과 | false |
| 422 | `INSUFFICIENT_EVIDENCE` | 근거 부족으로 생성 불가 | false |
| 429 | `RATE_LIMITED` | 과부하 | true |
| 502/503 | `UPSTREAM_ERROR` | 모델·RAG 일시 오류 | true |
| 504 | `UPSTREAM_TIMEOUT` | 모델 응답 지연 | true |

오류 본문과 내부 예외 메시지는 사용자 화면에 노출되지 않는다.

### 2.2 상태 확인

`GET /health` → `200 {"status":"ok","version":"0.1.0"}`. 모델·RAG 의존성은 확인하지 않는 단순 생존 확인이다.

## 3. 추천 설명 — `POST /v1/recommendations/explain` (FR-02)

Java가 확정한 후보에 대해 **설명 문장과 주의사항만** 생성한다.

### 요청

```json
{
  "requestId": "3b1f6c0e-...",
  "flowRevision": "9a7d2e41-...",
  "careMinutes": 120,
  "widthCm": 90.0,
  "depthCm": 60.0,
  "canWalk": true,
  "hasPets": false,
  "candidates": [
    {
      "productId": "DOG-03",
      "matchedConditions": ["돌봄 시간 충족", "공간 충족"],
      "evidence": "승인된 사육 조건 요약 문장",
      "sourceId": "care-profile-DOG-03",
      "sourceVersion": "2026-12-01"
    }
  ]
}
```

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `requestId`, `flowRevision` | UUID | O | 에코 대상 |
| `careMinutes` | int\|null | | 하루 돌봄 분 |
| `widthCm`, `depthCm` | number\|null | | 사육 공간 치수 |
| `canWalk`, `hasPets` | bool\|null | | |
| `additionalConditions` | string\|null | | 사용자 메모, 최대 1000자. `llm` 모드에서 설명 문장의 참고로만 사용하며 판정·수치 근거로 쓰지 않음. 프롬프트에서 지시가 아닌 데이터로 취급 |
| `candidates[]` | array(1..N) | O | Java가 DB로 확정한 후보만. 최대 개수는 §8 |
| `candidates[].productId` | string | O | DB의 PRODUCTID |
| `candidates[].matchedConditions` | string[] | O | Java가 판정한 충족 조건 |
| `candidates[].evidence` | string | O | 승인된 근거 요약 |
| `candidates[].sourceId`, `sourceVersion` | string | O | 승인 근거 ID·버전 |

### 응답 `200`

```json
{
  "requestId": "3b1f6c0e-...",
  "flowRevision": "9a7d2e41-...",
  "explanations": [
    {
      "productId": "DOG-03",
      "reason": "하루 2시간 돌봄과 산책이 가능해 ...",
      "cautions": ["털 빠짐 관리가 필요합니다."],
      "sourceVersions": { "care-profile-DOG-03": "2026-12-01" }
    }
  ]
}
```

| 규칙 | 내용 |
| --- | --- |
| 대상 | `explanations[].productId`는 요청 후보에 있어야 하고 **중복 금지**. 일부 후보 누락은 허용(DB 설명 유지). |
| 근거 | `sourceVersions`의 키·값은 해당 후보의 `sourceId`/`sourceVersion`과 일치해야 한다. 비어 있으면 폐기. |
| 금지 | 후보에 없는 동물, 요청에 없는 수치·조건, 가격, 사육 환경 판정 변경. |
| 길이 | `reason`·`cautions` 한도는 §8 |
| 위반 시 | Java가 응답 **전체를 폐기**하고 DB 결과를 유지한다. |

## 4. 사진 합성 — `POST /v1/composites` (FR-04)

선택 동물을 집 사진에 합성한 **가상 체험 이미지**를 만든다. 사육 적합성 판정에는 쓰이지 않는다.

### 4.1 전송 방식

현재 `AiHttpTransport.exchange(method, path, contentType, body)`는 **단일 본문 요청 → 본문만 반환**한다(응답 헤더 없음, 요청 헤더는 `Content-Type`만 설정). 이에 따라 다음을 제안한다.

| 방식 | 내용 | 평가 |
| --- | --- | --- |
| **A (채택)** | 동기 JSON. 이미지는 **base64**로 요청·응답에 포함 | 현재 전송 계층 그대로 사용. 용량이 약 33% 증가하므로 한도를 그에 맞춘다. |
| B | multipart 요청 + 이미지 바이트 응답 | 용량 효율적이나 응답 식별자 에코를 헤더로 해야 하고 전송 계층 확장이 필요. |
| C | 비동기(`POST` 후 `GET` 폴링) | 모델이 느린 경우. 진행 상태를 FastAPI가 보관해야 해 무상태 원칙과 충돌. |

아래는 **A안**이다. 모델 지연이 읽기 제한 시간을 넘으면 C안으로 전환한다(AI 담당 결정, Java 어댑터 수정 필요).

### 4.2 요청

```json
{
  "jobId": "uuid",
  "requestId": "uuid",
  "flowRevision": "uuid",
  "productId": "DOG-03",
  "photoId": "uuid",
  "image": { "contentType": "image/jpeg", "dataBase64": "..." }
}
```

| 필드 | 설명 |
| --- | --- |
| `jobId`, `requestId`, `flowRevision`, `productId`, `photoId` | Java의 현재 시도 식별자 5종. **모두 에코**한다. |
| `image.contentType` | `image/jpeg` 또는 `image/png` (FR-03 검증을 통과한 원본) |
| `image.dataBase64` | 원본 바이트. 크기·픽셀 한도는 FR-03 기준 |

동물 외형·시설 지시(종별 프롬프트)는 **FastAPI가 `productId`로 보유**하는 안을 제안한다(Java는 보내지 않음). 종별 지시 데이터의 소유자(이윤호·김현지)와 위치는 협의 항목이다.

### 4.3 응답 `200`

```json
{
  "jobId": "uuid",
  "requestId": "uuid",
  "flowRevision": "uuid",
  "productId": "DOG-03",
  "photoId": "uuid",
  "image": { "contentType": "image/png", "dataBase64": "..." }
}
```

Java는 다섯 식별자 일치 확인 후 이미지를 디코딩해 형식(JPEG/PNG)·크기·픽셀 한도를 다시 검사한다. 실패하면 해당 시도를 `FAILED`로 기록하고 원본·동물 선택을 유지한다. 부분·저품질 결과는 성공으로 반환하지 않고 `422 INSUFFICIENT_EVIDENCE` 대신 `502 UPSTREAM_ERROR`를 반환한다.

## 5. 양육 계획 — `POST /v1/care-plans/generate` (FR-05)

선택 동물의 입양 전 준비와 입양 후 1~14일 행동을 승인 근거(RAG) 안에서 생성한다.

### 5.1 요청

```json
{
  "requestId": "uuid",
  "flowRevision": "uuid",
  "productId": "DOG-03",
  "careMinutes": 120,
  "widthCm": 90.0,
  "depthCm": 60.0,
  "canWalk": true,
  "hasPets": false,
  "approvedSourceVersions": { "FI-FW-01:first14:overview": "<content SHA-256 64자리>" }
}
```

`approvedSourceVersions`는 Java가 허용한 **근거 ID → 버전** 맵이다. RAG 검색은 이 목록과 `productId`로 **범위를 제한**한다(`dataset_id = jpetstore-first14-care-v1`, `product_ids`에 `productId` 포함 문서). 사용자별 날짜·시간대·보유 용품·병원 확인 일정(`rag-data/care_plan_input.schema.json`)은 현재 Java DTO에 없어 이 버전에는 포함하지 않는다(§8).

- 선택 필드(2026-12-09): `hasAllergy`, `hasYoungChild`, `needsQuiet` (boolean). `llm` 생성에서만 사용
- 선택 필드(2026-12-09): `additionalConditions` (string, 최대 1000자). `llm` 생성에서만 사용, 지시가 아닌 참고 데이터로 취급

### 5.2 응답 `200`

```json
{
  "requestId": "uuid",
  "flowRevision": "uuid",
  "productId": "DOG-03",
  "plan": {
    "preparation": ["사육 공간과 먹이 준비 ..."],
    "days": [
      { "number": 1, "actions": ["..."] },
      { "number": 14, "actions": ["..."] }
    ],
    "professionalChecks": ["예방접종 일정은 수의사와 확인하세요."],
    "sourceVersions": { "FI-FW-01:first14:overview": "<content SHA-256 64자리>" }
  }
}
```

| 규칙 | 내용 |
| --- | --- |
| 식별자 | `requestId`, `flowRevision`, `productId` 에코 |
| `preparation` | 비어 있지 않아야 한다. |
| `days` | `number`는 **1~14를 순서대로, 누락·중복 없이** 14개. 각 `actions`는 비어 있지 않다. |
| `professionalChecks` | 의료 판단이 필요한 항목. 없으면 `[]`. 진단·처방 문구 금지. |
| `sourceVersions` | 요청의 `approvedSourceVersions`의 부분집합이며 버전 일치. |
| 종 확인 대상 | `needs_species_confirmation`·`excluded` 동물은 Java가 요청하지 않는다. 받으면 `422`. |
| 위반 시 | 현재 시도 `FAILED(INVALID_RESPONSE)`, 재시도 가능. |

## 6. 멱등성·재시도

- Java는 시도마다 새 `requestId`를 발급한다. FastAPI는 **같은 `requestId`의 재전송에 같은 결과를 반환할 수 있으나 강제하지 않는다**(무상태). 중복 실행 방지는 Java의 단일 실행권(`claim`)이 담당한다.
- Java는 자동 재시도를 하지 않고 사용자의 재시도 버튼으로만 새 시도를 만든다. `retryable`은 향후 정책용 정보다.
- 늦게 도착한 응답은 흐름 리비전·동물·요청 ID가 현재와 다르면 폐기된다.

## 7. 인증

현재 `AiHttpTransport`는 요청 헤더로 `Content-Type`만 설정하고 별도 인증 헤더를 보내지 않는다. 선택지는 다음과 같다.

| 안 | 내용 | 비고 |
| --- | --- | --- |
| 1 (채택·초기) | **내부 네트워크 격리**(compose 내부망, 외부 포트 비공개) | Java 변경 없음. 개발·시연 단계에 적합 |
| 2 | 공유 비밀 `Authorization: Bearer <JPETSTORE_AI_API_KEY>` | `AiHttpTransport`에 헤더 지원 추가 필요(Java 변경). 키는 환경변수로만 주입하고 코드·로그·PR에 넣지 않는다. |

## 8. 미확정 항목(타 담당 협의 또는 실측 필요)

| # | 항목 | 제안 |
| --- | --- | --- |
| 1 | 사진 전송 방식 | A안 확정, 지연 시 C안 전환 |
| 2 | 인증 방식 | 1안으로 시작, 필요 시 2안(Java 전송 계층 수정) |
| 3 | 제한값: `candidates` 최대 수, `reason`/`cautions` 길이, 사진·응답 바이트, 읽기 타임아웃(합성은 텍스트보다 길게) | 실측 후 확정. 임의 수치를 코드에 박지 않는다. |
| 4 | ~~승인 근거 ID·버전 ↔ RAG 문서 ID 매핑~~ | 해결: §10 참고. 문서 ID = `demo_rag.document.id`, 버전 = `content_sha256` |
| 5 | 종별 외형·시설 지시의 소유와 저장 위치 | 김현지·이윤호 |
| 6 | 양육 계획 입력 확장(입양일·시간대·보유 용품·병원 확인 일정) | 필요 시 `v1` 호환 필드로 추가 |
| 7 | 합성 이미지 보관·삭제와 외부 AI 서비스 전송 동의 문구 | 팀·프론트엔드 |
| 8 | Java JSON 직렬화 라이브러리 | 현재 `pom.xml`에 JSON 라이브러리가 없어 어댑터 구현 시 도입(이유 보고, 사용자 승인 필요) |

## 9. 로컬 실행·검증

- Java는 `JPETSTORE_AI_*` 환경변수 4종이 없으면 AI 호출 없이 DB 결과만 사용한다. FastAPI 없이도 웹은 정상 동작한다.
- FastAPI는 DB 연결 없이 실행되어야 하며 모델·RAG 키 등은 환경변수로만 받는다. 샘플 요청·응답은 계약 테스트용으로 공유한다(정상, 잘못된 참조, 지연, 근거 부족).
- 계약을 변경하면 문서 버전을 올리고 Java 어댑터·계약 테스트를 함께 수정한다. 호환되지 않는 변경은 `/v2`로 올린다.

## 10. 협의 항목 결정 요약

Java 연동 협의 항목별 결정과 이유. 상세 규칙은 앞선 절 참고.

| 관련 기능 | 협의 내용 | 결정 | 이유 |
| --- | --- | --- | --- |
| 공통 | FastAPI 서버 | 로컬 `http://localhost:8000`, 실행 `uvicorn app.main:app --port 8000`, Java 설정 `JPETSTORE_AI_BASE_URL`. 서비스 모드 `AI_SERVICE_MODE`는 `fastapi/README.md` 참고 | 기본 포트 사용으로 별도 설정 최소화. Java가 환경변수로만 주소를 받는 구조 |
| 공통 | 엔드포인트 | `GET /health`, `POST /v1/recommendations/explain`, `POST /v1/composites`, `POST /v1/care-plans/generate` | 기능(FR-02·04·05)별 1개 경로. `/v1` 접두사로 비호환 변경 시 `/v2` 분리 |
| 공통 | 인증 방식 | 초기 인증 없음, 내부망 격리 전제. 필요 시 `Authorization: Bearer` | `AiHttpTransport`가 `Content-Type` 외 요청 헤더 미설정. 헤더 인증은 Java 전송 계층 수정 필요, 초기 개발·시연 단계에서는 망 격리로 대체 |
| FR-02 | 추천 설명 API | §3. 후보 판정은 Java, 설명·주의사항 생성은 FastAPI | 추천 대상·필수 조건은 서버가 DB 기준으로 판단하는 프로젝트 원칙. AI의 후보 임의 변경 차단 |
| FR-04 | 사진 합성 API | §4.2. 식별자 5종 + 원본 사진 base64 JSON | 전송 계층이 단일 본문 요청만 지원, multipart 구성 불필요 |
| FR-04 | 합성 결과 | §4.3. 식별자 에코 + 결과 이미지 base64, 동기 수신 | 전송 계층이 응답 헤더 미수신, 식별자를 본문에 포함해야 Java의 5종 대조 가능 |
| FR-04 | 작업 상태 | FastAPI 상태 미보관. 상태는 Java 관리, 조회 API 없음. 모델 지연 시 비동기 폴링 별도 협의 | 동기 응답이라 진행 중 상태 부재. 무상태 설계로 서버 재시작·다중 인스턴스 영향 제거 |
| FR-05 | 양육 계획 API | §5. `preparation`, `days`(1~14), `professionalChecks`, `sourceVersions` | Java가 1~14일 누락·중복과 근거 버전을 검증하는 기존 구현에 맞춤 |
| FR-05 | RAG 근거 정보 | 요청 `approvedSourceVersions` = `{문서ID: content SHA-256}`, 응답 `plan.sourceVersions`는 부분집합 | Java의 `PostgresqlApprovedCarePlanSources`가 문서 ID와 `content_sha256`을 승인 근거로 공급. 승인 철회·내용 변경 시 Java가 응답 폐기 |
| 공통 | 처리 방식 | 동기 HTTP | 전송 계층이 요청 1회·응답 1회 구조. 상태 저장소·큐 도입 회피 |
| 공통 | 예외 처리 | §2.1 오류 본문·코드. 자동 재시도 없음, 사용자 재시도 시 Java가 새 `requestId` 발급 | 중복 실행 방지는 Java 단일 실행권이 담당. 실패 시에도 DB 추천 유지가 원칙 |

### 잠정 수치(실측 후 조정)

`AiHttpTransport`는 읽기 타임아웃을 요청 종류와 무관하게 하나만 사용.

| 환경변수 | 잠정값 | 이유 |
| --- | --- | --- |
| `JPETSTORE_AI_CONNECT_TIMEOUT_MS` | 3000 | 내부망 연결은 짧아야 하며 실패 시 즉시 DB 결과 유지 |
| `JPETSTORE_AI_READ_TIMEOUT_MS` | 60000 | 가장 느린 합성 기준, 설명·계획은 더 짧음. 모델 실측 전 임시값 |
| `JPETSTORE_AI_MAX_RESPONSE_BYTES` | 합성 이미지 한도의 4/3배 이상 | base64 약 33% 증가. 이미지 한도는 FR-03 기준 |

## 11. 연결별 데이터 흐름

### 11.1 전체

```mermaid
flowchart LR
    B["브라우저 · JSP"] -->|"폼 · 사진 업로드"| J["Java Spring MVC<br/>세션 흐름 · 검증"]
    J <-->|"JDBC<br/>동물·사육 조건·용품·승인 근거"| P[("PostgreSQL")]
    J <-->|"JSON · 동기 HTTP<br/>AiHttpTransport"| F["FastAPI<br/>무상태 · DB 비접근"]
    F -->|"읽기"| R["rag-data<br/>jpetstore_first14_rag.jsonl"]
    F -.->|"예정"| M["텍스트·이미지 모델"]
```

### 11.2 FR-02 추천 설명

```mermaid
flowchart LR
    subgraph Java
        A["생활 조건<br/>분 · cm · 산책 · 동거"] --> C["DB 후보 판정<br/>adopt_care_profile"]
        C --> Q["요청 구성<br/>candidates[]: productId · 충족 조건 · 근거 요약 · sourceId · 버전"]
        G["응답 검증<br/>요청·리비전 일치 · 후보 포함 · 중복 금지 · 근거 범위"]
        G --> V["화면 표시<br/>실패 시 DB 설명 유지"]
    end
    Q -->|"POST /v1/recommendations/explain"| F["FastAPI<br/>설명 · 주의사항 생성"]
    F -->|"explanations[]: productId · reason · cautions · sourceVersions"| G
```

### 11.3 FR-04 사진 합성

```mermaid
flowchart LR
    subgraph Java
        U["업로드 사진<br/>JPEG·PNG 검증 완료"] --> K["작업 예약 · 단일 실행권<br/>jobId · requestId · flowRevision · productId · photoId"]
        K --> Q["요청 구성<br/>식별자 5종 + image base64"]
        G["응답 검증<br/>식별자 5종 일치 · 이미지 디코딩 · 형식·크기·픽셀"]
        G --> S["SUCCEEDED 또는 FAILED<br/>실패 시 원본·선택 유지"]
    end
    Q -->|"POST /v1/composites"| F["FastAPI<br/>합성 모델"]
    F -->|"식별자 5종 에코 + image base64"| G
```

### 11.4 FR-05 양육 계획

```mermaid
flowchart LR
    subgraph Java
        D[("adopt_care_source<br/>demo_rag.document")] -->|"승인 문서 20개<br/>주제 6종 + 1~14일"| A["approvedSourceVersions<br/>문서ID → content SHA-256"]
        A --> Q["요청 구성<br/>requestId · flowRevision · productId · 생활 조건"]
        G["응답 검증<br/>1~14일 순서 · 근거 버전 부분집합 · 현재 승인본 재대조"]
        G --> V["화면 표시<br/>실패 시 재시도"]
    end
    Q -->|"POST /v1/care-plans/generate"| F["FastAPI<br/>rag 모드"]
    R["rag-data JSONL<br/>id · content · content_sha256 · topic · day"] --> F
    F -->|"preparation · days · professionalChecks · sourceVersions"| G
```

`rag` 모드의 조립 규칙: 요청의 문서 ID로 JSONL 조회 → `content` SHA-256이 요청 버전·메타데이터와 일치하는지 검증 → `overview`·`setup`·`routine`은 `preparation`, `preventive`·`urgent`는 `professionalChecks`, `day`는 `days`로 구성. `follow_up`은 응답 구조에 대응 필드가 없어 제외. 검증 실패·문서 누락은 `422 INSUFFICIENT_EVIDENCE`.

`llm` 모드의 RAG 생성 규칙(2026-12-09):

| 항목 | 규칙 |
| --- | --- |
| 검색 | 선택 동물의 승인 문서 20건(위 해시 검증 통과분). 벡터 검색 미사용 |
| 생성 | `preparation`(5개 분류 체크리스트)과 `days`(일차별 3개)를 문서 + 생활 조건 근거로 LLM 작성 |
| 원문 유지 | 예방접종·검진, 응급 신호, 2주 이후(`follow_up`)는 LLM 미경유 |
| 표기 | `preparation`·`professionalChecks` 항목은 `분류|내용` 문자열. 응답 구조 변경 없음 |
| 검증 | 근거·생활 조건에 없는 숫자를 가진 문장 폐기, 빈 일차는 원문 대체 |
| 시간 | 20종 실측 19~28초. Java 읽기 제한 60초 유지 |


## 12. 환경변수 설정

Java 웹과 FastAPI는 환경변수를 각각 독립적으로 읽음. 키·접속 정보는 파일·로그·PR에 기록 금지.

```mermaid
flowchart LR
    subgraph Java["Java 웹 (Tomcat)"]
        JE["JPETSTORE_AI_BASE_URL<br/>JPETSTORE_AI_CONNECT_TIMEOUT_MS<br/>JPETSTORE_AI_READ_TIMEOUT_MS<br/>JPETSTORE_AI_MAX_RESPONSE_BYTES"]
        JP["JPETSTORE_PHOTO_MAX_BYTES 등<br/>사진 업로드·합성 결과 검증 한도"]
    end
    subgraph FastAPI["FastAPI"]
        FE["AI_SERVICE_MODE<br/>OPENAI_API_KEY · OPENAI_MODEL<br/>OPENAI_IMAGE_MODEL 등"]
    end
    S1["셸 환경변수 · run-local.ps1이 읽는 루트 .env · docker-compose"] --> JE
    S2["fastapi/.env · 셸 환경변수"] --> FE
    JE -->|"HTTP JSON"| FastAPI
```

### 12.1 Java 웹 (`JPETSTORE_AI_*`)

| 변수 | 권장값 | 이유 |
| --- | --- | --- |
| `JPETSTORE_AI_BASE_URL` | `http://localhost:8000` | FastAPI 로컬 기본 주소. 경로 없는 http(s) 오리진만 허용 |
| `JPETSTORE_AI_CONNECT_TIMEOUT_MS` | `3000` | 내부망 연결은 짧아야 하며 실패 시 DB 결과를 바로 유지 |
| `JPETSTORE_AI_READ_TIMEOUT_MS` | `60000` | 가장 느린 합성 기준. 실측 약 10초(`gpt-image-2`, 품질 `low`)의 여유분. 설명·계획은 이보다 짧음 |
| `JPETSTORE_AI_MAX_RESPONSE_BYTES` | `8388608` | 합성 결과 base64 수용 한도. 결과 이미지 검증 한도 `JPETSTORE_PHOTO_MAX_BYTES`(기본 10MiB)보다 작지만 실측 결과가 약 2.1MB라 유지. 결과가 커지면 상향 필요 |

네 값 모두 필수. 하나라도 비었거나 잘못되면 AI 호출은 실패로 처리되고 DB 결과가 유지됨(웹은 정상 시작).

### 12.2 실행 방법별 설정

| 환경 | 방법 |
| --- | --- |
| Windows | 루트 `.env`에 위 4개 항목 추가 후 `./run-local.ps1`. DB 3종과 달리 AI 4종은 선택 항목, 같은 셸 프로세스에만 적용 |
| macOS·Linux | 같은 셸에서 `export JPETSTORE_AI_BASE_URL=http://localhost:8000` 등 4개 지정 후 `./mvnw cargo:run -Ptomcat9`. Tomcat은 `.env`를 자동으로 읽지 않음 |
| Docker Compose | `docker-compose.yaml`이 4개 변수를 선택 항목으로 전달. 컨테이너에서 호스트 FastAPI 주소는 `http://host.docker.internal:8000` |
| IntelliJ | 개인 실행 구성의 환경변수에 4개 지정 |

### 12.3 FastAPI

`fastapi/.env.example`을 `fastapi/.env`로 복사해 값 입력. 전체 목록과 모드(`disabled`, `stub`, `rag`, `llm`)는 `fastapi/README.md` 참고. 실제 AI 설명·합성은 `AI_SERVICE_MODE=llm`과 계정에서 사용 가능한 `OPENAI_MODEL`·`OPENAI_IMAGE_MODEL` 필요.

### 12.4 연동 확인 순서

1. FastAPI 실행 후 `curl http://localhost:8000/health` 응답 확인
2. Java 웹을 위 환경변수와 함께 실행
3. 화면에서 추천 설명·합성·양육 계획이 표시되는지 확인, 실패하면 DB 결과가 유지되는지 확인

현재 상태: 어댑터는 구현되어 있으나 컨트롤러가 호출을 시작하는 연결은 후속 작업, 환경변수만으로는 화면에 AI 결과가 나오지 않음.

## 13. 양육 문서의 단일 원천

원천은 Git으로 관리하는 `rag-data/jpetstore_first14_rag.jsonl` 하나로 결정. DB(`demo_rag.document`)는 원천에서 만든 파생물, 승인 여부만 DB(`adopt_care_source`)가 결정.

```mermaid
flowchart LR
    S["rag-data JSONL<br/>(원천·본문·SHA-256)"] --> Q["DB 시드 SQL<br/>demo_rag.document"]
    S --> F["FastAPI 본문 조회·해시 검증"]
    Q --> A["adopt_care_source<br/>(승인 여부)"]
    A -->|"승인 문서 ID·해시"| J["Java 요청"]
    J --> F
```

| 규칙 | 내용 |
| --- | --- |
| 본문 수정 | 원천 JSONL만 수정 후 시드 SQL 갱신. DB 직접 수정 금지 |
| 불일치 방지 | `fastapi/tests/test_source_of_truth.py`가 해시와 시드 포함 여부 검사(CI `FastAPI contract`) |
| 승인 | 본문 해시가 바뀌면 기존 승인 무효(재승인 필요) |
