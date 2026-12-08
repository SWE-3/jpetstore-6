# JPetAIdopt FastAPI AI 서비스 (스켈레톤)

[API 명세 v1.0](../docs/AI_API_SPECIFICATION.md) 구현 서비스. DB 접근 없이 Java가 보낸 요청 JSON만으로 동작. 실제 모델·RAG 미연결 상태.

## 뼈대 구조

```mermaid
flowchart LR
    J["Java Spring MVC<br/>AiHttpTransport"] -->|"HTTP JSON · 내부망"| M["app/main.py<br/>라우팅 · 입력 검증 · 제한값"]
    M --> S["app/schemas.py<br/>Pydantic 요청·응답 모델"]
    M --> V["app/services.py<br/>백엔드 선택"]
    M --> E["app/errors.py<br/>오류 코드 · HTTP 상태"]
    C["app/config.py<br/>환경변수"] --> M
    V -->|"disabled"| U["503 UPSTREAM_UNAVAILABLE"]
    V -->|"stub"| T["임시 응답<br/>접두어 '[임시 응답]'"]
    V -.->|"예정"| R["텍스트 모델 · RAG<br/>이미지 합성 모델"]
```

```mermaid
flowchart TD
    A["요청 수신"] --> B{"스키마 검증"}
    B -->|"실패"| X["400 INVALID_REQUEST<br/>requestId 포함"]
    B -->|"성공"| C{"제한값 검사<br/>후보 수 · 글자 수 · 이미지 바이트"}
    C -->|"초과"| X2["400 또는 413"]
    C -->|"통과"| D{"AI_SERVICE_MODE"}
    D -->|"disabled"| U["503 · retryable"]
    D -->|"stub"| E["임시 응답 생성"]
    E --> F["응답 모델 검증<br/>알 수 없는 필드 금지 · 14일 번호 검사"]
    F --> G["200 · 식별자 에코"]
```

| 엔드포인트 | 기능 | stub 모드 동작 |
| --- | --- | --- |
| `GET /health` | 생존 확인 | 정상 응답 |
| `POST /v1/recommendations/explain` | FR-02 추천 설명 | Java 전달 근거 에코 |
| `POST /v1/composites` | FR-04 사진 합성 | 가짜 이미지 미생성, 503 반환 |
| `POST /v1/care-plans/generate` | FR-05 양육 계획 | 임시 문구 14일 계획 |

## 실행 (Windows·macOS·Linux 공통)

```bash
cd fastapi
python -m venv .venv
# macOS/Linux: source .venv/bin/activate     Windows: .venv\Scripts\activate
pip install -r requirements.txt
cp .env.example .env   # Windows: copy .env.example .env, .env 커밋 금지
# .env의 OPENAI_*·AI_* 항목은 서버 시작 시 자동 로딩, 같은 이름의 셸 환경변수가 우선
AI_SERVICE_MODE=stub uvicorn app.main:app --port 8000   # PowerShell: $env:AI_SERVICE_MODE='stub'; uvicorn app.main:app --port 8000
```

Java 웹 설정: `JPETSTORE_AI_BASE_URL=http://localhost:8000`, 연결·읽기 타임아웃, 응답 바이트 한도 환경변수. 인증은 내부망 격리 전제, 외부 포트 공개 금지.

## 모드 (`AI_SERVICE_MODE`)

| 모드 | 동작 |
| --- | --- |
| `disabled` (기본) | 모든 AI 엔드포인트 `503 UPSTREAM_UNAVAILABLE` 반환, Java의 DB 결과 유지 |
| `llm` | `rag` + 추천 설명(FR-02)·사진 합성(FR-04)을 OpenAI로 처리(아래 참고) |
| `rag` | 양육 계획(FR-05)만 제공. 승인 문서 조립 방식(아래 참고), 설명·합성은 `503` |
| `stub` | 통합 테스트용 임시 응답. 모든 문구 `[임시 응답]` 접두어, Java 전달 근거만 반환. 실제 추천·계획으로 표시 금지 |

## 양육 계획 `rag` 모드

모델 없이 승인 문서만 조립, 새 문장 생성 금지. 근거 파일은 `AI_RAG_DATA_PATH`(미설정 시 저장소의 `rag-data/jpetstore_first14_rag.jsonl`).

```mermaid
flowchart LR
    Q["요청<br/>productId · approvedSourceVersions<br/>문서ID → content SHA-256"] --> L["JSONL 조회<br/>rag-data"]
    L --> C{"문서별 검증<br/>존재 · 동물 일치 · available<br/>종 확인 불필요 · SHA-256 일치"}
    C -->|"하나라도 실패"| X["422 INSUFFICIENT_EVIDENCE"]
    C -->|"통과"| N{"구성 검증<br/>주제 6종 + 1~14일 정확히 1개씩"}
    N -->|"누락·중복"| X
    N -->|"통과"| P["plan 조립"]
    P --> R1["preparation = overview · setup · routine"]
    P --> R2["professionalChecks = preventive · urgent"]
    P --> R3["days = 1~14일 daily_action"]
    P --> R4["sourceVersions = 사용 문서 · follow_up 제외"]
```

- `follow_up`은 응답 구조에 대응 필드가 없어 제외
- 근거 자료는 시연용(`is_demo`, `verified_for_production=false`), 운영 승인 데이터 아님

## 추천 설명 `llm` 모드

Java가 확정한 후보의 근거만으로 설명을 작성, 후보 추가·제외·순위 변경 불가.

```mermaid
flowchart LR
    Q["요청<br/>생활 조건 · candidates[]"] --> P["프롬프트 구성<br/>생활 조건 · productId · 충족 조건 · 근거 요약<br/>식별자 · 사용자 정보 제외"]
    P --> O["OpenAI<br/>구조화 JSON 출력"]
    O -->|"타임아웃 · 한도 초과 · 오류"| E["504 · 429 · 502"]
    O --> V{"서버 검증"}
    V -->|"후보 외 productId · 중복 · 빈 reason · 글자 수 초과"| D["항목 제외"]
    V -->|"통과"| M["Explanation 조립<br/>sourceVersions = 요청의 sourceId · 버전<br/>순서 = 요청 후보 순서"]
    D --> Z{"남은 항목"}
    Z -->|"0개"| E2["502 UPSTREAM_ERROR"]
    Z -->|"1개 이상"| M
```

- 근거·수치·가격·의료 판단 생성 금지를 프롬프트로 지시, 근거 ID·버전은 모델이 아니라 서버가 채움
- 후보 일부 누락 허용(Java가 DB 설명 유지)
- 외부 서비스(OpenAI)로 전송되는 정보: 생활 조건 수치와 후보 근거 요약. 계정·이름·자유 입력·사진은 미전송
- 자동 재시도 없음(`max_retries=0`), 요청 내용·키·공급자 오류 본문 로그 금지

## 사진 합성 `llm` 모드

가상 체험 이미지 생성, 사육 적합성 판정에 사용 금지. 동물 이름·분류는 `rag-data/animal_profiles.json`에서 `productId`로 조회.

```mermaid
flowchart LR
    Q["요청<br/>식별자 5종 + 원본 사진 base64"] --> P["프로필 조회<br/>productId → 이름 · 분류"]
    P -->|"미등록 동물"| X["422 INSUFFICIENT_EVIDENCE"]
    P --> B["프롬프트 구성<br/>방 구조 유지 · 동물 추가<br/>FISH 수조 · REPTILES 사육장 · BIRDS 새장<br/>식별자 · 사진 메타데이터 제외"]
    B --> O["OpenAI 이미지 편집<br/>OPENAI_IMAGE_MODEL"]
    O -->|"타임아웃 · 한도 초과 · 오류"| E["504 · 429 · 502"]
    O --> V{"결과 검증<br/>PNG 또는 JPEG 시그니처"}
    V -->|"불일치 · 빈 결과"| E
    V -->|"통과"| R["200<br/>식별자 5종 에코 + 결과 base64"]
```

- 원본 사진이 외부 서비스(OpenAI)로 전송됨, 전송 안내·보관 정책은 프론트엔드와 협의 필요
- 요청·응답에 이미지 base64가 포함되어 Java의 `JPETSTORE_AI_MAX_RESPONSE_BYTES`를 결과 크기보다 크게 설정. 실측: `gpt-image-2`, 품질 `low`, 입력 512px에서 결과 약 1.8MB(base64 약 2.4MB). 품질·크기 증가 시 더 커짐
- 지연: 같은 실측에서 약 10초, `JPETSTORE_AI_READ_TIMEOUT_MS`와 `AI_IMAGE_TIMEOUT_SECONDS` 확인
- 계정에서 쓸 수 있는 모델만 동작, 모델명이 계정에 없으면 `502`

## 환경변수 로딩

FastAPI는 `fastapi/.env`, 다음으로 저장소 루트 `.env`에서 `OPENAI_*`·`AI_*` 항목만 읽음. 실제 환경변수가 우선, 파일 간에는 앞 파일 우선. 루트 `.env`의 DB 접속 정보는 읽지 않음. `AI_ENV_FILE`로 단일 파일 지정 가능.

| 변수 | 의미 |
| --- | --- |
| `OPENAI_API_KEY` | OpenAI 키, 파일·로그·PR 기록 금지 |
| `OPENAI_MODEL` | 설명 생성 모델명 |
| `AI_LLM_TIMEOUT_SECONDS` | 설명 호출 제한 시간, 미설정 시 SDK 기본값 |
| `OPENAI_IMAGE_MODEL` | 사진 합성 모델명(계정에서 사용 가능한 모델) |
| `OPENAI_IMAGE_QUALITY` | 합성 품질, 선택 |
| `AI_IMAGE_TIMEOUT_SECONDS` | 합성 호출 제한 시간, 미설정 시 `AI_LLM_TIMEOUT_SECONDS` 적용 |
| `AI_ANIMAL_PROFILES_PATH` | 동물 프로필 파일, 기본 `rag-data/animal_profiles.json` |

## 선택 제한값

`AI_MAX_CANDIDATES`, `AI_MAX_TEXT_CHARS`, `AI_MAX_IMAGE_BYTES`. 미설정 시 제한 없음, 실측 후 확정. `AI_RAG_DATA_PATH`는 `rag`·`llm` 모드 근거 파일 경로.

## 테스트

```bash
cd fastapi && python -m pytest -q
```

구버전 starlette와 최신 httpx 조합에서 TestClient 실패 가능, 새 가상환경 사용 권장.

## 미구현

- 벡터 검색 RAG
- 합성 위치·크기 조정(P1)
- 종별 합성 지시 정교화(현재는 분류별 일반 프롬프트)
- 인증 헤더
- Dockerfile·compose 서비스
