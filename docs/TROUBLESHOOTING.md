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
| 2026-12-08 | 코이 외 동물의 14일 계획 생성 불가 | 돌봄 문서·사육 조건 미승인 | 선택 적용 `jpetstore-postgresql-demo-approval.sql` 추가, 빈 DB에서 20종 생성 확인 |
| 2026-12-08 | 계획 본문에 앱 내부 지시 형태의 문장 노출("체크리스트보다 진료 안내를 먼저 보여 줘요" 24건, 알림 등록 11건, 일정 자동 생성 5건) | 원천 문서에 작성 지침 혼입 | 미해결. 원천 문서 수정 중인 #65 병합 후 데이터 담당과 수정 |
| 2026-12-08 | 같은 동물의 이름 불일치(`AV-BG-01` 잉꼬/사랑앵무, `RP-BD-01` 비어디/비어디드 드래곤) | 화면 이름표와 돌봄 문서의 표기 상이 | 미해결. 데이터 담당과 표기 확정 필요 |

## 구조 문제

2026-12-08 코드 점검 결과. 1~4번 리팩토링 완료(동작·URL·화면 속성 변경 없음), 5번 보류.

```mermaid
flowchart LR
    C["Controller<br/>요청·화면만"] --> S["AdoptionSession<br/>흐름·CSRF·잠금"]
    C --> V["Service<br/>시작·재시도 판단"]
    V --> D["Dispatcher<br/>비동기 실행"]
    D --> A["FastAPI 어댑터"]
    C --> E["설명 보관소<br/>상태 조회"]
    D --> E
```

*위 그림은 1~4번 개선 후 구조.*

### 1. 시작·재시도 판단이 컨트롤러에 위치 (완료)

- **문제**: `CarePlanController.generate`, `AdoptionPhotoController.compose`가 "새로 시작할지, 다시 시도할지, 아무것도 안 할지"를 직접 결정
- **이유**: 이 결정은 화면 처리가 아니라 서비스의 동작 방식인데 두 컨트롤러에 따로 작성. 실제로 같은 결함이 두 곳에 발생(#64에서 각각 수정). 결정 방식만 시험하려 해도 HTTP 요청·세션 흉내 필요
- **지켜야 할 동작**(화면 모양과 무관한 서비스의 약속)

| 현재 상태 | 버튼 입력 시 |
| --- | --- |
| 만든 적 없음 | 새로 생성 |
| 실패 상태에서 그 실패를 다시 시도 | 재생성 |
| 생성 중이거나 성공 | 동작 없음 |
| 예전 실패 화면에서 입력 | 동작 없음 |

- **개선**: Service에 `startOrRetry(session, revision, productId, failedId)` 추가, 컨트롤러는 검증·호출·화면 이동만 담당

### 2. 세션·CSRF 처리 분산 (완료)

- **문제**: 흐름 조회 헬퍼가 4개 파일에 중복, CSRF·리비전 비교를 컨트롤러마다 작성
- **이유**: 새 POST에서 검사 누락 위험, 규칙 변경 시 다수 파일 수정. 이 항목으로 인한 사고는 아직 없음
- **개선**: `AdoptionSession`에 `flow(session)`, `isAuthorized(request, flow)` 통합. 사진 화면의 "토큰 + 사진 ID" 규칙 유지

### 3. 테스트 전용 코드가 운영 코드에 존재 (완료)

- **문제**: 기존 테스트 호환용 생성자와 `dispatcher == null` 분기
- **이유**: 운영에서 발생하지 않는 분기를 해석해야 함. 의존성 주입 오류 시 AI 기능이 오류 없이 꺼질 위험
- **개선**: 테스트 전용 생성자·`null` 분기 삭제, 테스트는 mock 주입

### 4. 디스패처의 이중 책임 (완료)

- **문제**: `AdoptionAiDispatcher`가 비동기 실행과 추천 설명의 세션 보관·상태 조회를 함께 담당
- **이유**: 변경 이유가 두 가지(단일 책임 원칙 위반)
- **개선**: 설명 보관·조회를 `RecommendationExplanationStore`로 분리

### 5. Service의 웹 계층 의존 (팀 합의 필요, 현재 보류 권장)

**문제**: Service가 웹 접속자의 임시 보관함(`HttpSession`)을 직접 읽고, 쓰고, 잠금

```java
// CarePlanService
public Optional<Request> start(HttpSession session, UUID revision, String productId)
public Optional<Status>  find (HttpSession session, UUID revision, String productId)
public boolean       complete(HttpSession session, Response response)
```

| 서비스 | 의존하는 웹 타입 |
| --- | --- |
| `CarePlanService`, `PhotoCompositeService`, `AdoptionAiDispatcher` | `HttpSession` |
| `SupplyCatalogService`, `SupplyEstimateService`, `SupplyCartService` | `HttpSession` |
| `AdoptionPhotoValidator` | 업로드 파일(`Part`) |

**이유**

1. 웹 밖(배치, 앱용 API)에서 재사용하려면 가짜 세션 필요
2. 계산 규칙 하나를 시험해도 `MockHttpSession` 준비 필요
3. 작업 상태가 서버 메모리에 있어 재시작 시 유실, DB 저장으로 바꾸려면 서비스 6개 수정
4. AI 호출 스레드가 요청 종료 후에도 세션을 보유, 그 사이 세션 만료 시 결과 폐기(오류는 처리됨)

**개선**: 저장 위치를 인터페이스 뒤로 분리

```java
interface AdoptionStateStore {
  <T> T update(String flowKey, Function<AdoptionState, T> change);  // 읽기·변경·잠금 일괄 처리
}

public Optional<Request> start(String flowKey, UUID revision, String productId)
```

```mermaid
flowchart TB
    subgraph now["지금"]
        direction LR
        C1[Controller] --> S1[Service] --> H1[(HttpSession)]
    end
    subgraph next["개선"]
        direction LR
        C2[Controller] --> S2[Service] --> I["AdoptionStateStore<br/>인터페이스"]
        I --> H2[(세션 구현)]
        I -.추후 교체.-> D[(DB 구현)]
    end
    now ~~~ next
```

**비용과 판단**

| 구분 | 내용 |
| --- | --- |
| 범위 | 서비스 6개, 컨트롤러, 관련 테스트 동시 수정 |
| 위험 | 세션 잠금으로 중복 실행을 막는 중. 이전 실수 시 AI 이중 호출·장바구니 이중 담기 가능 |
| 담당 | 대부분 Java 백엔드 영역 |
| 판단 | 배포 계획이 없고 서버 1대 시연이므로 보류. 알려진 설계 한계로 설명. DB 저장·다중 서버가 필요해지면 착수 |

## 문구 수정 후 추천 0건 (2026-12-09)

| 구분 | 내용 |
| --- | --- |
| 증상 | `[시연용]` 문구를 바꾼 직후 추천 후보 0건, 준비물 승인도 해제 |
| 원인 | `adopt_care_profile`·`adopt_animal_supply`의 트리거가 승인 열 외의 값이 바뀌면 승인을 해제. 문구만 바꿔도 동일 |
| 놓친 이유 | 빈 DB 검증에서 남은 문구 수만 확인하고 승인 수는 미확인 |
| 조치 | `storefront.sql`이 변경 전 승인 상태를 저장 후 복원, 개발 DB는 직전 백업의 승인 값으로 복구 |
| 확인 방법 | 데이터 SQL 적용 전후의 `active` 행 수 비교 |

## 아이폰 사진 업로드 거절 (2026-12-09)

| 구분 | 내용 |
| --- | --- |
| 증상 | JPEG로 변환한 아이폰 사진 업로드 불가, "사진의 픽셀 크기가 제한을 초과했습니다" |
| 원인 | 픽셀 상한 12,000,000. 아이폰 기본 4032×3024는 12,192,768 |
| 놓친 이유 | 작은 예시 그림으로만 업로드 확인 |
| 조치 | 기본값을 25,000,000 픽셀, 10MiB로 상향. 48MP 사진은 계속 거절 |
