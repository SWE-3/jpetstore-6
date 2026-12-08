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

-- 파일 개요: 시연용 DB에서 동물의 추천·14일 계획을 여는 선택 적용 SQL
-- 실제 검토 결과나 운영 데이터가 아님. 자동 실행·운영 DB 적용 금지(허용 설정 필요)
-- 대상: 돌봄 문서 상태가 available인 동물만. 종 확인 필요·제외 동물은 미승인
-- 사육 조건: 근거 미확정이라 제한 없음(0분, 산책·무동물 조건 없음), 화면에 [시연용] 표시
-- 이미 승인된 사육 조건과 근거는 변경하지 않음
BEGIN;
DO $guard$
BEGIN
    IF current_setting('jpetstore.allow_demo_approval', true) IS DISTINCT FROM 'on' THEN
        RAISE EXCEPTION 'Set jpetstore.allow_demo_approval=on only for an authorized demo database';
    END IF;
END;
$guard$;
CREATE TEMP TABLE jpet_demo_target ON COMMIT DROP AS
    SELECT p.productid FROM adopt_care_profile p
     WHERE NOT p.active
       AND EXISTS (SELECT 1 FROM adopt_care_source s
                    WHERE s.productid = p.productid AND s.care_flow_status = 'available');
-- 값 변경 시 승인이 해제되는 트리거 때문에 값 저장과 승인을 분리
UPDATE adopt_care_profile
   SET conditions_supported = true, minimum_care_minutes = 0, requires_walking = false,
       requires_pet_free_home = false, source_id = 'local-demo', source_version = '1',
       evidence_summary = '[시연용] 사육 조건 근거 미확정, 조건 제한 없이 표시',
       caution = '[시연용] 실제 사육 적합성은 전문가에게 확인해 주세요.'
 WHERE productid IN (SELECT productid FROM jpet_demo_target);
UPDATE adopt_care_profile SET active = true, approved_at = CURRENT_TIMESTAMP
 WHERE productid IN (SELECT productid FROM jpet_demo_target);
UPDATE adopt_care_source SET active = true, approved_at = CURRENT_TIMESTAMP, approved_by = 'demo-approval:김현지'
 WHERE care_flow_status = 'available' AND NOT active;
COMMIT;
