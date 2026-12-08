# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""파일 개요: 양육 계획 LLM 생성의 검증 규칙 테스트(OpenAI 호출 대체)."""
import json
from pathlib import Path

from fastapi.testclient import TestClient

from app import care_plan_llm
from app.config import DEFAULT_RAG_DATA, Settings
from app.main import create_app
from tests.test_care_plan_rag import _approved, _body


def test_근거에_없는_숫자는_버리고_응급_원문은_유지(monkeypatch):
    generated = {
        "preparation": {"shopping": ["이동장을 준비하세요."], "home": ["온도를 99도로 맞추세요."]},
        "days": [{"number": 1, "actions": ["조용한 자리를 확인하세요.", "먹이를 77그램 주세요."]}],
    }
    monkeypatch.setattr(care_plan_llm, "_complete", lambda settings, content: json.dumps(generated))
    settings = Settings(mode="llm", max_candidates=None, max_text_chars=None, max_image_bytes=None,
                        rag_data_path=Path(DEFAULT_RAG_DATA), openai_api_key="test", openai_model="test")
    approved = _approved()
    r = TestClient(create_app(settings)).post("/v1/care-plans/generate", json=_body(approved))

    assert r.status_code == 200, r.text
    plan = r.json()["plan"]
    assert plan["preparation"] == ["살 것|이동장을 준비하세요."]
    assert plan["days"][0]["actions"] == ["조용한 자리를 확인하세요."]
    assert plan["days"][1]["actions"], "생성되지 않은 날은 원문 대체"
    assert any(c.startswith("바로 병원에 연락|") for c in plan["professionalChecks"])
    assert any(c.startswith("2주 이후|") for c in plan["professionalChecks"])
    assert plan["sourceVersions"] == approved
