#!/usr/bin/env python3
# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
"""Check data references, first14 coverage and draft boundaries; never access a DB."""
import argparse
import copy
import hashlib
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "rag-data"
SQL = ROOT / "src/main/resources/database"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read_json(name):
    return json.loads((DATA / name).read_text(encoding="utf-8"))


def read_lines(name):
    return [json.loads(line) for line in (DATA / name).read_text(encoding="utf-8").splitlines() if line.strip()]


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def sql_documents(name):
    text = (SQL / name).read_text(encoding="utf-8")
    # Matches the four string columns in these two seed files, including SQL-escaped quotes.
    pattern = r"\('((?:[^']|'')*)',\s*'((?:[^']|'')*)',\s*'((?:[^']|'')*)',\s*'((?:[^']|'')*)'::jsonb\)"
    result = []
    for fields in re.findall(pattern, text):
        id_, title, content, metadata = [s.replace("''", "'") for s in fields]
        result.append(dict(id=id_, title=title, content=content, metadata=json.loads(metadata)))
    return result


def validate_first14(rows, profiles):
    require(len(rows) == len({r["id"] for r in rows}) == 486, "first14 IDs/count")
    groups = {p: [] for p in profiles}
    for r in rows:
        m = r["metadata"]
        require(len(m["product_ids"]) == 1, "one selected animal per document")
        pid = m["product_ids"][0]
        require(pid in profiles, "unknown first14 product")
        require(m["category_ids"] == [profiles[pid]["category_id"]], "category mismatch")
        require(m["dataset_id"] == "jpetstore-first14-care-v1", "first14 dataset filter")
        require(m["verified_for_production"] is False and m["clinical_review_status"] == "pending", "unreviewed care approval")
        require(m["source_review_status"] == "pending", "claim-level source review is still pending")
        require(m["topic"] == "excluded" or isinstance(m.get("plan_applies_to"), str) and m.get("plan_applies_to", "excluded").strip(), "missing plan applicability")
        require(m["sources"] and all(s["url"].startswith("https://") for s in m["sources"]), "missing sources")
        if pid in {"FI-FW-01", "FI-FW-02", "FI-BT-01"}:
            require("해수에는" not in r["content"], "marine guidance leaked into freshwater care")
        if m["topic"] == "day":
            require(type(m["day"]) is int and 1 <= m["day"] <= 14, "day outside 1–14")
            require(m["daily_action"] and m["daily_action"] in r["content"], "missing daily action")
            require(m["daily_action"].startswith("매일 기본 관리: ") and " 오늘 추가 점검: " in m["daily_action"],
                    "daily care omitted from dated checklist")
            require("이상 징후가 있으면 해당 일차를 기다리지 않아요" in r["content"], "calendar delays care")
        else:
            require(m["day"] is None and m["daily_action"] is None, "non-day metadata")
        groups[pid].append(r)
    statuses = {}
    for pid, group in groups.items():
        state = {r["metadata"]["care_flow_status"] for r in group}
        require(len(state) == 1, "inconsistent care status")
        status = state.pop()
        require(status in {"available", "excluded", "needs_species_confirmation"}, "unknown care status")
        statuses[pid] = status
        topics = [r["metadata"]["topic"] for r in group]
        if status == "excluded":
            require(topics == ["excluded"], "excluded animal has a general care plan")
            continue
        days = [r["metadata"]["day"] for r in group if r["metadata"]["topic"] == "day"]
        require(sorted(days) == list(range(1, 15)), "missing/duplicate day for " + pid)
        require(len({r["metadata"]["daily_action"] for r in group if r["metadata"]["topic"] == "day"}) == 14, "repeated daily action")
        for topic in ["overview", "setup", "routine", "preventive", "urgent", "follow_up"]:
            require(topics.count(topic) == 1, "missing/duplicate supporting topic")
        if status == "needs_species_confirmation":
            require(topics.count("species_gate") == 1, "missing species gate")
            require(all(r["metadata"]["requires_confirmed_species"] for r in group), "species condition lost")
            require(all(not r["metadata"]["show_before_species_confirmation"] for r in group if r["metadata"]["topic"] != "species_gate"), "plan shown before species confirmation")
    return statuses


def validate_supplies(data, documents, statuses, sources):
    supplies = {s["supply_id"] for s in data["supplies"]}
    require(len(supplies) == len(data["supplies"]), "duplicate supply ID")
    require(data["verified_for_production"] is False, "unreviewed supplies approved")
    require(all(s.get("description_ko", "").strip() for s in data["supplies"]), "missing supply purpose description")
    keys = set()
    for row in data["animal_supplies"]:
        pid, sid = row["product_id"], row["supply_id"]
        require(pid in statuses and statuses[pid] != "excluded", "excluded/unknown animal has supplies")
        require(sid in supplies and (pid, sid) not in keys, "duplicate/unknown animal supply")
        keys.add((pid, sid))
        require(row["required"] is True and row["requirement_status"] == "pending_review", "non-essential or unreviewed supply approval")
        require(not ({"quantity", "default_quantity", "price", "listprice"} & row.keys()), "invented quantity/price")
        require(row["item_id"] is None and row["price_status"] == "unpriced" and row["unpriced_reason"], "missing price misrepresented as free")
        require(row["requires_confirmed_species"] == (statuses[pid] == "needs_species_confirmation"), "supply species gate mismatch")
        if row["source_doc_id"] is not None:
            doc = documents[row["source_doc_id"]]
            require(pid in doc["metadata"]["product_ids"] and row["evidence_text"] in doc["content"], "supply evidence mismatch")
        else:
            require(row.get("source_url") in sources, "missing external supply source")
    expected = {(pid, "water_bowl") for pid in ("RP-LG-01", "RP-CG-01", "RP-BD-01")}
    expected |= {(pid, "hygrometer") for pid in ("RP-LG-01", "RP-BD-01")}
    expected |= {(pid, "uvb") for pid in ("RP-LG-01", "RP-CG-01")}
    require(expected <= keys, "reptile essential function omitted")
    rows = {(r["product_id"], r["supply_id"]): r for r in data["animal_supplies"]}
    require(all(word in rows[("RP-CG-01", "food")]["specification_note"] for word in ("배합식", "먹이곤충")), "crested gecko diet truncated")
    require(all(word in rows[("RP-BD-01", "food")]["specification_note"] for word in ("채소", "먹이곤충")), "bearded dragon diet truncated")
    require({pid for pid, _ in keys} == {pid for pid, status in statuses.items() if status != "excluded"}, "supply animal coverage")


def checks():
    profiles = {p["product_id"]: p for p in read_json("animal_profiles.json")}
    base, first = read_lines("rag_documents.jsonl"), read_lines("jpetstore_first14_rag.jsonl")
    item_ids = {id_ for p in profiles.values() for id_ in p["item_ids"]}
    catalog_rows = [r for r in base if r["metadata"]["data_kind"] == "catalog_snapshot"]
    require(len(item_ids) == len(catalog_rows) == 48 and {r["metadata"]["item_id"] for r in catalog_rows} == item_ids, "base catalog item coverage")
    documents = {r["id"]: r for r in base + first}
    require(len(profiles) == 26 and len(documents) == len(base) + len(first) == 626, "document/product count or collision")
    for r in documents.values():
        require(hashlib.sha256(r["content"].encode()).hexdigest() == r["metadata"]["content_sha256"], "content hash mismatch: " + r["id"])
    require(sql_documents("postgresql_rag_seed.sql") == base, "base SQL/JSONL mismatch")
    require(sql_documents("jpetstore_first14_rag_seed.sql") == first, "first14 SQL/JSONL mismatch")
    statuses = validate_first14(first, profiles)
    registry = read_json("source_registry.json")["sources"]
    sources = {s["url"]: s for s in registry}
    require(len(sources) == len({s["source_id"] for s in registry}) == len(registry), "duplicate source")
    for source in registry:
        require(source["clinical_review_status"] == "pending", "unreviewed clinical source approval")
        expected = {r["id"] for r in first if any(s["url"] == source["url"] for s in r["metadata"]["sources"])}
        require(set(source["document_ids"]) == expected, "source document links")
    require(all(s["url"] in sources for r in first for s in r["metadata"]["sources"]), "unregistered source")
    supplies = read_json("essential_supplies.json")
    validate_supplies(supplies, documents, statuses, sources)
    drafts = read_json("care_eligibility_drafts.json")["profiles"]
    require(len(drafts) == 26 and {p["productid"] for p in drafts} == set(profiles), "eligibility coverage")
    for p in drafts:
        require(p["active"] is False and p["conditions_supported"] is False and p["approved_at"] is None, "draft recommendation activated")
        require(all(p[k] is None for k in ["minimum_care_minutes", "requires_walking", "requires_pet_free_home", "minimum_width_cm", "minimum_depth_cm", "source_id", "source_version", "evidence_summary"]), "invented eligibility condition")
        require(p["review_status"] == "pending" and all(id_ in documents for id_ in p["source_doc_ids"]), "eligibility review/source")
    cases = read_lines("rag_eval_questions.jsonl") + read_lines("first14_eval_questions.jsonl")
    require(len(cases) == len({q["id"] for q in cases}) == 100, "evaluation count/duplicate ID")
    for q in cases:
        require(q["relevance_mode"] in {"any", "all"} and q["expected_doc_ids"], "evaluation relevance")
        require(all(id_ in documents for id_ in q["expected_doc_ids"]), "unresolved evaluation document")
        if q.get("for_evaluation_only"):
            for id_ in q["expected_doc_ids"]:
                doc, filters = documents[id_], q["retrieval_filter"]
                require(filters["dataset_id"] == doc["metadata"]["dataset_id"], "evaluation dataset filter")
                if "product_ids_contains" in filters:
                    require(filters["product_ids_contains"] in doc["metadata"]["product_ids"], "evaluation animal filter")
                for key in ["topic", "day"]:
                    require(key not in filters or filters[key] == doc["metadata"][key], "evaluation topic/day filter")
    read_json("care_plan_input.schema.json")
    database = read_json("database_validation_report.json")
    require(database["status"] == "passed" and database["live_user_db_accessed"] is False, "isolated DB validation report")
    for filename, digest in database["sql_sha256"].items():
        require(sha(SQL / filename) == digest, "DB report predates SQL change: " + filename)
    return {
        "status": "static_checks_passed_runtime_and_clinical_review_pending",
        "checks": {"products": 26, "base_documents": len(base), "first14_documents": len(first),
                   "complete_14_day_plans": 24, "daily_actions": 336, "species_gates": 4,
                   "excluded_animals": 2, "supply_kinds": len(supplies["supplies"]),
                   "animal_supply_links": len(supplies["animal_supplies"]), "sources": len(registry),
                   "base_eval_questions": 40, "first14_eval_questions": 60,
                   "sql_json_parity": True, "content_hashes": True, "references_resolve": True},
        "database_execution": {"executed_by_this_static_validator": False,
                               "isolated_seed_test_passed": True,
                               "isolated_test_report": "database_validation_report.json"},
        "live_user_db_accessed": False, "embeddings_and_retrieval_tested": False,
        "clinical_accuracy_verified": False, "catalog_supply_items_registered": False,
        "reviewed_eligibility_profiles_available": False,
    }


def self_test():
    profiles = {p["product_id"]: p for p in read_json("animal_profiles.json")}
    original = read_lines("jpetstore_first14_rag.jsonl")
    def rejected(rows):
        try:
            validate_first14(rows, profiles)
        except ValueError:
            return
        raise ValueError("invalid first14 fixture was accepted")
    rows = copy.deepcopy(original); rows.pop(); rejected(rows)
    rows = copy.deepcopy(original)
    day = next(r for r in rows if r["metadata"]["topic"] == "day")
    day["metadata"]["day"] = 0; rejected(rows)
    rows = copy.deepcopy(original)
    next(r for r in rows if r["metadata"]["topic"] == "species_gate")["metadata"]["requires_confirmed_species"] = False
    rejected(rows)
    rows = copy.deepcopy(original)
    next(r for r in rows if r["metadata"]["topic"] == "day")["metadata"]["day"] = 2
    rejected(rows)
    rows = copy.deepcopy(original)
    rows[0]["metadata"]["source_review_status"] = "public_sources_checked"
    rejected(rows)
    rows = copy.deepcopy(original)
    next(r for r in rows if r["id"] == "FI-FW-02:first14:setup")["content"] += " 해수에는 해수용 염도를 적용해요."
    rejected(rows)
    rows = copy.deepcopy(original)
    day = next(r for r in rows if r["metadata"]["topic"] == "day")
    action = day["metadata"]["daily_action"].split(" 오늘 추가 점검: ")[1]
    day["content"] = day["content"].replace(day["metadata"]["daily_action"], action)
    day["metadata"]["daily_action"] = action
    rejected(rows)
    docs = {r["id"]: r for r in original}
    statuses = validate_first14(original, profiles)
    sources = {s["url"]: s for s in read_json("source_registry.json")["sources"]}
    for field, value in [("quantity", 1), ("required", False), ("price_status", "free"), ("product_id", "FI-SW-02")]:
        supplies = copy.deepcopy(read_json("essential_supplies.json"))
        supplies["animal_supplies"][0][field] = value
        try:
            validate_supplies(supplies, docs, statuses, sources)
        except ValueError:
            continue
        raise ValueError("invalid supply fixture was accepted: " + field)
    for animal, supply in [("RP-LG-01", "water_bowl"), ("RP-CG-01", "uvb")]:
        broken = copy.deepcopy(read_json("essential_supplies.json"))
        broken["animal_supplies"] = [r for r in broken["animal_supplies"] if (r["product_id"], r["supply_id"]) != (animal, supply)]
        try:
            validate_supplies(broken, docs, statuses, sources)
        except ValueError:
            continue
        raise ValueError("missing reptile essential accepted")
    for animal in ("RP-CG-01", "RP-BD-01"):
        broken = copy.deepcopy(read_json("essential_supplies.json"))
        next(r for r in broken["animal_supplies"] if r["product_id"] == animal and r["supply_id"] == "food")["specification_note"] = "먹이곤충"
        try:
            validate_supplies(broken, docs, statuses, sources)
        except ValueError:
            continue
        raise ValueError("truncated reptile diet accepted")
    broken = copy.deepcopy(read_json("essential_supplies.json")); broken["supplies"][0]["description_ko"] = ""
    try:
        validate_supplies(broken, docs, statuses, sources)
    except ValueError:
        pass
    else:
        raise ValueError("missing supply description accepted")
    print("PASS: 16 invalid fixtures rejected (day coverage, species gate, source review, freshwater isolation, daily care, supply boundaries)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--refresh", action="store_true", help="write static report and refresh file hashes after validation")
    parser.add_argument("--self-test", action="store_true", help="also check invalid data fixtures")
    args = parser.parse_args()
    report = checks()
    if args.self_test:
        self_test()
    if args.refresh:
        (DATA / "validation_report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        manifest = read_json("manifest.json")
        manifest["source_file"] = "src/main/resources/database/jpetstore-hsqldb-dataload.sql"
        manifest["source_sha256"] = sha(ROOT / manifest["source_file"])
        manifest["extensions"] = {
            "jpetstore-first14-care-v1": {"document_count": 486, "eval_question_count": 60},
            "jpetstore-essential-supplies-v1": {"supply_kinds": report["checks"]["supply_kinds"], "animal_links": report["checks"]["animal_supply_links"], "has_quantities": False},
        }
        paths = sorted(p for p in DATA.iterdir() if p.is_file() and p.name != "manifest.json")
        paths += [SQL / "postgresql_rag_seed.sql", SQL / "jpetstore_first14_rag_seed.sql", ROOT / "scripts/validate_rag_data.py", ROOT / "scripts/test_rag_database.py"]
        import os
        manifest["files"] = {os.path.relpath(p, DATA): sha(p) for p in paths}
        (DATA / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    manifest = read_json("manifest.json")
    for name, digest in manifest["files"].items():
        require(sha(DATA / name) == digest, "manifest hash mismatch: " + name + " (run --refresh after reviewing changes)")
    print("PASS:", json.dumps(report["checks"], ensure_ascii=False))


if __name__ == "__main__":
    main()
