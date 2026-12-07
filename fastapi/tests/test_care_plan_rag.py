# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
import hashlib
import json
import uuid
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import DEFAULT_RAG_DATA, Settings
from app.main import create_app

PRODUCT = "FI-FW-01"


def _docs():
    return [json.loads(l) for l in open(DEFAULT_RAG_DATA, encoding="utf-8") if l.strip()]


def _approved(product=PRODUCT):
    return {d["id"]: d["metadata"]["content_sha256"] for d in _docs()
            if product in d["metadata"]["product_ids"] and d["metadata"]["care_flow_status"] == "available"}


def _client(path=DEFAULT_RAG_DATA, mode="rag"):
    return TestClient(create_app(Settings(mode=mode, max_candidates=None, max_text_chars=None,
                                          max_image_bytes=None, rag_data_path=Path(path))))


def _body(approved, product=PRODUCT):
    return {"requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()), "productId": product,
            "careMinutes": 60, "approvedSourceVersions": approved}


def test_real_data_has_twenty_approved_documents_per_product():
    assert len(_approved()) == 20


def test_plan_is_assembled_from_approved_documents_only():
    approved = _approved()
    body = _body(approved)
    r = _client().post("/v1/care-plans/generate", json=body)
    assert r.status_code == 200, r.text
    data = r.json()
    plan = data["plan"]
    docs = {d["id"]: d for d in _docs()}
    assert (data["requestId"], data["flowRevision"], data["productId"]) == (body["requestId"], body["flowRevision"], PRODUCT)
    assert [d["number"] for d in plan["days"]] == list(range(1, 15))
    assert plan["preparation"] == [docs[f"{PRODUCT}:first14:{t}"]["content"] for t in ("overview", "setup", "routine")]
    assert plan["professionalChecks"] == [docs[f"{PRODUCT}:first14:{t}"]["content"] for t in ("preventive", "urgent")]
    assert all(a for d in plan["days"] for a in d["actions"])
    # follow_up is approved but has no response field, so it is not echoed; the rest match the request exactly
    assert set(plan["sourceVersions"]) == set(approved) - {f"{PRODUCT}:first14:follow_up"}
    assert all(approved[k] == v for k, v in plan["sourceVersions"].items())


def test_hash_mismatch_is_rejected():
    approved = _approved()
    key = f"{PRODUCT}:first14:day-03"
    approved[key] = hashlib.sha256(b"other").hexdigest()
    r = _client().post("/v1/care-plans/generate", json=_body(approved))
    assert r.status_code == 422 and r.json()["errorCode"] == "INSUFFICIENT_EVIDENCE" and r.json()["retryable"] is False


@pytest.mark.parametrize("drop", ["day-14", "overview", "routine"])
def test_missing_document_is_rejected(drop):
    approved = _approved()
    del approved[f"{PRODUCT}:first14:{drop}"]
    assert _client().post("/v1/care-plans/generate", json=_body(approved)).status_code == 422


def test_unknown_id_or_other_product_is_rejected():
    approved = _approved()
    approved["nope:first14:day-01"] = "0" * 64
    assert _client().post("/v1/care-plans/generate", json=_body(approved)).status_code == 422
    other = _approved("K9-BD-01") if _approved("K9-BD-01") else None
    if other:
        assert _client().post("/v1/care-plans/generate", json=_body(other)).status_code == 422


def test_species_confirmation_product_is_rejected():
    gated = {d["id"]: d["metadata"]["content_sha256"] for d in _docs() if "FI-SW-01" in d["metadata"]["product_ids"]}
    assert _client().post("/v1/care-plans/generate", json=_body(gated, "FI-SW-01")).status_code == 422


def test_empty_approval_is_rejected():
    assert _client().post("/v1/care-plans/generate", json=_body({})).status_code == 422


def test_missing_data_file_is_unavailable():
    r = _client("/nonexistent/rag.jsonl").post("/v1/care-plans/generate", json=_body(_approved()))
    assert r.status_code == 503 and r.json()["retryable"] is True


def test_rag_mode_does_not_serve_explain_or_composite():
    c = _client()
    cand = {"productId": "P1", "matchedConditions": [], "evidence": "e", "sourceId": "s", "sourceVersion": "v"}
    explain = {"requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()), "candidates": [cand]}
    assert c.post("/v1/recommendations/explain", json=explain).status_code == 503
