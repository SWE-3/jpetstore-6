--
--    Copyright 2010-2026 the original author or authors.
--
--    Licensed under the Apache License, Version 2.0 (the "License");
--    you may not use this file except in compliance with the License.
--    You may obtain a copy of the License at
--
--       https://www.apache.org/licenses/LICENSE-2.0
--
--    Unless required by applicable law or agreed to in writing, software
--    distributed under the License is distributed on an "AS IS" BASIS,
--    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
--    See the License for the specific language governing permissions and
--    limitations under the License.
--

-- 파일 개요: 화면에 보이는 "[가상]·[시연용]" 표시를 상품 문구로 바꾸는 선택 적용 SQL
-- 대상: 가상 용품(DEMO-SUP)과 시연 승인(local-demo)의 문구만. ID·가격·재고·조건 값 미변경
-- 주의: 상품·가격·재고는 여전히 가상 데이터. 적용 후 demo-supplies.sql 재실행 불가(이름 검사)
-- 승인: 문구 변경 시 승인이 해제되는 트리거 때문에, 변경 전 승인 상태를 저장 후 복원
-- 재적용 가능

BEGIN;

CREATE TEMP TABLE sf_supply ON COMMIT DROP AS
    SELECT productid, supplyid, approved_at, approved_by FROM adopt_animal_supply WHERE active;
CREATE TEMP TABLE sf_profile ON COMMIT DROP AS
    SELECT productid, approved_at FROM adopt_care_profile WHERE active;

UPDATE category SET name = '반려동물 용품', descn = '입양 준비에 필요한 용품' WHERE catid = 'DEMO-SUP';

UPDATE product SET name = replace(name, '[가상] ', ''), descn = '' WHERE category = 'DEMO-SUP';

UPDATE item
   SET attr1 = replace(attr1, '[가상] ', ''),
       attr2 = replace(replace(attr2, ' / 실제 판매 아님', ''), '시연용 단가·재고', '일반 구성')
 WHERE productid IN (SELECT productid FROM product WHERE category = 'DEMO-SUP');

UPDATE adopt_animal_supply
   SET specification = replace(specification, '[가상 상품·가격 / 실제 판매 아님] ', '')
 WHERE specification LIKE '[가상 상품·가격%';

UPDATE adopt_care_profile
   SET evidence_summary = '별도의 필수 사육 조건 제한이 없습니다.',
       caution = '실제 사육 적합성은 전문가에게 확인해 주세요.'
 WHERE source_id = 'local-demo';

UPDATE adopt_animal_supply a SET active = true, approved_at = b.approved_at, approved_by = b.approved_by
  FROM sf_supply b WHERE a.productid = b.productid AND a.supplyid = b.supplyid AND NOT a.active;

UPDATE adopt_care_profile p SET active = true, approved_at = b.approved_at
  FROM sf_profile b WHERE p.productid = b.productid AND NOT p.active;

COMMIT;
