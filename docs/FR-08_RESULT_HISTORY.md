# FR-08 입양 결과 보관함

PRD v1.1과 TRD v0.2 §4.8에 대응하는 P1 기능이다. 아래 보관 기간과 이미지 동의 방식은 이번 구현에 적용한 기준이다. 공통 환경에 배포하기 전에 담당자가 적용 DB와 권한, 보관·백업 정책을 확인한다.

## 사용 순서

1. 로그인하고 JPetAIdopt에서 생활 조건을 제출한 뒤 추천 동물을 선택한다.
2. 사진을 건너뛰거나 가상 합성을 진행한다. 양육 계획 화면에서 계획을 생성하고 완료 상태를 확인한다. 실제 생성에는 선택 동물의 승인된 근거와 연결 가능한 AI 서버가 필요하다.
3. **결과 저장**을 누른다. 완료된 합성 이미지가 있으면 별도의 체크박스로 이미지 보관을 선택할 수 있다. 사진 전송 동의와 결과 보관 동의는 별개다.
4. 상세 화면 또는 **My Account → 입양 결과 보관함**에서 저장본을 연다. 로그아웃 및 서버 재시작 후에도 같은 계정으로 다시 열 수 있다.
5. 목록 또는 상세에서 **결과 삭제 → 삭제 확인**을 누른다. 해당 결과와 그 안의 이미지가 함께 삭제된다.

## 저장 범위와 상태

| 상태 | 동작 |
| --- | --- |
| 인증된 세션, 유효한 조건·선택, 현재 선택의 승인 근거를 검증한 14일 계획 완료 | 사용자 POST로만 저장 |
| 사진 생략, 미생성, 합성 진행 중 또는 실패 | 완료된 계획과 텍스트를 저장할 수 있음 |
| 합성 성공, 이미지 보관 동의 | 현재 리비전·선택 동물·원본 사진 ID·완료 작업 ID를 대조하고 검증된 합성 바이트를 저장 |
| 합성 성공, 동의 없음 | 텍스트만 저장 |
| 계획 미완료, 오래된 폼, 오래된 이미지에 대한 동의 | 저장 거부. 최신 계획 화면에서 다시 확인 |
| 동일 계정·계획·이미지 선택의 중복 제출 | 같은 결과 ID 반환. 텍스트만 저장한 뒤 동의해 이미지를 추가로 보관하면 별도 결과가 생김 |
| 로그아웃 또는 만료 | 로그인 화면으로 이동 |
| 다른 사용자의 결과, 없는 결과, 삭제한 결과 | 동일한 조회 불가 응답. 반복 삭제는 다른 행에 영향을 주지 않음 |

선택 시점에 DB 추천 후보·조건 일치 항목·주의·근거 및 해당 리비전에서 이미 생성된 설명을 수집한다. 설명이 미완료인 경우 DB 추천 근거를 보관한다. 양육 계획에는 준비 사항, 1~14일 행동, 전문가 확인 사항, 승인 근거 ID·버전과 계획 생성 시각이 포함된다. 저장·재조회에서는 AI를 호출하지 않는다.

## 데이터와 접근

독립 테이블 `adopt_saved_result`는 `account.userid` 외래 키와 계정 삭제 연쇄 정리를 사용한다. 현재 회원 Controller에는 계정 삭제 경로가 없다. 결과 ID는 DB가 생성한다. `snapshot`은 버전 1 JSONB로 조건, 선택 동물, 추천, 계획, 준비물·상품 참조를 담는다. 저장 시각은 PostgreSQL이 기록한다. 동물·상품은 스냅샷 안에서 식별하므로 카탈로그 변경 후에도 저장본을 읽을 수 있다.

합성 이미지는 같은 행의 `image_data BYTEA`와 MIME 컬럼에 저장한다. FR-04에서 PNG/JPEG 서명·디코딩·픽셀 수·용량을 검사한 완료 결과만 받아들인다. 기본 제한은 5 MiB이고 DB 제약은 기존 설정이 허용하는 최대 16 MiB까지다. 원본 사진, 임시 파일 경로, 세션·계정 객체는 저장하지 않는다. 저장·삭제는 트랜잭션으로 처리한다.

소유자는 서버의 인증된 `accountBean`에서 결정한다. 모든 목록·상세·이미지·삭제 SQL에 소유자 조건이 있다. 이미지에는 `Cache-Control: private, no-store`와 `X-Content-Type-Options: nosniff`를 적용한다. 사용자 및 AI 텍스트는 JSP에서 이스케이프한다. 저장·삭제는 기존 입양 세션 CSRF 토큰을 검증한다.

| 메서드 | 경로 (웹앱 컨텍스트 기준) | 결과 |
| --- | --- | --- |
| POST | `/adopt/history` | 저장 후 상세로 이동 |
| GET | `/adopt/history?page=1` | 저장일·ID 최신순, 페이지당 20건. 요약 컬럼만 읽음 |
| GET | `/adopt/history/{id}` | 스냅샷과 현재 상품 상태. 이미지 바이너리는 별도 요청 |
| GET | `/adopt/history/{id}/image` | 소유자 전용 합성 이미지 |
| POST | `/adopt/history/{id}/delete` | 삭제 후 목록으로 이동 |

준비물의 저장 당시 이름·규격·근거·ITEM 및 PRODUCT 식별자를 보관한다. 조회할 때 현재 ITEM과 연결 상품이 일치하면 DB 단가, 재고 및 기존 판매 정책의 판정을 표시한다. 상품이 없어지거나 매핑이 달라지면 해당 준비물에 조회 불가를 표시한다. 장바구니, 주문, 현재 입양 선택에는 쓰지 않는다.

## 기존 PostgreSQL에 추가하는 방법

`psql`의 `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`를 **승인된 대상**에 설정하고 해당 대상의 인증 수단을 사용한다. JDBC URL 또는 저장소의 `.env`는 psql이 자동 해석하지 않는다. Windows에서는 필요에 따라 PostgreSQL 설치 폴더의 `bin`을 PATH에 추가한다. 저장소 루트에서 다음을 실행한다.

```powershell
psql -X -v ON_ERROR_STOP=1 -c 'SELECT current_database(), current_user, current_schema(), to_regclass(''account'')'
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-result-history.sql
psql -X -v ON_ERROR_STOP=1 -c '\d+ adopt_saved_result'
.\run-local.ps1
```

첫 조회에서 애플리케이션이 사용하는 스키마와 기존 ACCOUNT를 확인한다. 기존 설치에는 보관함 SQL 한 파일만 추가한다. 기존 스키마·시드 재실행이나 DB 초기화는 필요하지 않다. 신규 테이블·인덱스는 `IF NOT EXISTS`를 사용한다. 같은 이름의 객체를 이미 다른 용도로 사용하는 환경은 먼저 정의를 비교한다. 마이그레이션과 앱의 계정이 다르면 DBA가 앱 계정에 테이블 읽기·삽입·삭제 및 ID 시퀀스 사용 권한을 부여한다. 신규 설치의 기본 DB 준비 절차는 [PostgreSQL 설정 가이드](POSTGRESQL_SETUP.md)를 따른다.

## 검증과 인계

- 단위 검증은 `.\mvnw.cmd test`, WAR 빌드는 `.\mvnw.cmd package`를 사용한다.
- PostgreSQL 회귀는 새로 초기화한 격리 DB와 기존 테스트 fixture, 보관함 SQL을 적용한 뒤 `JPETSTORE_P0_DISPOSABLE_DB=true`로 `.\mvnw.cmd verify -Ptomcat9`를 실행한다. 이 플래그는 기존 주문·계정 테스트도 활성화한다.
- `AdoptionFlowPostgresqlIT`는 사진 생략·합성 실패·성공, 리비전 교체, 양육 계획 보존, 다른 사용자 접근, 가격·재고·판매 상태 변경을 검증한다. `SavedResultPostgresqlIT`는 독립 커넥션의 동시 저장, 새 MyBatis 팩토리에서의 재조회, 스키마 재적용, 실패 시 롤백을 검증한다.
- `SavedResultBrowserIT`는 전용 시험 DB의 FI-FW-02에 테스트용 조건과 first14 근거가 승인된 상태에서 실행한다. `JPETSTORE_FR08_BROWSER=true`, `JPETSTORE_FR08_TEST_USER`, `JPETSTORE_FR08_TEST_PASSWORD`를 시험 계정으로 설정하고, 서버에는 로컬 FastAPI stub과 기존 AI 연결 환경변수를 사용한다. 배포된 서버 대상으로 `.\mvnw.cmd "-Dit.test=SavedResultBrowserIT" "-Djpetstore.test.baseUrl=http://127.0.0.1:8080/jpetstore" failsafe:integration-test failsafe:verify`를 실행한다. 기존 P0 회귀가 사용하는 미승인 fixture와 이 시나리오의 승인 fixture는 서로 다른 DB에서 사용한다.
- 계정 수정 시 인증 계정과 수정 대상의 일치 검사를 유지해야 한다. 열린 PR #65의 회원 검증과 통합할 때 이 동작을 함께 확인한다. 공통 헤더 진입 계약은 유지하고 보관함 링크는 회원 화면에 두었다.

## 변경 파일

| 위치 | 신규 | 수정 |
| --- | --- | --- |
| Java Domain·Service | `SavedResult.java`, `ResultSnapshot.java`, `SavedResultService.java` | `CarePlanService.java` (계획 완료 시각) |
| Java Controller | `SavedResultController.java` | `LivingConditionsController.java` (선택 시 추천 보존), `CarePlanController.java` (완료 계획·합성 ID 전달), `AccountController.java` (회원 수정 소유권) |
| Mapper·DB | `SavedResultMapper.java`, `SavedResultMapper.xml`, `jpetstore-postgresql-result-history.sql` | — |
| JSP | `adopt/History.jsp`, `adopt/HistoryDetail.jsp`, `adopt/HistorySave.jspf`, `adopt/HistoryDelete.jspf` | `adopt/CarePlan.jsp`, `account/EditAccountForm.jsp` |
| 검증 | `SavedResultControllerTest.java`, `SavedResultServiceTest.java`, `SavedResultPostgresqlIT.java`, `SavedResultBrowserIT.java` | `AdoptionFlowPostgresqlIT.java`, `AccountControllerTest.java`, `.github/actions/setup-jpetstore-postgres/action.yml` (격리 DB 스키마 적용) |
| 문서 | `docs/FR-08_RESULT_HISTORY.md` | `docs/POSTGRESQL_SETUP.md` |
