# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""AI backends: `disabled`, `stub`, `rag` (care plan assembled from approved documents) and `llm` (OpenAI explanations, composites and
care plans generated from approved documents).

The stub never invents facts. It only echoes what the Java server sent, and every text is
prefixed with STUB_PREFIX so it cannot be mistaken for a real recommendation or care plan.
It does not fabricate composite images: the composite endpoint reports the service as unavailable
so the Java side records a failed attempt and the flow continues without a photo.
"""
from . import care_plan_llm, care_plan_rag, composite_openai, llm_explain
from .config import Settings
from .errors import ApiError
from .schemas import (CarePlanRequest, CarePlanResponse, CompositeRequest, CompositeResponse, Day, Explanation,
                      ExplainRequest, ExplainResponse, Plan)

STUB_PREFIX = "[임시 응답]"


def explain(settings: Settings, req: ExplainRequest) -> ExplainResponse:
    if settings.mode == "llm":
        return llm_explain.explain(settings, req)
    if settings.mode != "stub":
        raise ApiError("UPSTREAM_UNAVAILABLE", req.request_id)
    items = [
        Explanation(
            product_id=c.product_id,
            reason=f"{STUB_PREFIX} AI 설명 미연결. DB 근거: {c.evidence}",
            cautions=[],
            source_versions={c.source_id: c.source_version},
        )
        for c in req.candidates
    ]
    return ExplainResponse(request_id=req.request_id, flow_revision=req.flow_revision, explanations=items)


def composite(settings: Settings, req: CompositeRequest) -> CompositeResponse:
    if settings.mode == "llm":
        return composite_openai.composite(settings, req)
    # no image model in other modes: never return the original photo as if it were a composite
    raise ApiError("UPSTREAM_UNAVAILABLE", req.request_id)


def care_plan(settings: Settings, req: CarePlanRequest) -> CarePlanResponse:
    if settings.mode in ("rag", "llm"):
        plan = (care_plan_llm.build_plan(settings, req) if settings.mode == "llm"
                else care_plan_rag.build_plan(settings.rag_data_path, req))
        return CarePlanResponse(request_id=req.request_id, flow_revision=req.flow_revision,
                                product_id=req.product_id, plan=plan)
    if settings.mode != "stub":
        raise ApiError("UPSTREAM_UNAVAILABLE", req.request_id)
    note = f"{STUB_PREFIX} 승인된 양육 계획 미연결."
    plan = Plan(
        preparation=[note],
        days=[Day(number=n, actions=[note]) for n in range(1, 15)],
        professional_checks=[],
        source_versions=dict(req.approved_source_versions),
    )
    return CarePlanResponse(request_id=req.request_id, flow_revision=req.flow_revision, product_id=req.product_id,
                            plan=plan)
