# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
import base64
import uuid

import pytest
from fastapi.testclient import TestClient

from app import composite_openai
from app.config import DEFAULT_ANIMAL_PROFILES, Settings
from app.errors import ApiError
from app.main import create_app

PNG_BYTES = b"\x89PNG\r\n\x1a\n" + b"result"
JPEG_BYTES = b"\xff\xd8\xff" + b"result"


def settings(**kw):
    base = dict(mode="llm", max_candidates=None, max_text_chars=None, max_image_bytes=None, openai_api_key="k",
                openai_model="m", openai_image_model="img", animal_profiles_path=DEFAULT_ANIMAL_PROFILES)
    base.update(kw)
    return Settings(**base)


def body(product="FI-FW-01"):
    return {"jobId": str(uuid.uuid4()), "requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()),
            "productId": product, "photoId": str(uuid.uuid4()),
            "image": {"contentType": "image/jpeg", "dataBase64": base64.b64encode(b"\xff\xd8\xffphoto").decode()}}


def post(monkeypatch, reply, st=None, b=None):
    seen = {}

    def fake(settings_, raw, content_type, prompt):
        seen.update(raw=raw, content_type=content_type, prompt=prompt)
        if isinstance(reply, Exception):
            raise reply
        return reply

    monkeypatch.setattr(composite_openai, "_edit", fake)
    b = b or body()
    return TestClient(create_app(st or settings())).post("/v1/composites", json=b), b, seen


def test_success_echoes_all_five_identifiers_and_detects_png(monkeypatch):
    r, b, seen = post(monkeypatch, PNG_BYTES)
    assert r.status_code == 200
    data = r.json()
    for key in ("jobId", "requestId", "flowRevision", "productId", "photoId"):
        assert data[key] == b[key]
    assert data["image"] == {"contentType": "image/png", "dataBase64": base64.b64encode(PNG_BYTES).decode()}
    assert seen["raw"] == b"\xff\xd8\xffphoto" and seen["content_type"] == "image/jpeg"


def test_jpeg_result_is_detected(monkeypatch):
    r, _, _ = post(monkeypatch, JPEG_BYTES)
    assert r.json()["image"]["contentType"] == "image/jpeg"


def test_prompt_uses_animal_name_and_facility_without_identifiers(monkeypatch):
    _, b, seen = post(monkeypatch, PNG_BYTES, b=body("FI-FW-01"))
    assert "aquarium" in seen["prompt"] and "virtual preview" in seen["prompt"]
    assert not any(b[k] in seen["prompt"] for k in ("jobId", "requestId", "flowRevision", "photoId"))
    _, _, dog = post(monkeypatch, PNG_BYTES, b=body("K9-BD-01"))
    assert "aquarium" not in dog["prompt"] and "terrarium" not in dog["prompt"] and "cage" not in dog["prompt"]
    _, _, reptile = post(monkeypatch, PNG_BYTES, b=body("RP-BD-01"))
    assert "terrarium" in reptile["prompt"]


@pytest.mark.parametrize("bad", [b"", b"GIF89a-not-allowed", b"plain text"])
def test_unusable_result_is_bad_gateway(monkeypatch, bad):
    r, b, _ = post(monkeypatch, bad)
    assert r.status_code == 502 and r.json()["requestId"] == b["requestId"]


def test_unknown_product_is_insufficient_evidence(monkeypatch):
    r, _, seen = post(monkeypatch, PNG_BYTES, b=body("NOPE-99"))
    assert r.status_code == 422 and r.json()["errorCode"] == "INSUFFICIENT_EVIDENCE" and not seen


@pytest.mark.parametrize("code,status", [("UPSTREAM_TIMEOUT", 504), ("RATE_LIMITED", 429), ("UPSTREAM_ERROR", 502)])
def test_provider_errors_carry_request_id(monkeypatch, code, status):
    r, b, _ = post(monkeypatch, ApiError(code))
    assert r.status_code == status and r.json()["requestId"] == b["requestId"] and r.json()["errorCode"] == code


def test_missing_key_or_image_model_is_unavailable(monkeypatch):
    for st in (settings(openai_api_key=None), settings(openai_image_model=None)):
        r, _, seen = post(monkeypatch, PNG_BYTES, st)
        assert r.status_code == 503 and not seen


def test_other_modes_never_fabricate_an_image(monkeypatch):
    for mode in ("stub", "rag", "disabled"):
        r, _, seen = post(monkeypatch, PNG_BYTES, settings(mode=mode))
        assert r.status_code == 503 and "image" not in r.json() and not seen
