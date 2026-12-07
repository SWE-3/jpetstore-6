# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""FastAPI app implementing docs/AI_API_SPECIFICATION.md (v1.0). It never touches the database."""
import base64
import binascii
from typing import Optional
from uuid import UUID

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from . import services
from .config import Settings, load_settings
from .errors import ApiError
from .schemas import (CarePlanRequest, CarePlanResponse, CompositeRequest, CompositeResponse, ErrorBody, ExplainRequest,
                      ExplainResponse, Health)

VERSION = "0.1.0"
IMAGE_TYPES = ("image/jpeg", "image/png")


def _error(code: str, request_id: Optional[UUID]) -> JSONResponse:
    err = ApiError(code, request_id)
    body = ErrorBody(request_id=request_id, error_code=code, retryable=err.retryable)
    return JSONResponse(status_code=err.status, content=body.model_dump(by_alias=True, mode="json"))


def _request_id(body) -> Optional[UUID]:
    value = body.get("requestId") if isinstance(body, dict) else None
    try:
        return UUID(str(value)) if value else None
    except ValueError:
        return None


def _check_text_limit(settings: Settings, request_id: UUID, texts) -> None:
    limit = settings.max_text_chars
    if limit is not None and any(len(t) > limit for t in texts):
        raise ApiError("INVALID_REQUEST", request_id)


def create_app(settings: Optional[Settings] = None) -> FastAPI:
    settings = settings or load_settings()
    app = FastAPI(title="JPetAIdopt AI service", version=VERSION, docs_url=None, redoc_url=None)

    @app.exception_handler(ApiError)
    async def _api_error(_: Request, exc: ApiError):
        return _error(exc.code, exc.request_id)

    @app.exception_handler(RequestValidationError)
    async def _invalid(_: Request, exc: RequestValidationError):
        return _error("INVALID_REQUEST", _request_id(exc.body))

    @app.get("/health", response_model=Health, response_model_by_alias=True)
    def health():
        return Health(status="ok", version=VERSION)

    @app.post("/v1/recommendations/explain", response_model=ExplainResponse, response_model_by_alias=True)
    def explain(req: ExplainRequest):
        if settings.max_candidates is not None and len(req.candidates) > settings.max_candidates:
            raise ApiError("INVALID_REQUEST", req.request_id)
        _check_text_limit(settings, req.request_id, [c.evidence for c in req.candidates])
        return services.explain(settings, req)

    @app.post("/v1/composites", response_model=CompositeResponse, response_model_by_alias=True)
    def composite(req: CompositeRequest):
        if req.image.content_type not in IMAGE_TYPES:
            raise ApiError("INVALID_REQUEST", req.request_id)
        try:
            raw = base64.b64decode(req.image.data_base64, validate=True)
        except (binascii.Error, ValueError):
            raise ApiError("INVALID_REQUEST", req.request_id)
        if settings.max_image_bytes is not None and len(raw) > settings.max_image_bytes:
            raise ApiError("PAYLOAD_TOO_LARGE", req.request_id)
        return services.composite(settings, req)

    @app.post("/v1/care-plans/generate", response_model=CarePlanResponse, response_model_by_alias=True)
    def care_plan(req: CarePlanRequest):
        return services.care_plan(settings, req)

    return app


app = create_app()
