# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
import base64
import uuid

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.services import STUB_PREFIX


def client(mode="stub", **limits):
    return TestClient(create_app(Settings(mode=mode, max_candidates=limits.get("c"), max_text_chars=limits.get("t"),
                                          max_image_bytes=limits.get("i"))))


def explain_body(n=1):
    return {"requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()), "careMinutes": 120, "widthCm": 90.0,
            "depthCm": 60.0, "canWalk": True, "hasPets": False, "unknownField": 1,
            "candidates": [{"productId": f"P{i}", "matchedConditions": ["돌봄 시간 충족"], "evidence": f"근거{i}",
                            "sourceId": f"s{i}", "sourceVersion": "v1"} for i in range(n)]}


def composite_body(data=b"\x89PNG-test", ctype="image/png"):
    return {"jobId": str(uuid.uuid4()), "requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()),
            "productId": "P1", "photoId": str(uuid.uuid4()),
            "image": {"contentType": ctype, "dataBase64": base64.b64encode(data).decode()}}


def plan_body():
    return {"requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()), "productId": "P1", "careMinutes": 60,
            "approvedSourceVersions": {"k1": "v1"}}


def test_health():
    r = client().get("/health")
    assert r.status_code == 200 and r.json() == {"status": "ok", "version": "0.1.0"}


def test_explain_echoes_ids_and_marks_stub():
    body = explain_body(2)
    r = client().post("/v1/recommendations/explain", json=body)
    assert r.status_code == 200
    data = r.json()
    assert data["requestId"] == body["requestId"] and data["flowRevision"] == body["flowRevision"]
    assert [e["productId"] for e in data["explanations"]] == ["P0", "P1"]
    for e, c in zip(data["explanations"], body["candidates"]):
        assert e["reason"].startswith(STUB_PREFIX)
        assert e["sourceVersions"] == {c["sourceId"]: c["sourceVersion"]}
        assert set(e) == {"productId", "reason", "cautions", "sourceVersions"}


def test_explain_rejects_empty_candidates_with_request_id():
    body = explain_body(1)
    body["candidates"] = []
    r = client().post("/v1/recommendations/explain", json=body)
    assert r.status_code == 400
    assert r.json() == {"requestId": body["requestId"], "errorCode": "INVALID_REQUEST", "retryable": False}


def test_explain_candidate_limit_and_text_limit():
    assert client(c=1).post("/v1/recommendations/explain", json=explain_body(2)).status_code == 400
    assert client(t=2).post("/v1/recommendations/explain", json=explain_body(1)).status_code == 400


def test_disabled_mode_is_unavailable_and_retryable():
    for path, body in (("/v1/recommendations/explain", explain_body()), ("/v1/care-plans/generate", plan_body()),
                       ("/v1/composites", composite_body())):
        r = client("disabled").post(path, json=body)
        assert r.status_code == 503
        assert r.json()["errorCode"] == "UPSTREAM_UNAVAILABLE" and r.json()["retryable"] is True


def test_care_plan_stub_has_fourteen_ordered_days():
    body = plan_body()
    r = client().post("/v1/care-plans/generate", json=body)
    assert r.status_code == 200
    plan = r.json()["plan"]
    assert [d["number"] for d in plan["days"]] == list(range(1, 15))
    assert plan["sourceVersions"] == body["approvedSourceVersions"]
    assert plan["preparation"][0].startswith(STUB_PREFIX) and plan["professionalChecks"] == []
    assert r.json()["productId"] == "P1"


def test_composite_never_fabricates_an_image():
    r = client("stub").post("/v1/composites", json=composite_body())
    assert r.status_code == 503 and "image" not in r.json()


def test_composite_input_validation():
    assert client().post("/v1/composites", json=composite_body(ctype="image/gif")).status_code == 400
    bad = composite_body()
    bad["image"]["dataBase64"] = "***not-base64***"
    assert client().post("/v1/composites", json=bad).status_code == 400
    assert client(i=3).post("/v1/composites", json=composite_body(b"123456")).status_code == 413


def test_invalid_uuid_returns_error_body_without_request_id():
    body = plan_body()
    body["flowRevision"] = "nope"
    r = client().post("/v1/care-plans/generate", json=body)
    assert r.status_code == 400
    assert r.json()["errorCode"] == "INVALID_REQUEST" and r.json()["requestId"] == body["requestId"]


def test_plan_schema_rejects_missing_day():
    from pydantic import ValidationError
    from app.schemas import Day, Plan
    days = [Day(number=n, actions=["a"]) for n in range(1, 14)]
    with pytest.raises(ValidationError):
        Plan(preparation=["p"], days=days, professional_checks=[], source_versions={})
