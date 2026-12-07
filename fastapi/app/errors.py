# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""Spec section 2.1 error body and exception type."""
from typing import Optional
from uuid import UUID

# errorCode -> (HTTP status, retryable)
ERRORS = {
    "INVALID_REQUEST": (400, False),
    "UNAUTHORIZED": (401, False),
    "PAYLOAD_TOO_LARGE": (413, False),
    "INSUFFICIENT_EVIDENCE": (422, False),
    "RATE_LIMITED": (429, True),
    "UPSTREAM_ERROR": (502, False),
    "UPSTREAM_UNAVAILABLE": (503, True),
    "UPSTREAM_TIMEOUT": (504, True),
}


class ApiError(Exception):
    def __init__(self, code: str, request_id: Optional[UUID] = None):
        super().__init__(code)
        self.code = code
        self.request_id = request_id

    @property
    def status(self) -> int:
        return ERRORS[self.code][0]

    @property
    def retryable(self) -> bool:
        return ERRORS[self.code][1]
