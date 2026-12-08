#!/usr/bin/env python3
# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
"""Test RAG seeds in a new disposable PostgreSQL cluster; never use the user's DB.

Requires initdb, pg_ctl and psql on PATH. The only persistent output is
rag-data/database_validation_report.json; refresh the manifest afterward.
"""
from pathlib import Path
import subprocess
import tempfile
import json
import hashlib
import os

root=Path(__file__).resolve().parents[1]
sqlroot=root/'src/main/resources/database'
env={k:v for k,v in os.environ.items() if not k.startswith(('PG','JPETSTORE_DB_'))}

def run(args, check=True):
    return subprocess.run(args, env=env, text=True, capture_output=True, check=check)

with tempfile.TemporaryDirectory(prefix='jpet-rag-isolated-') as temporary:
    base=Path(temporary);data=base/'data';socket=base/'socket';socket.mkdir()
    init=run(['initdb','-D',str(data),'-A','trust','-U','rag_isolated_test','--no-locale','-E','UTF8'],False)
    if init.returncode:
        print(init.stderr);raise SystemExit(init.returncode)
    started=False
    try:
        start=run(['pg_ctl','-D',str(data),'-l',str(base/'postgres.log'),'-o',f"-c listen_addresses='' -k {socket} -p 55493",'-w','start'],False)
        if start.returncode:
            print(start.stderr)
            print((base/'postgres.log').read_text())
            raise SystemExit(start.returncode)
        started=True
        cmd=['psql','-X','-w','-h',str(socket),'-p','55493','-U','rag_isolated_test','-d','postgres','-v','ON_ERROR_STOP=1','-At']
        def query(sql):return run(cmd+['-c',sql]).stdout.strip()
        def load(name):run(cmd+['-f',str(sqlroot/name)])
        load('jpetstore-postgresql-schema.sql');load('jpetstore-postgresql-dataload.sql')
        catalog="SELECT jsonb_build_object('products',(SELECT jsonb_agg(to_jsonb(p) ORDER BY productid) FROM product p),'items',(SELECT jsonb_agg(to_jsonb(i) ORDER BY itemid) FROM item i),'inventory',(SELECT jsonb_agg(to_jsonb(v) ORDER BY itemid) FROM inventory v));"
        before=query(catalog)
        counts=[]
        for _ in range(2):
            load('postgresql_rag_seed.sql');load('jpetstore_first14_rag_seed.sql')
            counts.append(query("SELECT count(*) FROM demo_rag.document;"))
        assert counts==['626','626'],counts
        assert query(catalog)==before
        profiles=json.loads((root/'rag-data/animal_profiles.json').read_text())
        stored_profiles=query("SELECT profile FROM demo_rag.animal_profile ORDER BY product_id;")
        assert {p['product_id']:p for p in map(json.loads,stored_profiles.splitlines())}=={p['product_id']:p for p in profiles}
        for filename in ['rag_documents.jsonl','jpetstore_first14_rag.jsonl']:
            expected={r['id']:r for r in [json.loads(l) for l in (root/'rag-data'/filename).read_text().splitlines() if l.strip()]}
            dataset=next(iter(expected.values()))['metadata']['dataset_id']
            actual=query("SELECT jsonb_build_object('id',id,'title',title,'content',content,'metadata',metadata) FROM demo_rag.document WHERE metadata->>'dataset_id'='"+dataset+"' ORDER BY id;")
            assert {r['id']:r for r in map(json.loads,actual.splitlines())}==expected
        load('jpetstore-postgresql-adopt-care-profile.sql')
        load('jpetstore-postgresql-adopt-data.sql')
        for _ in range(2):
            load('jpetstore-postgresql-adopt-data-drafts.sql')
        assert query('SELECT count(*) FROM adopt_care_source;')=='486'
        assert query('SELECT count(*) FROM adopt_animal_supply;')=='195'
        assert query("SELECT count(*) FROM adopt_care_source a JOIN demo_rag.document d ON d.id=a.document_id WHERE a.source_version IS DISTINCT FROM d.metadata->>'content_sha256';")=='0'
        assert query('SELECT count(*) FROM adopt_care_source WHERE active OR approved_at IS NOT NULL;')=='0'
        correction='jpetstore-postgresql-content-corrections.sql'
        rejected=run(cmd+['-f',str(sqlroot/correction)],False)
        assert rejected.returncode!=0, '교정 opt-in 없이 갱신됨'
        env['PGOPTIONS']='-c jpetstore.allow_content_corrections=on -c jpetstore.allow_demo_supplies=on'
        load(correction)
        load('jpetstore-postgresql-demo-supplies.sql')
        assert query('SELECT count(*) FROM adopt_animal_supply WHERE active;')=='195'
        protected="SELECT jsonb_build_object('items',(SELECT jsonb_agg(to_jsonb(i) ORDER BY itemid) FROM item i),'inventory',(SELECT jsonb_agg(to_jsonb(v) ORDER BY itemid) FROM inventory v),'links',(SELECT jsonb_agg(to_jsonb(a) ORDER BY productid,supplyid) FROM adopt_animal_supply a));"
        unchanged=query(protected)
        load(correction)
        load('jpetstore-postgresql-demo-supplies.sql')
        assert query(protected)==unchanged, '재적용으로 가격·재고·승인·연결이 변함'
        query("UPDATE product SET descn='담당자 수정 설명' WHERE productid='K9-DL-01'; UPDATE demo_rag.document SET content='담당자 수정 자료',metadata=metadata||'{\"custom\":true}'::jsonb WHERE id=(SELECT min(id) FROM demo_rag.document);")
        custom=query("SELECT content,metadata FROM demo_rag.document ORDER BY id LIMIT 1;")
        load(correction)
        assert query("SELECT descn FROM product WHERE productid='K9-DL-01';")=='담당자 수정 설명'
        assert query("SELECT content,metadata FROM demo_rag.document ORDER BY id LIMIT 1;")==custom
        env.pop('PGOPTIONS')
        query('CREATE DATABASE rag_missing_catalog;')
        other=[('rag_missing_catalog' if a=='postgres' else a) for a in cmd]
        run(other+['-c',"CREATE TABLE public.product(productid varchar(10) PRIMARY KEY);"])
        for name in ['postgresql_rag_seed.sql','jpetstore_first14_rag_seed.sql']:
            bad=run(other+['-f',str(sqlroot/name)],False)
            assert bad.returncode!=0,'Missing catalog was accepted: '+name
            schemas=run(other+['-c',"SELECT count(*) FROM pg_namespace WHERE nspname='demo_rag';"]).stdout.strip()
            assert schemas=='0','Failed seed left a schema behind'
        files=['jpetstore-postgresql-schema.sql','jpetstore-postgresql-dataload.sql','postgresql_rag_seed.sql','jpetstore_first14_rag_seed.sql',
               'jpetstore-postgresql-adopt-care-profile.sql','jpetstore-postgresql-adopt-data.sql','jpetstore-postgresql-adopt-data-drafts.sql','jpetstore-postgresql-content-corrections.sql']
        report={
            'status':'passed','environment':'fresh_disposable_postgresql_cluster_unix_socket_only',
            'live_user_db_accessed':False,'document_count':626,'profile_count':26,
            'repeated_seed_counts':[626,626],'jsonl_database_round_trip_match':True,
            'existing_product_item_inventory_preserved':True,'missing_catalog_rejected_atomically':True,
            'content_corrections_opt_in_required':True,'content_corrections_reapply_idempotent':True,'custom_document_and_catalog_preserved':True,'active_demo_supply_count':195,
            'draft_reference_versions_match':True,'draft_import_preserves_inactive_approval':True,
            'sql_sha256':{name:hashlib.sha256((sqlroot/name).read_bytes()).hexdigest() for name in files},
            'not_tested':['embeddings','retrieval_quality','clinical_accuracy','application_ui'],
        }
        (root/'rag-data/database_validation_report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
        print('PASS: isolated PostgreSQL seeds/drafts applied twice, 626 documents, exact JSONL/profile round-trip, inactive matching references, unchanged catalog, atomic missing-catalog rejection.')
    finally:
        if started:run(['pg_ctl','-D',str(data),'-m','fast','-w','stop'])
