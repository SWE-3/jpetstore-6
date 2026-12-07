# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""Runtime settings read from environment variables only."""
import os
from dataclasses import dataclass
from pathlib import Path
from typing import Optional

MODES = ("disabled", "stub", "rag")
DEFAULT_RAG_DATA = Path(__file__).resolve().parents[2] / "rag-data" / "jpetstore_first14_rag.jsonl"


def _optional_positive_int(name: str) -> Optional[int]:
    raw = os.environ.get(name, "").strip()
    if not raw:
        return None
    value = int(raw)
    if value <= 0:
        raise ValueError(f"{name} must be a positive integer")
    return value


@dataclass(frozen=True)
class Settings:
    mode: str
    max_candidates: Optional[int]
    max_text_chars: Optional[int]
    max_image_bytes: Optional[int]
    rag_data_path: Optional[Path] = None


def load_settings() -> Settings:
    mode = os.environ.get("AI_SERVICE_MODE", "disabled").strip() or "disabled"
    if mode not in MODES:
        raise ValueError(f"AI_SERVICE_MODE must be one of {MODES}")
    return Settings(
        mode=mode,
        max_candidates=_optional_positive_int("AI_MAX_CANDIDATES"),
        max_text_chars=_optional_positive_int("AI_MAX_TEXT_CHARS"),
        max_image_bytes=_optional_positive_int("AI_MAX_IMAGE_BYTES"),
        rag_data_path=Path(os.environ.get("AI_RAG_DATA_PATH", "").strip() or DEFAULT_RAG_DATA),
    )
