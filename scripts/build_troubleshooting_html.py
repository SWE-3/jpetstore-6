"""파일 개요

책임: docs/TROUBLESHOOTING.md를 단독 열람용 HTML(docs/TROUBLESHOOTING.html)로 변환.
- 원천은 MD 하나, HTML 직접 수정 금지
- 실행: pip install markdown 후 python3 scripts/build_troubleshooting_html.py
"""

import html
import re
from pathlib import Path

import markdown

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "docs" / "TROUBLESHOOTING.md"
TARGET = ROOT / "docs" / "TROUBLESHOOTING.html"

PAGE = """<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>트러블슈팅 기록</title>
<style>
:root {{ color-scheme: light dark; --line: #8884; --soft: #8881; }}
body {{ max-width: 62rem; margin: 0 auto; padding: 2rem 1.25rem 4rem; line-height: 1.65;
       font-family: -apple-system, "Apple SD Gothic Neo", "Malgun Gothic", sans-serif; }}
h1 {{ font-size: 1.6rem; }}
h2 {{ margin-top: 2.5rem; border-bottom: 1px solid var(--line); padding-bottom: .3rem; }}
h3 {{ margin-top: 1.8rem; font-size: 1.1rem; }}
.table {{ overflow-x: auto; }}
table {{ border-collapse: collapse; width: 100%; font-size: .92rem; }}
th, td {{ border: 1px solid var(--line); padding: .5rem .65rem; text-align: left; vertical-align: top; }}
th {{ background: var(--soft); }}
td:first-child {{ white-space: nowrap; }}
code {{ background: var(--soft); border-radius: 4px; padding: .05rem .3rem; font-size: .92em; }}
pre {{ background: var(--soft); border-radius: 8px; padding: 1rem; overflow-x: auto; }}
</style>
</head>
<body>
{body}
<script type="module">
// 구조도 렌더링. 오프라인이면 원문 텍스트 그대로 표시
import mermaid from "https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.esm.min.mjs";
mermaid.initialize({{ startOnLoad: false }});
await mermaid.run({{ querySelector: "pre.mermaid" }});
</script>
</body>
</html>
"""


def build() -> str:
    body = markdown.markdown(
        SOURCE.read_text(encoding="utf-8"),
        extensions=["tables", "fenced_code", "toc"],
        extension_configs={"toc": {"slugify": lambda value, sep: re.sub(r"\s+", sep, value.strip())}},
    )
    body = re.sub(
        r'<pre><code class="language-mermaid">(.*?)</code></pre>',
        lambda m: '<pre class="mermaid">' + html.escape(html.unescape(m.group(1)), quote=False) + "</pre>",
        body,
        flags=re.S,
    )
    body = body.replace("<table>", '<div class="table"><table>').replace("</table>", "</table></div>")
    return PAGE.format(body=body)


if __name__ == "__main__":
    TARGET.write_text(build(), encoding="utf-8")
    print(TARGET.relative_to(ROOT))
