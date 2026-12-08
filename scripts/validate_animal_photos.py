#!/usr/bin/env python3
# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
"""Validate animal reference photos, catalog/recommendation coverage and attribution."""
import argparse
import hashlib
import json
import re
from pathlib import Path
from urllib.parse import urlparse

from validate_supply_photos import credits

ROOT = Path(__file__).resolve().parents[1]
CREDITS = ROOT / "src/main/webapp/images/animal-photo-credits.html"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write-credits", action="store_true")
    args = parser.parse_args()
    photos = json.loads((ROOT / "docs/animal-photo-sources.json").read_text(encoding="utf-8"))["photos"]
    animals = json.loads((ROOT / "rag-data/animal_profiles.json").read_text(encoding="utf-8"))
    ids = {a["product_id"] for a in animals}
    assert len(photos) == len(ids) == 26 and {p["product_id"] for p in photos} == ids
    java = (ROOT / "src/main/java/org/mybatis/jpetstore/service/RecommendationService.java").read_text(encoding="utf-8")
    mapping = re.search(r'REFERENCE_PHOTOS\s*=.*?Arrays.asList\((.*?)\)\)\);', java, re.S)
    assert mapping and set(re.findall(r'"([A-Z0-9-]+)"', mapping.group(1))) == ids
    names = (ROOT / "src/main/webapp/WEB-INF/jsp/catalog/IncludeBreedNames.jspf").read_text(encoding="utf-8")
    assert set(re.findall(r"'([A-Z0-9-]+)'\s*:", names)) == ids
    labels = dict(re.findall(r"'([A-Z0-9-]+)'\s*:\s*'([^']+)'", names))
    assert all(labels[a["product_id"]] == a["name_ko"] for a in animals), "화면과 RAG의 동물 이름 불일치"
    assert all(p["name_ko"] == next(a["name_ko"] for a in animals if a["product_id"] == p["product_id"]) for p in photos), "사진 출처의 동물 이름 불일치"
    presentation = (ROOT / "src/main/webapp/WEB-INF/jsp/catalog/IncludeBreedPresentation.jspf").read_text(encoding="utf-8")
    assert '/images/animals/${product.productId}.jpg' in presentation
    for p in photos:
        assert p["path"] == "/images/animals/" + p["product_id"] + ".jpg"
        data = (ROOT / "src/main/webapp" / p["path"].lstrip("/")).read_bytes()
        assert data.startswith(b"\xff\xd8") and data.endswith(b"\xff\xd9"), p["product_id"]
        assert len(data) == p["bytes"] and hashlib.sha256(data).hexdigest() == p["sha256"], p["product_id"]
        assert p["creator"].strip() and p["reference_note"].strip()
        assert p["license"].startswith("CC BY") or p["license"] in {"CC0", "Public domain"}
        assert urlparse(p["source_page"]).hostname == "commons.wikimedia.org"
        for url in [p["source_page"], p["download_url"], p["license_url"], *p["creator_links"]]:
            assert urlparse(url).scheme in {"https", "http"}
    text = credits(photos, subject="동물", id_field="product_id")
    if args.write_credits:
        CREDITS.write_text(text, encoding="utf-8")
    else:
        assert CREDITS.read_text(encoding="utf-8") == text, "Regenerate animal credits"
    print("PASS: 26 animal photos, catalog/recommendation coverage, JPEGs, hashes, authors and credits")


if __name__ == "__main__":
    main()
