# JPetAIdopt P0 Java 백엔드 연동 인계

제품 범위는 [PRD v1.1](JPetAIdopt_PRD_v1.1.docx), 기술 설계와 미확정 사항은 [TRD v0.2](JPetAIdopt_TRD_v0.2.md)를 따른다. 아래 DTO와 상태는 Java 내부 계약이다. 공개 폼, FastAPI JSON과 운영 데이터 형식은 팀 합의 후 연결한다.

| 항목 | 상태 | 기준 문서 및 접점 |
| --- | --- | --- |
| PostgreSQL 및 서버 실행 | 구현 및 검증 완료 | [DB 준비와 검증](POSTGRESQL_SETUP.md) |
| FR-01 생활 조건 | 구현 및 검증 완료 | `LivingConditionsController`, `LivingConditionsService` |
| FR-02 추천 판정 및 동물 선택 | 구현 및 검증 완료, 운영 데이터 공급 필요 | `PostgresqlVerifiedCareProfiles`, `RecommendationService` |
| FR-03 사진 업로드 | 구현 및 검증 완료 | [업로드와 비공개 조회](FR-03_PHOTO_UPLOAD.md) |
| 공통 AI HTTP 전송 | 구현 및 검증 완료 | [전송 설정과 실패 처리](FR-02_FASTAPI_DRAFT.md#공통-http-전송-설정) |
| FR-02 AI 설명 | Java 내부 기반 완료, 실제 외부 연동 필요 | [추천 설명](FR-02_FASTAPI_DRAFT.md) |
| FR-04 사진 합성 | Java 내부 기반 완료, 실제 외부 연동 및 팀원 협의 필요 | [합성 상태](FR-04_COMPOSITE_JAVA.md) |
| FR-05 양육 계획 | Java 내부 기반 완료, 운영 데이터 공급 및 실제 외부 연동 필요 | [양육 계획](FR-05_CARE_PLAN_JAVA.md) |
| FR-06 준비물과 비용 | Java 내부 기반 완료, 운영 데이터 공급 및 팀원 협의 필요 | [예상 비용](FR-06_SUPPLY_ESTIMATE_JAVA.md) |
| FR-07 Cart | Java 내부 기반 완료, 운영 데이터 공급 및 팀원 협의 필요 | [Cart 연동](FR-07_SUPPLY_CART_JAVA.md) |

공개 MVC 접점과 운영 어댑터는 아래 협의 항목에 따라 추가한다. FR-08 저장은 미구현이며 P0 산정 범위 밖이다. P0 진행률은 7.5/10(75%)이다.

## 이동화 · 프론트엔드

- 현재 경로는 `GET /adopt`, `GET|POST /adopt/conditions`, `GET /adopt/recommendations`, `POST /adopt/recommendations/select`, `GET /adopt/photo`, `GET /adopt/photo/original/{id}`, `POST /adopt/photo/{upload,cancel,skip}`, `GET /cart`이다. 생활 조건은 `livingConditions`, 추천 결과는 `recommendations`, 선택은 `animalId`·`revision`·`csrfToken`을 사용한다. 사진 처리도 현재 리비전과 CSRF 토큰을 확인한다.
- 현재 폼은 `careHours`(시간), m 공간 치수 및 숨겨진 `unit`을 사용한다. 내부 판정과 AI DTO는 분·cm를 사용한다. 기존 Chrome 테스트는 `#careMinutes`와 select 형태의 `unit`을 기대한다. PRD는 제외 동물 입력을 요구하고 서버는 `excludedAnimalIds`를 검증하지만 현재 JSP에는 해당 입력이 없다. 화면과 테스트 조정은 프론트엔드와 협의한다.
- FR-02는 서버 확정 후보에 설명만 표시한다. 설명 누락·실패 시 DB 후보와 선택을 유지한다. FR-04는 작업 상태·재시도·원본/결과 조회를 연결한다. 사진을 생략하거나 합성에 실패해도 현재 동물 선택과 조건으로 FR-05에 진입할 수 있다.
- FR-05는 입양 전 준비, 일차별 1~14일 일정, 검토가 필요한 항목과 실패 상태를 표시한다. FR-06은 준비물 ID별 보유 여부와 구매 필요 수량·단가를 구분하고, 모든 필수 금액이 확정된 경우에만 전체 예상액을 표시한다.
- FR-07은 사용자가 고른 준비물·ITEM·양의 정수 수량과 확인한 단가를 제출할 접점이 필요하다. 요청 ID와 리비전은 재전송과 오래된 요청을 구분한다. 가격, 판매 상태, 재고, 매핑 오류 시에도 기존 Cart를 유지한다. 가격 재확인 및 성공 뒤 기존 Cart로 이동하는 방식과 View·Model·폼·상태·오류 키를 협의한다.

## 김현지 · AI·ML

- 공통 `AiHttpTransport`에는 서버 설정으로 주소와 연결·읽기 타임아웃, 응답 바이트 한도를 공급한다. 전송은 리다이렉트를 따르지 않는다. 각 어댑터가 Java DTO와 외부 형식을 변환하고, 호출부에서 실패와 총 작업 시간을 관리한다.
- FR-02는 Java가 제공한 후보 PRODUCTID에 한해 설명과 승인 근거 ID·버전을 반환한다. Java가 후보와 선택 권한을 관리한다. FR-04는 작업 ID·요청 ID·리비전·PRODUCTID·원본 사진 UUID를 모두 대조하며 이미지 디코딩과 형식을 검사한다. 사진 교체는 리비전을 유지할 수 있어 UUID를 함께 비교한다.
- FR-05는 요청 ID·리비전·PRODUCTID를 대조하고 승인 근거 ID·버전 및 첫 14일의 범위·중복·누락을 검증한다. 테스트는 Java 내부 응답을 생성한다. 운영 요청 필드, 경로, JSON 버전, 인증, 오류 값, 재시도·중복 키, 동기/비동기, 타임아웃, 본문 한도, 사진 전송·동의·저장·삭제 정책은 합의가 필요하다.
- AI의 추천이나 상품 ID는 Cart 변경 권한을 갖지 않는다. 변경은 Java의 승인 매핑, 최신 DB 상태 및 사용자 선택을 기준으로 한다.

## 이윤호 · 데이터

- 실제 사육 조건은 `adopt_care_profile`의 승인 조건을 충족해야 후보에 반영된다. 양육 지식은 PostgresqlApprovedCarePlanSources가 별도 승인 테이블에서 연결한다. 근거 ID는 first14 문서 ID, 버전은 본문 SHA-256이며 종·일차 스냅샷과 전체 14일 구성을 검사한다. 실제 RAG 검색은 AI 담당자가 이 허용 목록으로 제한한다.
- 승인 준비물은 동물 PRODUCTID, 준비물 ID, 승인·출처 정보, 필수/선택, 판매 PRODUCTID·ITEMID 매핑을 공급한다. 사용자 지시의 필수 상품 단가 합계와 추가 개수 계산은 `quoteUnitPrices`를 사용하며 양육 기준 수량이 없어도 된다. 기존 기준 수량 기반 `estimate`는 별도로 유지한다. 표시 수량을 사육에 필요한 권장 수량으로 해석하지 않는다.
- 판매 상태 코드의 의미, 기준 상품 선정, 복수 매핑과 중복 ITEM, 보유 수량 및 재고 부족 표시 정책을 합의한다. 미확정 수량이나 가격은 미확정 상태를 유지한다. 통합 테스트에 사용하는 판매 코드와 준비물은 격리 fixture다.

## 신혁관 · Java 백엔드

1. AI 담당자와 외부 계약을 합의한 뒤 FR-02·04·05 운영 어댑터를 구현한다. 데이터 담당자와 승인 근거·준비물·판매 상태의 DB 공급자는 연결됐으며 실제 값과 승인 반영을 확인한다.
2. 프론트엔드와 계약을 확정한 뒤 FR-02 설명과 FR-04~07의 공개 MVC 접점을 연결한다. FR-07 가격 재확인, 요청 키 보관, 여러 상품 중 일부 실패 정책은 계약에 반영한다.
3. 실제 승인 데이터와 AI가 연결된 환경에서 오류 복구·타임아웃·재전송·사진 삭제·브라우저·주문까지 다시 검증한다. 다중 인스턴스에서의 세션, 이미지 및 멱등 키 보존과 세션을 넘는 주문 재고 경합 정책은 별도 운영 검증이 필요하다.

## 통합 검증 재실행

### 2026-12-07 단가·총액 작업 우선순위

1. 데이터 담당자: `care_eligibility_drafts.json`의 26종 초안 중 검토된 조건부터 승인하고 `adopt_care_profile`에 적용할 데이터 SQL을 공급한다. 현재 저장소 초안은 승인 0건이며 코드가 값을 추정해 활성화하지 않는다.
2. Java 백엔드: 필수 상품 단가 한 번 + 사용자 추가 개수의 단가, 보유품 제외, 미산정 행과 부분 합계·완전 총액을 반환하는 `quoteUnitPrices`를 구현했다. 기존 수량 기반 계산과 Cart 변경 경로는 유지한다.
3. 데이터 담당자: 필수 용품 후보 35종류·동물별 연결 184건의 적합성·근거를 승인하고 판매 PRODUCTID·ITEMID와 연결한다. 현재 후보의 ITEM 매핑은 모두 비어 있으며 승인 공급자도 아직 없다. 이 상태에서 무료나 예상 가격을 만들지 않는다.
4. 프론트엔드와 백엔드: FR-06 인계 문서의 JavaBean 속성으로 상품 단가·추가 개수·행 금액을 표시하고 맨 아래 `completeTotal`을 총액으로 연결한다. 총액이 미확정이면 `calculatedRequiredSubtotal`과 `unpricedSupplyIds`를 표시한다. 공개 경로·폼·CSRF와 오류 표시 계약을 합의한 뒤 연결한다.
5. 데이터·Java 담당자: ITEM 판매 코드의 의미를 합의해 `ItemSalePolicy`를 공급한다. 판매 상태가 미확정인 경우 Cart 추가를 허용하지 않는 현재 동작을 유지한다. AI 담당자는 양육 문서와 승인된 근거 ID·버전의 연결을 별도로 공급한다.

FR-06은 운영 데이터·공개 화면 연결이 남아 있어 부분 구현으로 유지한다. P0 Java 진행률은 기존 7.5/10(75%)이며 이 계산 보강만으로 완료 점수를 올리지 않는다.

[PostgreSQL 가이드](POSTGRESQL_SETUP.md)에 따라 새 격리 DB에 기본 스키마·시드·사육 조건 스키마와 `src/test/resources/database/adopt-care-profile-fixture.sql`을 적용한다. 격리 DB 전용 환경변수와 함께 `JPETSTORE_P0_DISPOSABLE_DB=true`를 설정하고 `mvn verify -Ptomcat9`를 실행한다. `-Dit.test=AdoptionFlowPostgresqlIT,SupplyCatalogPostgresqlIT`로 PostgreSQL 통합 사례만 선택할 수 있다.

`AdoptionFlowPostgresqlIT`는 같은 세션에서 조건 검증과 실제 PostgreSQL 후보 조회부터 사진 생략·합성 성공·합성 실패, 첫 14일 응답 검증, 예상 비용, 명시적 Cart 추가까지 확인한다. 사진 생략 흐름은 주문 확정 후 재고 차감과 재확정 거부까지 확인하며 주문 관련 쓰기는 테스트 트랜잭션을 롤백한다. AI 전송 없이 테스트 전용 응답과 생성한 PNG를 사용한다. 잘못된 AI 응답, 타임아웃, 보유·상품·가격·재고 경계값 및 동시 중복 제출은 개별 서비스·Controller 테스트를 함께 실행해 확인한다.

## 승인 데이터 연결 구현 (2026-12-07)

[승인 데이터 연결 가이드](APPROVED_ADOPTION_DATA.md)에 테이블·SQL 순서·승인 필드·버전 변경 처리와 담당자가 직접 채울 항목을 정리했다. 26종 사육 조건, 35종 용품·184개 관계, 486개 근거 참조는 비활성 검토용 SQL로 준비할 수 있다. 기존 승인 행과 상품·가격·재고는 덮어쓰지 않는다. 공개 승인 API와 자동 승인 기능은 없으며 실제 값·내용 승인은 담당자 영역이다.

이 변경은 실제 승인 데이터, 프론트엔드 접점 및 AI 구현이 준비됐다는 뜻이 아니다. FR-05~07은 공개 흐름 연동이 남아 있어 P0 Java 진행률은 75%로 유지한다.
