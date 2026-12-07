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

-- Empty review tables only. This migration never approves or prices a product.
BEGIN;
SET LOCAL standard_conforming_strings = on;

CREATE TABLE IF NOT EXISTS public.adopt_supply (
    supplyid text PRIMARY KEY CHECK (btrim(supplyid) <> ''),
    name text NOT NULL CHECK (btrim(name) <> ''),
    category text NOT NULL CHECK (btrim(category) <> '')
);

CREATE TABLE IF NOT EXISTS public.adopt_animal_supply (
    productid varchar(10) NOT NULL REFERENCES public.product(productid),
    supplyid text NOT NULL REFERENCES public.adopt_supply(supplyid),
    specification text,
    required boolean,
    base_quantity integer CHECK (base_quantity > 0),
    source_id text NOT NULL CHECK (btrim(source_id) <> ''),
    source_version text NOT NULL CHECK (btrim(source_version) <> ''),
    evidence_text text NOT NULL CHECK (btrim(evidence_text) <> ''),
    requires_species_confirmation boolean NOT NULL DEFAULT true,
    sale_productid varchar(10) REFERENCES public.product(productid),
    itemid varchar(10) REFERENCES public.item(itemid),
    active boolean NOT NULL DEFAULT false,
    approved_at timestamptz,
    approved_by text,
    PRIMARY KEY (productid, supplyid),
    CHECK ((sale_productid IS NULL) = (itemid IS NULL)),
    CHECK (NOT active OR (required IS NOT NULL AND approved_at IS NOT NULL
        AND NULLIF(btrim(approved_by), '') IS NOT NULL))
);

CREATE TABLE IF NOT EXISTS public.adopt_care_source (
    document_id text NOT NULL CHECK (btrim(document_id) <> ''),
    productid varchar(10) NOT NULL REFERENCES public.product(productid),
    source_version varchar(64) NOT NULL CHECK (source_version ~ '^[0-9a-f]{64}$'),
    dataset_id text NOT NULL,
    topic text NOT NULL,
    day smallint,
    requires_species_confirmation boolean NOT NULL DEFAULT true,
    care_flow_status text NOT NULL,
    active boolean NOT NULL DEFAULT false,
    approved_at timestamptz,
    approved_by text,
    PRIMARY KEY (document_id, productid),
    CHECK ((topic = 'day' AND day IS NOT NULL AND day BETWEEN 1 AND 14) OR (topic <> 'day' AND day IS NULL)),
    CHECK (NOT active OR (approved_at IS NOT NULL AND NULLIF(btrim(approved_by), '') IS NOT NULL))
);

CREATE TABLE IF NOT EXISTS public.adopt_item_sale_status (
    status_code varchar(2) PRIMARY KEY CHECK (status_code = btrim(status_code) AND status_code <> ''),
    can_sell boolean,
    active boolean NOT NULL DEFAULT false,
    approved_at timestamptz,
    approved_by text,
    CHECK (NOT active OR (can_sell IS NOT NULL AND approved_at IS NOT NULL
        AND NULLIF(btrim(approved_by), '') IS NOT NULL))
);

-- Changing reviewed business data invalidates approval, even if an UPDATE also tries to retain it.
CREATE OR REPLACE FUNCTION public.adopt_invalidate_data_review() RETURNS trigger AS $body$
BEGIN
    IF (to_jsonb(NEW) - 'active' - 'approved_at' - 'approved_by') IS DISTINCT FROM
       (to_jsonb(OLD) - 'active' - 'approved_at' - 'approved_by') THEN
        NEW.active := false;
        NEW.approved_at := NULL;
        NEW.approved_by := NULL;
    END IF;
    RETURN NEW;
END;
$body$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.adopt_invalidate_supply_review() RETURNS trigger AS $body$
BEGIN
    IF NEW.name IS DISTINCT FROM OLD.name OR NEW.category IS DISTINCT FROM OLD.category THEN
        UPDATE public.adopt_animal_supply
        SET active = false, approved_at = NULL, approved_by = NULL
        WHERE supplyid = NEW.supplyid;
    END IF;
    RETURN NEW;
END;
$body$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION public.adopt_invalidate_profile_review() RETURNS trigger AS $body$
BEGIN
    IF (to_jsonb(NEW) - 'active' - 'approved_at') IS DISTINCT FROM
       (to_jsonb(OLD) - 'active' - 'approved_at') THEN
        NEW.active := false;
        NEW.approved_at := NULL;
    END IF;
    RETURN NEW;
END;
$body$ LANGUAGE plpgsql;

DO $body$
BEGIN
    IF to_regclass('public.adopt_care_profile') IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM pg_trigger WHERE tgname = 'adopt_care_profile_review'
        AND tgrelid = to_regclass('public.adopt_care_profile')) THEN
        CREATE TRIGGER adopt_care_profile_review BEFORE UPDATE ON public.adopt_care_profile
        FOR EACH ROW EXECUTE FUNCTION public.adopt_invalidate_profile_review();
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'adopt_animal_supply_review'
        AND tgrelid = 'public.adopt_animal_supply'::regclass) THEN
        CREATE TRIGGER adopt_animal_supply_review BEFORE UPDATE ON public.adopt_animal_supply
        FOR EACH ROW EXECUTE FUNCTION public.adopt_invalidate_data_review();
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'adopt_care_source_review'
        AND tgrelid = 'public.adopt_care_source'::regclass) THEN
        CREATE TRIGGER adopt_care_source_review BEFORE UPDATE ON public.adopt_care_source
        FOR EACH ROW EXECUTE FUNCTION public.adopt_invalidate_data_review();
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'adopt_item_sale_status_review'
        AND tgrelid = 'public.adopt_item_sale_status'::regclass) THEN
        CREATE TRIGGER adopt_item_sale_status_review BEFORE UPDATE ON public.adopt_item_sale_status
        FOR EACH ROW EXECUTE FUNCTION public.adopt_invalidate_data_review();
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'adopt_supply_review'
        AND tgrelid = 'public.adopt_supply'::regclass) THEN
        CREATE TRIGGER adopt_supply_review BEFORE UPDATE ON public.adopt_supply
        FOR EACH ROW EXECUTE FUNCTION public.adopt_invalidate_supply_review();
    END IF;
END;
$body$;

COMMIT;
