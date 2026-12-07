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
# .env 자동 로딩 없음, 값은 셸 환경변수로 지정
AI_SERVICE_MODE=stub uvicorn app.main:app --port 8000   # PowerShell: $env:AI_SERVICE_MODE='stub'; uvicorn app.main:app --port 8000
```

Java 웹 설정: `JPETSTORE_AI_BASE_URL=http://localhost:8000`, 연결·읽기 타임아웃, 응답 바이트 한도 환경변수. 인증은 내부망 격리 전제, 외부 포트 공개 금지.

## 모드 (`AI_SERVICE_MODE`)

| 모드 | 동작 |
| --- | --- |
| `disabled` (기본) | 모든 AI 엔드포인트 `503 UPSTREAM_UNAVAILABLE` 반환, Java의 DB 결과 유지 |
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

## 선택 제한값

`AI_MAX_CANDIDATES`, `AI_MAX_TEXT_CHARS`, `AI_MAX_IMAGE_BYTES`. 미설정 시 제한 없음, 실측 후 확정. `AI_RAG_DATA_PATH`는 `rag` 모드 근거 파일 경로.

## 테스트

```bash
cd fastapi && python -m pytest -q
```

구버전 starlette와 최신 httpx 조합에서 TestClient 실패 가능, 새 가상환경 사용 권장.

## 미구현

- 추천 설명(FR-02)용 텍스트 모델, 벡터 검색 RAG
- 이미지 합성 모델, 종별 합성 지시
- 인증 헤더
- Dockerfile·compose 서비스
