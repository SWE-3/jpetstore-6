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

BEGIN;

CREATE TABLE adopt_care_profile (
    productid varchar(10) PRIMARY KEY REFERENCES product (productid),
    active boolean NOT NULL DEFAULT false,
    approved_at timestamp with time zone,
    conditions_supported boolean NOT NULL DEFAULT false,
    minimum_care_minutes integer CHECK (minimum_care_minutes BETWEEN 0 AND 1440),
    requires_walking boolean,
    requires_pet_free_home boolean,
    minimum_width_cm numeric CHECK (minimum_width_cm > 0 AND minimum_width_cm < 'Infinity'::numeric),
    minimum_depth_cm numeric CHECK (minimum_depth_cm > 0 AND minimum_depth_cm < 'Infinity'::numeric),
    source_id text,
    source_version text,
    evidence_summary text,
    caution text
);

COMMIT;
