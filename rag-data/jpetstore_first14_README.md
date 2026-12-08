# JPetStore 반려동물 첫 14일 돌봄 데이터

추천 결과에서 학생 또는 보호자가 동물을 선택한 뒤, 입양 전 준비물과 입양 후 하루별 돌봄 행동을 보여 주는 한국어 RAG 데이터입니다. 실제 입양일을 1일차로 계산합니다.

## 파일과 범위

| 파일 | 용도 |
| --- | --- |
| `rag-data/jpetstore_first14_rag.jsonl` | 검색 인덱스에 추가할 원본 문서. 기존과 같은 `id`, `title`, `content`, `metadata` 필드를 사용합니다. |
| `src/main/resources/database/jpetstore_first14_rag_seed.sql` | PostgreSQL의 `demo_rag.document`에 같은 문서를 넣습니다. 같은 파일을 다시 실행하면 동일한 문서 ID를 갱신합니다. |

첨부한 프로필 26개, 기존 JSONL 140건, SQL 시드에 명시된 상품 26개의 ID 집합을 대조했습니다. 범위는 첨부 시드 버전이며 운영 DB의 현재 카탈로그는 별도로 확인해야 합니다.

| 상품군 | 일반 돌봄 계획 | 종 확인 후 계획 | 가정용 추천 제외 |
| --- | --- | --- | --- |
| 개 6 | 불도그, 푸들, 달마시안, 골든 리트리버, 래브라도 리트리버, 치와와 |  |  |
| 고양이 5 | 맹크스, 페르시안, 러시안 블루, 랙돌, 메인쿤 |  |  |
| 관상어 5 | 비단잉어, 금붕어, 베타 | 엔젤피시 | 타이거샤크 |
| 파충류 5 | 레오파드 게코, 크레스티드 게코, 비어디드 드래곤 | 이구아나 | 방울뱀 |
| 조류 5 | 사랑앵무, 왕관앵무, 카나리아 | 아마존 앵무, 핀치 |  |
| 합계 | 20 | 4 | 2 |

총 486건입니다. 상품 24개에 하루별 체크리스트 336건과 입양 전 준비, 세팅, 일상관리, 예방 및 건강검진, 이상 징후, 후속 계획 문서 144건이 있습니다. 종 확인 안내 4건과 가정 사육 제외 안내 2건을 포함합니다. 상품 옵션 `EST-*`는 기존 상품 연결에 사용하고 돌봄은 `product_id` 단위로 연결합니다.

## 적용 흐름

1. 상품 선택 직후 선택한 `product_id`로 문서를 조회합니다. 별칭은 상품 선택 화면에서 해석하고, 이후 조회에는 선택된 상품 ID를 사용합니다.
2. `care_flow_status = excluded`이면 `topic = excluded`를 표시하고 용품과 14일 일정을 비활성화합니다.
3. `care_flow_status = needs_species_confirmation`이면 `topic = species_gate`로 학명과 조건을 먼저 확인합니다. 확인한 개체가 문서의 `plan_applies_to`에 해당할 때만 돌봄 계획을 엽니다. 이구아나 계획은 **녹색이구아나(Iguana iguana)**에만 적용합니다. 해당 조건이 맞지 않거나 확인할 수 없는 종은 전문 상담으로 연결합니다.
4. 입양 전 화면에서는 `overview`와 `setup`을 표시합니다. 입양일이 확정되면 현지 달력 날짜 차이에 1을 더해 1~14일차를 계산합니다. `metadata.day`가 오늘 일차인 문서의 `daily_action`을 체크 항목으로 표시하고 `content`를 상세 보기로 제공합니다. 15일차 이후에는 `follow_up`을 보여 줍니다.
5. 예방접종·약과 관련된 답변은 `preventive`부터 검색합니다. 접종 알림은 보호자가 병원에서 확인한 날짜로 등록합니다. 일정형 알림과 검역 종료는 별도로 처리합니다.
6. 사용자가 호흡곤란, 쓰러짐, 배뇨 불가 등 위급한 상황을 입력하면 일반 체크리스트나 종 확인 흐름보다 진료 연락 안내를 우선합니다. 종이 확인되지 않았으면 추정 사육 조건 대신 해당 동물을 진료할 수 있는 기관에 연락하도록 안내합니다.

## 검색과 적재

2026-12-08 편집에서 담수·해수 설명을 분리하고, 크레스티드 게코 식단의 출처 대응과 매일 관리·날짜별 추가 점검을 정리했습니다. 일정은 적응을 돕는 편집 예시이며 진료·접종·검역 종료일이 아닙니다. 출처의 문장별 검토가 완료되지 않아 `source_review_status=pending`을 유지합니다. 상세 근거와 기존 DB·인덱스 갱신 절차는 `docs/ANIMAL_CONTENT_REVIEW.md`를 참고합니다.

이 절의 적재 절차는 개발용 검색 실험 기준입니다. 운영 검색에는 검토·승인된 문서 버전만 공급하며 초안·시연 정책을 일괄 승인하지 않습니다. 기존 DB의 문서와 인덱스는 파일 변경만으로 갱신되지 않습니다.

- JSONL은 검색용 지식 문서입니다. 임베딩 입력은 `title`과 `content`를 사용하고, 상품·일차·상태 필드는 메타데이터 필터에 사용합니다. DB 적재와 임베딩 생성은 각각 실행합니다.
- 새 돌봄 답변에서는 `dataset_id = jpetstore-first14-care-v1`을 먼저 적용한 다음 `product_ids`에 선택한 ID가 있는 문서만 검색합니다. 오늘의 체크리스트와 종 확인은 메타데이터로 확정 조회하고, 자유 질문은 같은 상품 안에서 주제 필터와 유사도 검색을 적용할 수 있습니다.
- PostgreSQL은 JPetStore의 `public.product`가 있는 개발용 DB에서 실행합니다. SQL은 필수 상품 26개를 확인한 뒤 한 트랜잭션에서 문서를 적재합니다. 파일 마지막 조회에서 새 데이터의 건수 486을 확인할 수 있습니다.
- 앱에서 같은 문서를 두 번 적재하지 않도록 JSONL과 SQL 중 연결 방식에 맞는 경로를 사용하고 벡터 인덱스의 문서 키에는 `id`를 사용합니다.

프로젝트 루트에서 아래 명령의 호스트·포트·계정·DB 이름을 전용 개발 DB 설정으로 바꿔 실행합니다. 비밀번호는 `-W` 프롬프트에 입력합니다. 프로젝트는 `JPETSTORE_DB_URL`, `JPETSTORE_DB_USER`, `JPETSTORE_DB_PASSWORD`를 사용하며, JDBC 형식의 `JPETSTORE_DB_URL`은 psql 접속 문자열로 직접 사용할 수 없습니다. 이 명령은 DB에 문서를 쓰므로 접속 대상을 먼저 확인합니다.

```bash
psql -h '<호스트>' -p '<포트>' -U '<계정>' -d '<DB 이름>' -W \
  -v ON_ERROR_STOP=1 -f src/main/resources/database/jpetstore_first14_rag_seed.sql
```

```sql
-- 앱에서 실행하는 파라미터화 쿼리 예시
-- $1 = product_id, $2 = 입양 후 일차
SELECT id, title, content, metadata->>'daily_action' AS daily_action
FROM demo_rag.document
WHERE metadata @> jsonb_build_object(
    'dataset_id', 'jpetstore-first14-care-v1',
    'product_ids', jsonb_build_array($1::text),
    'topic', 'day',
    'day', $2::integer
);
```

## 근거와 검토 상태

각 문서에 `sources` 배열을 넣어 WSAVA, Merck Veterinary Manual, Cornell 수의대, VCA, RSPCA, OATA 등 확인한 원문을 연결했습니다. `source_as_of`는 출처를 확인한 날짜입니다. `clinical_review_status = pending`과 `verified_for_production = false`는 실제 서비스 공개 전에 수의학 검토가 필요하다는 뜻입니다. 진료기관의 계획이 확인되면 접종·검사·검역 일정을 개체 기록에 반영합니다.


## 서비스용 데이터 정리 결과 (2026-12-04)

사용자 결정에 따라 준비물 추천은 **필수 용품만** 대상으로 하고, 추천 수량은 관리하지 않습니다. PRD·TRD의 기존 수량·필수/선택 표기는 이 작업 범위에서 해당 결정으로 조정합니다. 구매할 상품과 장바구니 수량은 별도의 사용자 선택이며 자동으로 추가하지 않습니다. 이후 내용 교정은 원문·SQL·참조 버전을 함께 갱신하며 아래 최신 교정 결과를 따릅니다.

| 파일 | 용도 | 검색 색인 입력 |
| --- | --- | --- |
| `rag-data/essential_supplies.json` | 필수 용품 후보 35종류, 24종 동물과의 연결 195건 | 아니요. 준비물 목록·보유 체크의 구조화 데이터 |
| `rag-data/care_eligibility_drafts.json` | 동물 26종의 추천 조건 검토 양식 | 아니요. 검토 전 조건을 추천에 사용하지 않음 |
| `rag-data/care_plan_input.schema.json` | 입양일·시간대·생활 조건·종 확인·보유 용품·병원 확정 일정의 입력 계약 초안 | 아니요. 사용자별 입력 구조 |
| `rag-data/source_registry.json` | 기존 출처와 보완한 용품 출처 40개의 검토 상태·문서 연결 | 아니요. 출처 관리 자료 |
| `rag-data/first14_eval_questions.jsonl` | 새 문서의 검색·답변 평가 60건 | 아니요. 평가 정답 유출 방지 |
| `rag-data/database_validation_report.json` | 격리 PostgreSQL 실행·반복 실행·롤백 검증 결과 | 아니요 |
| `rag-data/validation_report.json`, `rag-data/manifest.json` | 정적 검증 결과 및 파일 해시 | 아니요 |

### 필수 용품과 가격 처리

- 추천 목록은 `essential_supplies.json`의 `animal_supplies`에서 선택 동물의 연결만 사용합니다. 모든 연결은 `required=true`이며 수량 필드는 없습니다. `setup` 문서는 환경 설명도 포함하므로 그 문장의 모든 물건을 필수 구매품으로 자동 변환하지 않습니다.
- `supply_id`는 준비물 종류의 식별자입니다. 실제 판매 상품 ID와 구분합니다. 원문 근거 또는 외부 출처 URL, 종 확인 조건을 함께 보존합니다.
- 현재 목록은 검토 대기인 필수 후보입니다. `required=true`는 후보 분류이며 사육 전문가의 승인 완료를 뜻하지 않습니다. 이미 가진 적합한 용품은 새로 구매할 필요가 없습니다. 제외 2종에는 연결을 만들지 않았습니다.
- 모든 `item_id`는 `null`, `price_status`는 `unpriced`입니다. 가격이 없다는 뜻이며 무료나 0원이라는 뜻이 아닙니다. 팀의 판매 용품 시드가 준비되면 유효한 ITEM과 연결하고 현재 DB 단가를 조회합니다. 준비물 데이터에 양육 기준 수량을 임의로 추가하지 않습니다. 2026-12-07 사용자 지시에 따른 가격 표시는 필수 상품 단가를 한 번씩 합산하고 사용자가 추가한 개수의 단가를 더합니다. 연결 상품이나 가격이 없으면 완전한 총액을 만들지 않고 확인된 금액과 미산정 항목을 구분합니다. Java 연동은 docs/FR-06_SUPPLY_ESTIMATE_JAVA.md의 quoteUnitPrices 계약을 사용합니다.
- 개의 산책 장비·잠자리와 고양이 이동장·모래 보완은 [RSPCA 준비 안내](https://www.rspca.org.uk/adviceandwelfare/pets/dogs/health/puppycare), [Cats Protection 준비 안내](https://www.cats.org.uk/help-and-advice/getting-a-cat/preparing-for-a-cat)를 참고했습니다. 페이지 내용 확인과 종·개체별 임상 승인은 별개입니다. 해외 안내의 법적 요건을 한국 요건으로 전용하지 않습니다.

### 추천 조건과 PR #11 연결

- [PR #11](https://github.com/SWE-3/jpetstore-6/pull/11)은 `adopt_care_profile` 테이블과 승인된 사육 조건 조회를 추가하는 작업입니다. 이 변경에서는 그 SQL·Mapper·Java 파일을 수정하지 않습니다.
- 추천 조건 초안의 DB 대응 필드는 PR #11의 `productid`, `minimum_care_minutes`, `requires_walking`, `requires_pet_free_home`, `minimum_width_cm`, `minimum_depth_cm`, `source_id`, `source_version`, `evidence_summary`, `caution`과 맞췄습니다.
- 근거가 없는 조건을 만들지 않았습니다. `active=false`, `conditions_supported=false`, `approved_at=null`이며 미확정 수치·불리언은 `null`입니다. 0이나 false로 치환하면 미확인 상태를 적합으로 오판할 수 있습니다. 출처·버전·검토 조건을 채우고 승인받은 뒤 PR #11의 공급자로 연결해야 합니다.
- JSON 자체는 검토 양식입니다. 현재 비활성 초안 SQL과 PostgreSQL 공급자가 구현되어 있으며, RAG 프로필·일정은 승인된 추천 조건의 대체물이 아닙니다.

### 사용자별 계획과 건강 정보

- 입력 계약은 초안이며 API나 화면에 자동 연결되지 않습니다. 서버가 현재 카탈로그 ID, 현재 동물에 속한 보유 용품 ID, 유효한 시간대·날짜·종 적용 조건을 검증해야 합니다.
- 입양 전에는 `adoption_date=null`로 준비 안내를 제공하고, 입양 후에는 해당 시간대의 달력 날짜 차이에 1을 더해 1~14일차를 정합니다. 미래 입양일은 입양 전으로 처리하고 15일차부터 후속 계획을 표시합니다. 이 날짜 계산은 앱에서 구현·테스트해야 합니다.
- 개체의 나이·진료 기록이 없으면 미확인 상태를 유지합니다. 접종·투약 알림은 병원에서 확인한 날짜와 확인 근거가 있을 때만 사용합니다. 건강 정보는 사용자별 기록으로 관리하고 공용 RAG 문서나 시드에 저장하지 않습니다.
- 기본 `policy:unknown`을 개체 이력 미제공이라는 범위로 수정했습니다. 일반적인 예방·검진 안내가 있다는 사실과 개별 개체의 실제 접종 날짜를 알고 있다는 사실은 다릅니다.
- 종 확인·일차 조회는 메타데이터로 결정합니다. 위급한 상황은 일반 일정보다 진료 연락 안내를 우선합니다. 아직 검토 대기인 자료를 승인된 의료 안내로 표시하지 않습니다.

### 검증과 남은 작업

```bash
python3 scripts/validate_rag_data.py --self-test
# SQL 변경 시 새 격리 DB에서 재검증 (PostgreSQL 도구가 PATH에 있어야 함)
python3 scripts/test_rag_database.py
# 자료 변경 내용을 검토한 뒤 정적 보고서와 해시 갱신
python3 scripts/validate_rag_data.py --refresh --self-test
```

정적 검증은 626개 문서의 ID·본문 해시·SQL 일치, 상품/카테고리·출처·평가 참조, 24종의 일차 누락·중복, 종 확인 조건, 필수 용품 연결, 미검토 추천 조건의 비활성 상태를 검사합니다. 잘못된 입력 16개를 거부하는 자체 검사도 포함합니다. 기존 manifest의 잘못된 해시를 갱신했고 first14 및 새 자료를 등록했습니다.

새 격리 PostgreSQL 클러스터에서 기본·first14 시드를 두 번 실행해 626건 유지, JSONL과 DB 내용 일치, 기존 PRODUCT·ITEM·INVENTORY 보존, 카탈로그 누락 시 트랜잭션 롤백을 확인했습니다. 실제 사용자 DB는 사용하지 않았습니다. DB 보고서의 SQL 해시가 바뀌면 격리 DB 검증을 다시 수행해야 합니다.

현재 시연 상품·ITEM·가격·장바구니 연결과 Java→FastAPI JSONL 양육 계획 연동은 구현·검증되어 있습니다. 실제 상품 SKU/사진/사양 확정, 필수 후보·추천 조건의 전문 검토·승인과 실제 임베딩·검색 품질 평가는 남아 있습니다. 출처 40개에 임상 승인을 부여한 것이 아니며 `source_registry.json`의 검토 상태를 확인해야 합니다.

## PostgreSQL 승인 연결

원본 문서를 자동 승인하지 않고 문서 ID·본문 해시·적용 범위에 대한 별도 검토를 관리한다. `scripts/prepare_adoption_data.py`로 비활성 검토 SQL을 준비하고 [승인 데이터 연결 가이드](../docs/APPROVED_ADOPTION_DATA.md)를 따른다. PostgresqlApprovedCarePlanSources와 PostgresqlApprovedSupplies가 승인 후 데이터를 공급한다. 비활성 초안 가져오기는 기존 문서·프로필 JSON을 변경하지 않는다. 본문 교정은 별도의 명시적 opt-in 절차로 수행한다.


## 최신 내용 교정 및 기존 DB 갱신 (2026-12-08)

35종 용품의 용도·제한 설명, 195개 연결, 파충류 준비물·먹이 보완과 일반 계획의 개체 적용 범위를 반영했습니다. 가격은 서비스의 USD·소수점 두 자리 및 현재 DB 값으로 처리합니다. 실제 구매 수량·접종일·투약량을 RAG가 만들어내지 않습니다.

기존 DB는 원문 시드를 무조건 덮어쓰지 말고 [교정 SQL 적용 안내](../docs/DATA_CONTENT_AUDIT.md#다른-팀원-db에-적용)를 따릅니다. 로컬 개발 DB에는 사용자 요청으로 교정을 적용해 오래된 사육/용품 근거 버전을 0건으로 맞췄습니다. 가격·재고·실판매 상태·임상 승인 상태는 보존했습니다. 이는 별도 격리 PostgreSQL 검증과 구분합니다.
