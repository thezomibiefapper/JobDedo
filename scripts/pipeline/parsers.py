"""Format adapters: RSS/Atom, HTML list pages, JSON APIs -> RawItem lists.

Adapters never raise for bad input — a malformed document yields an empty list and the
scanner records ``parse_error`` / ``parse_zero`` for the source.
"""
from __future__ import annotations

import dataclasses
import datetime as dt
import email.utils
import html
import json
import re
import urllib.parse
import xml.etree.ElementTree as ET

from .common import UTC
from .notices import canonical_url, clean_title, is_generic_anchor

from html.parser import HTMLParser

try:  # lxml is faster and more forgiving; html.parser is the dependency-free fallback
    import lxml  # type: ignore  # noqa: F401
    _HTML_PARSER = "lxml"
except ImportError:  # pragma: no cover
    _HTML_PARSER = "html.parser"

try:
    from bs4 import BeautifulSoup  # type: ignore
except ImportError:  # pragma: no cover
    BeautifulSoup = None  # type: ignore

MAX_ANCHORS = 4000
MAX_ITEMS = 120
_ATOM = "{http://www.w3.org/2005/Atom}"
_DANGEROUS_XML_RE = re.compile(r"<!ENTITY", re.I)


@dataclasses.dataclass
class RawItem:
    title: str
    url: str
    context: str = ""          # surrounding text used to find a publish date
    published: dt.datetime | None = None  # from RSS pubDate / JSON date fields (UTC)
    link_kind: str = "notice"  # "notice" (own link) or "portal" (shared landing page)


def _strip_tags(text: str) -> str:
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", html.unescape(text or ""))).strip()


def _parse_http_date(value: str | None) -> dt.datetime | None:
    if not value:
        return None
    value = value.strip()
    try:
        parsed = email.utils.parsedate_to_datetime(value)
    except (TypeError, ValueError):
        parsed = None
    if parsed is None:
        try:
            parsed = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
        except ValueError:
            return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=UTC)
    return parsed.astimezone(UTC)


# --------------------------------------------------------------------------- RSS / Atom
def parse_feed(text: str, base_url: str) -> list[RawItem]:
    if not text or _DANGEROUS_XML_RE.search(text):  # entity-expansion ("billion laughs") defence
        return []
    try:
        root = ET.fromstring(text.lstrip("\ufeff \t\r\n"))
    except ET.ParseError:
        return []
    items: list[RawItem] = []
    entries = root.findall(".//item") or root.findall(f".//{_ATOM}entry")
    for el in entries[:MAX_ITEMS]:
        title = _strip_tags(el.findtext("title") or el.findtext(f"{_ATOM}title") or "")
        desc = _strip_tags(
            el.findtext("description") or el.findtext(f"{_ATOM}summary") or el.findtext(f"{_ATOM}content") or ""
        )
        link = (el.findtext("link") or "").strip()
        if not link:
            for node in el.findall(f"{_ATOM}link"):
                if node.get("rel", "alternate") == "alternate" and node.get("href"):
                    link = node.get("href", "").strip()
                    break
        url = canonical_url(link, base_url) if link else None
        if not url:
            continue
        # UPSC-style feeds put the real notice name in <description> and a generic org name in <title>.
        if desc and len(desc) <= 220 and (len(title.split()) <= 4 or not title):
            headline = desc if (not title or title.lower() in desc.lower() or len(title.split()) <= 4) else f"{title} — {desc}"
        else:
            headline = title or desc
        published = _parse_http_date(el.findtext("pubDate") or el.findtext(f"{_ATOM}updated") or el.findtext(f"{_ATOM}published"))
        items.append(RawItem(title=clean_title(headline), url=url, context=desc[:300], published=published))
    return items


# ------------------------------------------------------------------------------ HTML
def _row_context(anchor) -> str:
    for tag in ("tr", "li"):
        node = anchor.find_parent(tag)
        if node is not None:
            return re.sub(r"\s+", " ", node.get_text(" ", strip=True))[:400]
    parent = anchor.parent
    return re.sub(r"\s+", " ", parent.get_text(" ", strip=True))[:300] if parent is not None else ""


_DATE_NUM_RE = re.compile(r"\b\d{1,2}\s*[/.\-]\s*\d{1,2}\s*[/.\-]\s*\d{4}\b")


def _title_from_row(anchor) -> str:
    """When the link text is just 'Download', the real title lives next to the link."""
    anchor_text = re.sub(r"\s+", " ", anchor.get_text(" ", strip=True))
    row = anchor.find_parent("tr")
    if row is not None:
        best = ""
        for cell in row.find_all(["td", "th"], recursive=False):
            if cell.find(lambda t: t is anchor) is not None:
                continue
            txt = _DATE_NUM_RE.sub("", re.sub(r"\s+", " ", cell.get_text(" ", strip=True))).strip()
            if 14 <= len(txt) <= 220 and len(txt.split()) >= 3 and len(txt) > len(best):
                best = txt
        return best
    holder = anchor.find_parent("li") or anchor.parent
    if holder is None:
        return ""
    txt = re.sub(r"\s+", " ", holder.get_text(" ", strip=True))
    if anchor_text:
        txt = txt.replace(anchor_text, " ", 1)
    txt = _DATE_NUM_RE.sub("", txt)
    txt = re.sub(r"\s+", " ", txt).strip(" -–—|:")
    return txt if 14 <= len(txt) <= 220 and len(txt.split()) >= 3 else ""


class _StdlibLinkParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.base_href: str | None = None
        self.skip_depth = 0
        self.in_a = False
        self.a_href = ""
        self.a_title = ""
        self.a_text: list[str] = []
        self.row_depth = 0
        self.row_text: list[str] = []
        self.anchors: list[tuple[str, str, str, str]] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        t = tag.lower()
        attr = {k.lower(): (v or "") for k, v in attrs}
        if t == "base" and attr.get("href") and not self.base_href:
            self.base_href = attr["href"]
        if t in ("script", "style", "noscript", "nav", "footer", "svg", "iframe"):
            self.skip_depth += 1
            return
        if self.skip_depth:
            return
        if t in ("tr", "li"):
            self.row_depth += 1
            if self.row_depth == 1:
                self.row_text = []
        if t == "a" and attr.get("href"):
            if self.in_a and len(self.anchors) < MAX_ANCHORS:
                self.anchors.append((
                    self.a_href,
                    self.a_title,
                    "".join(self.a_text),
                    "".join(self.row_text) if self.row_depth else "",
                ))
            self.in_a = True
            self.a_href = attr["href"].strip()
            self.a_title = attr.get("title", "")
            self.a_text = []

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if t in ("script", "style", "noscript", "nav", "footer", "svg", "iframe") and self.skip_depth:
            self.skip_depth -= 1
            return
        if t == "a" and self.in_a:
            self.in_a = False
            if len(self.anchors) < MAX_ANCHORS:
                self.anchors.append((
                    self.a_href,
                    self.a_title,
                    "".join(self.a_text),
                    "".join(self.row_text) if self.row_depth else "",
                ))
        if t in ("tr", "li") and self.row_depth:
            self.row_depth -= 1

    def handle_data(self, data: str) -> None:
        if self.skip_depth:
            return
        if self.in_a:
            self.a_text.append(data)
        if self.row_depth:
            self.row_text.append(data + " ")


def _parse_html_stdlib(text: str, base_url: str) -> list[RawItem]:
    parser = _StdlibLinkParser()
    try:
        parser.feed(text)
    except Exception:
        return []
    base = urllib.parse.urljoin(base_url, parser.base_href) if parser.base_href else base_url
    best: dict[str, RawItem] = {}
    for href, title_attr, anchor_txt, row_txt in parser.anchors:
        if not href or href.startswith(("#", "javascript:", "mailto:", "tel:", "data:")):
            continue
        url = canonical_url(href, base)
        if not url:
            continue
        label = clean_title(title_attr or anchor_txt)
        if is_generic_anchor(label) and row_txt:
            cleaned_row = _DATE_NUM_RE.sub("", re.sub(r"\s+", " ", row_txt)).strip()
            label = clean_title(cleaned_row) if 14 <= len(cleaned_row) <= 220 else ""
        if not label:
            continue
        item = RawItem(title=label, url=url, context=re.sub(r"\s+", " ", row_txt)[:300])
        previous = best.get(url)
        if previous is None or len(item.title) > len(previous.title):
            best[url] = item
    return list(best.values())[:MAX_ITEMS]


def parse_html_list(text: str, base_url: str) -> list[RawItem]:
    if not text or len(text) < 40:
        return []
    if BeautifulSoup is None:
        return _parse_html_stdlib(text, base_url)
    try:
        soup = BeautifulSoup(text, _HTML_PARSER)
    except Exception:  # noqa: BLE001 - bs4 can raise odd errors on hostile input
        return []
    for tag in soup(["script", "style", "noscript", "nav", "footer", "svg", "iframe"]):
        tag.decompose()
    base_tag = soup.find("base", href=True)
    base = urllib.parse.urljoin(base_url, base_tag["href"]) if base_tag else base_url

    best: dict[str, RawItem] = {}
    for index, anchor in enumerate(soup.find_all("a", href=True)):
        if index >= MAX_ANCHORS:
            break
        href = (anchor.get("href") or "").strip()
        if not href or href.startswith(("#", "javascript:", "mailto:", "tel:", "data:")):
            continue
        url = canonical_url(href, base)
        if not url:
            continue
        label = clean_title(anchor.get("title") or anchor.get_text(" ", strip=True))
        if is_generic_anchor(label):
            label = clean_title(_title_from_row(anchor))
        if not label:
            continue
        item = RawItem(title=label, url=url, context=_row_context(anchor))
        previous = best.get(url)
        if previous is None or len(item.title) > len(previous.title):
            best[url] = item
    return list(best.values())[:MAX_ITEMS]


# ------------------------------------------------------------------------------ JSON
_TITLE_KEYS = ("headline", "title", "noticeTitle", "notice_title", "subject", "name", "heading", "description")
_URL_KEYS = ("url", "link", "href", "pdf", "pdfUrl", "pdf_url", "fileUrl", "file_url", "filePath", "file", "documentUrl")
_DATE_KEYS = ("date", "publishedAt", "published_at", "publishDate", "noticeDate", "notice_date", "createdAt", "created_at", "updatedAt")


def _find_rows(data, depth: int = 0):
    if depth > 3:
        return []
    if isinstance(data, list):
        return [row for row in data if isinstance(row, dict)]
    if isinstance(data, dict):
        for key in ("data", "records", "items", "results", "notices", "rows", "content"):
            if key in data:
                rows = _find_rows(data[key], depth + 1)
                if rows:
                    return rows
    return []


def parse_json_notices(text: str, base_url: str, fallback_url: str) -> list[RawItem]:
    try:
        data = json.loads(text)
    except (ValueError, TypeError):
        return []
    items: list[RawItem] = []
    for row in _find_rows(data)[:MAX_ITEMS]:
        title = clean_title(_strip_tags(str(next((row[k] for k in _TITLE_KEYS if row.get(k)), ""))))
        raw_url = str(next((row[k] for k in _URL_KEYS if row.get(k)), "") or "")
        url = canonical_url(raw_url, base_url) if raw_url else None
        kind = "notice"
        if not url:
            url, kind = canonical_url(fallback_url), "portal"
        if not title or not url:
            continue
        published = _parse_http_date(str(next((row[k] for k in _DATE_KEYS if row.get(k)), "") or ""))
        items.append(RawItem(title=title, url=url, published=published, link_kind=kind))
    return items


def parse_for(parser: str, text: str, base_url: str, fallback_url: str) -> list[RawItem]:
    if parser == "rss":
        return parse_feed(text, base_url)
    if parser in ("ssc-api", "json-api"):
        return parse_json_notices(text, base_url, fallback_url)
    return parse_html_list(text, base_url)
