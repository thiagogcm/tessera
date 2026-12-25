#!/usr/bin/env python3
"""Fetch public Open Finance Brasil Confluence ADFs, tree metadata, and media.

Uses only anonymous public REST endpoints. No credentials.
"""

from __future__ import annotations

import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE = "https://openfinancebrasil.atlassian.net/wiki"
SPACE = "OF"
ROOT_ID = "1215135767"
USER_AGENT = "tessera-adf-experiment/1.0 (public clone; no credentials)"
HERE = Path(__file__).resolve().parent
FIXTURES = HERE / "fixtures"


def request(url: str, accept: str = "application/json") -> tuple[bytes, str]:
    req = urllib.request.Request(url, headers={"Accept": accept, "User-Agent": USER_AGENT})
    last_error: Exception | None = None
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=90) as response:
                return response.read(), response.headers.get("Content-Type", "")
        except urllib.error.HTTPError as error:
            last_error = error
            if error.code in {429, 500, 502, 503, 504} and attempt < 3:
                time.sleep(2**attempt)
                continue
            raise
        except urllib.error.URLError as error:
            last_error = error
            if attempt < 3:
                time.sleep(2**attempt)
                continue
            raise
    raise RuntimeError(f"failed to fetch {url}: {last_error}")


def get_json(url: str) -> dict:
    body, _ = request(url)
    return json.loads(body.decode("utf-8"))


def paginate(url: str) -> list[dict]:
    results: list[dict] = []
    next_url: str | None = url
    while next_url:
        payload = get_json(next_url)
        results.extend(payload.get("results") or [])
        nxt = (payload.get("_links") or {}).get("next")
        if not nxt:
            break
        next_url = urllib.parse.urljoin("https://openfinancebrasil.atlassian.net", nxt)
    return results


def extension_for(media_type: str, title: str) -> str:
    mapping = {
        "image/png": ".png",
        "image/jpeg": ".jpg",
        "image/gif": ".gif",
        "image/webp": ".webp",
        "image/svg+xml": ".svg",
        "application/pdf": ".pdf",
    }
    if media_type in mapping:
        return mapping[media_type]
    suffix = Path(title).suffix.lower()
    return suffix if suffix else ".bin"


def main() -> int:
    FIXTURES.mkdir(parents=True, exist_ok=True)
    adf_dir = FIXTURES / "adf"
    media_dir = FIXTURES / "media"
    adf_dir.mkdir(exist_ok=True)
    media_dir.mkdir(exist_ok=True)

    root = get_json(f"{BASE}/api/v2/pages/{ROOT_ID}")
    pages = [
        {
            "id": root["id"],
            "title": root["title"],
            "parentId": None,
            "depth": 0,
            "position": root.get("position"),
        }
    ]
    # The descendants endpoint stopped at depth 2 for this space, so walk children.
    queue = [(ROOT_ID, 0)]
    seen = {ROOT_ID}
    while queue:
        parent_id, depth = queue.pop(0)
        for item in paginate(f"{BASE}/api/v2/pages/{parent_id}/children?limit=250"):
            child_id = item["id"]
            if child_id in seen:
                continue
            seen.add(child_id)
            pages.append(
                {
                    "id": child_id,
                    "title": item["title"],
                    "parentId": parent_id,
                    "depth": depth + 1,
                    "position": item.get("childPosition"),
                }
            )
            queue.append((child_id, depth + 1))

    media_index: dict[str, dict] = {}
    attachments_by_page: dict[str, list[dict]] = {}

    for page in pages:
        page_id = page["id"]
        detail = get_json(f"{BASE}/api/v2/pages/{page_id}?body-format=atlas_doc_format")
        adf_value = detail["body"]["atlas_doc_format"]["value"]
        adf = json.loads(adf_value)
        (adf_dir / f"{page_id}.json").write_text(
            json.dumps(adf, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        page["title"] = detail["title"]
        page["version"] = detail["version"]["number"]
        page["webui"] = detail["_links"]["webui"]
        page["url"] = "https://openfinancebrasil.atlassian.net/wiki" + detail["_links"]["webui"]
        page["adfBytes"] = len(adf_value.encode("utf-8"))

        attachments = paginate(f"{BASE}/api/v2/pages/{page_id}/attachments?limit=250")
        stored = []
        for attachment in attachments:
            file_id = attachment.get("fileId")
            title = attachment.get("title") or file_id
            media_type = attachment.get("mediaType") or "application/octet-stream"
            ext = extension_for(media_type, title)
            record = {
                "id": attachment.get("id"),
                "fileId": file_id,
                "pageId": page_id,
                "title": title,
                "mediaType": media_type,
                "fileSize": attachment.get("fileSize"),
                "downloadLink": attachment.get("downloadLink"),
            }
            stored.append(record)
            if file_id and file_id not in media_index:
                dest = media_dir / f"{file_id}{ext}"
                download = attachment.get("downloadLink") or ""
                if download.startswith("/wiki/"):
                    download_url = "https://openfinancebrasil.atlassian.net" + download
                elif download.startswith("/"):
                    download_url = "https://openfinancebrasil.atlassian.net/wiki" + download
                else:
                    download_url = urllib.parse.urljoin(BASE + "/", download)
                try:
                    blob, content_type = request(download_url, accept="*/*")
                    dest.write_bytes(blob)
                    record["localPath"] = f"media/{dest.name}"
                    record["downloadedBytes"] = len(blob)
                    record["downloadContentType"] = content_type
                    media_index[file_id] = {
                        "fileId": file_id,
                        "pageId": page_id,
                        "title": title,
                        "mediaType": media_type,
                        "localPath": record["localPath"],
                        "bytes": len(blob),
                    }
                except Exception as error:  # noqa: BLE001 - record and continue
                    record["downloadError"] = str(error)
        attachments_by_page[page_id] = stored
        print(f"fetched {page_id} {page['title']} adf={page['adfBytes']} attachments={len(stored)}")

    tree = {
        "space": SPACE,
        "spaceUrl": f"{BASE}/spaces/{SPACE}/overview",
        "rootId": ROOT_ID,
        "rootTitle": pages[0]["title"],
        "pageCount": len(pages),
        "pages": pages,
    }
    (FIXTURES / "tree.json").write_text(json.dumps(tree, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (FIXTURES / "attachments.json").write_text(
        json.dumps(attachments_by_page, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    (FIXTURES / "media-index.json").write_text(
        json.dumps(media_index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {len(pages)} pages and {len(media_index)} media files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
