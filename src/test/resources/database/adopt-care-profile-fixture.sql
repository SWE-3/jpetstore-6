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

-- Synthetic test values. Apply only to a disposable integration database.
BEGIN;

INSERT INTO adopt_care_profile (
    productid, active, approved_at, conditions_supported, minimum_care_minutes,
    requires_walking, requires_pet_free_home, source_id, source_version, evidence_summary, caution
) VALUES
    ('FI-SW-01', true, CURRENT_TIMESTAMP, true, 60, false, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('FI-FW-01', true, CURRENT_TIMESTAMP, true, 60, false, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('FI-FW-02', true, CURRENT_TIMESTAMP, true, 61, false, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('FI-SW-02', false, CURRENT_TIMESTAMP, true, 60, false, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('K9-BD-01', true, NULL, true, 60, false, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('K9-RT-01', true, CURRENT_TIMESTAMP, true, 60, false, false, 'fixture', '1', '', 'Fixture only'),
    ('K9-RT-02', true, CURRENT_TIMESTAMP, true, 60, NULL, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('K9-DL-01', true, CURRENT_TIMESTAMP, false, 60, false, false, 'fixture', '1', 'Fixture only', 'Fixture only'),
    ('K9-PO-02', true, CURRENT_TIMESTAMP, true, 60, false, false, 'fixture', NULL, 'Fixture only', 'Fixture only');

UPDATE adopt_care_profile SET minimum_width_cm = 50, minimum_depth_cm = 40 WHERE productid = 'FI-SW-01';

DO $$
BEGIN
    INSERT INTO adopt_care_profile (productid) VALUES ('NO-ANIMAL');
    RAISE EXCEPTION 'Unregistered PRODUCTID was accepted';
EXCEPTION WHEN foreign_key_violation THEN
    NULL;
END
$$;

COMMIT;
