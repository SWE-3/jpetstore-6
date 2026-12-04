# JPetAIdopt 공동 개발 지침

## 1. 프로젝트와 기준 문서

JPetAIdopt는 기존 JPetStore를 확장하는 소프트웨어공학 팀 프로젝트다. 팀 저장소는 [SWE-3/jpetstore-6](https://github.com/SWE-3/jpetstore-6)이며 기본 브랜치는 `master`다.

- [PRD v1.1](docs/JPetAIdopt_PRD_v1.1.docx)은 팀이 확정한 제품 요구사항이다.
- [TRD v0.2](docs/JPetAIdopt_TRD_v0.2.md)에는 확정 기술 사항과 검토용 기술 설계가 함께 있다.
- [PostgreSQL 설정 가이드](docs/POSTGRESQL_SETUP.md)는 로컬 DB 준비, 스키마·시드 적용, 실행 및 테스트 기준이다.

최신 문서가 있으면 버전과 팀의 확정 여부를 확인한다. 확정 요구사항과 팀 결정을 우선 적용하고, PRD에 없는 기능을 추가하거나 검토용 설계와 미확정 정책을 임의로 확정하지 않는다.

## 2. 기술 스택과 코드 구조

확정된 스택은 JPetStore 기반의 Java, Spring MVC, JSP, HTML·CSS·JavaScript, Maven, MyBatis, PostgreSQL과 FastAPI 기반 AI 서버 및 RAG다. 지원 범위는 정해진 동물 카테고리 내 등록 동물 전체다. 기존 스택이나 프로젝트 구조를 변경하려면 사용자 승인을 받는다. 라이브러리와 의존성은 필요한 경우에만 도입하고 이유를 보고한다.

| 경로 | 구성 |
| --- | --- |
| `src/main/java/org/mybatis/jpetstore/` | Controller는 요청·화면·세션, Service는 업무 로직, Mapper는 DB 접근, Domain은 모델을 담당한다. |
| `src/main/resources/` | MyBatis Mapper XML, 메시지 리소스, `database/`의 초기화 SQL이 있다. |
| `src/main/webapp/` | `WEB-INF/jsp/`에 화면과 공통 레이아웃이 있고, `css/`와 `images/`에 정적 자산이 있다. |
| `src/test/java/` | 패키지별 단위·Mapper 테스트와 Chrome 화면 통합 테스트 `ScreenTransitionIT`가 있다. |

## 3. 팀 역할과 작업 범위

| 담당 | 역할 |
| --- | --- |
| 이윤호 | 동물 및 용품 더미데이터 |
| 신혁관 | 웹 프론트엔드 및 백엔드 |
| 이동화 | 웹 프론트엔드 및 백엔드 |
| 김현지 | AI, 머신러닝, FastAPI, RAG |

Codex는 웹 프론트엔드와 백엔드를 지원한다. 요청 범위에 웹·AI 인터페이스 설계 및 웹 측 연동 코드를 포함할 수 있다. 다른 팀원의 담당 영역을 임의로 구현하거나 수정하지 않으며, 팀원의 데이터와 기존 변경사항을 보존한다.

## 4. 작업 시작 전

1. `AGENTS.md`와 관련 PRD·TRD를 읽고 작업 범위와 완료 조건을 확인한다.
2. `git branch --show-current`, `git rev-parse HEAD`, `git status --short --branch -uall`로 현재 브랜치, HEAD, 수정·스테이징·미추적 파일을 확인한다.
3. `git fetch origin`으로 팀 원격의 최신 상태를 확인한다. 관련 코드와 테스트, 팀원 작업과 기능 중복, 선행 PR의 병합 상태와 의존 관계를 확인한다.
4. 기존 미커밋 변경을 보존한다. 팀원 작업과 충돌할 가능성이 있으면 겹치는 파일과 원인을 보고하고 해결 방향을 확인한다.

## 5. 기능 구현

- 기존 Controller·Service·Mapper·Domain·JSP와 공통 레이아웃을 재사용한다. Java는 주변 코드에 맞춰 2칸 들여쓰기와 기존 패키지·클래스 명명 규칙을 따른다. Maven의 formatter와 impsort 설정을 사용한다.
- 요청 범위의 파일만 수정한다. 불필요한 리팩토링과 후속 기능의 선행 구현을 피하고, 회원·상품·주문·장바구니 동작을 보존한다.
- 클라이언트 입력은 서버에서 최종 검증한다. 요청마다 사용자별 세션과 데이터 접근 범위를 검증한다.
- 임시 기능은 화면과 보고에서 임시 상태를 명확히 표시한다. 임시 기준이 필요하면 변경하기 쉽게 두고 가정과 합의가 필요한 항목을 보고한다. 가짜 AI 결과를 실제 추천처럼 표시하지 않는다.

## 6. DB 및 AI 연동

- PostgreSQL과 기존 MyBatis 구조를 사용한다. 추천 대상과 필수 사육 조건은 서버가 DB를 기준으로 판단한다. AI가 반환한 동물·상품 식별자는 DB의 유효한 후보와 대조한다.
- 가격과 예상 비용은 실제 DB의 상품 가격으로 계산한다. 근거 없는 사육 정보·수치와 AI 생성 가격을 사용하지 않는다.
- FastAPI 연동은 팀이 합의한 인터페이스를 따르고 요청 타임아웃, 오류 처리, 응답 검증을 구현한다. AI 모델과 벡터 저장소 등 미확정 기술은 팀과 합의한다.
- 사진 합성은 가상 체험으로 제공하며 실제 사육 적합성 판정에 사용하지 않는다. 장바구니에는 사용자가 직접 선택한 상품과 수량만 추가한다.

## 7. 데이터베이스 안전

- 기존 데이터와 팀원의 시드를 보존한다. 신규 동물·용품 데이터는 담당 팀원의 작업을 우선한다.
- 대상과 권한이 확인된 DB에서만 쓰기 작업을 수행한다. 쓰기 테스트는 확인된 격리 테스트 DB에서만 실행한다. 기존 DB에 `DROP`, `TRUNCATE`, 전체 초기화를 임의로 수행하지 않는다.
- 스키마를 변경할 때 기존 행의 호환성, 참조 무결성, ID 중복과 참조 충돌을 확인한다. 앱 재실행이나 초기화 재적용으로 기존 데이터가 삭제·변경되지 않도록 한다. 초기화 및 스키마 변경 절차를 문서화한다.

## 8. 로컬 실행과 환경변수 보안

- 루트의 `.env`는 로컬 설정용이다. 새 환경은 `.env.example`을 복사해 `JPETSTORE_DB_URL`, `JPETSTORE_DB_USER`, `JPETSTORE_DB_PASSWORD`를 채운다. 기존 `.env`는 보존한다. 예시 파일에는 실제 인증 정보를 넣지 않는다.
- Windows에서 로컬 개발 서버를 실행할 때는 저장소 루트의 `run-local.ps1`을 우선 사용한다. 최초 DB 준비와 수동 실행 방법은 [PostgreSQL 설정 가이드](docs/POSTGRESQL_SETUP.md)를 따른다.
- Maven·Tomcat은 실행 셸에서 환경변수를 상속하고, IntelliJ는 개인 실행 구성에서 주입한다. Spring MVC와 Tomcat은 `.env`를 자동으로 읽지 않는다. Compose는 환경 파일로 값을 전달하며 GitHub Actions는 자체 격리 DB와 임시 자격 증명을 사용한다.
- `.gitignore`는 아래 규칙을 유지한다. `.dockerignore`에서도 민감한 환경 파일을 제외해 Docker 빌드 컨텍스트와 이미지에 들어가지 않게 한다.

```gitignore
.env
.env.*
!.env.example
```

- 실제 접속 정보, 비밀번호, API 키와 인증 정보는 소스·Git·Docker 이미지에 넣거나 로그·테스트 결과·커밋 메시지·PR·최종 보고에 출력하지 않는다. 이미 추적되거나 유출된 인증 정보를 발견하면 추가 공개를 막고 값을 인용하지 않은 채 사용자에게 보고한다.

## 9. 테스트와 품질 검증

| 명령 | 용도 |
| --- | --- |
| `mvn test` | JUnit 단위·Service·Controller 및 기존 HSQLDB Mapper 테스트를 실행한다. |
| `mvn package` | 테스트를 실행하고 WAR를 패키징한다. |
| `./run-local.ps1` | Windows PowerShell에서 DB와 8080 포트를 확인한 후 Maven 빌드·테스트 및 Tomcat 실행을 진행한다. |
| `mvn cargo:run -Ptomcat9` | PostgreSQL 접속 환경을 적용한 셸에서 Tomcat으로 앱을 수동 실행한다. |
| `mvn verify -Ptomcat9` | 초기화된 격리 PostgreSQL과 Chrome 환경에서 화면 통합 및 기존 기능 회귀를 검증한다. |

변경 범위에 따라 MyBatis Mapper와 PostgreSQL 통합을 추가로 검증한다. 새 기능에는 가능하면 정상·예외·경계값 테스트를 작성한다. 기존 명명에 맞춰 단위·Mapper 테스트는 `*Test`, 통합 테스트는 `*IT`를 사용한다. HSQLDB 통과만으로 PostgreSQL 호환성을 판단하지 않는다. 실패 원인을 기록하고 테스트 삭제로 통과시키지 않는다.

자체 리뷰에서 전체 diff와 `git diff --check`를 확인하고 민감정보 및 불필요한 파일을 검사한다. 테스트 결과는 성공·실패·미실행으로 구분한다.

## 10. 브랜치와 커밋

`master`에서 직접 기능을 개발하지 않는다. 최신 팀 `master`를 기준으로 `feature/adopt-recommendations`, `fix/condition-validation`, `refactor/adopt-service`, `docs/api-specification`, `chore/environment-config`처럼 목적별 독립 브랜치를 사용한다.

사용자가 별도로 제한하지 않으면 구현 → 테스트와 자체 리뷰 → 전체 diff·민감정보 검사 → 범위 내 파일만 스테이징 → 커밋 → 푸시 → PR 생성 → 충돌 확인 → 충돌이 없으면 병합 → 로컬 `master` 최신화 → 병합된 작업 브랜치 정리까지 진행한다. 팀원 변경과 불필요한 파일을 함께 커밋하지 않는다. 강제 푸시, 임의의 `git reset --hard`, 무분별한 `git clean`을 금지한다.

독립적인 변경은 가능한 한 별도 커밋으로 나눈다. Conventional Commits의 `type: 한국어 작업 설명` 형식을 사용한다.

- `feat: 생활 조건 입력 기능 구현`
- `fix: 생활 조건 입력값 검증 오류 수정`
- `refactor: 추천 서비스 구조 개선`
- `test: 동물 추천 필터링 테스트 추가`
- `docs: FastAPI 연동 명세 작성`
- `chore: 환경변수 관리 설정 추가`
- `ci: PostgreSQL 통합 테스트 환경 개선`
- `style: 반려동물 추천 화면 디자인 개선`

## 11. Pull Request와 병합

푸시는 팀 저장소 `SWE-3/jpetstore-6`의 `origin`만 사용한다. PR의 base와 head 저장소는 모두 `SWE-3/jpetstore-6`이며, base 브랜치는 `master`, head는 현재 작업 브랜치다. 포크 이전 원본 저장소에 PR을 생성하지 않는다.

```powershell
gh pr create --repo SWE-3/jpetstore-6 --base master --head (git branch --show-current)
```

PR 제목과 본문은 한국어로 작성한다. 본문에 작업 목적, 관련 PRD·TRD 요구사항, 주요 변경 사항, 테스트 결과, 미검증 사항, 팀원이 확인할 항목을 포함한다.

사용자가 해당 작업의 병합을 별도로 제한하지 않으면 PR의 저장소와 브랜치가 올바른지 확인한다. 병합 충돌이 없으면 추가 승인 없이 즉시 병합한다. GitHub가 필수 검사, 리뷰, 권한 또는 브랜치 보호 때문에 병합을 제한하면 해당 조건을 보고하고 보호 규칙이나 권한 제한을 우회하지 않는다.

CI와 리뷰 결과는 확인해 보고한다. GitHub가 강제하는 조건 외에는 진행 중이거나 실패한 CI 및 미완료 리뷰를 병합 대기 조건으로 두지 않는다. 병합 충돌이 있으면 겹치는 변경을 확인하고 팀원 작업을 보존한다. 다른 팀원이 먼저 병합한 경우 상태를 확인하고 중복 병합을 시도하지 않는다. 병합 확인 후 작업 트리가 깨끗한 로컬 `master`에서 `git pull --ff-only`로 최신화하고 작업 트리를 확인한다. 병합 및 최신화 확인 후 이번 작업의 로컬·원격 작업 브랜치를 삭제한다. 다른 팀원의 브랜치는 보존한다. 다른 작업 트리가 사용 중이거나 PR에 포함되지 않은 커밋이 있으면 해당 브랜치를 보존하고 이유를 보고한다.

## 12. 최종 보고와 적용 범위

모든 결과는 한국어로 보고한다. 다음 내용을 포함한다.

- 작업 목적과 구현 결과, 생성·수정 파일, 주요 변경 사항, PRD·TRD 충족 여부
- 실행한 테스트와 결과, 미검증·미구현 항목, 발견한 문제와 해결 방법
- 임시 기준과 기술적 가정, 팀과 추가 합의할 항목
- 작업 브랜치, 커밋 메시지와 ID, Push 결과, PR URL, GitHub Actions 결과, 병합 여부, 최종 Git 상태
- 다음 개발 단계 권장 사항

수행하지 않은 작업은 완료로 보고하지 않는다. 이 파일에는 프로젝트 전체에 지속적으로 적용할 규칙을 기록한다. 일회성 요구사항, 작업 상태, 기능별 구현 지시는 해당 작업 프롬프트에서 관리한다. 사용자 또는 팀이 정책을 명시적으로 변경하면 최신 지시를 따른다.
