"""파일 개요

책임: 양육 문서의 단일 원천(rag-data JSONL)과 파생물의 일치 검증.
- 원천 문서의 content_sha256과 본문 해시 일치
- DB 시드 SQL(demo_rag.document)에 모든 원천 본문 포함
"""

import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "rag-data" / "jpetstore_first14_rag.jsonl"
SEED = ROOT / "src" / "main" / "resources" / "database" / "jpetstore_first14_rag_seed.sql"


def _documents():
    return [json.loads(line) for line in SOURCE.read_text(encoding="utf-8").splitlines() if line.strip()]


def test_원천_문서_해시_일치():
    for doc in _documents():
        digest = hashlib.sha256(doc["content"].encode("utf-8")).hexdigest()
        assert digest == doc["metadata"]["content_sha256"], doc["id"]


def test_DB_시드가_원천_본문을_모두_포함():
    seed = SEED.read_text(encoding="utf-8")
    missing = [
        doc["id"]
        for doc in _documents()
        if not any(
            text in seed
            for text in (
                doc["content"],
                doc["content"].replace("'", "''"),
                json.dumps(doc["content"], ensure_ascii=False)[1:-1].replace("'", "''"),
            )
        )
    ]
    assert not missing, missing[:5]
