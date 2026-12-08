# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""Runtime settings read from environment variables only."""
import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import Optional

MODES = ("disabled", "stub", "rag", "llm")
ENV_FILE_PREFIXES = ("OPENAI_", "AI_")
ENV_FILES = (Path(__file__).resolve().parents[1] / ".env", Path(__file__).resolve().parents[2] / ".env")
DEFAULT_ANIMAL_PROFILES = Path(__file__).resolve().parents[2] / "rag-data" / "animal_profiles.json"
DEFAULT_RAG_DATA = Path(__file__).resolve().parents[2] / "rag-data" / "jpetstore_first14_rag.jsonl"


def _optional_positive_int(name: str) -> Optional[int]:
    raw = os.environ.get(name, "").strip()
    if not raw:
        return None
    value = int(raw)
    if value <= 0:
        raise ValueError(f"{name} must be a positive integer")
    return value


def load_env_file() -> None:
    """Copy only OPENAI_* / AI_* entries of fastapi/.env, then the repository root .env, into the environment.

    Real environment variables always win, and the first file wins over the second. The root .env also holds
    database credentials; those are deliberately never read here. `AI_ENV_FILE` selects a single file instead.
    """
    override = os.environ.get("AI_ENV_FILE")
    for path in ((Path(override),) if override else ENV_FILES):
        try:
            lines = path.read_text(encoding="utf-8-sig").splitlines()
        except OSError:
            continue
        for line in lines:
            name, sep, raw = line.strip().partition("=")
            name = name.strip()
            if not sep or name.startswith("#") or not name.startswith(ENV_FILE_PREFIXES) or name in os.environ:
                continue
            value = raw.strip()
            if value[:1] in ("'", '"') and len(value) >= 2 and value.endswith(value[:1]):
                value = value[1:-1]
            else:
                value = value.split(" #", 1)[0].strip()
            if value:
                os.environ[name] = value


@dataclass(frozen=True)
class Settings:
    mode: str
    max_candidates: Optional[int]
    max_text_chars: Optional[int]
    max_image_bytes: Optional[int]
    rag_data_path: Optional[Path] = None
    openai_api_key: Optional[str] = field(default=None, repr=False)
    openai_model: Optional[str] = None
    llm_timeout_seconds: Optional[int] = None
    openai_image_model: Optional[str] = None
    openai_image_quality: Optional[str] = None
    image_timeout_seconds: Optional[int] = None
    animal_profiles_path: Optional[Path] = None


def load_settings() -> Settings:
    load_env_file()
    mode = os.environ.get("AI_SERVICE_MODE", "disabled").strip() or "disabled"
    if mode not in MODES:
        raise ValueError(f"AI_SERVICE_MODE must be one of {MODES}")
    return Settings(
        mode=mode,
        max_candidates=_optional_positive_int("AI_MAX_CANDIDATES"),
        max_text_chars=_optional_positive_int("AI_MAX_TEXT_CHARS"),
        max_image_bytes=_optional_positive_int("AI_MAX_IMAGE_BYTES"),
        rag_data_path=Path(os.environ.get("AI_RAG_DATA_PATH", "").strip() or DEFAULT_RAG_DATA),
        openai_api_key=os.environ.get("OPENAI_API_KEY", "").strip() or None,
        openai_model=os.environ.get("OPENAI_MODEL", "").strip() or None,
        llm_timeout_seconds=_optional_positive_int("AI_LLM_TIMEOUT_SECONDS"),
        openai_image_model=os.environ.get("OPENAI_IMAGE_MODEL", "").strip() or None,
        openai_image_quality=os.environ.get("OPENAI_IMAGE_QUALITY", "").strip() or None,
        image_timeout_seconds=_optional_positive_int("AI_IMAGE_TIMEOUT_SECONDS"),
        animal_profiles_path=Path(os.environ.get("AI_ANIMAL_PROFILES_PATH", "").strip() or DEFAULT_ANIMAL_PROFILES),
    )
