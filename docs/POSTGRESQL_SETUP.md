# JPetStore PostgreSQL 개발 환경

## 준비

- 팀에서 사용할 PostgreSQL 서버 버전과 호스트·포트·DB·계정을 확인한다. SQL 적용에는 `psql`이 필요하다.
- 빌드와 테스트에는 JDK 21 및 Maven 3.9 환경을 사용할 수 있다. 웹 실행에는 프로젝트의 Cargo Tomcat 9 프로필 또는 로컬 Tomcat 9를 사용한다.
- 개발용 DB와 쓰기 테스트 전용 DB를 구분한다. 기존 데이터가 있는 DB는 백업하고 스키마와 데이터 이관 계획을 먼저 검토한다.

## 데이터베이스 생성 및 초기화

관리 권한이 있는 계정으로 `psql`에 접속한다. 아래 이름은 예시이며 팀에서 승인한 전용 개발 또는 테스트 DB와 계정 이름으로 바꾼다. `\password`는 입력을 프롬프트로 받는다.

```sql
CREATE ROLE local_jpet_role LOGIN;
\password local_jpet_role
CREATE DATABASE local_jpet_db OWNER local_jpet_role ENCODING 'UTF8';
```

저장소 루트의 PowerShell에서 접속 대상을 지정하고 먼저 확인한다. 초기화 계정에는 대상 스키마에서 객체를 생성할 권한이 필요하다. SQL과 애플리케이션이 같은 스키마를 사용하도록 확인한다.

```powershell
$env:PGHOST = '<호스트>'
$env:PGPORT = '<포트>'
$env:PGDATABASE = '<데이터베이스명>'
$env:PGUSER = '<초기화 계정>'
psql -X -c 'SELECT current_database(), current_user, current_schema(), version()'
```

새 빈 DB에서 기본 스키마, 개발용 시드, FR-02 사육 조건 스키마 순으로 적용한다. 각 파일은 트랜잭션으로 실행되며 `ON_ERROR_STOP`은 오류가 발생하면 해당 파일의 실행을 중단한다. 각 단계가 성공한 뒤 다음 명령을 실행한다.

```powershell
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-schema.sql
# 첫 명령이 성공한 뒤 실행
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-dataload.sql
# 카탈로그 준비가 끝난 뒤 실행
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-adopt-care-profile.sql
```

기존 테이블이 있으면 스키마 생성이 실패하고 해당 트랜잭션이 롤백된다. 개발용 시드는 동일 PK를 건너뛰며 기존 가격·재고·주문 번호를 덮어쓰지 않는다. 시드에는 기존 데모 로그인 계정이 포함되어 있으므로 로컬 개발 및 격리 테스트에만 사용한다. 실제 회원·주문 데이터나 별도 환경의 팀 데이터 이관은 백업, ID 충돌 및 주문 번호 검토가 필요한 별도 작업이다.

## 추가 동물 데이터 적용

기존 PostgreSQL DB에 신규 동물 10종과 ITEM 20개(EST-29~EST-48)를 넣을 때는 접속 대상을 위와 같이 설정한 뒤 데이터 파일만 다시 실행한다. 스키마 파일은 다시 실행하지 않는다.

```powershell
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-dataload.sql
```

새 ITEM의 초기 재고는 각각 100개다. 동일 PK가 이미 있으면 건너뛰므로 기존 가격과 현재 재고는 유지된다. SQL은 앱 시작 시 자동 적용되지 않으므로 코드 pull이나 서버 재시작만으로 기존 DB에 추가되지 않는다.

## FR-02 사육 조건 스키마 적용

기존 DB와 신규 DB 모두 기본 스키마와 동물 카탈로그가 준비된 뒤, 대상 DB와 권한을 확인하고 아래 파일을 한 번 적용한다. 기존 테이블·행은 유지되며 빈 테이블만 추가된다. 애플리케이션 DB 계정에 이 테이블의 조회 권한이 필요하다.

```powershell
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-adopt-care-profile.sql
```

`adopt_care_profile`은 동물 PRODUCTID당 현재 프로필 한 행만 보관한다. 동물 ID는 기존 PRODUCT를 참조한다. 비활성이거나 승인 시각, 출처 ID·버전, 근거 요약, 주의사항, 판정 값이 누락된 행은 추천 대상에서 제외된다. `conditions_supported`는 검토된 필수 조건을 현재 판정기에서 모두 확인할 수 있을 때만 활성화한다. 치수의 NULL은 검토 결과 해당 축에 적용할 최소 기준이 없음을 뜻한다. 실제 동물의 기준, 출처 승인·변경 절차, 개정 이력과 증빙의 관리 방식은 팀 합의 후 확정한다.

코드 pull, WAR 재빌드, 서버 재시작은 이 SQL을 자동 적용하지 않는다. 각 팀원은 앱이 실제 사용하는 DB에 스키마를 한 번 적용해야 한다. 같은 DB·계정으로 `SHOW search_path;`와 `SELECT to_regclass('product'), to_regclass('adopt_care_profile');`을 실행하면 Mapper가 이름으로 찾을 수 있는 객체를 확인할 수 있다. 누락이 확인되면 [필수 테이블 누락 복구](#필수-테이블-누락-복구) 절차를 따른다. 빈 테이블 적용 후 승인된 사육 조건이 없으면 추천 없음 안내가 표시되는 것이 정상이다. 테스트용 fixture를 일반 개발 DB에 넣어 추천을 강제로 활성화하지 않는다.

격리 PostgreSQL에서 화면 통합 테스트를 실행할 때만 위 파일 적용 뒤 아래 테스트 전용 SQL을 한 번 적용한다. 합성 데이터이며 WAR와 기본 시드에 포함되지 않는다. 일반 개발 DB와 운영 DB에는 적용하지 않는다.

```powershell
psql -X -v ON_ERROR_STOP=1 -f src/test/resources/database/adopt-care-profile-fixture.sql
```

## 승인 양육 근거·필수 용품·판매 상태 준비

[승인 데이터 연결 가이드](APPROVED_ADOPTION_DATA.md)에 따라 새 빈 검토 테이블과 비활성 검토 행을 준비한다. 실제 사육 수치·내용 승인·판매 상품 및 가격·판매 상태 의미는 담당자가 확인한다. 검토용 시드는 기존 행을 덮어쓰지 않고 자동 승인하지 않는다. 이 선택 기능의 테이블이 없으면 해당 공급자는 미제공으로 처리한다. 기존 필수 테이블 점검과 자동 초기화 금지 원칙은 유지한다.



## 시연용 DB 한 번에 준비 (선택)

실제 검토 데이터 없이 추천 → 합성 → 14일 계획 → 장바구니를 확인하기 위한 절차. 가상 용품과 시연용 승인이 들어가므로 **빈 시연 전용 DB에서만** 적용, 운영·공용 DB 적용 금지.

```bash
D=src/main/resources/database
for f in jpetstore-postgresql-schema.sql jpetstore-postgresql-dataload.sql \
         jpetstore-postgresql-adopt-care-profile.sql jpetstore-postgresql-adopt-data.sql \
         jpetstore_first14_rag_seed.sql jpetstore-postgresql-adopt-data-drafts.sql \
         jpetstore-postgresql-result-history.sql; do
  psql -X -v ON_ERROR_STOP=1 -f $D/$f
done
PGOPTIONS="-c jpetstore.allow_demo_approval=on" psql -X -v ON_ERROR_STOP=1 -f $D/jpetstore-postgresql-demo-approval.sql
PGOPTIONS="-c jpetstore.allow_demo_supplies=on" psql -X -v ON_ERROR_STOP=1 -f $D/jpetstore-postgresql-demo-supplies.sql
```

- 열리는 동물 20종. 종 확인 필요 4종(`AV-CB-01`, `AV-SB-02`, `FI-SW-01`, `RP-LI-02`)과 제외 2종(`FI-SW-02`, `RP-SN-01`)은 미승인
- 사육 조건은 제한 없음, 화면에 `[시연용]` 표시. 생활 조건에 따른 추천 걸러내기 확인 불가
- AI 설명·합성은 FastAPI `llm` 모드와 API 키 필요, 14일 계획은 `rag` 모드로 가능
