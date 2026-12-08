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
CREATE TABLE IF NOT EXISTS adopt_saved_result (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  owner_id varchar(80) NOT NULL REFERENCES account(userid) ON DELETE CASCADE,
  save_key varchar(100) NOT NULL,
  animal_name text NOT NULL,
  saved_at timestamptz NOT NULL DEFAULT current_timestamp,
  snapshot jsonb NOT NULL CHECK (snapshot ? 'version'),
  image_type text,
  image_data bytea,
  UNIQUE (owner_id, save_key),
  CHECK ((image_type IS NULL AND image_data IS NULL) OR
         (image_type IS NOT NULL AND image_type IN ('image/png','image/jpeg') AND
          image_data IS NOT NULL AND octet_length(image_data) BETWEEN 1 AND 16777216))
);
CREATE INDEX IF NOT EXISTS adopt_saved_result_owner_date ON adopt_saved_result(owner_id, saved_at DESC, id DESC);
COMMIT;
