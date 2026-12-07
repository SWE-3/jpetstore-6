# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
"""FR-05 care plan assembled only from approved first14 documents (no generation, no invented text).

The Java server sends {documentId: content SHA-256}. Every id must exist in the JSONL, belong to the selected
product, be an `available` plan document, and match the SHA-256 of its content. Anything else is rejected with
INSUFFICIENT_EVIDENCE so the Java side keeps its DB result and offers a retry.
"""
import hashlib
import json
from functools import lru_cache
from pathlib import Path
from typing import Dict, List, Optional

from .errors import ApiError
from .schemas import CarePlanRequest, Day, Plan

DATASET_ID = "jpetstore-first14-care-v1"
PREPARATION_TOPICS = ("overview", "setup", "routine")
CHECK_TOPICS = ("preventive", "urgent")
UNUSED_TOPICS = ("follow_up",)  # no counterpart in the response schema
REQUIRED_TOPICS = set(PREPARATION_TOPICS + CHECK_TOPICS + UNUSED_TOPICS)


@lru_cache(maxsize=4)
def _load(path: str, mtime_ns: int) -> Dict[str, dict]:
    docs: Dict[str, dict] = {}
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.strip():
                doc = json.loads(line)
                docs[doc["id"]] = doc
    return docs


def load_documents(path: Optional[Path]) -> Dict[str, dict]:
    try:
        return _load(str(path), Path(path).stat().st_mtime_ns)
    except (OSError, ValueError, KeyError, TypeError):
        raise ApiError("UPSTREAM_UNAVAILABLE")


def _sha256(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def _approved(doc: Optional[dict], version: str, product_id: str) -> bool:
    if not doc:
        return False
    meta = doc.get("metadata") or {}
    content = doc.get("content")
    return (isinstance(content, str) and bool(content.strip())
            and meta.get("dataset_id") == DATASET_ID
            and meta.get("care_flow_status") == "available"
            and meta.get("requires_confirmed_species") is False
            and product_id in (meta.get("product_ids") or [])
            and _sha256(content) == version == meta.get("content_sha256"))


def _day_action(doc: dict) -> str:
    action = (doc.get("metadata") or {}).get("daily_action")
    return action if isinstance(action, str) and action.strip() and action in doc["content"] else doc["content"]


def build_plan(path: Optional[Path], req: CarePlanRequest) -> Plan:
    docs = load_documents(path)
    topics: Dict[str, dict] = {}
    days: Dict[int, dict] = {}
    for doc_id, version in req.approved_source_versions.items():
        doc = docs.get(doc_id)
        if not _approved(doc, version, req.product_id):
            raise ApiError("INSUFFICIENT_EVIDENCE", req.request_id)
        meta = doc["metadata"]
        topic, day = meta.get("topic"), meta.get("day")
        if topic == "day":
            if not isinstance(day, int) or day in days:
                raise ApiError("INSUFFICIENT_EVIDENCE", req.request_id)
            days[day] = doc
        elif topic in REQUIRED_TOPICS and day is None and topic not in topics:
            topics[topic] = doc
        else:
            raise ApiError("INSUFFICIENT_EVIDENCE", req.request_id)
    if set(topics) != REQUIRED_TOPICS or sorted(days) != list(range(1, 15)):
        raise ApiError("INSUFFICIENT_EVIDENCE", req.request_id)

    used: List[dict] = [topics[t] for t in PREPARATION_TOPICS + CHECK_TOPICS] + [days[n] for n in range(1, 15)]
    return Plan(
        preparation=[topics[t]["content"] for t in PREPARATION_TOPICS],
        days=[Day(number=n, actions=[_day_action(days[n])]) for n in range(1, 15)],
        professional_checks=[topics[t]["content"] for t in CHECK_TOPICS],
        source_versions={d["id"]: req.approved_source_versions[d["id"]] for d in used},
    )
