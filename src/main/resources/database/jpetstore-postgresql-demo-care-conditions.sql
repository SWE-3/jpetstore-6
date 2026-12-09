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

-- 파일 개요: 시연용 사육 조건(개의 산책·운동 시간, 파충류·새·금붕어의 사육 공간). 추천에서 실제로 걸러지는 값.
-- 근거와 미결정 항목은 docs/CARE_CONDITION_SOURCES.md. 데이터 담당 검토 전 임시 기준.
-- 시연용·시험용 행(source_id = 'local-demo', 'fixture')만 변경. 값 변경 시 승인이 해제되는 트리거 때문에 승인 상태를 보관 후 복원.
\set ON_ERROR_STOP on
BEGIN;

CREATE TEMP TABLE dc_profile ON COMMIT DROP AS
    SELECT productid, approved_at FROM adopt_care_profile WHERE active;

-- 개: 산책 필수와 하루 최소 운동 시간
UPDATE adopt_care_profile p
   SET requires_walking = true, minimum_care_minutes = v.minutes,
       evidence_summary = '산책이 필요하고 하루 ' || v.minutes || '분 이상 운동이 권장되는 견종입니다.'
  FROM (VALUES ('K9-RT-01', 120), ('K9-RT-02', 120), ('K9-DL-01', 120),
               ('K9-PO-02', 60), ('K9-BD-01', 60), ('K9-CW-01', 30)) AS v(productid, minutes)
 WHERE p.productid = v.productid AND p.source_id IN ('local-demo', 'fixture');

-- 물고기: 근거 없는 시험용 시간·치수 제거
UPDATE adopt_care_profile
   SET minimum_care_minutes = 0, minimum_width_cm = NULL, minimum_depth_cm = NULL,
       evidence_summary = '별도의 필수 사육 조건 제한이 없습니다.'
 WHERE productid IN ('FI-FW-01', 'FI-SW-01') AND source_id IN ('local-demo', 'fixture');

-- 파충류·새·금붕어: 사육 시설을 둘 바닥면 최소 크기
UPDATE adopt_care_profile p
   SET minimum_care_minutes = 0, minimum_width_cm = v.width, minimum_depth_cm = v.depth,
       evidence_summary = '사육 시설을 둘 바닥면이 가로 ' || v.width || 'cm, 세로 ' || v.depth || 'cm 이상 필요합니다.'
  FROM (VALUES ('RP-BD-01', 120, 60), ('RP-LG-01', 60, 30), ('RP-CG-01', 45, 45), ('FI-FW-02', 45, 30),
               ('AV-BG-01', 30, 30), ('AV-CN-01', 30, 30), ('AV-CT-01', 60, 60)) AS v(productid, width, depth)
 WHERE p.productid = v.productid AND p.source_id IN ('local-demo', 'fixture');

UPDATE adopt_care_profile p SET active = true, approved_at = b.approved_at
  FROM dc_profile b WHERE p.productid = b.productid AND NOT p.active;

COMMIT;
