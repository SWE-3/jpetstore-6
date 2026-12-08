# 트러블슈팅 기록

AI·FastAPI 연동 작업의 문제와 해결 기록. 새 문제는 이 파일에 추가. 비밀번호·API 키 등 인증 정보 기록 금지.

| 일자 | 증상 | 원인 | 해결 |
| --- | --- | --- | --- |
| 2026-12-08 | Tomcat 500, `role "local_jpet_role" does not exist` | 호스트 PostgreSQL이 `127.0.0.1:5432`·`[::1]:5432` 점유, Docker DB 접속이 호스트로 전달 | 별도 컨테이너 `jpet-postgres`를 `127.0.0.1:55432`로 실행, `.env` URL 변경 |
| 2026-12-08 | 추천 화면에 동물 없음 | `adopt_care_profile` 26건 전부 비활성(승인 값 없음) | 데이터 담당자의 승인 값 필요. 근거 없는 값 입력 금지 |
| 2026-12-08 | OpenAI 401 `expired_secret_key` | API 키 만료 | 키 재발급 |
| 2026-12-08 | 합성 400 `invalid_value`(model) | 계정에서 `gpt-image-1-mini` 사용 불가 | `OPENAI_IMAGE_MODEL=gpt-image-2` 지정 |
| 2026-12-08 | 로컬 Maven OpenRewrite 오류 | JDK 27 사용(프로젝트 기준 21) | `-Drewrite.skip=true -Dlicense.skip=true` 또는 JDK 21 사용 |
| 2026-12-08 | 빌드 후 무관한 파일 변경 | Maven 포매터 자동 적용 | 커밋 전 `git status` 확인, 무관 파일 복원 |
| 2026-12-08 | 삭제한 테스트가 계속 실행 | `target/`의 이전 클래스 잔존 | `mvn clean test` |
| 2026-12-08 | 계약 테스트 설명 요청 503 | `rag` 모드는 설명 모델 없음(의도된 동작) | 설명 계약은 `stub` 서버로 검증 |
| 2026-12-08 | 오류 메시지에 로컬 DB 비밀번호 출력 | `sh -c` 인자로 비밀번호 전달 | 비밀번호 교체, `docker exec -e PGPASSWORD` 방식으로 변경 |
| 2026-12-08 | 개발 DB에서 추천 이후 단계 확인 불가 | 승인된 사육 조건·근거·용품 데이터 부재 | 로컬 개발 DB에만 팀 통합 테스트 fixture와 시연용 가상 용품 적용(화면에 `Fixture only`·`[가상]` 표시). 빈 DB는 `local_jpet_db_empty`로 보관. 실제 데이터 아님, 저장소·운영 반영 금지 |
| 2026-12-08 | 시연용 용품 SQL 실행 거부 | 선택 적용 보호 장치 | 승인된 시연 DB에서만 `SET jpetstore.allow_demo_supplies=on` 후 실행 |
| 2026-12-08 | `master` 갱신 후 로컬 DB의 돌봄 문서 불일치 | 원천 문서·파생 SQL 변경(#62), 시드는 자동 적용되지 않음 | 기존 DB를 `local_jpet_db_old`로 보관하고 최신 SQL로 `local_jpet_db` 재생성 |
| 2026-12-08 | 사진 교체 후 이전 탭의 동의 폼으로 새 사진 전송 가능 | 사진을 바꿔도 흐름 리비전이 같고, 동의 폼에 사진 식별 값 없음 | 폼 토큰에 사진 ID 결합(#64), 회귀 테스트 추가 |
| 2026-12-08 | 오래된 실패 ID 제출로 새 AI 작업 시작 | "시작·재시도" 판단을 두 컨트롤러에 중복 구현, 같은 결함이 두 곳에 발생 | 두 컨트롤러 각각 수정(#64). 구조 개선은 아래 [구조 문제](#구조-문제) 1번 |
| 2026-12-08 | CI 서버 통합 작업 대량 실패 | 화면 통합 테스트가 이전 영문 이름·위치에 의존 | `support.yaml` 삭제(#67). 테스트 수정은 #65에서 진행, 병합 후 CI 복구 검토 |
| 2026-12-08 | 병합 브랜치 자동 삭제 설정 실패(404) | 저장소 관리자 권한 없음 | GitHub Actions 워크플로로 대체(#68) |

## 구조 문제

2026-12-08 코드 점검 결과. 현재 동작은 정상, 리팩토링 전 상태.

```mermaid
flowchart LR
    C["Controller<br/>요청·화면만"] --> S["AdoptionSession<br/>흐름·CSRF·잠금"]
    C --> V["Service<br/>시작·재시도 판단"]
    V --> D["Dispatcher<br/>비동기 실행"]
    D --> A["FastAPI 어댑터"]
    C --> E["설명 보관소<br/>상태 조회"]
    D --> E
```

*위 그림은 개선 목표 구조.*

### 1. 시작·재시도 판단이 컨트롤러에 위치 (우선)

- **문제**: `CarePlanController.generate`, `AdoptionPhotoController.compose`가 업무 규칙을 직접 판단
- **이유**: 같은 규칙의 중복 구현. 실제로 같은 결함이 두 곳에 발생(#64에서 각각 수정). 규칙 검증에 HTTP·세션 모사 필요
- **개선**: Service에 `startOrRetry(session, revision, productId, failedId)` 추가, 컨트롤러는 검증·호출·화면 이동만 담당

### 2. 세션·CSRF 처리 분산

- **문제**: 흐름 조회 헬퍼가 4개 파일에 중복, CSRF·리비전 비교를 컨트롤러마다 작성
- **이유**: 새 POST에서 검사 누락 위험, 규칙 변경 시 다수 파일 수정. 이 항목으로 인한 사고는 아직 없음
- **개선**: `AdoptionSession`에 `flow(session)`, `isAuthorized(request, flow)` 통합. 사진 화면의 "토큰 + 사진 ID" 규칙 유지

### 3. 테스트 전용 코드가 운영 코드에 존재 (우선)

- **문제**: 기존 테스트 호환용 생성자와 `dispatcher == null` 분기
- **이유**: 운영에서 발생하지 않는 분기를 해석해야 함. 의존성 주입 오류 시 AI 기능이 오류 없이 꺼질 위험
- **개선**: 테스트 전용 생성자·`null` 분기 삭제, 테스트는 mock 주입

### 4. 디스패처의 이중 책임 (선택)

- **문제**: `AdoptionAiDispatcher`가 비동기 실행과 추천 설명의 세션 보관·상태 조회를 함께 담당
- **이유**: 변경 이유가 두 가지(단일 책임 원칙 위반)
- **개선**: 설명 보관·조회를 `RecommendationExplanationStore`로 분리

### 5. Service의 웹 계층 의존 (팀 합의 필요)

- **문제**: Service 7개가 `HttpSession` 등 웹 타입에 의존
- **이유**: 계층 분리 위반, 웹 밖에서 재사용·단위 테스트 어려움
- **개선**: 세션 접근을 웹 계층으로 이동. 범위가 커 백엔드 담당과 합의 후 별도 진행
