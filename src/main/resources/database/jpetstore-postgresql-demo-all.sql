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

-- 파일 개요: 빈 시연 전용 DB를 한 번에 준비하는 psql 스크립트(스키마·시드·시연용 승인·가상 용품)
-- 실행: psql -X -d <빈 DB> -f src/main/resources/database/jpetstore-postgresql-demo-all.sql
-- 기존 테이블이 있는 DB에서는 변경 없이 중단. 운영·공용 DB 적용 금지

\set ON_ERROR_STOP on
\encoding UTF8

DO $guard$
BEGIN
  IF to_regclass('account') IS NOT NULL THEN
    RAISE EXCEPTION 'This database already has JPetStore tables. Use a new empty demo database.';
  END IF;
END;
$guard$;

\ir jpetstore-postgresql-schema.sql
\ir jpetstore-postgresql-dataload.sql
\ir jpetstore-postgresql-adopt-care-profile.sql
\ir jpetstore-postgresql-adopt-data.sql
\ir jpetstore_first14_rag_seed.sql
\ir jpetstore-postgresql-adopt-data-drafts.sql
\ir jpetstore-postgresql-result-history.sql
SET jpetstore.allow_demo_approval = 'on';
SET jpetstore.allow_demo_supplies = 'on';
\ir jpetstore-postgresql-demo-approval.sql
\ir jpetstore-postgresql-demo-supplies.sql
\ir jpetstore-postgresql-krw.sql
\ir jpetstore-postgresql-demo-supply-options.sql
\ir jpetstore-postgresql-storefront.sql
\ir jpetstore-postgresql-demo-care-conditions.sql
