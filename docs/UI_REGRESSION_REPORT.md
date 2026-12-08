# 최신 UI 공유 Chrome 및 전체 기능 회귀 검증

**후속 수정 반영:** 아래 최초 검사에서 실패한 회원 검증·권한 4건과 용품 세션 직렬화 문제를 수정했다. 현재 결과는 문서 마지막 ‘후속 수정 결과’를 우선한다. 최초 실패 기록은 재현 근거로 보존한다.

검증일: 2026-12-08. 기준 `origin/master` = `65a4cb0c78ca5bbc4a61e035ef5e7648b68aae22`.
PR #61과 #62·#63, Java/FastAPI 호출 연동 PR #58이 병합된 상태를 기준으로 검사했다. PR 생성 전 열린 PR은 없었다.

## 1. 작업 요약

공유 `ScreenTransitionIT`의 기존 12개 메서드를 유지하며 한국어 화면, 실제 링크, 상품·품목 ID, 입력 이름을 기준으로 정상화했다. 단언 삭제·Skip·timeout 증가는 하지 않았다. 주문은 확인에서 끝내지 않고 확정·저장·내역·상세까지 확인한다.

수정한 실제 결함은 한글 폼 데이터 저장 시 문자 깨짐과 검색·추천 이미지 뒤의 잘못된 문자열이다. 기존 UTF-8 필터를 전체 요청에 적용했으며 주문·회원 한글 저장을 DB와 비교한다. 헤더를 로그인·로그아웃·내 정보·입양 지원으로 통일했다. 로고와 공개 경로는 유지한다. CSS는 수정하지 않아 기존 `ui-account-conditions-order-1`을 유지했다.

회원 검증·인증 결함은 업무 로직을 임의 수정하지 않고 `AccountValidationRegressionIT`에서 정상 상태를 기대하는 실패로 기록했다. **이 PR은 검토용이며 해당 차단 결함 해결 전 전체 서비스 최종 통과로 판단하면 안 된다.**

## 2. Git 및 변경 범위

- 작업 브랜치: `fix/ui-regression-tests`, 별도 worktree 사용.
- 원래 개발 디렉터리와 `master`는 작업 시작 당시 상태로 보존했다.
- 수정: 공유 Chrome 테스트, CI 격리 DB 명시, 공통 헤더, 검색·추천 JSP, `WEB-INF/web.xml`.
- 추가: 공통 UI/DB 검증 도구, 서비스·용품·회원 검증 회귀 테스트, 본 보고서.
- Java 업무 로직, SQL 시드, RAG 원천, FastAPI 구현, AGENTS.md, 환경 파일은 변경하지 않았다.
- 커밋·Push·PR·CI의 최종 상태는 연결된 PR 및 최종 보고에 기록한다. 병합하지 않는다.

## 3. 수정 전후 실제 테스트 결과

최종 fresh DB의 `clean verify` 결과다. 기존 203개에는 외부 FastAPI 계약 3개가 포함된다. 총 Java 243개 중 239개 통과, 회원 결함 재현 4개 실패, 오류·Skip 0개다. Python 51개는 별도 집계다.

| 종류 | 수정 전 통과/전체 | 최종 통과/전체 | 실패 | 오류 | Skip |
|---|---:|---:|---:|---:|---:|
| Java 단위·Mapper·Controller·Service | 200/203 | 203/203 | 0 | 0 | 0 |
| 공유 ScreenTransitionIT | 1/12 | 12/12 | 0 | 0 | 0 |
| 추가 Chrome 서비스·용품 회귀 | 미실행 | 8/8 | 0 | 0 | 0 |
| 회원 검증·인증 HTTP 회귀 | 미실행 | 0/4 | 4 | 0 | 0 |
| PostgreSQL 통합 | 16/16 | 16/16 | 0 | 0 | 0 |
| Python FastAPI | 미실행 | 51/51 | 0 | 0 | 0 |

수정 전 Java Skip 3개는 실제 FastAPI 서버 환경변수가 없었기 때문이다. 최종 검사에서는 별도 로컬 rag/stub 서버를 실행하여 이 3개도 실제 HTTP로 검사했다. Python 모델 호출 관련 테스트는 mock 검사를 포함하며 51개 성공을 실제 모델 성공으로 해석하지 않는다.

실행 명령(각 회차 새 격리 DB 사용):

```sh
./mvnw --batch-mode --no-transfer-progress -Dlicense.skip=true \
  -Dformatter.skip=true -Dimpsort.skip=true clean verify -Ptomcat9 \
  -Dcargo.servlet.port=18081 -Dcargo.rmi.port=18005 -Dcargo.tomcat.ajp.port=18009 \
  -Djpetstore.test.baseUrl=http://127.0.0.1:18081/jpetstore \
  -Dselenide.screenshots=false -Dselenide.savePageSource=false
python -m pytest fastapi/tests -q
```

DB 접속 환경변수는 **폐기 가능한 격리 DB**에만 지정한다. `JPETSTORE_P0_DISPOSABLE_DB=true`를 명시해야 화면 쓰기 검사가 실행된다. 개발 DB를 이 플래그로 지정하면 안 된다. 스키마·기본 시드·사육 조건 fixture·RAG 시드·입양 검토 테이블 적용 순서는 [기존 DB 가이드](POSTGRESQL_SETUP.md)와 `.github/actions/setup-jpetstore-postgres/action.yml`을 따른다. 인증 정보는 보고서나 명령 로그에 기록하지 않는다.

실제 FastAPI 계약 검사를 포함하려면 별도 loopback 서버의 `JPETSTORE_AI_CONTRACT_URL`(rag), `JPETSTORE_AI_CONTRACT_STUB_URL`(stub)을 지정한다. Chrome의 실제 RAG 계획 검사는 웹 서버에도 `JPETSTORE_AI_BASE_URL`, `JPETSTORE_AI_CONNECT_TIMEOUT_MS`, `JPETSTORE_AI_READ_TIMEOUT_MS`, `JPETSTORE_AI_MAX_RESPONSE_BYTES`를 전달한다. AI 미설정 환경에서는 동일 Chrome 메서드가 생성 불가 안내를 검증하며 가짜 계획을 주입하지 않는다.

## 4. 공유 Chrome 12개 수정 내역

| 메서드 | 기존 첫 실패 원인 | 변경 및 보존한 목적 | 최종 |
|---|---|---|---|
| testAdoptionLivingConditions | 과거 생활 조건 제목 | 최신 제목, 바인딩 오류·입력 복원·후보 없음 유지 | 통과 |
| selectsOnlyEligiblePostgresqlCandidatesAndClearsPhotoAfterChangingAnimal | 기존에도 통과 | 적격 후보 순서·변조 선택·사진 교체·동물 변경 시 정리 유지 | 통과 |
| testOrder | 검색 결과 테이블 소실 | 실제 검색 카드·품목, DB 가격×수량, 별도 배송지 주문 확정·DB 저장·내역·상세 | 통과 |
| testRegistrationUser | 영문 로그인 안내 | 최신 한국어·폼 이름, 실제 가입 후 로그인 | 통과 |
| testUpdateProfile | User Information h3 소실 | 실제 회원 수정·저장 후 DB 전화번호 비교 | 통과 |
| testSelectItems | Fish 제목 | 카테고리→품종→품목→돌아가기, 실제 ID와 속성 | 통과 |
| testViewCart | Shopping Cart 문구 | 한국어 장바구니·빈 상태 | 통과 |
| testViewHelp | ? 링크 | 실제 도움말 URL·한국어 제목 | 통과 |
| testCategoryCardsOnCatalogHome | 영문 카테고리 제목 | 5개 한국어 카테고리·홈 복귀 | 통과 |
| testCatalogNavigation | 영문 카테고리 제목 | 실제 메뉴·용품 필터·빈 검색·동물 탐색 이동 | 통과 |
| testCategoryCardImagesOnCatalogHome | 영문 카테고리 제목 | 5개 이미지 클릭 대상과 이동 유지 | 통과 |
| testLogoContent | 영문 카테고리 제목 | 브랜드 로고로 홈 복귀·다른 카테고리 이동 | 통과 |

홈 첫 요청의 `c:url`이 세션 쿠키 확립 전 `;jsessionid`를 붙이는 경우도 있어 경로와 query의 의미를 기준으로 링크를 선택한다. 고정 테이블 행·4자리 주문 번호 가정은 제거했다. 각 검사 후 Chrome을 닫아 세션을 분리한다. 실패 화면 캡처 자동 생성은 껐으며 실패 자체는 그대로 반환한다.

## 5. 기존 서비스 기능

| 기능 | 검증 방법·범위 | 결과 |
|---|---|---|
| 시작·홈·로고·메뉴·푸터 | 실제 Chrome 이동, 이미지, 링크 | 통과 |
| 5개 동물 카테고리 | DB 상품 ID 목록과 카드 비교 | 통과 |
| 품종 26종·판매 품목 | 대표 이미지 전부 로드, 실제 품목별 가격·재고·ID 비교 | 통과 |
| 검색 | 실제 DB 검색 개수, 이미지, 결과 없음 | 통과 |
| 동물 용품 | 격리 전용 fixture의 목록·필터·가격·재고·수량·장바구니 | 통과 |
| 장바구니 | 동일·복수 상품, 수량 3, 새로고침, 삭제, 단가·합계 | 통과 |
| 로그인·로그아웃 | 정상·오류·변경 비밀번호·로그아웃 후 주문 접근 | 통과 |
| 회원가입·정보 저장 | 생성·한글 이름·전화·주소·관심 동물·설정·DB 재조회 | 정상 흐름 통과, 예외 결함 별도 |
| 주문 입력·동일 배송지 | 시연용 카드, 확인·확정·저장 | 통과 |
| 별도 배송지 | 한글 배송지, 수량×DB 단가, 주문 완료·DB 비교 | 통과 |
| 주문 내역·상세 | 화면 주문 번호와 실제 주문 저장 결과 대조 | 통과 |

가격은 `$` 및 소수점 두 자리로 검증한다. 고정 예시 가격을 무조건 기대하지 않고 테스트 DB의 실제 `item.listprice`로 계산한다. 주문은 시연용 저장 기능이며 실결제가 아니다. 장바구니는 세션 데이터로 별도 영구 DB 테이블이 없다.

## 6. 입양 지원 FR별 판정

| FR | 실제 구현 | Java·PG 검사 | Chrome | 실제 AI·RAG | 판정 |
|---|---|---|---|---|---|
| FR-01 생활 조건 | 입력·검증·복원·선호 복수 선택·선택 사진 | 정상·오류·경계·단위 변환 | 필수 오류, 실제 ID 복원, 카드 클릭·Space, 반려동물 입력 제어 | 해당 없음 | 구현·검증 |
| FR-02 추천·선택 | DB 적격 후보와 AI 설명 확장 | 후보·순서·revision·세션·CSRF·변조 요청 | 적격 2건/후보 없음 구분·선택 변경 | rag 모드 설명 미제공 503, stub 설명 계약 성공; 실제 LLM 미검증 | DB 흐름 완료, 모델 연동 대기 |
| FR-03 사진 입력 | 기기·카메라 입력·미리보기·교체·삭제·건너뛰기 | 파일 형식·내용·크기·세션·revision·CSRF | 정상·빈 파일·형식·초과·취소·재업로드·삭제·skip | 합성 동의 전 전송 없음 | PC 검증, 실제 모바일 카메라 미검증 |
| FR-04 가상 합성 | 동의·비동기 요청·상태·재시도·안전 검증 | mock 계약·오류·타임아웃·상태 정리 | 동의 dialog 열기·취소·동의 제출, 합성 실패 시 원본 유지 | 실제 이미지 모델 미호출 | 조건부 완료 |
| FR-05 첫 14일 계획 | 승인 source ID·hash 검증, 생성·표시 | mock·실제 FastAPI 계약·PG 승인/해시/14일 완전성 | 임시 승인 fixture→실제 rag HTTP→1~14일 표시 | 실제 로컬 JSONL RAG 성공, 실제 LLM·벡터 DB 미검증 | 현재 rag 모드 검증 |
| FR-06 준비물·비용 | 승인 매핑·판매 상태·가격·필수 1+추가 수량 | PG 실제 가격·재고·미승인·변경·재적용 | 빈 상태·격리 fixture의 필수 1+추가 2 비용 계산 | AI 생성 가격 사용 안 함 | 구현 범위 검증 |
| FR-07 장바구니 | 명시 선택·수량·가격 재확인·중복 방지 | Java·PG 계약 검사 | 카탈로그 및 입양 준비물→명시 선택한 수량 3개 장바구니 연결 | 해당 없음 | 구현 범위 검증 |
| FR-08 보관함(P1) | 영구 결과 보관·재조회·삭제 미구현 | 미실행 | 미실행 | 해당 없음 | 미구현, 이번 작업에서 추가 안 함 |

독립적인 생활 공간/환경 분석 결과 화면·엔드포인트는 현재 코드에서 확인되지 않았다. 사진 합성이나 DB 적합성 필터를 별도 환경 분석 AI 구현으로 보고하지 않는다. RAG는 현재 로컬 JSONL 근거 검증·조회 방식이며 벡터 검색 서비스 전체가 검증된 것은 아니다.

## 7. PostgreSQL 통합

기존 테스트 16개를 모두 실제 PostgreSQL 14.24에서 실행했다. `DemoSupplyCatalogPostgresqlIT` 3개, `SupplyCatalogPostgresqlIT` 1개, `AdoptionFlowPostgresqlIT` 3개, `ApprovedAdoptionDataPostgresqlIT` 9개다. 이전 opt-in 재적용 오류는 재현되지 않았다. 명시 opt-in 요구와 수정 가격·재고·매핑·승인 취소 보존을 그대로 검사했다.

별도 신규 클러스터 `127.0.0.1:55495`와 매 회차 새 DB를 사용했다. 최종 DB는 `regression_final4`다. 기존 개발 DB에는 테스트 회원·주문·승인·시연 데이터를 쓰지 않았다. Chrome 용품 fixture는 고유 상품·품목·매핑만 생성하고 해당 행만 검사 종료 후 삭제한다. 계획 fixture의 임시 승인은 finally에서 해제한다. 이 임시 승인은 실제 데이터 승인과 무관하다.

중간 검사에서 전체 데모 시드를 Chrome에 commit하면 다른 PG 검사의 빈 상태 가정을 오염시키는 문제가 확인됐다. 이를 고유 fixture와 명시 정리로 교체했으며 기대값을 완화하지 않았다. 전 회차 DB를 재사용하지 않고 최종 재실행했다.

## 8. 발견 결함 및 처리

| 결함 | 재현·예상/실제 | 원인·파일·영향 | 담당·처리 |
|---|---|---|---|
| 한글 주문·회원 저장 문자 깨짐 | 한글 주소 저장→DB 재조회. 원문 기대, Latin-1 오해석 문자열 저장 | `WEB-INF/web.xml` UTF-8 필터가 `/adopt/*`에만 적용 | 웹 설정, `/*`로 최소 수정 후 재검증 |
| 검색·추천 화면에 태그 잔여 문자열 | 검색/추천의 사진 뒤에 `loading=...` 문자열 노출 | SearchProducts.jsp·Recommendations.jsp의 중복 태그 꼬리 | 프론트, 제거·노출 방지 단언 |
| 필수 회원 정보 검증 누락 | 필수 텍스트를 빈 값으로 제출. 저장 거절 기대, account 1행 저장 | AccountController.newAccount에서 검증 없이 insertAccount | Java 백엔드, 미수정·회귀 실패 |
| 이메일·비밀번호 확인 누락 | 잘못된 이메일과 다른 확인값 제출. 거절 기대, 저장됨 | 같은 경로 및 반복 비밀번호 검증 누락 | Java 백엔드, 미수정·회귀 실패 |
| 중복 회원 500 | 같은 계정 가입을 2회 요청. 입력 안내 기대, 500 | 중복 계정 SQL 예외 미처리 | Java 백엔드, 미수정·회귀 실패 |
| **비로그인 회원 수정 가능** | 격리에서 생성한 계정에 인증 쿠키 없는 수정 요청. 원본 보존 기대, 이름이 변경됨 | AccountController.editAccount에서 요청 username을 신뢰하고 세션/소유자 검사 없이 updateAccount | **Java 백엔드, 병합 차단**. 인증 및 세션 기준 대상 고정·회귀 통과 필요 |
| 종료 시 세션 직렬화 경고 | 용품 카탈로그 사용 후 검증 Tomcat 종료 | SupplyCatalogController.PageOffers가 Serializable이 아님, NotSerializableException | Java 백엔드, 미수정. 정상 요청 실패와 구분; 재시작 후 제안 토큰 보존 미보장 |

오류 근거는 Maven failsafe XML 및 텍스트의 해당 메서드 결과다. 비밀번호·토큰·실제 접속 정보·전체 세션 ID는 보고서에 싣지 않는다. 팀원에게 메시지나 메일을 임의 전송하지 않고 이 보고서와 검토용 PR로 전달한다.

로그인 폼의 데모 기본값은 기존 SignonForm.jsp의 하드코딩에서 온 것이다. 이번 테스트에서 환경 파일을 읽어 넣은 값이 아니며 인증 값은 여기 재기재하지 않는다. 기본값 제거 여부는 팀 결정이 필요하다.

## 9. 반응형·접근성

| 실제 viewport | 결과 | 범위 |
|---|---|---|
| 1920px | 통과 | 아래 17개 주요 화면 |
| 1440px | 통과 | 동일 |
| 1280px | 통과 | 동일 |
| 768px | 통과 | 동일 |
| 390px | 통과 | 동일 |

1920·1440·1280·768·390px를 실제 Chrome headless 렌더링에서 검사한다. 단순 HTTP 검사가 아니다. 시작·홈·카테고리·품종·품목·용품·장바구니·로그인·가입·회원 수정·주문 입력·생활 조건·추천·사진·양육 계획·준비물·도움말을 대상으로 한다.

문서 가로 넘침, 입력창 화면 밖 배치, 입력창과 버튼 겹침, 표시 이미지 로드, 실제 viewport 너비, 생활 조건의 포커스 outline을 확인한다. 선호 카드 전체 클릭·Space 토글·실제 checkbox·복수 선택·한국어 안내를 검증한다. 사진 카메라의 capture 속성 확인을 실제 휴대전화 카메라 촬영 성공으로 보고하지 않는다. 모든 화면의 시각적 완성도를 픽셀 단위로 육안 승인한 것은 아니며 자동 렌더링 검사의 범위로 한정한다. 불필요한 화면 캡처는 생성하지 않았다.

## 10. 빌드·배포·CI

Java 21.0.6, Maven Wrapper, Tomcat 9.0.120, Chrome 158.0.8127.108, Selenium 4.53.0, Selenide 7.19.2를 사용했다. clean package 단계에서 WAR·exploded를 만들고 같은 소스의 WAR를 별도 Tomcat에 배포했다. 전체 verify의 최종 반환값은 회원 검증 결함 때문에 실패한다. 패키징 성공과 전체 검증 통과는 구분한다.

소스·WAR·exploded의 CSS, JavaScript, web.xml, 공통 헤더, 회원/주문 JSP 내용이 일치한다. Cargo 배포 WAR의 SHA-256도 target WAR와 일치한다. 실제 HTTP의 CSS(200, text/css)와 JavaScript(200, text/javascript) 내용이 소스와 같다. 브라우저 캐시 비활성화에 의존하지 않았다. CDP 158/157 및 BiDi 로그 수집 경고가 있었지만 실제 Chrome 동작 검사는 실행됐다.

작업 기준 master의 Java CI·CodeQL·FastAPI contract는 성공이었다. Container Support는 조회 시 queued였다. 신규 PR 검사는 최종 보고 시 조회한 상태를 명시하며, 미완료 검사를 성공으로 표현하지 않는다. 관리자 우회·자동 병합은 하지 않는다.

## 11. 기존 작업·환경 보호

기존 개발 디렉터리의 `.env`와 미커밋 파일, 사용자 서버, PostgreSQL, 다른 팀원 브랜치를 보존했다. 기존 사용자 Tomcat PID 51776(8080), PostgreSQL PID 55386(5432)을 종료하지 않았다. 검증 HTTP 18081, shutdown 18005, AJP 18009, PostgreSQL 55495, FastAPI rag 18090·stub 18091을 사용했다. Chrome base URL은 명시적으로 18081로 지정하여 8080에 접근하지 않았다.

작업 종료 시 이번 작업에서 시작한 검증용 Tomcat·Chrome·FastAPI·격리 DB 프로세스만 정리한다. 원래 프로세스가 유지됨을 재확인했다. 원래 프로젝트를 clean하지 않았고 WAR를 교체하지 않았다.

## 12. 남은 작업·담당

1. Java 백엔드: 위 회원 인증·입력·중복 검증 차단 결함 수정 후 실패 4개를 유지한 채 재검증. 권한 검증 우선.
2. Java 백엔드: 카탈로그 제안 토큰 세션 직렬화 정책 확인.
3. 데이터 담당: 실제 판매 용품·가격·재고·판매 코드와 사육/근거 승인은 본 fixture 검증과 별개로 진행. 이번 작업에 실제 승인 데이터 변경 없음.
4. AI 담당: 실제 LLM 설명·이미지 모델·비용 승인된 환경, 실제 공간 분석 범위, 벡터 검색 기반 RAG는 별도 확인. 실제 외부 유료 API를 무단 호출하지 않았다.
5. 프론트 담당: 모바일 실기기 촬영 및 전체 시각적 최종 승인. 데모 로그인 기본값 정책 협의.
6. PR 검토자: 검토용 PR이며 회원 권한 결함 해결 전 전체 서비스 승인/병합 금지.

## 13. 최종 판정

| 영역 | 판정 | 근거 |
|---|---|---|
| 프론트 UI | 조건부 완료 | 최신 UI 유지, 발견 템플릿·인코딩 결함 수정, 실기기/육안 최종 승인은 별도 |
| 공유 Chrome 정상화 | 완료 | 기존 12개 유지 및 통과 |
| 기존 서비스 회귀 | 조건부 완료 | 정상 사용자 흐름과 DB 검사, 회원 예외·인증 결함 잔존 |
| 입양 지원 검증 | 조건부 완료 | 현재 구현·fixture 흐름 검사, 미구현 P1 및 실제 외부 모델 구분 |
| 실제 AI 연동 검증 | 조건부 완료 | Java→FastAPI HTTP 및 로컬 RAG 14일 계획 성공, 실제 외부 모델 미검증 |
| 전체 서비스 최종 검증 | **미완료** | 회원 인증·검증 차단 결함과 실제 모델·실기기 미검증을 숨기지 않음 |

## 재현 결과 보존

최종 로컬 Maven 로그와 XML은 `/tmp/jpetstore-ui-regression-runtime/final4.log`, 별도 worktree의 `target/surefire-reports`, `target/failsafe-reports`에 남겼다. 임시 로그·실행 환경·인증 정보는 Git에 추가하지 않는다. 공유 테스트의 수정 전 결과는 보호된 임시 runtime의 baseline-results에 보존했다.

## 후속 수정 결과 — 회원 검증·권한 및 데이터 전체 점검

2026-12-08 사용자 후속 요청에 따라 최초 회귀 검사에서 발견된 Java 백엔드 결함을 수정했다.

- 회원 가입/수정의 필수값, DB 컬럼 길이, 기본 이메일 형식, 비밀번호 확인, 표시 언어·관심 동물 값을 서버에서 검증한다. 비밀번호가 비어 있는 수정은 기존 비밀번호를 유지하며 새 복잡도 정책은 추가하지 않았다.
- 중복 아이디를 안내하고, 동시 가입의 DuplicateKeyException도 SQL/내부 정보를 노출하지 않는 입력 오류로 처리한다.
- 회원 정보 조회/수정에 인증을 요구하고 수정 대상을 세션에서 결정한다. 다른 회원 ID 요청은 403으로 거절하고 요청의 상태 값도 신뢰하지 않는다. 폼 바인딩은 실제 공개 필드로 제한한다.
- 기존의 실패 4개를 유지하고 로그인한 다른 회원 수정 시도 및 잘못된 수정 시 원래 프로필·비밀번호 보존 검사 2개를 추가했다.
- 용품 카탈로그 PageOffers와 Offer를 직렬화 가능하게 하고 실제 세션 직렬화/복원 뒤에도 원래 제안으로 담을 수 있는지 검증했다.

| 검사 | 최초 결과 | 수정 후 |
|---|---:|---:|
| Java 단위·Mapper·Controller·Service | 203/203 | 211/211 |
| 공유 ScreenTransitionIT | 12/12 | 12/12 |
| 추가 Chrome 서비스·용품 회귀 | 8/8 | 8/8 |
| 회원 입력·권한 HTTP 회귀 | 0/4 | 6/6 |
| PostgreSQL 통합 | 16/16 | 16/16 |
| 전체 Java | 239/243 | **253/253** |
| FastAPI Python | 51/51 | 51/51 |

실패·오류·Skip 0개. clean verify의 WAR 패키징·별도 Tomcat 배포·최종 검증까지 성공했다. 앞서 남겼던 NotSerializableException 경고는 후속 전체 실행에서 발생하지 않았다. Maven formatter/impsort와 diff 검사를 적용했다. 회원 테스트 입력과 새 주문은 격리 DB에만 저장했다.

전체 데이터 형식·의미·실제 로컬 DB 읽기 전용 대조 결과는 [동물·용품·RAG 점검 보고서](DATA_CONTENT_AUDIT.md)와 [전체 목록·보완안 JSON](DATA_CONTENT_AUDIT.json)에 있다. 원문/카탈로그 수정·임상 승인·실제 제품 확정과 기존 DB의 364+24개 보관 버전 갱신은 수행하지 않았다. 따라서 웹 회귀 검사 통과와 운영 데이터·실제 모델의 최종 승인은 구분한다. 실제 외부 AI 모델과 벡터 검색 품질을 새로 검증한 결과는 아니다.

계속 검토용 PR로 유지하며 자동 병합하지 않는다. 최초 보고의 회원 결함 4건은 후속 수정으로 해결됐지만 데이터 검토 필요 사항과 실기기/실제 모델 미검증은 남아 있다.
