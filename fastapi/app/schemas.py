# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""Request/response models for docs/AI_API_SPECIFICATION.md (v1.0).

Requests ignore unknown fields. Responses forbid them because the Java side rejects them.
"""
from typing import Dict, List, Optional
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, model_validator
from pydantic.alias_generators import to_camel


class _Request(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, extra="ignore")


class _Response(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, extra="forbid")


class Health(_Response):
    status: str
    version: str


class ErrorBody(_Response):
    request_id: Optional[UUID] = None
    error_code: str
    retryable: bool


# ---- 3. recommendation explanation -------------------------------------------------

class ApprovedCandidate(_Request):
    product_id: str = Field(min_length=1)
    matched_conditions: List[str]
    evidence: str
    source_id: str = Field(min_length=1)
    source_version: str = Field(min_length=1)


class ExplainRequest(_Request):
    request_id: UUID
    flow_revision: UUID
    care_minutes: Optional[int] = None
    width_cm: Optional[float] = None
    depth_cm: Optional[float] = None
    can_walk: Optional[bool] = None
    has_pets: Optional[bool] = None
    additional_conditions: Optional[str] = Field(default=None, max_length=1000)
    candidates: List[ApprovedCandidate] = Field(min_length=1)


class Explanation(_Response):
    product_id: str
    reason: str = Field(min_length=1)
    cautions: List[str]
    source_versions: Dict[str, str]


class ExplainResponse(_Response):
    request_id: UUID
    flow_revision: UUID
    explanations: List[Explanation]


# ---- 4. photo composite -----------------------------------------------------------

class ImagePayload(_Request):
    content_type: str
    data_base64: str = Field(min_length=1)


class ResponseImage(_Response):
    content_type: str
    data_base64: str = Field(min_length=1)


class CompositeRequest(_Request):
    job_id: UUID
    request_id: UUID
    flow_revision: UUID
    product_id: str = Field(min_length=1)
    photo_id: UUID
    image: ImagePayload


class CompositeResponse(_Response):
    job_id: UUID
    request_id: UUID
    flow_revision: UUID
    product_id: str
    photo_id: UUID
    image: ResponseImage


# ---- 5. care plan ------------------------------------------------------------------

class CarePlanRequest(_Request):
    request_id: UUID
    flow_revision: UUID
    product_id: str = Field(min_length=1)
    care_minutes: Optional[int] = None
    width_cm: Optional[float] = None
    depth_cm: Optional[float] = None
    can_walk: Optional[bool] = None
    has_pets: Optional[bool] = None
    has_allergy: Optional[bool] = None
    has_young_child: Optional[bool] = None
    needs_quiet: Optional[bool] = None
    additional_conditions: Optional[str] = Field(default=None, max_length=1000)
    approved_source_versions: Dict[str, str]


class Day(_Response):
    number: int
    actions: List[str] = Field(min_length=1)


class Plan(_Response):
    preparation: List[str] = Field(min_length=1)
    days: List[Day]
    professional_checks: List[str]
    source_versions: Dict[str, str]

    @model_validator(mode="after")
    def _days_are_one_to_fourteen(self) -> "Plan":
        if [d.number for d in self.days] != list(range(1, 15)):
            raise ValueError("days must be numbered 1..14 in order without gaps or duplicates")
        return self


class CarePlanResponse(_Response):
    request_id: UUID
    flow_revision: UUID
    product_id: str
    plan: Plan
