# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""Shared OpenAI client construction and provider-error mapping (no provider text is ever surfaced)."""
from contextlib import contextmanager
from typing import Optional

from .config import Settings
from .errors import ApiError


def client(settings: Settings, timeout_seconds: Optional[int]):
    import openai

    return openai.OpenAI(api_key=settings.openai_api_key, timeout=timeout_seconds, max_retries=0)


@contextmanager
def provider_errors():
    import openai

    try:
        yield
    except openai.APITimeoutError:
        raise ApiError("UPSTREAM_TIMEOUT")
    except openai.RateLimitError:
        raise ApiError("RATE_LIMITED")
    except openai.OpenAIError:
        raise ApiError("UPSTREAM_ERROR")
