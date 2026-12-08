#!/usr/bin/env python3
# Copyright 2010-2026 the original author or authors.
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy at https://www.apache.org/licenses/LICENSE-2.0
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
"""Check bundled reference photos and their credits, without network or database access."""
import argparse
import hashlib
import html
import json
import re
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
CREDITS = ROOT / "src/main/webapp/images/supply-photo-credits.html"


def credits(photos, subject="용품", id_field="supply_id"):
    introduction = ("사진은 용품 종류 또는 설치 환경의 예시입니다. 실제 판매 상품, 안전성, 동물별 규격·성능의 보증이 아닙니다. "
                    if subject == "용품" else "사진은 동물 종류를 소개하는 대표 예시입니다. 실제 판매 개체나 품종·종의 확정, 사육 적합성을 보증하지 않습니다. ")
    esc = html.escape
    sections = []
    for p in photos:
        author_links = " · ".join('<a href="' + esc(u, quote=True) + '">저작자 링크</a>' for u in p["creator_links"])
        sections.append(
            '<article id="' + esc(p[id_field], quote=True) + '"><h2>' + esc(p["name_ko"]) + '</h2>'
            '<img src="' + esc(p["path"].removeprefix("/images/"), quote=True) + '" alt="" width="240" loading="lazy">'
            '<p>' + esc(p["reference_note"]) + '</p><p>저작자: ' + esc(p["creator"]) + ' ' + author_links + '</p>'
            '<p><a href="' + esc(p["source_page"], quote=True) + '">' + esc(p["title"]) + '</a> · '
            '<a href="' + esc(p["license_url"], quote=True) + '">' + esc(p["license"]) + '</a></p>'
            '<p>' + esc(p["changes"]) + '</p></article>')
    return ('<!doctype html>\n<html lang="ko"><head><meta charset="utf-8">'
            '<meta name="viewport" content="width=device-width, initial-scale=1">'
            '<title>' + esc(subject) + ' 참고 사진 출처와 이용 조건</title></head><body>'
            '<h1>' + esc(subject) + ' 참고 사진 출처와 이용 조건</h1><p>' + introduction +
            '브랜드·저작자의 서비스 추천이나 제휴를 의미하지 않습니다.</p>'
            '<p>각 사진의 라이선스는 해당 사진에 적용되며 저장소의 Apache 라이선스로 대체되지 않습니다. '
            'CC BY-SA 사진의 수정본을 배포할 때에는 해당 라이선스 조건을 유지해야 합니다.</p>'
            + '\n'.join(sections) + '</body></html>\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write-credits", action="store_true")
    args = parser.parse_args()
    photos = json.loads((ROOT / "docs/supply-photo-sources.json").read_text(encoding="utf-8"))["photos"]
    supplies = json.loads((ROOT / "rag-data/essential_supplies.json").read_text(encoding="utf-8"))["supplies"]
    ids = {s["supply_id"] for s in supplies}
    assert len(photos) == len(ids) == 35 and {p["supply_id"] for p in photos} == ids, "Missing/duplicate photo mapping"
    java = (ROOT / "src/main/java/org/mybatis/jpetstore/service/SupplyCatalogService.java").read_text(encoding="utf-8")
    reference_ids = re.search(r'REFERENCE_PHOTOS\s*=.*?Arrays.asList\((.*?)\)\)\);', java, re.S)
    assert reference_ids and set(re.findall(r'"([a-z_]+)"', reference_ids.group(1))) == ids, "Java photo mapping differs"
    for p in photos:
        expected = "/images/supply-" + p["supply_id"].replace("_", "-") + ".jpg"
        assert p["path"] == expected
        data = (ROOT / "src/main/webapp" / expected.lstrip("/")).read_bytes()
        assert data.startswith(b"\xff\xd8") and data.endswith(b"\xff\xd9"), expected
        assert len(data) == p["bytes"] and hashlib.sha256(data).hexdigest() == p["sha256"], expected
        assert p["creator"].strip() and p["title"].strip() and p["reference_note"].strip()
        assert p["license"].startswith("CC BY") or p["license"] in {"CC0", "Public domain", "PDM"}
        assert urlparse(p["source_page"]).hostname == "commons.wikimedia.org"
        for u in [p["source_page"], p["download_url"], p["license_url"], *p["creator_links"]]:
            assert urlparse(u).scheme in {"https", "http"}, "Unsafe credit URL"
    text = credits(photos)
    if args.write_credits:
        CREDITS.write_text(text, encoding="utf-8")
    else:
        assert CREDITS.read_text(encoding="utf-8") == text, "Regenerate photo credits after manifest updates"
    print("PASS: 35 supply photo mappings, JPEG files, hashes, authors, licenses and credits")


if __name__ == "__main__":
    main()
