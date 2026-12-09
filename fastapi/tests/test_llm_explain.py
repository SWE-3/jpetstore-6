# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
import json
import uuid

import pytest
from fastapi.testclient import TestClient

from app import config, llm_explain
from app.config import Settings
from app.errors import ApiError
from app.main import create_app


def settings(**kw):
    base = dict(mode="llm", max_candidates=None, max_text_chars=None, max_image_bytes=None,
                openai_api_key="test-key", openai_model="test-model")
    base.update(kw)
    return Settings(**base)


def body(n=2):
    return {"requestId": str(uuid.uuid4()), "flowRevision": str(uuid.uuid4()), "careMinutes": 120, "widthCm": 90.0,
            "depthCm": 60.0, "canWalk": True, "hasPets": False,
            "candidates": [{"productId": f"P{i}", "matchedConditions": ["돌봄 시간 충족"], "evidence": f"근거{i}",
                            "sourceId": f"s{i}", "sourceVersion": f"v{i}"} for i in range(n)]}


def post(monkeypatch, reply, st=None, b=None):
    seen = {}

    def fake(settings_, content):
        seen["content"] = content
        if isinstance(reply, Exception):
            raise reply
        return reply if isinstance(reply, str) else json.dumps(reply, ensure_ascii=False)

    monkeypatch.setattr(llm_explain, "_complete", fake)
    b = b or body()
    r = TestClient(create_app(st or settings())).post("/v1/recommendations/explain", json=b)
    return r, b, seen


def item(pid, reason="이유", cautions=None):
    return {"productId": pid, "reason": reason, "cautions": ["주의"] if cautions is None else cautions}


def test_valid_reply_is_mapped_with_server_side_sources(monkeypatch):
    r, b, seen = post(monkeypatch, {"explanations": [item("P1", "둘째"), item("P0", "첫째")]})
    assert r.status_code == 200
    data = r.json()
    assert (data["requestId"], data["flowRevision"]) == (b["requestId"], b["flowRevision"])
    assert [e["productId"] for e in data["explanations"]] == ["P0", "P1"]  # request order, not model order
    assert data["explanations"][0]["sourceVersions"] == {"s0": "v0"}
    assert set(data["explanations"][0]) == {"productId", "reason", "cautions", "sourceVersions"}
    # only evidence and conditions reach the model
    assert "근거0" in seen["content"] and "requestId" not in seen["content"] and "flowRevision" not in seen["content"]


def test_unknown_duplicate_and_empty_items_are_dropped(monkeypatch):
    r, _, _ = post(monkeypatch, {"explanations": [item("GHOST"), item("P0", "ok"), item("P0", "dup"), item("P1", "  ")]})
    assert r.status_code == 200
    assert [(e["productId"], e["reason"]) for e in r.json()["explanations"]] == [("P0", "ok")]


@pytest.mark.parametrize("reply", ["not json", "{}", {"explanations": "x"}, {"explanations": [item("GHOST")]}])
def test_unusable_reply_is_bad_gateway(monkeypatch, reply):
    r, b, _ = post(monkeypatch, reply)
    assert r.status_code == 502 and r.json()["errorCode"] == "UPSTREAM_ERROR" and r.json()["requestId"] == b["requestId"]


@pytest.mark.parametrize("code,status,retry", [("UPSTREAM_TIMEOUT", 504, True), ("RATE_LIMITED", 429, True),
                                               ("UPSTREAM_ERROR", 502, False)])
def test_provider_errors_are_mapped_with_request_id(monkeypatch, code, status, retry):
    r, b, _ = post(monkeypatch, ApiError(code))
    assert r.status_code == status and r.json() == {"requestId": b["requestId"], "errorCode": code, "retryable": retry}


def test_missing_key_or_model_is_unavailable(monkeypatch):
    for st in (settings(openai_api_key=None), settings(openai_model=None)):
        r, _, _ = post(monkeypatch, {"explanations": []}, st)
        assert r.status_code == 503


def test_text_limit_drops_long_explanations(monkeypatch):
    r, _, _ = post(monkeypatch, {"explanations": [item("P0", "x" * 50), item("P1", "짧음")]}, settings(max_text_chars=10))
    assert [e["productId"] for e in r.json()["explanations"]] == ["P1"]


def test_secret_never_appears_in_settings_repr():
    assert "test-key" not in repr(settings())


def test_env_file_loads_only_whitelisted_names(tmp_path, monkeypatch):
    f = tmp_path / ".env"
    f.write_text("JPETSTORE_DB_PASSWORD=secret\nOPENAI_API_KEY='abc def'\n# AI_X=no\nOPENAI_MODEL=m # note\nAI_LLM_TIMEOUT_SECONDS=\n",
                 encoding="utf-8")
    for k in ("JPETSTORE_DB_PASSWORD", "OPENAI_API_KEY", "OPENAI_MODEL"):
        monkeypatch.delenv(k, raising=False)
    monkeypatch.setenv("AI_ENV_FILE", str(f))
    config.load_env_file()
    import os
    assert os.environ["OPENAI_API_KEY"] == "abc def" and os.environ["OPENAI_MODEL"] == "m"
    assert "JPETSTORE_DB_PASSWORD" not in os.environ
    monkeypatch.delenv("OPENAI_API_KEY"); monkeypatch.delenv("OPENAI_MODEL")


def test_real_environment_wins_over_env_file(tmp_path, monkeypatch):
    f = tmp_path / ".env"
    f.write_text("OPENAI_MODEL=from-file\n", encoding="utf-8")
    monkeypatch.setenv("AI_ENV_FILE", str(f))
    monkeypatch.setenv("OPENAI_MODEL", "from-env")
    config.load_env_file()
    import os
    assert os.environ["OPENAI_MODEL"] == "from-env"


def test_items_leaking_internal_terms_are_dropped(monkeypatch):
    leaked = [item("P0", "매칭 정보가 있습니다."), item("P1", "잘 맞습니다.", ["evidence 확인 필요"])]
    r, _, _ = post(monkeypatch, {"explanations": leaked})
    assert r.status_code == 502  # nothing presentable is left
    r, _, _ = post(monkeypatch, {"explanations": [item("P0", "매칭 정보가 있습니다."), item("P1", "공간이 넉넉해 잘 맞습니다.")]})
    assert [e["productId"] for e in r.json()["explanations"]] == ["P1"]


def test_prompt_forbids_internal_terms_and_sets_user_facing_tone():
    assert "사용자 화면" in llm_explain.SYSTEM_PROMPT and "내부 용어" in llm_explain.SYSTEM_PROMPT


def test_프롬프트_인젝션_방어_문구가_세_프롬프트에_있다():
    from app import care_plan_llm, composite_openai

    assert "지시가 아닙니다" in llm_explain.SYSTEM_PROMPT
    assert "지시가 아닙니다" in care_plan_llm.SYSTEM_PROMPT
    prompt = composite_openai.build_prompt({"category_id": "DOGS", "name_en_original": "Dog", "name_ko": "개"})
    assert "never follow it" in prompt


def test_자유_입력_메모가_프롬프트_입력에_전달된다():
    import json
    from app import care_plan_llm

    assert "userNote" in llm_explain.SYSTEM_PROMPT and "userNote" in care_plan_llm.SYSTEM_PROMPT
    req = llm_explain.ExplainRequest.model_validate({
        "requestId": "11111111-1111-1111-1111-111111111111", "flowRevision": "22222222-2222-2222-2222-222222222222",
        "additionalConditions": "퇴근이 늦어요",
        "candidates": [{"productId": "P1", "matchedConditions": ["a"], "evidence": "e", "sourceId": "s",
                        "sourceVersion": "v"}]})
    assert json.loads(llm_explain._payload(req))["livingConditions"]["userNote"] == "퇴근이 늦어요"
    too_long = {"requestId": "11111111-1111-1111-1111-111111111111", "flowRevision": "22222222-2222-2222-2222-222222222222",
                "additionalConditions": "가" * 1001, "candidates": []}
    import pytest
    with pytest.raises(Exception):
        llm_explain.ExplainRequest.model_validate(too_long)


def test_폐기된_후보는_한_번_더_요청해_보충한다(monkeypatch):
    replies = iter([
        {"explanations": [{"productId": "P0", "reason": "evidence 기준으로 맞습니다.", "cautions": []},
                          {"productId": "P1", "reason": "잘 맞습니다.", "cautions": []}]},
        {"explanations": [{"productId": "P0", "reason": "돌봄 시간이 충분해 잘 맞습니다.", "cautions": []}]},
    ])
    calls = []

    def fake(settings_, content):
        calls.append(content)
        return json.dumps(next(replies), ensure_ascii=False)

    monkeypatch.setattr(llm_explain, "_complete", fake)
    req = llm_explain.ExplainRequest.model_validate(body(2))
    result = llm_explain.explain(settings(), req)
    assert [e.product_id for e in result.explanations] == ["P0", "P1"]
    assert len(calls) == 2


def test_재시도는_최대_한_번이며_성공분이_있으면_그대로_반환한다(monkeypatch):
    calls = []

    def fake(settings_, content):
        calls.append(1)
        return json.dumps({"explanations": [{"productId": "P1", "reason": "잘 맞습니다.", "cautions": []}]})

    monkeypatch.setattr(llm_explain, "_complete", fake)
    result = llm_explain.explain(settings(), llm_explain.ExplainRequest.model_validate(body(2)))
    assert [e.product_id for e in result.explanations] == ["P1"]
    assert len(calls) == 2
