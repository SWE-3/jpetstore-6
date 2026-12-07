# 가상 판매 용품 적용 및 실제 데이터 교체

사용자의 임시 가격·상품 연결 요청에 따른 **시연용 데이터**다. 시장 가격, 실제 재고, 사육 권장 규격을 의미하지 않는다. 기존 원본 용품 JSON과 RAG 문서에는 가격을 넣지 않는다.

## 구성

- 카테고리 `DEMO-SUP`, 상품 `DMP-001`~`DMP-035`, 판매 옵션 `DMI-001`~`DMI-035`
- 상품 이름의 `[가상]`, 설명·옵션의 `실제 판매 아님`, 연결 규격의 가상 표시로 기존 화면과 준비물 조회에서도 구별한다.
- 35개 필수 용품 종류를 기존 동물별 관계 184개에 연결한다. 같은 용품 종류의 가상 SKU를 공유하며 실제 종별 규격을 보증하지 않는다.
- 단가는 ID 순서에 따른 임의 값 **7.50~92.50**, 재고는 상품당 **1000**이다. 기존 JPetStore의 `$` 통화 표시를 그대로 사용하며 실제 가격·환율 자료가 아니다.
- 전용 상태 `DM`은 가상 상품의 시연용 장바구니 추가를 허용한다. 기존 동물의 `P` 등 판매 상태 의미는 변경하지 않는다.
- 사용자가 검토·연결을 요청한 용품 관계만 `user-authorized-demo-v1`로 활성화한다. 실제 사육 조건과 양육·의학 문서 승인은 수행하지 않는다. 종 확인이 필요한 동물의 제한도 유지한다.
- 합계는 기존 `quoteUnitPrices`의 필수 용품 단가 1회 + 명시적 추가 개수이며 보유 용품은 제외한다. 조회는 Cart·재고를 변경하지 않는다.

## 명시적으로 적용

기존 기본 카탈로그, 사육 조건 스키마, first14 문서, `jpetstore-postgresql-adopt-data.sql`, `jpetstore-postgresql-adopt-data-drafts.sql`을 먼저 준비한다. 기존 DB를 초기화하지 않는다.

대상·권한을 확인한 로컬 또는 시연 DB에만 실행한다. 접속 설정은 [PostgreSQL 설정 가이드](POSTGRESQL_SETUP.md)를 따른다.

```bash
psql -X -v ON_ERROR_STOP=1 \
  -c "SET jpetstore.allow_demo_supplies='on'" \
  -f src/main/resources/database/jpetstore-postgresql-demo-supplies.sql
```

명시적 설정 없이는 SQL이 중단된다. 앱 시작이나 기본 DB 초기화에는 자동 등록하지 않는다. 상품·ITEM·재고는 `ON CONFLICT DO NOTHING`으로 기존 값을 보존한다. ID 충돌은 전체 트랜잭션을 중단한다. 연결은 원본과 일치하는 미승인·미매핑 관계에만 적용한다. 기존 실제 매핑, 편집된 가격·재고, 취소된 승인·재검토 상태를 재적용으로 덮어쓰거나 되살리지 않는다.

파일은 다음 명령으로 재생성·검증한다. 도구는 DB에 접속하지 않는다.

```bash
python3 scripts/prepare_demo_supply_catalog.py
python3 scripts/prepare_demo_supply_catalog.py --check
```

## 실제 데이터가 준비되면

1. 실제 용품 PRODUCT·ITEM·INVENTORY를 별도 실제 ID로 등록한다. 가상 카테고리와 ID는 실물 상품에 재사용하지 않는다. 실제 판매 상태를 검토해 승인한다.
2. 동물별 `adopt_animal_supply`의 `sale_productid`, `itemid`, 실제 `specification`, 근거 정보를 갱신한다. 가상 표시도 이때 제거한다.
3. 데이터 변경 시 승인 해제 트리거가 적용되므로, 내용을 확인한 뒤 별도 UPDATE에서 실제 검토자·시각으로 승인한다. 기존 `base_quantity=NULL`을 임의 권장 수량으로 채울 필요는 없다.
4. 현재 DB 가격 재조회 → 합계 → 사용자 명시적 Cart 추가를 검증한다. 과거 가상 SKU를 담은 Cart는 비우고 실제 상품을 다시 선택한다.
5. 가상 상품의 신규 추가를 막으려면 `DM` 정책을 판매 불가로 변경하고 별도로 승인한다. 기존 주문이 참조할 수 있는 가상 SKU·주문 이력은 임의 삭제하지 않는다.

새 실제 상품 카테고리와 가격 통화는 팀 데이터 담당자가 확정한다. 실제 양육 조건과 의료 근거 승인, FR-05~07의 프론트엔드·실제 AI 연결은 이 시연 데이터 설치로 완료되지 않는다.
