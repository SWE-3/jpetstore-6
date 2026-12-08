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

-- 파일 개요: 달러 가격을 원화로 바꾸는 SQL(1달러=1,400원, 10원 자리 이하 절삭)
-- 재실행 안전: 단가 1,000 미만(달러 값)인 행만 환산. 용품 SQL을 나중에 적용했으면 다시 실행
-- 주의: 원화 단가가 1,000원 미만인 상품이 생기면 판별 기준 변경 필요

BEGIN;

-- 원화 주문 총액 수용
ALTER TABLE orders ALTER COLUMN totalprice TYPE numeric(14,2);

UPDATE lineitem SET unitprice = floor(unitprice * 14) * 100 WHERE unitprice < 1000;

-- 주문 총액은 환산된 품목 합계와 일치
UPDATE orders o SET totalprice = t.total
FROM (SELECT orderid, sum(unitprice * quantity) AS total FROM lineitem GROUP BY orderid) t
WHERE o.orderid = t.orderid AND o.totalprice <> t.total;

UPDATE item SET listprice = floor(listprice * 14) * 100 WHERE listprice < 1000;
UPDATE item SET unitcost = floor(unitcost * 14) * 100 WHERE unitcost < 1000;

COMMIT;
