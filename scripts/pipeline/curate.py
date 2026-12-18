"""Curated layer: turn live official notices (+ document-extracted dates) into
the exact shapes consumed by the website (notices, board, events, recent),
while keeping unmatched notices in ``unclassified``, expiring past events (>30d)
into ``archived``, applying corrigendum supersede history, and letting
``overrides.json`` win on any field keyed by slug.
"""
from __future__ import annotations

import datetime as dt
import re
from typing import Any

from .common import canonical_json, iso_z, parse_iso, sha256_hex, short_hash, to_ist

CURATED_SCHEMA_VERSION = 1
EXPIRY_DAYS = 30
# Only actionable deadlines/exam dates become Board milestones; admit-card/result/answer-key dates stay notice-only.
BOARD_STAGES = {"application_start", "application_end", "exam"}

# Map sourceId -> org_id(s) or direct family id(s) when names differ from families.json
SOURCE_ORG_ALIASES: dict[str, tuple[str, ...]] = {
    "upsc": ("upsc",),
    "ssc": ("ssc",),
    "ibps": ("ibps",),
    "sbi": ("sbi",),
    "rbi": ("rbi",),
    "nta-exams": ("nta",),
    "ugcnet": ("nta",),
    "csirnet": ("nta",),
    "cuet": ("nta",),
    "neet": ("nta",),
    "jeemain": ("nta",),
    "gate": ("iitm",),
    "ctet": ("cbse",),
    "nbe": ("nbems",),
    "sci": ("judiciary",),
    "indian-army": ("defence",),
    "indian-navy": ("defence",),
    "indian-airforce": ("defence",),
    "coast-guard": ("defence",),
    "apprenticeshipindia": ("apprentice-portal",),
    "infosys-careers": ("infosys",),
    "tcs-nextstep": ("tcs",),
    "rrbcdg": ("rrb",),
    "rrb": ("rrb",),
    "rrc": ("rrb",),
    "barc": ("barc-npcil",),
    "npcil": ("barc-npcil",),
    "coalindia": ("coalindia",),
    "indiapost": ("indiapost",),
    "epfo": ("epfo",),
    "fci": ("fci",),
    "nielit": ("nielit",),
    "kvs": ("kvs", "nvs"),
}

# Unambiguous single-family sources where any valid notice from that source maps directly
SINGLE_FAMILY_SOURCES: dict[str, str] = {
    "ugcnet": "ugc-net",
    "csirnet": "csir-net",
    "neet": "neet-ug",
    "jeemain": "jee-main",
    "gate": "gate",
    "ctet": "ctet",
    "apprenticeshipindia": "apprentice-india",
    "infosys-careers": "infosys",
    "tcs-nextstep": "tcs",
}

# Explicit keyword rules for multi-family sources (checked before generic token overlap)
FAMILY_KEYWORD_RULES: dict[str, tuple[str, ...]] = {
    "upsc-nda": (r"\bnda\b", r"national\s+defence\s+academy", r"naval\s+academy"),
    "upsc-cds": (r"\bcds\b", r"combined\s+defence\s+services"),
    "upsc-cse": (r"\bcse\b", r"civil\s+services", r"\bias\b", r"\bips\b", r"\bifs\b"),
    "upsc-ese": (r"\bese\b", r"\bies\b", r"engineering\s+services"),
    "upsc-capf": (r"\bcapf\b", r"assistant\s+commandants?"),
    "ssc-cgl": (r"\bcgl\b", r"combined\s+graduate\s+level"),
    "ssc-chsl": (r"\bchsl\b", r"combined\s+higher\s+secondary", r"10\+2"),
    "ssc-mts": (r"\bmts\b", r"multi[\s\-]*tasking", r"havaldar"),
    "ssc-gd": (r"\bgd\b", r"constable\s*\(?gd\)?"),
    "ssc-cpo": (r"\bcpo\b", r"sub[\-\s]*inspector.*delhi\s+police"),
    "ssc-je": (r"\bssc\s*je\b", r"junior\s+engineer"),
    "ssc-steno": (r"\bsteno", r"selection\s+post"),
    "ibps-po": (r"\bibps\s*po\b", r"\bcrp\s*po\b", r"probationary\s+officer"),
    "ibps-clerk": (r"\bibps\s*clerk\b", r"\bcrp\s*clerks?\b", r"\bcsa\b", r"customer\s+service\s+associate"),
    "ibps-rrb": (r"\bibps\s*rrb\b", r"\bcrp\s*rrb\b", r"regional\s+rural\s+banks"),
    "ibps-so": (r"\bibps\s*so\b", r"\bcrp\s*spl\b", r"specialist\s+officer"),
    "sbi-po": (r"\bsbi\s*po\b", r"probationary\s+officer"),
    "sbi-clerk": (r"\bsbi\s*clerk\b", r"junior\s+associate"),
    "sbi-so": (r"\bsco\b", r"\bcbo\b", r"specialist\s+cadre", r"rajbhasha"),
    "rbi-grade-b": (r"grade\s*['\"]?b['\"]?", r"grade\s*['\"]?a['\"]?"),
    "rbi-assistant": (r"\bassistant\b",),
    "cuet-ug": (r"cuet\s*\(?ug\)?",),
    "cuet-pg": (r"cuet\s*\(?pg\)?",),
    "ugc-net": (r"ugc[\s\-]*net",),
    "csir-net": (r"csir[\s\-]*ugc[\s\-]*net", r"csir[\s\-]*net"),
    "jee-main": (r"jee\s*\(?main\)?",),
    "neet-ug": (r"neet\s*\(?ug\)?",),
    "rrb-ntpc": (r"\bntpc\b", r"non[\-\s]*technical\s+popular"),
    "rrb-group-d": (r"group\s*['\"]?d['\"]?", r"level[\-\s]*1"),
    "rrb-alp": (r"\balp\b", r"assistant\s+loco\s+pilot"),
    "rrb-je": (r"\bje\b", r"junior\s+engineer", r"technician"),
    "rpf": (r"\brpf\b", r"railway\s+protection"),
}

_STOP_WORDS = {
    "the", "and", "for", "with", "from", "into", "exam", "examination", "recruitment",
    "notice", "notification", "official", "online", "apply", "india", "govt", "all",
    "post", "posts", "year", "2025", "2026", "2027", "2028",
}

_ADVT_RE = re.compile(r"\b(?:advt\.?\s*(?:no\.?)?|no\.?)\s*([a-z0-9/\-]{3,28})", re.I)
_YEAR_RE = re.compile(r"\b(20\d{2})\b")

_SECTOR_EMBLEM = {
    "police_defence": "/static/img/emblem-defence.jpg",
    "banking": "/static/img/emblem-banking.jpg",
    "railway": "/static/img/emblem-banking.jpg",
    "engineering": "/static/img/emblem-engineering.jpg",
    "psu": "/static/img/emblem-engineering.jpg",
    "teaching": "/static/img/emblem-academia.jpg",
    "medical": "/static/img/emblem-academia.jpg",
}

_STAGE_LABEL = {
    "application_start": "Apply from",
    "application_begin": "Apply from",
    "application_end": "Apply by",
    "exam": "Exam",
    "admit_card": "Admit card",
    "result": "Result",
    "answer_key": "Answer key",
    "notification": "Notification",
}


def _slugify(text: str, max_len: int = 56) -> str:
    clean = re.sub(r"[^a-z0-9]+", "-", (text or "").lower()).strip("-")
    return clean[:max_len].strip("-") or "notice"


def _fmt_date_short(iso: str) -> str:
    try:
        d = dt.date.fromisoformat(iso)
        return d.strftime("%d %b %Y").lstrip("0")
    except ValueError:
        return iso


def _emblem_for(family_id: str, sector: str) -> str:
    fid = (family_id or "").lower()
    if sector in _SECTOR_EMBLEM:
        return _SECTOR_EMBLEM[sector]
    if re.search(r"nda|cds|capf|afcat|agniveer|gd|constable|police|defence|army|navy", fid):
        return "/static/img/emblem-defence.jpg"
    if re.search(r"sbi|ibps|rbi|nabard|sebi|rrb|lic|bank|railway", fid):
        return "/static/img/emblem-banking.jpg"
    if re.search(r"gate|ese|ies|isro|barc|drdo|psu|je\b", fid):
        return "/static/img/emblem-engineering.jpg"
    if re.search(r"ugc|net|ctet|tet|kvs|nvs|neet|aiims|teach|med", fid):
        return "/static/img/emblem-academia.jpg"
    return "/static/img/emblem-officer.jpg"


def _tokens(text: str) -> set[str]:
    words = re.findall(r"[a-z0-9]+", (text or "").lower())
    return {w for w in words if len(w) >= 2 and w not in _STOP_WORDS}


def match_family(
    live_notice: dict[str, Any],
    families: list[dict[str, Any]],
) -> dict[str, Any] | None:
    """Match a live notice to a tracked family using sourceId + title keywords.

    Returns None when uncertain instead of guessing a family.
    """
    source_id = str(live_notice.get("sourceId") or "").lower().strip()
    title = str(live_notice.get("title") or "").strip()
    if not source_id or not title:
        return None

    by_id = {f["id"]: f for f in families if isinstance(f, dict) and f.get("id")}

    # 1. Explicit single-family source mapping (e.g. gate -> gate, ugcnet -> ugc-net)
    if source_id in SINGLE_FAMILY_SOURCES:
        fam = by_id.get(SINGLE_FAMILY_SOURCES[source_id])
        if fam:
            return fam

    # 2. Candidate families matching source_id / org_id
    alias_orgs = set(SOURCE_ORG_ALIASES.get(source_id, (source_id,)))
    candidates = [
        f for f in families
        if isinstance(f, dict)
        and (
            str(f.get("org_id") or "").lower() in alias_orgs
            or str(f.get("id") or "").lower() == source_id
            or str(f.get("id") or "").lower().startswith(source_id + "-")
        )
    ]
    if not candidates:
        return None

    # 3. If this official source maps unambiguously to exactly one family in families.json
    if len(candidates) == 1:
        return candidates[0]

    # 4. Multi-family source: require explicit keyword/pattern match
    low_title = title.lower()
    scored: list[tuple[int, dict[str, Any]]] = []
    title_toks = _tokens(title)

    for fam in candidates:
        fid = str(fam.get("id") or "")
        score = 0
        for pat in FAMILY_KEYWORD_RULES.get(fid, ()):
            if re.search(pat, low_title, re.I):
                score += 10
        # Also match strong family name tokens when rules don't exist
        fam_toks = _tokens(str(fam.get("name") or "")) - _tokens(str(fam.get("org_abbr") or ""))
        overlap = title_toks & fam_toks
        if overlap:
            score += len(overlap) * 2
        if score > 0:
            scored.append((score, fam))

    if not scored:
        return None
    scored.sort(key=lambda pair: pair[0], reverse=True)
    best_score, best_fam = scored[0]
    # Reject ambiguous ties on multi-family sources
    if len(scored) > 1 and scored[1][0] == best_score:
        return None
    return best_fam if best_score >= 4 else None


def _notice_key_tokens(title: str, advt_no: str | None) -> tuple[str | None, set[str], str | None]:
    m_adv = _ADVT_RE.search(title or "")
    adv = (advt_no or (m_adv.group(1) if m_adv else None))
    adv_norm = adv.lower().strip() if adv else None
    years = _YEAR_RE.findall(title or "")
    year = years[-1] if years else None
    toks = _tokens(title) - {"corrigendum", "addendum", "revised", "revision", "extension", "extended", "date", "dates"}
    return adv_norm, toks, year


def _find_corrigendum_target(
    corr_notice: dict[str, Any],
    family_id: str,
    notices_map: dict[str, dict[str, Any]],
) -> str | None:
    """Find the existing notice in ``family_id`` superseded by a corrigendum."""
    corr_info = corr_notice.get("docInfo") or {}
    c_adv, c_toks, c_year = _notice_key_tokens(corr_notice.get("title", ""), corr_info.get("advtNo"))
    best_slug: str | None = None
    best_score = 0
    for slug, existing in notices_map.items():
        if existing.get("family") != family_id or existing.get("kind") == "corrigendum":
            continue
        e_adv, e_toks, e_year = _notice_key_tokens(existing.get("title", ""), existing.get("advt_no"))
        score = 0
        if c_adv and e_adv and c_adv == e_adv:
            score += 20
        if c_year and e_year and c_year == e_year:
            score += 3
        elif c_year and e_year and c_year != e_year:
            continue
        score += len(c_toks & e_toks)
        if score > best_score:
            best_score = score
            best_slug = slug
    return best_slug if best_score >= 3 else None


def _doc_dates_to_notice_dates(live_notice: dict[str, Any]) -> list[dict[str, Any]]:
    """Only accept dates extracted from the notice's own document (docDates)."""
    doc_checked = live_notice.get("docChecked") or live_notice.get("lastSeenAt") or ""
    checked_short = _fmt_date_short(doc_checked[:10]) if len(doc_checked) >= 10 else ""
    out: list[dict[str, Any]] = []
    for d in live_notice.get("docDates") or []:
        if not isinstance(d, dict):
            continue
        stage = str(d.get("stage") or "")
        date_iso = str(d.get("date") or "")
        if not stage or not date_iso:
            continue
        try:
            dt.date.fromisoformat(date_iso)
        except ValueError:
            continue
        confidence = d.get("confidence") if d.get("confidence") in ("official", "reported", "expected") else "official"
        note = str(d.get("note") or "").strip()
        if not note:
            lbl = _STAGE_LABEL.get(stage, stage.replace("_", " ").title())
            note = f"{lbl} (from official notice{', read ' + checked_short if checked_short else ''})."
        out.append({
            "stage": stage,
            "date": date_iso,
            "confidence": confidence,
            "note": note,
        })
    return out


def _apply_corrigendum(
    target: dict[str, Any],
    corr_notice: dict[str, Any],
    corr_dates: list[dict[str, Any]],
    corr_slug: str,
    now_iso: str,
) -> None:
    """Supersede matching stages (or all dates) on ``target`` and record history."""
    if not corr_dates:
        return
    old_dates = list(target.get("dates") or [])
    old_by_stage = {d.get("stage"): d for d in old_dates if d.get("stage")}
    new_by_stage = {d.get("stage"): d for d in corr_dates if d.get("stage")}

    history = list(target.get("history") or [])
    revisions = list(target.get("revisions") or [])
    changed_at = corr_notice.get("docChecked") or corr_notice.get("firstSeenAt") or now_iso

    for stage, new_d in new_by_stage.items():
        prev_d = old_by_stage.get(stage)
        if prev_d and prev_d.get("date") != new_d.get("date"):
            history.append({
                "stage": stage,
                "oldDate": prev_d.get("date"),
                "newDate": new_d.get("date"),
                "supersededBy": corr_slug,
                "title": corr_notice.get("title"),
                "changedAt": changed_at,
            })
            revisions.append({
                "field": f"{stage} date",
                "old_val": str(prev_d.get("date") or ""),
                "new_val": str(new_d.get("date") or ""),
                "changed_at": changed_at,
            })
        elif not prev_d:
            history.append({
                "stage": stage,
                "oldDate": None,
                "newDate": new_d.get("date"),
                "supersededBy": corr_slug,
                "title": corr_notice.get("title"),
                "changedAt": changed_at,
            })

    merged_dates = []
    seen_stages: set[str] = set()
    for d in corr_dates:
        merged_dates.append(d)
        seen_stages.add(d["stage"])
    for d in old_dates:
        if d.get("stage") not in seen_stages:
            merged_dates.append(d)

    target["dates"] = merged_dates
    target["history"] = history
    target["revisions"] = revisions
    target["last_verified_at"] = changed_at
    target["provenance"] = "official_notice"
    target["docCheckedAt"] = corr_notice.get("docChecked") or changed_at
    target["sources"] = list(target.get("sources") or []) + [{
        "notice_id": corr_notice.get("id", corr_slug),
        "source_id": corr_notice.get("sourceId", ""),
        "url": corr_notice.get("url", target.get("official_url", "")),
        "seen_at": changed_at,
    }]


def _build_slug(live_notice: dict[str, Any], family: dict[str, Any]) -> str:
    base = _slugify(f"{family['id']}-{live_notice.get('title', '')}", max_len=52)
    suffix = short_hash(str(live_notice.get("id") or live_notice.get("url") or base), 6)
    return f"{base}-{suffix}"


def _build_notice_entry(
    live_notice: dict[str, Any],
    family: dict[str, Any],
    dates: list[dict[str, Any]],
    slug: str,
) -> dict[str, Any]:
    info = live_notice.get("docInfo") or {}
    checked = live_notice.get("docChecked") or live_notice.get("lastSeenAt") or live_notice.get("firstSeenAt") or ""
    kind_raw = str(live_notice.get("kind") or "notification")
    kind = "exam" if family.get("category") == "exam" and kind_raw == "notification" else (
        "job" if family.get("category") == "job" and kind_raw == "notification" else kind_raw
    )
    return {
        "slug": slug,
        "title": str(live_notice.get("title") or ""),
        "family": family["id"],
        "org": str(family.get("org_abbr") or live_notice.get("sourceName") or ""),
        "sector": str(family.get("sector") or "central"),
        "state_code": family.get("state_code"),
        "vacancies": info.get("vacancies") or live_notice.get("vacancies"),
        "qualification": family.get("qualification_level"),
        "advt_no": info.get("advtNo"),
        "location": "All India" if not family.get("state_code") else family.get("state_code"),
        "application_mode": "Online",
        "salary_hint": None,
        "age_limit_hint": None,
        "kind": kind,
        "status": "verified",
        "official_url": str(live_notice.get("url") or ""),
        "pdf_url": str(live_notice.get("url") or "") if str(live_notice.get("url") or "").lower().endswith(".pdf") else None,
        "last_verified_at": checked,
        "is_sample": False,
        "dates": dates,
        "sources": [{
            "notice_id": str(live_notice.get("id") or slug),
            "source_id": str(live_notice.get("sourceId") or ""),
            "url": str(live_notice.get("url") or ""),
            "seen_at": str(live_notice.get("lastSeenAt") or checked),
        }],
        "revisions": [],
        "history": [],
        "provenance": "official_notice" if dates else "official_notice_nodates",
        "docCheckedAt": live_notice.get("docChecked"),
        "sourceId": live_notice.get("sourceId"),
        "sourceName": live_notice.get("sourceName"),
        "relaxedTls": bool(live_notice.get("relaxedTls")),
    }


def _build_board_row(
    notice: dict[str, Any],
    family: dict[str, Any] | None,
    date_entry: dict[str, Any],
    existing_row: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Build a Board/Calendar Milestone row. Never stores a precomputed countdown."""
    stage = str(date_entry.get("stage") or "exam")
    date_iso = str(date_entry.get("date") or "")
    stage_lbl = _STAGE_LABEL.get(stage, stage.replace("_", " ").title())
    org = str(notice.get("org") or (family or {}).get("org_abbr") or "Official")
    sector = str(notice.get("sector") or (family or {}).get("sector") or "central")
    display_title = (existing_row or {}).get("displayTitle") or (family or {}).get("name") or notice.get("title") or ""
    tags = list((existing_row or {}).get("tags") or [])
    if not tags:
        tags = ["Official notice" if notice.get("provenance") == "official_notice" else "Official date"]
        if notice.get("qualification"):
            tags.append(str(notice["qualification"]))
        if notice.get("vacancies"):
            tags.append(str(notice["vacancies"]))

    row = {
        "id": (existing_row or {}).get("id") or f"cur-{short_hash(notice['slug'] + '|' + stage + '|' + date_iso, 16)}",
        "family": str(notice.get("family") or ""),
        "kind": str((family or {}).get("category") or ("exam" if notice.get("kind") == "exam" else "job")),
        "sector": sector,
        "state": str(notice.get("state_code") or (existing_row or {}).get("state") or ""),
        "qualification": str(notice.get("qualification") or (existing_row or {}).get("qualification") or ""),
        "mode": str(notice.get("application_mode") or (existing_row or {}).get("mode") or "Online"),
        "ageHint": str(notice.get("age_limit_hint") or (existing_row or {}).get("ageHint") or "Check official notice for age limits"),
        "daysLeft": 0,  # NEVER publish a computed countdown; browser computes from date + IST today
        "displayTitle": display_title,
        "title": str(notice.get("title") or ""),
        "slug": str(notice.get("slug") or ""),
        "orgLine": f"{org} · {stage_lbl} · {_fmt_date_short(date_iso)}",
        "emblem": (existing_row or {}).get("emblem") or _emblem_for(str(notice.get("family") or ""), sector),
        "daysNum": "",
        "daysSub": "",
        "tags": tags[:4],
        "officialUrl": str(notice.get("official_url") or ""),
        "date": date_iso,
        "note": str(date_entry.get("note") or ""),
        "readout": f"Select a bubble before {_fmt_date_short(date_iso)}",
        "provenance": notice.get("provenance") or "curated",
        "docCheckedAt": notice.get("docCheckedAt"),
    }
    if notice.get("history"):
        row["revised"] = True
    return row


def _apply_overrides(
    notices: dict[str, dict[str, Any]],
    board: list[dict[str, Any]],
    overrides: dict[str, Any],
) -> list[str]:
    """Apply owner overrides keyed by slug. Returns list of stale override keys."""
    if not isinstance(overrides, dict) or not overrides:
        return []

    # Support either { "notices": { slug: {...} }, "suppressed": [...] } or flat { slug: {...} }
    if "notices" in overrides and isinstance(overrides["notices"], dict):
        notice_overrides = overrides["notices"]
    else:
        notice_overrides = {
            k: v for k, v in overrides.items()
            if k not in ("board", "suppressed", "_comment") and isinstance(v, dict)
        }

    suppressed = set(overrides.get("suppressed") or []) if isinstance(overrides.get("suppressed"), list) else set()
    matched: set[str] = set()

    for slug in list(suppressed):
        if slug in notices:
            notices.pop(slug, None)
            matched.add(slug)
        before_len = len(board)
        board[:] = [b for b in board if b.get("slug") != slug]
        if len(board) < before_len:
            matched.add(slug)

    for slug, patch in notice_overrides.items():
        if not isinstance(patch, dict):
            continue
        hit = False
        if slug in notices:
            notices[slug].update(patch)
            notices[slug]["provenance"] = patch.get("provenance", "owner_override")
            hit = True
        for row in board:
            if row.get("slug") == slug:
                for field in ("title", "displayTitle", "officialUrl", "date", "note", "qualification", "sector", "state", "kind"):
                    if field in patch:
                        row[field] = patch[field]
                if "official_url" in patch:
                    row["officialUrl"] = patch["official_url"]
                row["daysLeft"] = 0
                row["provenance"] = patch.get("provenance", "owner_override")
                hit = True
        if hit:
            matched.add(slug)

    all_keys = set(notice_overrides.keys()) | suppressed
    return sorted(all_keys - matched)


def curate_live(
    live: dict[str, Any],
    families: list[dict[str, Any]],
    now: dt.datetime,
    *,
    base_notices: dict[str, dict[str, Any]] | None = None,
    base_board: list[dict[str, Any]] | None = None,
    base_events: list[dict[str, Any]] | None = None,
    base_recent: list[dict[str, Any]] | None = None,
    overrides: dict[str, Any] | None = None,
    previous_curated: dict[str, Any] | None = None,
) -> dict[str, Any]:
    """Build ``curated.json`` from ``live.json`` + ``families.json`` + baseline + ``overrides.json``."""
    today = to_ist(now).date()
    expiry_cutoff = (today - dt.timedelta(days=EXPIRY_DAYS)).isoformat()
    fam_by_id = {f["id"]: f for f in families if isinstance(f, dict) and f.get("id")}

    # 1. Start from baseline curated notices (with provenance="curated")
    notices: dict[str, dict[str, Any]] = {}
    for slug, raw_n in (base_notices or {}).items():
        if isinstance(raw_n, dict):
            n = dict(raw_n)
            n.setdefault("provenance", "curated")
            n.setdefault("history", [])
            n.setdefault("revisions", [])
            notices[slug] = n

    base_board_by_slug_date: dict[tuple[str, str], dict[str, Any]] = {}
    for row in (base_board or []):
        if isinstance(row, dict) and row.get("slug") and row.get("date"):
            base_board_by_slug_date[(row["slug"], row["date"])] = dict(row)

    # 2. Classify live notices into families (and hold unclassified separately)
    live_notices = list(live.get("notices") or [])
    unclassified: list[dict[str, Any]] = []
    classified_live: list[tuple[dict[str, Any], dict[str, Any]]] = []
    for ln in live_notices:
        if not isinstance(ln, dict):
            continue
        fam = match_family(ln, families)
        if fam is None:
            unclassified.append({
                "id": ln.get("id"),
                "sourceId": ln.get("sourceId"),
                "sourceName": ln.get("sourceName"),
                "title": ln.get("title"),
                "url": ln.get("url"),
                "kind": ln.get("kind"),
                "publishedOn": ln.get("publishedOn"),
                "firstSeenAt": ln.get("firstSeenAt"),
                "docDates": ln.get("docDates") or [],
                "docCheckedAt": ln.get("docChecked"),
                "provenance": "official_notice",
            })
        else:
            classified_live.append((ln, fam))

    # Process regular notices first, then corrigendums chronologically so revisions supersede older dates
    regular = [(ln, fam) for ln, fam in classified_live if ln.get("kind") != "corrigendum"]
    corrigendums = [(ln, fam) for ln, fam in classified_live if ln.get("kind") == "corrigendum"]
    corrigendums.sort(key=lambda pair: pair[0].get("firstSeenAt") or "")

    recent_live: list[dict[str, Any]] = []

    for ln, fam in regular:
        dates = _doc_dates_to_notice_dates(ln)
        slug = _build_slug(ln, fam)
        # If baseline already has an entry for this exact official URL, update it in place
        matched_existing = next(
            (s for s, ex in notices.items() if ex.get("official_url") == ln.get("url") and ln.get("url")),
            None,
        )
        target_slug = matched_existing or slug
        entry = _build_notice_entry(ln, fam, dates, target_slug)
        if matched_existing and not dates and notices[matched_existing].get("dates"):
            # Keep baseline dates if the live re-fetch had no readable PDF dates
            entry["dates"] = notices[matched_existing]["dates"]
            entry["provenance"] = notices[matched_existing].get("provenance", "curated")
        notices[target_slug] = entry
        recent_live.append({
            "slug": target_slug,
            "title": entry["title"],
            "sub": f"{entry['org']} · {fam.get('name', '')} · {entry['sector'].replace('_', ' ').title()}",
            "provenance": entry["provenance"],
            "docCheckedAt": entry.get("docCheckedAt"),
        })

    for ln, fam in corrigendums:
        dates = _doc_dates_to_notice_dates(ln)
        corr_slug = _build_slug(ln, fam)
        target_slug = _find_corrigendum_target(ln, fam["id"], notices)
        if target_slug and target_slug in notices and dates:
            _apply_corrigendum(notices[target_slug], ln, dates, corr_slug, iso_z(now))
        # Also keep the corrigendum notice itself addressable by slug
        notices[corr_slug] = _build_notice_entry(ln, fam, dates, corr_slug)
        recent_live.append({
            "slug": corr_slug,
            "title": str(ln.get("title") or ""),
            "sub": f"{fam.get('org_abbr', ln.get('sourceName', ''))} · Corrigendum · {fam.get('name', '')}",
            "provenance": "official_notice" if dates else "official_notice_nodates",
            "docCheckedAt": ln.get("docChecked"),
        })

    # 3. Build board & events from baseline + notices with trusted dates
    board_map: dict[tuple[str, str], dict[str, Any]] = {}
    for row in (base_board or []):
        if isinstance(row, dict) and row.get("slug") and row.get("date"):
            r = dict(row)
            r["daysLeft"] = 0
            r["daysNum"] = ""
            r["daysSub"] = ""
            r.setdefault("provenance", notices.get(r["slug"], {}).get("provenance", "curated"))
            r.setdefault("docCheckedAt", notices.get(r["slug"], {}).get("docCheckedAt"))
            board_map[(r["slug"], r["date"])] = r

    for slug, n in notices.items():
        if n.get("kind") == "corrigendum":
            continue
        fam = fam_by_id.get(n.get("family", ""))
        for d in n.get("dates") or []:
            if not isinstance(d, dict) or not d.get("date") or d.get("stage") not in BOARD_STAGES:
                continue
            existing = base_board_by_slug_date.get((slug, d["date"]))
            row = _build_board_row(n, fam, d, existing)
            board_map[(slug, d["date"])] = row

    board = list(board_map.values())

    # 4. Apply owner overrides BEFORE expiry check so overrides can adjust dates
    stale_overrides = _apply_overrides(notices, board, overrides or {})

    # 5. Expire items more than 30 days in the past into archived
    active_board: list[dict[str, Any]] = []
    archived: list[dict[str, Any]] = []
    for row in board:
        row["daysLeft"] = 0
        row["daysNum"] = ""
        row["daysSub"] = ""
        d_iso = str(row.get("date") or "")
        if d_iso and d_iso < expiry_cutoff:
            archived.append(row)
        else:
            active_board.append(row)

    active_board.sort(key=lambda r: (r.get("date") or "9999-99-99", r.get("slug") or ""))
    archived.sort(key=lambda r: r.get("date") or "", reverse=True)

    # 6. Derive events from active_board (keeping compatibility with events.json)
    base_events_by_id = {e.get("id"): e for e in (base_events or []) if isinstance(e, dict) and e.get("id")}
    events: list[dict[str, Any]] = []
    for row in active_board:
        be = base_events_by_id.get(row.get("id"), {})
        events.append({
            "id": row["id"],
            "slug": row["slug"],
            "exam": row["title"],
            "org": row["orgLine"].split(" · ")[0] if row.get("orgLine") else "",
            "kind": row["kind"],
            "date": row["date"],
            "verified": True,
            "source_id": be.get("source_id") or notices.get(row["slug"], {}).get("sourceId") or "",
            "note": row.get("note") or "",
            "provenance": row.get("provenance") or "curated",
        })

    # 7. Merge recent list (live classified first, then baseline recent, deduplicated)
    seen_recent: set[str] = set()
    recent: list[dict[str, Any]] = []
    for item in [*recent_live, *(base_recent or [])]:
        if not isinstance(item, dict) or not item.get("slug"):
            continue
        if item["slug"] in seen_recent or item["slug"] not in notices:
            continue
        seen_recent.add(item["slug"])
        n = notices[item["slug"]]
        recent.append({
            "slug": item["slug"],
            "title": item.get("title") or n.get("title", ""),
            "sub": item.get("sub") or "",
            "provenance": item.get("provenance") or n.get("provenance", "curated"),
            "docCheckedAt": item.get("docCheckedAt") or n.get("docCheckedAt"),
        })
        if len(recent) >= 24:
            break

    official_count = sum(1 for n in notices.values() if str(n.get("provenance", "")).startswith("official_notice"))
    stats = {
        "noticesCount": len(notices),
        "boardCount": len(active_board),
        "eventsCount": len(events),
        "recentCount": len(recent),
        "unclassifiedCount": len(unclassified),
        "archivedCount": len(archived),
        "officialCount": official_count,
        "curatedCount": len(notices) - official_count,
        "staleOverridesCount": len(stale_overrides),
    }

    curated: dict[str, Any] = {
        "schemaVersion": CURATED_SCHEMA_VERSION,
        "generatedAt": iso_z(now),
        "lastChangeAt": iso_z(now),
        "contentHash": "",
        "stats": stats,
        "notices": notices,
        "board": active_board,
        "events": events,
        "recent": recent,
        "unclassified": unclassified[:100],
        "archived": archived[:100],
        "staleOverrides": stale_overrides,
    }
    curated["contentHash"] = curated_content_hash(curated)
    if isinstance(previous_curated, dict) and previous_curated.get("contentHash") == curated["contentHash"]:
        if previous_curated.get("lastChangeAt"):
            curated["lastChangeAt"] = previous_curated["lastChangeAt"]
    return curated


def curated_content_hash(curated: dict[str, Any]) -> str:
    payload = {
        "notices": {
            k: {
                "title": v.get("title"),
                "dates": v.get("dates"),
                "provenance": v.get("provenance"),
                "history": v.get("history"),
            }
            for k, v in sorted((curated.get("notices") or {}).items())
            if isinstance(v, dict)
        },
        "board": [(b.get("slug"), b.get("date"), b.get("title"), b.get("provenance")) for b in curated.get("board") or []],
        "unclassified": [u.get("id") for u in curated.get("unclassified") or []],
        "archived": [(a.get("slug"), a.get("date")) for a in curated.get("archived") or []],
    }
    return sha256_hex(canonical_json(payload))[:16]
