#!/usr/bin/env python3
# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""알려진 이전 내용만 교정하는 명시적 적용 SQL을 만든다. DB에는 접속하지 않는다."""
import argparse
import hashlib
import json
import re
import subprocess

from prepare_adoption_data import ROOT, insert, sql

OUTPUT = ROOT / 'src/main/resources/database/jpetstore-postgresql-content-corrections.sql'
BASELINES = ('25cd19f', 'e9841f0')


def historical(ref, name, jsonl=False):
    text = subprocess.check_output(['git', 'show', ref + ':rag-data/' + name], cwd=ROOT, text=True)
    return [json.loads(line) for line in text.splitlines() if line.strip()] if jsonl else json.loads(text)


def current(name, jsonl=False):
    text = (ROOT / 'rag-data' / name).read_text(encoding='utf-8')
    return [json.loads(line) for line in text.splitlines() if line.strip()] if jsonl else json.loads(text)


def array(values):
    return 'ARRAY[' + ','.join(sql(value) for value in sorted(set(values))) + ']::text[]'


def render():
    documents = current('rag_documents.jsonl', True) + current('jpetstore_first14_rag.jsonl', True)
    by_id = {row['id']: row for row in documents}
    prior = {}
    old_links = {}
    old_profiles = {}
    for ref in BASELINES:
        for filename in ('rag_documents.jsonl', 'jpetstore_first14_rag.jsonl'):
            for row in historical(ref, filename, True):
                prior.setdefault(row['id'], []).append(row)
        for row in historical(ref, 'essential_supplies.json')['animal_supplies']:
            old_links.setdefault((row['product_id'], row['supply_id']), []).append(row)
        for row in historical(ref, 'animal_profiles.json'):
            old_profiles.setdefault(row['product_id'], []).append(row)
    text = '''-- 알려진 이전 문서·설명만 교정한다. 가격·재고·사용자 수정·임상 승인을 덮어쓰지 않는다.
-- 생성: scripts/prepare_content_corrections.py (원천 이력 25cd19f, e9841f0)
-- 기존 DB를 초기화하지 않는다. 자동 시작에 연결하지 않는다.
-- 적용 세션에 jpetstore.allow_content_corrections=on을 명시해야 한다.
BEGIN;
SET LOCAL standard_conforming_strings = on;
DO $guard$
BEGIN
  IF current_setting('jpetstore.allow_content_corrections',true) IS DISTINCT FROM 'on' THEN
    RAISE EXCEPTION 'Explicit content corrections opt-in is required';
  END IF;
  IF to_regclass('demo_rag.document') IS NULL OR to_regclass('public.adopt_animal_supply') IS NULL THEN
    RAISE EXCEPTION 'Apply catalog, RAG and adoption review schemas first';
  END IF;
END;
$guard$;
CREATE TEMP TABLE jpet_correct_documents (
  id text PRIMARY KEY, title text, content text, metadata jsonb,
  old_md5 text[], old_versions text[], old_titles text[]
) ON COMMIT DROP;
INSERT INTO jpet_correct_documents VALUES
'''
    rows = []
    for row in documents:
        old = prior[row['id']]
        md5 = [hashlib.md5(r['content'].encode()).hexdigest() for r in old + [row]]
        versions = [r['metadata']['content_sha256'] for r in old + [row]]
        values = [sql(row['id']), sql(row['title']), sql(row['content']), sql(json.dumps(row['metadata'], ensure_ascii=False)) + '::jsonb', array(md5), array(versions), array(r['title'] for r in old + [row])]
        rows.append('(' + ','.join(values) + ')')
    text += ',\n'.join(rows) + ';\n'
    text += '''DO $guard$
BEGIN
  IF EXISTS (SELECT 1 FROM jpet_correct_documents n, jsonb_array_elements_text(n.metadata->'product_ids') AS ids(productid)
             WHERE NOT EXISTS (SELECT 1 FROM public.product p WHERE p.productid=ids.productid)) THEN
    RAISE EXCEPTION 'Required animal catalog products are missing';
  END IF;
END;
$guard$;
-- MD5는 임상 신뢰 판정이 아닌 정확한 이전 본문 비교용이다. 새 근거 버전은 SHA-256을 유지한다.
UPDATE demo_rag.document d
SET title=CASE WHEN d.title=ANY(n.old_titles) THEN n.title ELSE d.title END,
    content=n.content, metadata=d.metadata || n.metadata
FROM jpet_correct_documents n
WHERE d.id=n.id AND md5(d.content)=ANY(n.old_md5)
  AND d.metadata->'product_ids'=n.metadata->'product_ids'
  AND d.metadata->>'dataset_id'=n.metadata->>'dataset_id'
  AND COALESCE(d.metadata->>'verified_for_production','false')='false'
  AND COALESCE(d.metadata->>'clinical_review_status','pending')='pending'
  AND COALESCE(d.metadata->>'source_review_status','pending')='pending'
  AND (d.content IS DISTINCT FROM n.content OR NOT d.metadata @> n.metadata
       OR (d.title=ANY(n.old_titles) AND d.title IS DISTINCT FROM n.title));
INSERT INTO demo_rag.document(id,title,content,metadata)
SELECT id,title,content,metadata FROM jpet_correct_documents ON CONFLICT(id) DO NOTHING;

-- 검토 대기 근거의 버전만 맞춘다. 이미 승인되거나 담당자가 수정한 검토 행은 보존한다.
UPDATE public.adopt_care_source a
SET source_version=n.metadata->>'content_sha256'
FROM jpet_correct_documents n JOIN demo_rag.document d ON d.id=n.id
WHERE a.document_id=n.id AND a.productid=n.metadata->'product_ids'->>0
  AND a.source_version=ANY(n.old_versions) AND NOT a.active AND a.approved_at IS NULL AND a.approved_by IS NULL
  AND d.content=n.content AND d.metadata->>'content_sha256'=n.metadata->>'content_sha256'
  AND a.source_version IS DISTINCT FROM n.metadata->>'content_sha256';

CREATE TEMP TABLE jpet_correct_profiles(productid text, previous jsonb, replacement jsonb) ON COMMIT DROP;
'''
    profile_rows = []
    for profile in current('animal_profiles.json'):
        for old in old_profiles[profile['product_id']]:
            profile_rows.append((profile['product_id'], json.dumps(old, ensure_ascii=False), json.dumps(profile, ensure_ascii=False)))
    # JSON 문자열을 임시 JSONB 컬럼으로 전달하고 전체 이전 값이 일치할 때만 바꾼다.
    text += insert('jpet_correct_profiles', ['productid', 'previous', 'replacement'], profile_rows, 'productid, previous').replace('ON CONFLICT (productid, previous) DO NOTHING;', ';')
    text += '''UPDATE demo_rag.animal_profile p SET profile=n.replacement
FROM jpet_correct_profiles n
WHERE p.product_id=n.productid AND p.profile=n.previous AND p.profile IS DISTINCT FROM n.replacement;
CREATE TEMP TABLE jpet_correct_supplies(
 productid text,supplyid text,specification text,source_id text,source_version text,evidence text,
 requires_species boolean,old_specs text[],old_versions text[],old_evidence text[],
 demo_productid text,demo_itemid text,PRIMARY KEY(productid,supplyid)
) ON COMMIT DROP;
INSERT INTO jpet_correct_supplies VALUES
'''
    supplies = current('essential_supplies.json')
    demo_ids = {row['supply_id']: (f'DMP-{i:03}', f'DMI-{i:03}') for i, row in enumerate(sorted(supplies['supplies'], key=lambda r: r['supply_id']), 1)}
    rows = []
    for row in supplies['animal_supplies']:
        old = old_links.get((row['product_id'], row['supply_id']), [])
        ref = by_id.get(row['source_doc_id'])
        version = ref['metadata']['content_sha256'] if ref else hashlib.sha256(row['evidence_text'].encode()).hexdigest()
        versions = []
        for previous in old:
            if previous['source_doc_id']:
                versions.extend(r['metadata']['content_sha256'] for r in prior.get(previous['source_doc_id'], []))
            else:
                versions.append(hashlib.sha256(previous['evidence_text'].encode()).hexdigest())
        values = [row['product_id'], row['supply_id'], row['specification_note'], row['source_doc_id'] or row['source_url'], version, row['evidence_text'], row['requires_confirmed_species']]
        values = list(map(sql, values)) + [array([x['specification_note'] for x in old] + [row['specification_note']]), array(versions + [version]), array([x['evidence_text'] for x in old] + [row['evidence_text']])]
        values += list(map(sql, demo_ids[row['supply_id']]))
        rows.append('(' + ','.join(values) + ')')
    text += ',\n'.join(rows) + ';\n'
    text += '''-- 새 종류는 기존 ID를 유지하고 새 관계는 비활성으로만 추가한다.
INSERT INTO public.adopt_animal_supply(productid,supplyid,specification,required,source_id,source_version,evidence_text,requires_species_confirmation)
SELECT n.productid,n.supplyid,n.specification,true,n.source_id,n.source_version,n.evidence,n.requires_species
FROM jpet_correct_supplies n
WHERE n.source_id NOT IN (SELECT id FROM jpet_correct_documents)
   OR EXISTS(SELECT 1 FROM demo_rag.document d JOIN jpet_correct_documents expected ON d.id=expected.id
             WHERE d.id=n.source_id AND d.content=expected.content AND d.metadata->>'content_sha256'=n.source_version)
ON CONFLICT(productid,supplyid) DO NOTHING;

CREATE TEMP TABLE jpet_correct_eligible ON COMMIT DROP AS
SELECT a.productid,a.supplyid,a.active AS was_demo_active
FROM public.adopt_animal_supply a JOIN jpet_correct_supplies n USING(productid,supplyid)
WHERE a.required IS TRUE AND a.source_id=n.source_id AND a.source_version=ANY(n.old_versions)
 AND a.evidence_text=ANY(n.old_evidence)
 AND (a.source_version IS DISTINCT FROM n.source_version OR a.evidence_text IS DISTINCT FROM n.evidence
      OR a.requires_species_confirmation IS DISTINCT FROM n.requires_species
      OR (CASE WHEN a.itemid IS NULL THEN a.specification ELSE substring(a.specification from length('[가상 상품·가격 / 실제 판매 아님] ')+1) END) IS DISTINCT FROM n.specification)
 AND (a.specification=ANY(n.old_specs) OR substring(a.specification from length('[가상 상품·가격 / 실제 판매 아님] ')+1)=ANY(n.old_specs))
 AND ((a.itemid IS NULL AND a.sale_productid IS NULL AND NOT a.active AND a.approved_at IS NULL AND a.approved_by IS NULL)
      OR (a.itemid=n.demo_itemid AND a.sale_productid=n.demo_productid AND a.approved_by='user-authorized-demo-v1'
          AND current_setting('jpetstore.allow_demo_supplies',true)='on'))
 AND (n.source_id NOT IN(SELECT id FROM jpet_correct_documents)
      OR EXISTS(SELECT 1 FROM demo_rag.document d JOIN jpet_correct_documents expected ON d.id=expected.id
                WHERE d.id=n.source_id AND d.content=expected.content AND d.metadata->>'content_sha256'=n.source_version));
UPDATE public.adopt_animal_supply a
SET specification=CASE WHEN a.itemid IS NULL THEN n.specification ELSE '[가상 상품·가격 / 실제 판매 아님] '||n.specification END,
    source_version=n.source_version,evidence_text=n.evidence,requires_species_confirmation=n.requires_species
FROM jpet_correct_supplies n JOIN jpet_correct_eligible e USING(productid,supplyid)
WHERE a.productid=n.productid AND a.supplyid=n.supplyid;
-- 트리거가 변경 후 승인을 해제한다. 명시적 시연 opt-in의 기존 시연 행만 다시 활성화한다.
UPDATE public.adopt_animal_supply a
SET active=true,approved_at=CURRENT_TIMESTAMP,approved_by='user-authorized-demo-v1'
FROM jpet_correct_eligible e
WHERE a.productid=e.productid AND a.supplyid=e.supplyid AND e.was_demo_active
  AND current_setting('jpetstore.allow_demo_supplies',true)='on';

CREATE TEMP TABLE jpet_correct_catalog(productid text,previous_name text,new_name text,previous_description text,new_description text) ON COMMIT DROP;
'''
    definitions = (ROOT / 'src/main/webapp/WEB-INF/jsp/catalog/IncludeAnimalIntroductionData.jspf').read_text()
    introduction, notes = definitions.split('animalIntroductionNotes', 1)
    summaries = dict(re.findall(r"'([A-Z0-9-]+)'\s*:\s*'([^']*)'", introduction))
    note_map = dict(re.findall(r"'([A-Z0-9-]+)'\s*:\s*'([^']*)'", notes))
    catalog = []
    for profile in current('animal_profiles.json'):
        id_ = profile['product_id']
        description = summaries[id_] + ' ' + note_map.get(id_, '종류를 소개하는 참고 정보이며 개체별 사육 조건은 확인이 필요합니다.')
        catalog.append((id_,profile['name_en_original'],profile['name_en_original'].replace('Dalmation','Dalmatian'),profile['description_original'],description))
    text += insert('jpet_correct_catalog', ['productid','previous_name','new_name','previous_description','new_description'], catalog, 'productid').replace('ON CONFLICT (productid) DO NOTHING;', ';')
    text += '''UPDATE public.product p
SET name=CASE WHEN p.name=n.previous_name THEN n.new_name ELSE p.name END,
    descn=CASE WHEN p.descn=n.previous_description THEN n.new_description ELSE p.descn END
FROM jpet_correct_catalog n WHERE p.productid=n.productid AND p.name IN(n.previous_name,n.new_name);
CREATE TEMP TABLE jpet_correct_demo_description(productid text PRIMARY KEY,name text,description text) ON COMMIT DROP;
'''
    descriptions = [(demo_ids[row['supply_id']][0], '[가상] '+row['name_ko'], '가상 상품·가격·재고 / 실제 판매 아님 / '+row['description_ko']) for row in supplies['supplies']]
    text += insert('jpet_correct_demo_description', ['productid','name','description'], descriptions, 'productid')
    text += '''UPDATE public.product p SET descn=n.description
FROM jpet_correct_demo_description n
WHERE p.productid=n.productid AND p.category='DEMO-SUP' AND p.name=n.name
  AND p.descn='가상 상품·가격·재고 / 실제 판매 아님 / 규격 확인 필요';
UPDATE public.item SET attr1='시연 옵션: '||attr1||' (실제 안전성·외형 보증 아님)'
WHERE (productid='FI-SW-02' AND attr1='Toothless')
   OR (productid='RP-SN-01' AND attr1 IN('Venomless','Rattleless'))
   OR (productid='K9-DL-01' AND attr1='Spotless');
COMMIT;
'''
    return text


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check',action='store_true')
    args=parser.parse_args()
    text=render()
    if args.check:
        assert OUTPUT.read_text(encoding='utf-8')==text, '교정 SQL과 원천 자료가 다릅니다'
        print('PASS: explicit content correction SQL matches reviewed source files')
    else:
        OUTPUT.write_text(text,encoding='utf-8')
        print('Generated guarded correction SQL; no database was accessed')


if __name__=='__main__':
    main()
