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

## 원화 가격 적용

화면은 원화 표시, 기본 시드는 달러 값이므로 시드 적용 후 한 번 실행(1달러=1,400원, 10원 자리 이하 절삭). 기존 DB도 동일.

```bash
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-krw.sql
```

- 단가 1,000 미만인 행만 환산, 재실행 안전. 달러 값 시드를 추가 적용한 경우 다시 실행
- 시연용 통합 SQL(`jpetstore-postgresql-demo-all.sql`)에는 포함됨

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

## FR-08 결과 보관함 추가

기존 ACCOUNT가 있는 앱 스키마에서 아래 파일을 한 번 적용한다. 재적용해도 기존 저장 행은 유지된다. 공유 DB는 담당자가 대상과 권한을 확인한 뒤 적용한다.

```powershell
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-result-history.sql
```

[보관함 스키마와 검증 절차](FR-08_RESULT_HISTORY.md)

## Docker로 전체 실행 (시연용)

루트 `.env`에 `JPETSTORE_DB_PASSWORD`, `fastapi/.env`에 OpenAI 설정을 넣은 뒤 실행.

```bash
docker compose up --build        # http://localhost:8080/jpetstore/
JPETSTORE_PORT=8081 docker compose up --build   # 8080 사용 중인 경우
```

DB는 첫 실행에만 시연용 데이터로 초기화. 데이터까지 지우고 다시 만들 때만 `docker compose down -v`.

## 시연용 DB 한 번에 준비 (선택)

실제 검토 데이터 없이 추천 → 합성 → 14일 계획 → 장바구니를 확인하기 위한 절차. 가상 용품과 시연용 승인이 들어가므로 **빈 시연 전용 DB에서만** 적용, 운영·공용 DB 적용 금지.

빈 DB를 만든 뒤 파일 하나 실행. PowerShell·bash 공통, 기존 테이블이 있으면 변경 없이 중단.

```bash
createdb -h 호스트 -p 포트 -U 사용자 jpet_demo
psql -X -h 호스트 -p 포트 -U 사용자 -d jpet_demo -f src/main/resources/database/jpetstore-postgresql-demo-all.sql
```

PC에 `psql`이 없고 PostgreSQL이 Docker 컨테이너인 경우:

```bash
docker cp src/main/resources/database 컨테이너:/tmp/jpet-sql
docker exec 컨테이너 createdb -U 사용자 jpet_demo
docker exec 컨테이너 psql -X -U 사용자 -d jpet_demo -f /tmp/jpet-sql/jpetstore-postgresql-demo-all.sql
```

이후 `.env`의 `JPETSTORE_DB_URL`을 `jpet_demo`로 변경.

### 시연용 사육 조건

기존 시연 DB에는 `jpetstore-postgresql-demo-care-conditions.sql`만 추가 실행. 값의 근거와 미결정 항목은 [CARE_CONDITION_SOURCES.md](CARE_CONDITION_SOURCES.md).

- 열리는 동물 20종. 종 확인 필요 4종(`AV-CB-01`, `AV-SB-02`, `FI-SW-01`, `RP-LI-02`)과 제외 2종(`FI-SW-02`, `RP-SN-01`)은 미승인
- 개는 산책·돌봄 시간, 파충류·새·금붕어는 사육 공간 치수로 추천에서 제외 가능. 치수 미입력 시 해당 동물 제외
- AI 설명·합성은 FastAPI `llm` 모드와 API 키 필요, 14일 계획은 `rag` 모드로 가능

### 가상 용품 후보(보급형·기본형·고급형)

통합 SQL에는 포함. 가상 용품을 이미 적용한 DB는 아래 파일 추가 실행.

```bash
PGOPTIONS="-c jpetstore.allow_demo_supplies=on" psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-demo-supply-options.sql
```

- 같은 연결 상품의 품목이 선택 후보, 기본값은 승인된 연결 품목. 실제 상품 연결 시에도 동일 규칙

### 화면 문구 정리 (`jpetstore-postgresql-storefront.sql`)

- 화면의 `[가상]`·`[시연용]` 표시를 상품 문구로 변경, ID·가격·재고·사육 조건은 미변경. `demo-all.sql`에 포함
- 이미 만든 시연 DB에는 이 파일만 추가 적용(재적용 가능)
- 상품·가격·재고는 계속 가상 데이터. 적용 후 `demo-supplies.sql` 재실행은 이름 검사에서 중단

## 애플리케이션 실행

저장소 루트에 `.env`가 없으면 `.env.example`을 복사한다. 기존 `.env`의 팀원별 설정은 유지한다. 애플리케이션 계정에는 대상 스키마 사용 권한과 필요한 테이블 조회·삽입·수정 권한이 필요하다.

```powershell
if (-not (Test-Path -LiteralPath .env)) { Copy-Item .env.example .env }
```

`.env`에 `JPETSTORE_DB_URL`, `JPETSTORE_DB_USER`, `JPETSTORE_DB_PASSWORD`를 한 줄에 하나씩 입력한다. URL 형식은 `jdbc:postgresql://호스트:포트/데이터베이스명`이며 사용자명과 비밀번호는 별도 항목에 둔다. 비밀번호에 달러 기호나 공백 등 특수 문자가 있으면 작은따옴표로 감싼다. 파일 내용이나 접속 정보를 출력·공유하지 않는다.

### Windows PowerShell 자동 실행

```powershell
.\run-local.ps1
```

다른 디렉터리에서도 호출 연산자와 따옴표로 감싼 스크립트 경로를 사용할 수 있습니다. 예를 들어 `& 'C:\개발 작업\jpetstore-6\run-local.ps1'`처럼 실행합니다. 스크립트는 자신의 위치에서 `.env`를 읽으며 빈 줄과 주석을 건너뜁니다. 작은따옴표 또는 큰따옴표 안의 달러 기호와 공백을 보존합니다. 인용된 값에서 `\\`와 사용 중인 따옴표 앞의 역슬래시는 이스케이프로 처리합니다.

- **환경변수 오류** — 루트의 `.env`에 세 필수 값을 입력하고 짝이 맞는 따옴표를 사용합니다. 비밀번호를 콘솔이나 이슈에 붙여 넣지 않습니다.
- **DB 연결 및 인증 오류** — 서버에 접속할 수 없으면 PostgreSQL 서비스나 컨테이너와 JDBC 호스트·포트를 확인합니다. 인증 또는 접속 권한 오류가 표시되면 `.env`의 계정·비밀번호와 서버의 접속 허용 규칙을 확인합니다. 그 외 연결 실패는 DB 이름과 TLS 설정도 확인합니다.
- **필수 테이블 점검** — `psql.exe`를 PATH에 추가하거나 Windows PostgreSQL 기본 설치 경로에 설치합니다. 자동 실행은 JDBC URL에 옵션이 없거나 `sslmode` 단독 옵션이 있는 경우를 지원합니다. 앱 계정의 검색 경로에서 기본 테이블 13개와 `adopt_care_profile`을 읽기 전용으로 확인한 뒤 Maven을 실행합니다. 테이블 존재 여부를 확인하며 컬럼, 데이터, 테이블별 권한은 별도로 확인합니다. JDBC 설정을 재현할 수 없는 환경에서는 같은 DB·계정·검색 경로를 JDBC 클라이언트에서 사용해 스크립트의 `schemaQuery`를 실행하고, 결과가 `schema-check:`이면 아래 수동 실행 절차를 따릅니다.
- **포트 충돌** — 표시된 PID와 프로세스를 확인합니다. 해당 앱의 콘솔에서 Ctrl+C 또는 서비스 관리 도구로 정상 종료한 뒤 재실행합니다.
- **빌드 또는 서버 오류** — 프로젝트 Maven Wrapper는 빌드와 테스트가 성공한 뒤에만 Tomcat을 실행합니다. 시작 로그를 확인하고 `http://localhost:8080/jpetstore/`에 접속합니다. 실행 창에서 Ctrl+C로 종료합니다.
- **실행 정책** — 조직 정책이 허용한다면 해당 프로세스에만 적용되는 `powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\run-local.ps1"` 명령을 사용할 수 있습니다. 그룹 정책으로 제한되는 환경에서는 관리자에게 확인하거나 아래 수동 명령을 사용합니다.

#### 필수 테이블 누락 복구

1. 먼저 `.env`가 프로젝트 DB를 가리키는지 확인합니다. 같은 앱 계정으로 `SHOW search_path;`를 실행하고, `psql`의 `\dt *.*`로 대상 테이블이 다른 스키마에 이미 있는지 확인합니다. 테이블이 있으면 DB 담당자와 앱 계정의 검색 경로, 대상 스키마의 `USAGE` 권한, 테이블 권한을 확인합니다.
2. `adopt_care_profile`만 실제로 없고 `product`가 준비되어 있으면 [FR-02 사육 조건 스키마 적용](#fr-02-사육-조건-스키마-적용)의 SQL 파일만 실행합니다. 적용 계정의 생성 대상과 앱 계정의 검색 경로가 같은 스키마를 가리키는지 확인합니다.
3. 새 빈 프로젝트 DB임을 확인했다면 [데이터베이스 생성 및 초기화](#데이터베이스-생성-및-초기화)의 순서대로 기본 스키마, 개발용 시드, 사육 조건 스키마를 수동 적용합니다.
4. 기존 DB의 기본 테이블이 실제로 누락됐다면 전체 초기화 파일을 다시 실행하지 않습니다. 저장소에는 부분 복구용 SQL이 없습니다. DB 담당자가 백업을 확보하고 `jpetstore-postgresql-schema.sql`의 누락 테이블 정의, FK·인덱스, 원래 데이터 및 주문 번호 복원 필요성을 확인한 뒤, 검토한 복구 SQL을 격리 DB에서 검증하고 적용합니다.

자동 실행 스크립트는 위 SQL을 적용하거나 시드를 적재하지 않습니다.

### PowerShell, Maven과 로컬 Tomcat

Spring MVC와 Tomcat에는 `.env` 자동 로딩 기능이 없다. 저장소 루트의 PowerShell에 아래 블록을 붙여 넣고 **같은 셸**에서 Maven 또는 Tomcat을 시작한다. 값은 현재 프로세스와 자식 프로세스에만 전달된다.

```powershell
$dbEnvFile = '.env'
$dbEnvNames = 'JPETSTORE_DB_URL', 'JPETSTORE_DB_USER', 'JPETSTORE_DB_PASSWORD'
$dbEnvValues = @{}
foreach ($line in Get-Content -LiteralPath $dbEnvFile -Encoding UTF8 -ErrorAction Stop) {
    if ($line -match '^\s*(JPETSTORE_DB_URL|JPETSTORE_DB_USER|JPETSTORE_DB_PASSWORD)\s*=(.*)$') {
        $name = $Matches[1]
        $raw = $Matches[2].Trim()
        if ($raw.StartsWith("'")) {
            if ($raw -notmatch "^'((?:[^'\\]|\\.)*)'\s*(?:#.*)?$") { throw "Invalid value for $name." }
            $dbEnvValues[$name] = $Matches[1] -replace '\\([''\\])', '$1'
        } else {
            if ($raw -match '^"' -or $raw -match '\$') { throw "Use single quotes for $name." }
            $dbEnvValues[$name] = ($raw -replace '\s+#.*$', '').TrimEnd()
        }
    }
}
foreach ($name in $dbEnvNames) {
    if ([string]::IsNullOrWhiteSpace($dbEnvValues[$name])) { throw "Set $name in $dbEnvFile." }
}
foreach ($name in $dbEnvNames) {
    [Environment]::SetEnvironmentVariable($name, $dbEnvValues[$name], 'Process')
}
Remove-Variable dbEnvValues, line, raw, Matches -ErrorAction SilentlyContinue
```

```powershell
mvn package
mvn cargo:run -Ptomcat9
```

다른 셸에서는 같은 세 변수를 직접 내보낸 뒤 Maven 또는 Tomcat을 실행한다. Cargo 기본 주소는 `http://localhost:8080/jpetstore/`다. 직접 실행하는 Tomcat에는 같은 셸에서 `target/jpetstore.war`를 배포한 뒤 서버를 시작한다. 스토어 메뉴의 **JPetAIdopt** 또는 `/jpetstore/adopt/conditions`에서 생활 조건 입력을 연다.

### IntelliJ

Run/Debug Configurations에서 사용하는 Maven 또는 로컬 Tomcat 구성의 **Environment variables**에 프로젝트 루트의 `.env` 경로를 추가한다. 파일 선택 항목이 없는 구성은 세 변수를 개인 실행 구성에 입력하거나 위 PowerShell에서 실행한다. 비밀번호가 포함된 실행 구성을 프로젝트 파일로 공유하지 않는다.

### Docker Compose

Compose는 `.env`를 읽어 웹 컨테이너에 세 변수를 전달한다. 동일 변수의 값이 셸에도 설정되어 있으면 셸 값이 우선한다. JDBC에는 컨테이너에서 접속할 수 있는 호스트를 사용한다. Windows·macOS Docker Desktop에서 호스트 DB의 주소로 `host.docker.internal`을 사용할 수 있다. PostgreSQL의 접속 허용 여부는 환경 관리자에게 확인한다.

```powershell
docker compose --env-file .env config --quiet
docker compose --env-file .env up --build -d
```

### GitHub Actions

CI는 로컬 `.env`와 개발자 계정 대신 기존 PostgreSQL 초기화 액션으로 작업별 DB를 준비하고 임시 자격 증명을 실행 환경에 전달한다.

## 검증

- `mvn test` 또는 `mvn package`는 기존 단위 테스트와 HSQLDB Mapper 테스트를 실행한다.
- Chrome과 사용 가능한 ChromeDriver 환경에서, 새로 초기화한 격리 PostgreSQL 테스트 DB를 JDBC 환경변수로 지정한 뒤 `mvn verify -Ptomcat9`를 실행한다. 기존 화면 통합 테스트는 회원과 주문을 생성하므로 반복 실행에도 새 테스트 DB를 사용한다.
- PowerShell에서 격리 DB 접속값을 `.env.test`에 입력한 경우 위 블록의 `${d}dbEnvFile`을 `'.env.test'`로 바꿔 읽어 들인다. 실행 전 대상 DB를 확인한다.
- 새 DB에는 13개 테이블과 카테고리 5개, 상품 26개, ITEM 48개, 재고 48개, 공급업체 2개가 들어 있어야 한다. 초기 주문 번호는 1000이다. 시드를 재적용해 행 수와 기존 재고·주문 번호가 유지되는지 확인한다.
- 카테고리에서 상품 목록을 열고 상품명을 검색한다. 상품과 ITEM 상세를 확인한 뒤 개발용 계정으로 로그인하여 장바구니 추가·수량 변경·삭제를 확인한다. 주문 확정 전후에 해당 ITEM의 `inventory.qty`를 비교하고 `orders`, `orderstatus`, `lineitem`의 주문 기록을 확인한다. Tomcat만 재시작한 뒤 같은 주문과 재고를 다시 조회한다.

## HSQLDB와의 차이

실행용 WAR는 PostgreSQL JDBC를 사용한다. HSQLDB 드라이버는 테스트 범위에 있으며 원본 SQL 세 파일도 보존한다. 애플리케이션 시작 시 SQL을 자동 적용하지 않으므로 재시작해도 기존 DB의 데이터가 유지된다.

PostgreSQL의 스키마는 기존 PK·FK·인덱스·NULL 허용 여부를 유지한다. 가격과 금액은 `decimal(10,2)`이고 주문일 및 주문 상태 날짜는 원본과 같은 `date`다. 주문 목록과 상세를 조회할 때는 JDBC가 기존 Java `LocalDateTime` 필드에 매핑할 수 있도록 주문일을 자정의 `timestamp`로 읽는다. 인용하지 않은 식별자는 PostgreSQL에서 소문자로 처리되므로 기존 Mapper의 대문자 SQL과 함께 사용할 수 있다. 주문 번호는 기존 `sequence` 테이블의 `ordernum` 행을 트랜잭션에서 잠그고 증가시킨다.
