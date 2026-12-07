# 승인 사육·양육 지식·필수 용품 데이터 연결

PNG 협의표의 기술 작업은 PostgreSQL 공급자로 연결한다. 실제 사육 조건, 내용 승인, 판매 상품과 가격, 판매 상태 코드의 의미는 담당자가 결정한다. 이 문서의 SQL과 도구는 그 결정을 대신하지 않는다. 기존 사육 조건·상품·회원·주문 데이터와 승인 행을 덮어쓰지 않는다.

사용자가 요청한 임시 가격·상품 연결은 별도의 [가상 판매 용품](DEMO_SUPPLY_CATALOG.md) SQL로 제공한다. 기본 검토 시드와 실제 운영 자료는 그대로 유지하며, 명시적으로 선택한 시연 DB에만 적용한다.

## 완료된 연결

| 항목 | 구현 |
| --- | --- |
| FR-02 사육 조건 | 기존 `adopt_care_profile`과 조회 공급자 유지. 26종의 비활성 검토 행을 SQL로 준비 |
| FR-05 양육 문서 | 기존 first14 486건 유지. 승인 문서 ID·상품·본문 버전·주제·일차·종 확인 조건을 `adopt_care_source`에 연결 |
| FR-05 근거 버전 | `sourceId = 원본 문서 id`, `sourceVersion = UTF-8 본문 SHA-256`. PostgreSQL 공급자가 원문·메타데이터·승인 버전을 대조 |
| FR-06 필수 용품 | `adopt_supply` 35종류와 `adopt_animal_supply` 184개 관계. 검토 대기 행은 서비스에서 사용하지 않음 |
| FR-06 수량·총액 | 기준 수량이 없어도 기본 단가 한 번 + 사용자 추가 개수로 계산. 기존 `quoteUnitPrices` 사용 |
| FR-06~07 상품 매핑 | 승인 관계에서 판매 PRODUCTID·ITEMID를 읽고 현재 카탈로그와 대조. 잘못되거나 없는 매핑은 미산정 |
| FR-06~07 판매 상태 | `adopt_item_sale_status`의 명시적으로 승인된 판단만 사용. 미확정·판매 가능·판매 불가를 구분 |

Java의 `PostgresqlApprovedSupplies`, `PostgresqlApprovedCarePlanSources`, `PostgresqlItemSalePolicy`는 기존 내부 인터페이스의 운영 구현체다. 같은 역할의 별도 bean을 동시에 등록하지 않는다. 새 선택 기능의 테이블이 아직 없으면 빈 공급 또는 미확정으로 처리해 기존 화면 시작을 막지 않는다. DB 연결 자체의 장애를 데이터 없음으로 위장하지 않는다.

## 한 번 적용할 순서

대상 DB와 권한을 먼저 확인한다. `psql`은 프로젝트의 JDBC URL을 직접 받지 않으므로 [PostgreSQL 설정 가이드](POSTGRESQL_SETUP.md)의 접속 설정을 사용한다. 기존 `.env`와 인증 정보는 공유하지 않는다.

1. 기존 기본 스키마·카탈로그와 `jpetstore-postgresql-adopt-care-profile.sql`이 적용돼 있는지 확인한다. 기존 테이블을 재생성하지 않는다.
2. `postgresql_rag_seed.sql`, `jpetstore_first14_rag_seed.sql`로 RAG 원본을 준비한다. 기존 시드는 같은 문서 ID를 갱신하므로 별도 팀원 개정이 있는 DB에는 먼저 차이를 검토한다.
3. 아래 두 파일을 적용한다.

```bash
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-adopt-data.sql
psql -X -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore-postgresql-adopt-data-drafts.sql
```

새 마이그레이션은 빈 검토 테이블과 승인 무효화 트리거만 만든다. 검토용 시드는 26개 사육 조건, 35개 용품, 184개 동물 연결, 486개 근거 참조를 비활성으로 준비한다. 현재 카탈로그의 판매 상태 코드는 발견만 하고 `can_sell=NULL`로 남긴다. 가격·재고를 생성하거나 `P`의 의미를 추정하지 않는다. 기존 행은 `ON CONFLICT DO NOTHING`으로 보존하며 반복 실행해도 승인·매핑을 덮어쓰지 않는다.

검토용 시드는 기존 JSON에서 재생성한다. 원본 JSON이 바뀌면 변경 내용을 검토한 뒤 실행한다.

```bash
python3 scripts/prepare_adoption_data.py
python3 scripts/prepare_adoption_data.py --check
```

이 도구는 DB에 접속하거나 승인하지 않는다. 새로운 RAG 버전을 DB에 적용하면 과거 버전의 승인은 자동으로 새 본문에 승계되지 않는다.

## 담당자가 채울 값

### 1. 실제 사육 조건과 승인

`adopt_care_profile`에서 대상 `productid`를 확인하고 실제 근거에 따라 다음 값을 채운다.

- `minimum_care_minutes`, `requires_walking`, `requires_pet_free_home`
- `minimum_width_cm`, `minimum_depth_cm`: 검토 결과 해당 축의 최소 기준이 없을 때만 NULL로 유지
- `source_id`, `source_version`, `evidence_summary`, `caution`
- 모든 필수 조건을 현재 판정기가 확인할 수 있는 경우에만 `conditions_supported=true`

검토 후에만 `approved_at`과 `active`를 설정한다. 양육 문서나 미검토 더미 프로필을 승인된 수치의 대체물로 사용하지 않는다. 제외 대상 동물을 일반 가정용 추천으로 활성화하지 않는다.

### 2. 필수 용품과 판매 상품

`adopt_animal_supply`에서 `productid`·`supplyid`를 선택하고 실제 필요한 용품인지와 규격·근거를 검토한다. `sale_productid`와 `itemid`에는 실제 등록된 판매 용품의 한 쌍을 넣는다. 두 값은 함께 입력하거나 함께 비워 둔다. 실제 ITEM이 다른 PRODUCT에 속하면 비용 계산에서 잘못된 매핑으로 표시한다. 동물을 판매하는 ITEM을 용품으로 대신 연결하지 않는다.

`required=true`인 승인 항목만 공급한다. `base_quantity`는 단가 합계에 필요하지 않으며 사육 권장 수량을 임의로 만들지 않는다. 상품이 없으면 매핑을 비워 두어도 승인된 준비물 목록에는 남고 비용은 미산정이 된다. 실제 판매 상품·단가·재고는 기존 PRODUCT·ITEM·INVENTORY에 담당자가 등록한다.

용품 관계와 판매 상태의 실제 값을 먼저 수정한 뒤, 별도 UPDATE에서 승인한다. 아래 식별자·검토자는 예시 자리이므로 실제 대상과 검토 결과로 바꾼다.

```sql
UPDATE public.adopt_animal_supply
SET active = true, approved_at = CURRENT_TIMESTAMP, approved_by = '<검토자>'
WHERE productid = '<동물 PRODUCTID>' AND supplyid = '<준비물 ID>';
```

### 3. 양육 지식 승인

`adopt_care_source`에 문서 ID와 본문 해시 버전이 이미 들어 있다. 원문을 검토한 문서만 `approved_by`, `approved_at`, `active`로 승인한다. 원본 파일의 제작 시점 `clinical_review_status=pending`을 코드가 승인으로 바꾸지 않으며, DB의 버전에 대한 명시적 검토가 별도로 필요하다.

공급자는 현재 선택 동물의 승인된 `overview`, `setup`, `routine`, `preventive`, `urgent`, `follow_up` 각 1건과 중복·누락 없는 1~14일 문서 14건이 모두 준비됐을 때만 근거 맵을 제공한다. 일부 문서만 승인되면 생성을 시작하지 않는다. 임의의 추가 주제·중복 일차도 허용하지 않는다.

메타데이터의 동물·데이터셋·주제·일차·종 확인 상태와 본문 SHA-256이 승인 스냅샷과 일치해야 한다. 원문이 변경되거나 승인 버전이 다르면 사용하지 않는다. 종 확인이 필요한 4종은 현재 조건 입력에 확인 정보가 없어 일반 양육 계획 공급에서 계속 제외한다. `requires_species_confirmation`을 임의로 지워 이 제한을 우회하지 않는다. 가정용 추천 제외 2종도 공급하지 않는다.

`CarePlanService`는 생성 완료와 성공 결과 재조회 시에도 현재 승인을 다시 확인한다. 승인 취소·버전 변경으로 근거가 사라지면 과거 결과를 제공하지 않고 `FAILED/UNAVAILABLE`로 전환해 재시도를 요구한다. 잘못된 동물·리비전 조회는 기존 결과를 바꾸지 않는다. 실제 RAG 검색·AI 모델은 AI 담당 영역이며 요청의 근거 ID·버전으로 범위를 제한해야 한다. FastAPI의 확정된 요청 구조는 변경하지 않는다.

### 4. 판매 상태 의미

`adopt_item_sale_status`에서 각 코드의 실제 의미를 확인한 뒤 `can_sell=true` 또는 `false`를 입력하고 별도 UPDATE에서 승인한다. 미등록·미승인·NULL은 `UNCONFIRMED`, 승인된 true는 `SELLABLE`, 승인된 false는 `NOT_FOR_SALE`이다. `P`는 기본값으로 허용되지 않는다.

미확정이면 Cart 결과는 `SALE_POLICY_UNCONFIRMED`, 승인된 판매 불가이면 `NOT_FOR_SALE`이다. 가격 합계가 계산됐다고 판매 가능으로 간주하지 않는다. 재고와 사용자 확인 단가도 추가 시점에 다시 검사한다.

## 승인 변경의 안전장치

- 용품의 규격·근거·수량·매핑, 근거 참조의 버전·주제·범위, 판매 코드 판단을 바꾸면 트리거가 `active=false`, `approved_at=NULL`, `approved_by=NULL`로 만든다.
- 기존 `adopt_care_profile`의 실제 조건·출처·지원 여부가 바뀌어도 `active=false`, `approved_at=NULL`로 되돌린다. 기존 테이블에는 `approved_by` 컬럼을 임의로 추가하지 않는다.
- 값 변경과 승인을 같은 UPDATE에 넣어도 승인은 해제된다. 내용을 확인한 뒤 별도 승인 UPDATE가 필요하다.
- 용품명·분류를 바꾸면 해당 용품의 모든 동물 연결을 재검토하도록 승인 해제한다.
- 조회 결과를 MyBatis 캐시에 남겨 취소 전 승인을 재사용하지 않는다. 원문 본문 변경은 Java 해시 검증으로도 차단한다.
- 데이터 승인은 DB 관리 경로에서만 수행한다. 일반 사용자용 승인 API나 자동 일괄 승인 기능은 제공하지 않는다.

## 검증

단위 테스트는 기본 공급 없음·잘못된 근거·해시·일차·중복·미확정 판매 코드와 기존 Cart 동작을 확인한다. `ApprovedAdoptionDataPostgresqlIT`는 `JPETSTORE_P0_DISPOSABLE_DB=true`가 명시된 새 격리 DB에서만 실행한다. 쓰기는 테스트별로 롤백한다.

```bash
./mvnw test --batch-mode --no-transfer-progress -Dlicense.skip=true
# 새 격리 DB에 위 순서로 준비한 경우에만:
./mvnw test --batch-mode --no-transfer-progress -Dlicense.skip=true -Dtest=ApprovedAdoptionDataPostgresqlIT
```

격리 검증은 미승인 차단, 20건의 정확한 양육 근거 제공, 일차·본문 변경 차단, 승인 변경 무효화, 올바른 상품 매핑의 단가·총액·명시적 Cart 반영, 재고 보존, 선택 테이블 미설치 시 처리 및 반복 SQL 적용을 확인한다. 실제 내용의 전문적 정확성과 판매 정책의 의미를 검증했다는 뜻은 아니다.
