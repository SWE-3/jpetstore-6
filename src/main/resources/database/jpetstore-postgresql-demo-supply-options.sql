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

-- 파일 개요: 시연용 가상 용품의 보급형·기본형·고급형 후보와 품목별 가상 단가(원)
-- 실제 상품·시세가 아님. 용품 SQL 적용 후 실행, 허용 설정 필요, 재실행 안전
-- 대상: 가상 용품(판매 상태 DM)만. 실제 상품 미변경

BEGIN;

DO $guard$
BEGIN
  IF current_setting('jpetstore.allow_demo_supplies', true) IS DISTINCT FROM 'on' THEN
    RAISE EXCEPTION 'Set jpetstore.allow_demo_supplies=on only for an authorized demo database';
  END IF;
END;
$guard$;

CREATE TEMP TABLE jpet_demo_price (n int PRIMARY KEY, price numeric(10,2)) ON COMMIT DROP;
INSERT INTO jpet_demo_price VALUES
  (1, 25000),
  (2, 12000),
  (3, 9000),
  (4, 60000),
  (5, 35000),
  (6, 12000),
  (7, 90000),
  (8, 30000),
  (9, 18000),
  (10, 8000),
  (11, 22000),
  (12, 15000),
  (13, 20000),
  (14, 14000),
  (15, 9000),
  (16, 15000),
  (17, 18000),
  (18, 28000),
  (19, 14000),
  (20, 32000),
  (21, 17000),
  (22, 10000),
  (23, 25000),
  (24, 45000),
  (25, 16000),
  (26, 24000),
  (27, 11000),
  (28, 80000),
  (29, 7000),
  (30, 33000),
  (31, 35000),
  (32, 8000),
  (33, 19000),
  (34, 9000),
  (35, 16000);

-- 후보: 기본형(DMI-0nn), 보급형(DMI-1nn), 고급형(DMI-2nn). 10원 자리 이하 절삭
CREATE TEMP TABLE jpet_demo_option ON COMMIT DROP AS
SELECT 'DMI-' || lpad((p.n + t.base)::text, 3, '0') AS itemid, 'DMP-' || lpad(p.n::text, 3, '0') AS productid,
       floor(p.price * t.rate / 100) * 100 AS price, t.label, t.note || ' / 실제 판매 아님' AS note
FROM jpet_demo_price p
CROSS JOIN (VALUES (100, 0.6, '보급형', '필수 기능 위주'),
                   (0, 1.0, '기본형', '일반 구성'),
                   (200, 1.8, '고급형', '내구성·편의 기능 강화')) AS t(base, rate, label, note)
WHERE EXISTS (SELECT 1 FROM item i WHERE i.itemid = 'DMI-' || lpad(p.n::text, 3, '0') AND i.status = 'DM');

INSERT INTO item (itemid, productid, listprice, unitcost, supplier, status, attr1, attr2)
SELECT itemid, productid, price, NULL, NULL, 'DM', label, note FROM jpet_demo_option
ON CONFLICT (itemid) DO NOTHING;
UPDATE item i SET listprice = o.price, attr1 = o.label, attr2 = o.note
FROM jpet_demo_option o WHERE i.itemid = o.itemid AND i.productid = o.productid AND i.status = 'DM';
INSERT INTO inventory (itemid, qty) SELECT itemid, 1000 FROM jpet_demo_option ON CONFLICT (itemid) DO NOTHING;

COMMIT;
