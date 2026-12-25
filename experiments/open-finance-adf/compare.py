#!/usr/bin/env python3
"""Compare reconstructed Tessera HTML against source ADF text and structure."""

from __future__ import annotations

import json
import re
import sys
from difflib import SequenceMatcher
from html.parser import HTMLParser
from pathlib import Path

HERE = Path(__file__).resolve().parent
FIXTURES = HERE / "fixtures"
SITE = HERE / "out" / "site"


class TextExtractor(HTMLParser):
    def __init__(self) -> None:
        super().__init__()
        self.parts: list[str] = []
        self.skip = 0
        self.headings: list[str] = []
        self._heading: list[str] | None = None
        self.tables = 0
        self.images = 0
        self.links = 0
        self.list_items = 0

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag in {"script", "style"}:
            self.skip += 1
        if tag in {"h1", "h2", "h3", "h4", "h5", "h6"}:
            self._heading = []
        if tag == "table":
            self.tables += 1
        if tag == "img":
            self.images += 1
        if tag == "a":
            self.links += 1
        if tag == "li":
            self.list_items += 1

    def handle_endtag(self, tag: str) -> None:
        if tag in {"script", "style"} and self.skip:
            self.skip -= 1
        if tag in {"h1", "h2", "h3", "h4", "h5", "h6"} and self._heading is not None:
            self.headings.append(normalize("".join(self._heading)))
            self._heading = None

    def handle_data(self, data: str) -> None:
        if self.skip:
            return
        self.parts.append(data)
        if self._heading is not None:
            self._heading.append(data)


def normalize(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip()


def walk(node, texts, headings, counts):
    if isinstance(node, dict):
        node_type = node.get("type")
        if node_type:
            counts[node_type] = counts.get(node_type, 0) + 1
        if node_type == "text" and node.get("text"):
            texts.append(node["text"])
        if node_type == "heading":
            headings.append(normalize(plain(node)))
        if node_type in {"inlineCard", "blockCard"}:
            counts["_cards"] = counts.get("_cards", 0) + 1
        for value in node.values():
            walk(value, texts, headings, counts)
    elif isinstance(node, list):
        for value in node:
            walk(value, texts, headings, counts)


def plain(node) -> str:
    if isinstance(node, dict):
        if node.get("type") == "text":
            return node.get("text") or ""
        return "".join(plain(child) for child in node.get("content") or [])
    return ""


def html_path(page_id: str, root_id: str) -> Path:
    if page_id == root_id:
        return SITE / "index.html"
    return SITE / "pages" / page_id / "index.html"


def coverage(source: str, reconstructed: str) -> float:
    source_tokens = [tok for tok in re.findall(r"\w+", source.lower()) if tok]
    if not source_tokens:
        return 1.0
    recon = reconstructed.lower()
    hits = sum(1 for tok in source_tokens if tok in recon)
    return hits / len(source_tokens)


def sequence_ratio(source: str, reconstructed: str) -> float:
    source_tokens = re.findall(r"\w+", source.lower())
    recon_tokens = re.findall(r"\w+", reconstructed.lower())
    if not source_tokens:
        return 1.0
    return SequenceMatcher(a=source_tokens, b=recon_tokens).ratio()


def main() -> int:
    tree = json.loads((FIXTURES / "tree.json").read_text(encoding="utf-8"))
    root_id = tree["rootId"]
    pages_out = []
    totals = {
        "pages": 0,
        "adfTextChars": 0,
        "htmlTextChars": 0,
        "headingMatches": 0,
        "headingTotal": 0,
        "tableMatches": 0,
        "imageMatches": 0,
        "tokenCoverageSum": 0.0,
        "sequenceCoverageSum": 0.0,
    }

    for page in tree["pages"]:
        page_id = page["id"]
        adf = json.loads((FIXTURES / "adf" / f"{page_id}.json").read_text(encoding="utf-8"))
        texts: list[str] = []
        headings: list[str] = []
        counts: dict[str, int] = {}
        walk(adf, texts, headings, counts)
        adf_text = normalize(" ".join(texts))

        path = html_path(page_id, root_id)
        html = path.read_text(encoding="utf-8")
        parser = TextExtractor()
        parser.feed(html)
        html_text = normalize("".join(parser.parts))

        heading_hits = 0
        html_headings = set(parser.headings)
        for heading in headings:
            if heading and (heading in html_headings or heading in html_text):
                heading_hits += 1

        token_cov = coverage(adf_text, html_text)
        seq_cov = sequence_ratio(adf_text, html_text)
        table_ok = counts.get("table", 0) == parser.tables
        image_ok = counts.get("mediaInline", 0) + counts.get("media", 0) == parser.images

        record = {
            "id": page_id,
            "title": page["title"],
            "url": page["url"],
            "adfChars": len(adf_text),
            "htmlChars": len(html_text),
            "tokenCoverage": round(token_cov, 4),
            "sequenceCoverage": round(seq_cov, 4),
            "adfHeadings": len(headings),
            "matchedHeadings": heading_hits,
            "adfTables": counts.get("table", 0),
            "htmlTables": parser.tables,
            "adfImages": counts.get("mediaInline", 0) + counts.get("media", 0),
            "htmlImages": parser.images,
            "adfLists": counts.get("bulletList", 0) + counts.get("orderedList", 0),
            "adfCards": counts.get("_cards", 0),
            "htmlLinks": parser.links,
            "tablesMatch": table_ok,
            "imagesMatch": image_ok,
        }
        pages_out.append(record)
        totals["pages"] += 1
        totals["adfTextChars"] += len(adf_text)
        totals["htmlTextChars"] += len(html_text)
        totals["headingMatches"] += heading_hits
        totals["headingTotal"] += len(headings)
        totals["tableMatches"] += int(table_ok)
        totals["imageMatches"] += int(image_ok)
        totals["tokenCoverageSum"] += token_cov
        totals["sequenceCoverageSum"] += seq_cov

    summary = {
        "pages": totals["pages"],
        "meanTokenCoverage": round(totals["tokenCoverageSum"] / totals["pages"], 4),
        "meanSequenceCoverage": round(totals["sequenceCoverageSum"] / totals["pages"], 4),
        "headingMatchRate": round(
            totals["headingMatches"] / totals["headingTotal"], 4
        )
        if totals["headingTotal"]
        else 1.0,
        "pagesWithMatchingTableCount": totals["tableMatches"],
        "pagesWithMatchingImageCount": totals["imageMatches"],
        "adfTextChars": totals["adfTextChars"],
        "htmlTextChars": totals["htmlTextChars"],
        "pagesDetail": pages_out,
    }
    out = HERE / "out" / "comparison.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"pages={summary['pages']} coverage={summary['meanTokenCoverage']} "
        f"sequence={summary['meanSequenceCoverage']} "
        f"headings={summary['headingMatchRate']} tables={summary['pagesWithMatchingTableCount']} "
        f"images={summary['pagesWithMatchingImageCount']}"
    )
    weak = [p for p in pages_out if p["tokenCoverage"] < 0.9]
    for page in weak:
        print(f"  low coverage {page['id']} {page['title']}: {page['tokenCoverage']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
