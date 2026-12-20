/**
 * Curated data layer.
 *
 * Loads `curated.json` (the pipeline's output from `scripts/pipeline/curate.py`)
 * which transforms live official notices + document-extracted dates into the exact
 * structures consumed by Board, Calendar, Exam, Notice, Search, Eligibility, and Saved.
 *
 * Guarantees:
 *  - starts immediately from the bundled snapshot so offline/cold-start never fails
 *  - validates every field, URL (http/https only), and calendar date
 *  - recomputes countdowns (`daysLeft`, `daysNum`, `daysSub`) in the browser from IST today
 *  - newest of {bundled snapshot, localStorage cache, network} always wins
 */

import boardJson from "../data/board.json";
import eventsJson from "../data/events.json";
import familiesJson from "../data/families.json";
import noticesJson from "../data/notices.json";
import recentJson from "../data/recent.json";
import {
  fetchSnapshot,
  readCacheEnvelope,
  safeUrl,
  writeCacheEnvelope,
  type CacheEntry,
  type SnapshotEndpoint,
} from "./live";

export const DEFAULT_CURATED_URL = "https://thezomibiefapper.github.io/JobDedo/curated.json";
export const CURATED_CACHE_KEY = "jobdedo.curated.v2";
export const LEGACY_CURATED_CACHE_KEY = "jobdedo.curated.v1";
export const MAX_CURATED_BYTES = 1_800_000;
export const CURATED_FETCH_TIMEOUT_MS = 8_000;
export const CURATED_POLL_MS = 5 * 60_000;
export const CURATED_HIDDEN_POLL_MS = 15 * 60_000;
export const CURATED_VISIBILITY_DEBOUNCE_MS = 30_000;
const FUTURE_TOLERANCE_MS = 60 * 60_000;

const ISO_Z = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/;
const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/;

export type CuratedProvenance =
  | "official_notice"
  | "official_notice_nodates"
  | "owner_override"
  | "curated";

export interface CuratedHistoryEntry {
  stage: string;
  oldDate: string | null;
  newDate: string;
  supersededBy: string;
  title?: string;
  changedAt: string;
}

export interface NoticeDate {
  stage: string;
  date: string;
  confidence: string;
  note: string;
}

export interface Notice {
  slug: string;
  title: string;
  family: string;
  org: string;
  sector: string;
  state_code: string | null;
  vacancies: string | null;
  qualification: string | null;
  advt_no: string | null;
  location: string | null;
  application_mode: string | null;
  salary_hint: string | null;
  age_limit_hint: string | null;
  kind: string;
  status: string;
  official_url: string;
  last_verified_at: string;
  is_sample: boolean;
  dates: NoticeDate[];
  provenance?: CuratedProvenance;
  docCheckedAt?: string | null;
  history?: CuratedHistoryEntry[];
  revisions?: { field: string; old_val: string; new_val: string; changed_at: string }[];
  sources?: { notice_id: string; source_id: string; url: string; seen_at: string }[];
}

export interface Family {
  id: string;
  slug: string;
  name: string;
  org_id: string;
  org_abbr: string;
  org_kind: string;
  sector: string;
  state_code: string | null;
  qualification_level: string | null;
  category: string;
  description: string | null;
  papers_json: string | null;
  next_date: string | null;
  next_stage: string | null;
  notice_count: number;
}

export interface Milestone {
  id: string;
  family: string;
  kind: string;
  sector: string;
  state: string;
  qualification: string;
  mode: string;
  ageHint: string;
  daysLeft: number;
  displayTitle: string;
  title: string;
  slug: string;
  orgLine: string;
  emblem: string;
  daysNum: string;
  daysSub: string;
  tags: string[];
  officialUrl: string;
  date: string;
  note: string;
  readout: string;
  provenance?: CuratedProvenance;
  docCheckedAt?: string | null;
  revised?: boolean;
}

export interface RecentItem {
  slug: string;
  title: string;
  sub: string;
  provenance?: CuratedProvenance;
  docCheckedAt?: string | null;
}

export interface UnclassifiedNotice {
  id: string;
  sourceId: string;
  sourceName: string;
  title: string;
  url: string;
  kind: string;
  publishedOn: string | null;
  firstSeenAt: string;
  docDates: { stage: string; date: string; confidence: string }[];
  docCheckedAt?: string | null;
  provenance?: CuratedProvenance;
}

export interface CuratedStats {
  noticesCount: number;
  boardCount: number;
  eventsCount: number;
  recentCount: number;
  unclassifiedCount: number;
  archivedCount: number;
  officialCount: number;
  curatedCount: number;
  staleOverridesCount: number;
}

export interface CuratedData {
  generatedAt: string | null;
  lastChangeAt: string | null;
  contentHash: string;
  notices: Record<string, Notice>;
  board: Milestone[];
  events: Record<string, unknown>[];
  recent: RecentItem[];
  unclassified: UnclassifiedNotice[];
  archived: Milestone[];
  staleOverrides: string[];
  stats: CuratedStats;
}

const titleFixes: Record<string, string> = {
  "ugc-net": "UGC NET 2026",
  "ibps-rrb": "IBPS RRB 2026",
  "sbi-so": "SBI Specialist Officer 2026",
  "upsc-nda": "UPSC NDA & NA 2027",
  "upsc-cds": "UPSC CDS 2027",
  "rbi-grade-b": "RBI Grade B 2026",
  "ibps-clerk": "IBPS Clerk 2026",
  "upsc-cse": "UPSC CSE 2027",
  "jee-main": "JEE Main 2027",
  "upsc-ese": "UPSC ESE 2027",
  gate: "GATE 2027",
  "upsc-capf": "UPSC CAPF 2027",
};

export function currentIstDateIso(nowMs = Date.now()): string {
  try {
    const parts = new Intl.DateTimeFormat("en-CA", {
      timeZone: "Asia/Kolkata",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).formatToParts(new Date(nowMs));
    const y = parts.find((p) => p.type === "year")?.value;
    const m = parts.find((p) => p.type === "month")?.value;
    const d = parts.find((p) => p.type === "day")?.value;
    if (y && m && d) return `${y}-${m}-${d}`;
  } catch {
    // Fallback if Intl timeZone is unavailable
  }
  const ist = new Date(nowMs + 5.5 * 3600_000);
  return ist.toISOString().slice(0, 10);
}

export function cycleYearForIst(todayIso = currentIstDateIso()): number {
  const y = Number(todayIso.slice(0, 4)) || 2026;
  const m = Number(todayIso.slice(5, 7)) || 1;
  return m >= 8 ? y + 1 : y;
}

export function defaultCutoffIso(todayIso = currentIstDateIso()): string {
  return `${cycleYearForIst(todayIso)}-08-01`;
}

export function cutoffPresets(todayIso = currentIstDateIso()): { iso: string; label: string }[] {
  const y = cycleYearForIst(todayIso);
  return [
    { iso: `${y}-08-01`, label: `1 Aug ${y} (UPSC/SSC)` },
    { iso: `${y}-01-01`, label: `1 Jan ${y}` },
    { iso: `${y}-07-01`, label: `1 Jul ${y}` },
  ];
}

export function computeDaysLeft(isoDate: string, fromIso: string): number {
  const a = new Date(`${isoDate}T00:00:00+05:30`).getTime();
  const b = new Date(`${fromIso}T00:00:00+05:30`).getTime();
  return Math.round((a - b) / 86_400_000);
}

export function hydrateMilestone(raw: Milestone, todayIso = currentIstDateIso()): Milestone {
  const daysLeft = raw.date ? computeDaysLeft(raw.date, todayIso) : raw.daysLeft;
  const daysNum =
    daysLeft === 0 ? "NOW" : daysLeft < 0 ? `${Math.abs(daysLeft)}` : String(daysLeft);
  const daysSub =
    daysLeft === 0
      ? "TODAY"
      : daysLeft === 1
        ? "DAY LEFT"
        : daysLeft < 0
          ? "DAYS AGO"
          : "DAYS LEFT";
  return {
    ...raw,
    daysLeft,
    daysNum,
    daysSub,
    displayTitle: titleFixes[raw.family] || raw.displayTitle,
  };
}

export function provenanceLabel(
  provenance?: CuratedProvenance | string,
  docCheckedAt?: string | null,
): string {
  if (provenance === "official_notice" || provenance === "official_notice_nodates") {
    if (docCheckedAt && docCheckedAt.length >= 10) {
      const dateStr = docCheckedAt.slice(0, 10);
      if (DATE_ONLY.test(dateStr)) {
        const d = new Date(`${dateStr}T00:00:00+05:30`);
        const short = d.toLocaleDateString("en-IN", {
          day: "numeric",
          month: "short",
          timeZone: "Asia/Kolkata",
        });
        return provenance === "official_notice"
          ? `from official notice, read ${short}`
          : `from official notice (no dates in doc), read ${short}`;
      }
    }
    return provenance === "official_notice"
      ? "from official notice"
      : "from official notice (no dates in doc)";
  }
  if (provenance === "owner_override") {
    return "verified & updated by editor";
  }
  return "curated by hand";
}

const isObj = (v: unknown): v is Record<string, unknown> =>
  typeof v === "object" && v !== null && !Array.isArray(v);
const str = (v: unknown, max = 400): string | null =>
  typeof v === "string" && v.trim() ? v.trim().slice(0, max) : null;
const iso = (v: unknown): string | null =>
  typeof v === "string" && ISO_Z.test(v) && !Number.isNaN(Date.parse(v)) ? v : null;

function validDay(v: unknown): v is string {
  if (typeof v !== "string" || !DATE_ONLY.test(v)) return false;
  const parsed = new Date(`${v}T00:00:00Z`);
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().slice(0, 10) === v;
}

const ALLOWED_EMBLEMS = new Set([
  "/static/img/emblem-officer.jpg",
  "/static/img/emblem-defence.jpg",
  "/static/img/emblem-banking.jpg",
  "/static/img/emblem-engineering.jpg",
  "/static/img/emblem-academia.jpg",
]);

function parseMilestone(raw: unknown, todayIso: string): Milestone | null {
  if (!isObj(raw)) return null;
  const slug = str(raw.slug, 120);
  const title = str(raw.title, 300);
  const date = validDay(raw.date) ? raw.date : null;
  if (!slug || !title || !date) return null;
  const officialUrl = raw.officialUrl ? safeUrl(raw.officialUrl) : "";
  if (raw.officialUrl && officialUrl === null) return null;

  const provenance =
    raw.provenance === "official_notice" ||
    raw.provenance === "official_notice_nodates" ||
    raw.provenance === "owner_override" ||
    raw.provenance === "curated"
      ? raw.provenance
      : "curated";

  return hydrateMilestone(
    {
      id: str(raw.id, 120) ?? slug,
      family: str(raw.family, 80) ?? "",
      kind: str(raw.kind, 40) ?? "exam",
      sector: str(raw.sector, 40) ?? "central",
      state: typeof raw.state === "string" ? raw.state.slice(0, 12) : "",
      qualification: typeof raw.qualification === "string" ? raw.qualification.slice(0, 120) : "",
      mode: typeof raw.mode === "string" ? raw.mode.slice(0, 40) : "Online",
      ageHint: typeof raw.ageHint === "string" ? raw.ageHint.slice(0, 160) : "",
      daysLeft: 0,
      displayTitle: str(raw.displayTitle, 200) ?? title,
      title,
      slug,
      orgLine: typeof raw.orgLine === "string" ? raw.orgLine.slice(0, 160) : "",
      emblem:
        typeof raw.emblem === "string" && ALLOWED_EMBLEMS.has(raw.emblem.trim())
          ? raw.emblem.trim()
          : "/static/img/emblem-officer.jpg",
      daysNum: "",
      daysSub: "",
      tags: Array.isArray(raw.tags)
        ? raw.tags.map((t) => str(t, 80)).filter((t): t is string => !!t).slice(0, 6)
        : [],
      officialUrl: officialUrl || "",
      date,
      note: typeof raw.note === "string" ? raw.note.slice(0, 300) : "",
      readout: typeof raw.readout === "string" ? raw.readout.slice(0, 120) : "",
      provenance,
      docCheckedAt: typeof raw.docCheckedAt === "string" ? raw.docCheckedAt.slice(0, 40) : null,
      revised: raw.revised === true,
    },
    todayIso,
  );
}

function parseNotice(slug: string, raw: unknown): Notice | null {
  if (!isObj(raw)) return null;
  const title = str(raw.title, 300);
  if (!title) return null;
  const officialUrl = raw.official_url ? safeUrl(raw.official_url) : "";
  if (raw.official_url && officialUrl === null) return null;
  const dates: NoticeDate[] = Array.isArray(raw.dates)
    ? raw.dates
        .filter((d): d is Record<string, unknown> => isObj(d) && validDay(d.date) && typeof d.stage === "string")
        .map((d) => ({
          stage: String(d.stage),
          date: String(d.date),
          confidence: typeof d.confidence === "string" ? d.confidence : "official",
          note: typeof d.note === "string" ? d.note : "",
        }))
    : [];
  const provenance =
    raw.provenance === "official_notice" ||
    raw.provenance === "official_notice_nodates" ||
    raw.provenance === "owner_override" ||
    raw.provenance === "curated"
      ? raw.provenance
      : "curated";

  return {
    slug,
    title,
    family: typeof raw.family === "string" ? raw.family : "",
    org: typeof raw.org === "string" ? raw.org : "",
    sector: typeof raw.sector === "string" ? raw.sector : "central",
    state_code: typeof raw.state_code === "string" ? raw.state_code : null,
    vacancies: typeof raw.vacancies === "string" ? raw.vacancies : null,
    qualification: typeof raw.qualification === "string" ? raw.qualification : null,
    advt_no: typeof raw.advt_no === "string" ? raw.advt_no : null,
    location: typeof raw.location === "string" ? raw.location : null,
    application_mode: typeof raw.application_mode === "string" ? raw.application_mode : null,
    salary_hint: typeof raw.salary_hint === "string" ? raw.salary_hint : null,
    age_limit_hint: typeof raw.age_limit_hint === "string" ? raw.age_limit_hint : null,
    kind: typeof raw.kind === "string" ? raw.kind : "exam",
    status: typeof raw.status === "string" ? raw.status : "verified",
    official_url: officialUrl || "",
    last_verified_at: typeof raw.last_verified_at === "string" ? raw.last_verified_at : "",
    is_sample: raw.is_sample === true,
    dates,
    provenance,
    docCheckedAt: typeof raw.docCheckedAt === "string" ? raw.docCheckedAt : null,
    history: Array.isArray(raw.history) ? (raw.history as CuratedHistoryEntry[]) : [],
    revisions: Array.isArray(raw.revisions)
      ? (raw.revisions as { field: string; old_val: string; new_val: string; changed_at: string }[])
      : [],
    sources: Array.isArray(raw.sources)
      ? raw.sources
          .filter(
            (s): s is { notice_id: string; source_id: string; url: string; seen_at: string } =>
              isObj(s) && typeof s.url === "string" && !!safeUrl(s.url),
          )
          .map((s) => ({
            notice_id: typeof s.notice_id === "string" ? s.notice_id : "",
            source_id: typeof s.source_id === "string" ? s.source_id : "",
            url: safeUrl(s.url) || "",
            seen_at: typeof s.seen_at === "string" ? s.seen_at : "",
          }))
      : [],
  };
}

export function parseCurated(
  raw: unknown,
  opts: { allowNullTimestamp?: boolean; nowMs?: number } = {},
): CuratedData | null {
  if (!isObj(raw) || raw.schemaVersion !== 1) return null;
  const nowMs = opts.nowMs ?? Date.now();
  const generatedAt = iso(raw.generatedAt);
  if (!generatedAt && !(opts.allowNullTimestamp && raw.generatedAt === null)) return null;
  if (generatedAt && Date.parse(generatedAt) > nowMs + FUTURE_TOLERANCE_MS) return null;
  if (!isObj(raw.notices) || !Array.isArray(raw.board)) return null;

  const todayIso = currentIstDateIso(nowMs);
  const notices: Record<string, Notice> = {};
  for (const [k, v] of Object.entries(raw.notices)) {
    const parsed = parseNotice(k, v);
    if (parsed) notices[k] = parsed;
  }

  const board = raw.board
    .map((m) => parseMilestone(m, todayIso))
    .filter((m): m is Milestone => m !== null)
    .sort((a, b) => a.daysLeft - b.daysLeft);

  const archived = Array.isArray(raw.archived)
    ? raw.archived
        .map((m) => parseMilestone(m, todayIso))
        .filter((m): m is Milestone => m !== null)
    : [];

  const recent: RecentItem[] = Array.isArray(raw.recent)
    ? raw.recent
        .filter((r): r is Record<string, unknown> => isObj(r) && typeof r.slug === "string" && typeof r.title === "string")
        .map((r) => ({
          slug: String(r.slug),
          title: String(r.title),
          sub: typeof r.sub === "string" ? r.sub : "",
          provenance:
            r.provenance === "official_notice" ||
            r.provenance === "official_notice_nodates" ||
            r.provenance === "owner_override" ||
            r.provenance === "curated"
              ? r.provenance
              : "curated",
          docCheckedAt: typeof r.docCheckedAt === "string" ? r.docCheckedAt : null,
        }))
    : [];

  const unclassified: UnclassifiedNotice[] = Array.isArray(raw.unclassified)
    ? raw.unclassified
        .filter((u): u is Record<string, unknown> => isObj(u) && typeof u.title === "string" && !!safeUrl(u.url))
        .map((u) => ({
          id: str(u.id, 64) ?? str(u.url, 64) ?? "",
          sourceId: str(u.sourceId, 64) ?? "",
          sourceName: str(u.sourceName, 120) ?? "",
          title: str(u.title, 300) ?? "",
          url: safeUrl(u.url)!,
          kind: str(u.kind, 40) ?? "other",
          publishedOn: validDay(u.publishedOn) ? u.publishedOn : null,
          firstSeenAt: typeof u.firstSeenAt === "string" ? u.firstSeenAt : "",
          docDates: Array.isArray(u.docDates) ? (u.docDates as { stage: string; date: string; confidence: string }[]) : [],
          docCheckedAt: typeof u.docCheckedAt === "string" ? u.docCheckedAt : null,
          provenance: "official_notice",
        }))
    : [];

  const rawStats = isObj(raw.stats) ? raw.stats : {};
  const officialCount = Object.values(notices).filter((n) => n.provenance?.startsWith("official_notice")).length;

  return {
    generatedAt,
    lastChangeAt: iso(raw.lastChangeAt),
    contentHash: str(raw.contentHash, 40) ?? "",
    notices,
    board,
    events: Array.isArray(raw.events) ? (raw.events as Record<string, unknown>[]) : [],
    recent,
    unclassified,
    archived,
    staleOverrides: Array.isArray(raw.staleOverrides)
      ? raw.staleOverrides.filter((s): s is string => typeof s === "string")
      : [],
    stats: {
      noticesCount: Object.keys(notices).length,
      boardCount: board.length,
      eventsCount: Array.isArray(raw.events) ? raw.events.length : board.length,
      recentCount: recent.length,
      unclassifiedCount: unclassified.length,
      archivedCount: archived.length,
      officialCount: typeof rawStats.officialCount === "number" ? rawStats.officialCount : officialCount,
      curatedCount: Object.keys(notices).length - officialCount,
      staleOverridesCount: Array.isArray(raw.staleOverrides) ? raw.staleOverrides.length : 0,
    },
  };
}

export function bundledCuratedSeed(nowMs = Date.now()): CuratedData {
  const todayIso = currentIstDateIso(nowMs);
  const notices: Record<string, Notice> = {};
  for (const [slug, raw] of Object.entries(noticesJson as Record<string, unknown>)) {
    const parsed = parseNotice(slug, raw);
    if (parsed) notices[slug] = parsed;
  }
  const board = (boardJson as Milestone[])
    .map((m) => hydrateMilestone({ ...m, provenance: m.provenance || "curated" }, todayIso))
    .sort((a, b) => a.daysLeft - b.daysLeft);

  const recent = (recentJson as RecentItem[]).map((r) => ({
    ...r,
    provenance: (r.provenance || "curated") as CuratedProvenance,
  }));

  return {
    generatedAt: null,
    lastChangeAt: null,
    contentHash: "bundled",
    notices,
    board,
    events: eventsJson as Record<string, unknown>[],
    recent,
    unclassified: [],
    archived: [],
    staleOverrides: [],
    stats: {
      noticesCount: Object.keys(notices).length,
      boardCount: board.length,
      eventsCount: (eventsJson as unknown[]).length,
      recentCount: recent.length,
      unclassifiedCount: 0,
      archivedCount: 0,
      officialCount: 0,
      curatedCount: Object.keys(notices).length,
      staleOverridesCount: 0,
    },
  };
}

export function enrichFamiliesFromCurated(
  baseFamilies: Family[],
  data: CuratedData,
  todayIso = currentIstDateIso(),
): Family[] {
  const noticesByFam = new Map<string, Notice[]>();
  for (const n of Object.values(data.notices)) {
    if (!n.family) continue;
    const list = noticesByFam.get(n.family) || [];
    list.push(n);
    noticesByFam.set(n.family, list);
  }
  const boardByFam = new Map<string, Milestone[]>();
  for (const m of data.board) {
    if (!m.family) continue;
    const list = boardByFam.get(m.family) || [];
    list.push(m);
    boardByFam.set(m.family, list);
  }

  return baseFamilies.map((fam) => {
    const fNotices = noticesByFam.get(fam.id) || [];
    const fBoard = (boardByFam.get(fam.id) || []).slice().sort((a, b) => a.date.localeCompare(b.date));
    const upcomingBoard = fBoard.find((m) => m.date >= todayIso);

    const allDates = fNotices
      .flatMap((n) => n.dates)
      .sort((a, b) => a.date.localeCompare(b.date));
    const upcomingNoticeDate = allDates.find((d) => d.date >= todayIso);

    const fallbackFamDate = fam.next_date && fam.next_date >= todayIso ? fam.next_date : null;
    const nextDate = upcomingBoard?.date || upcomingNoticeDate?.date || fallbackFamDate;
    const nextStage =
      upcomingNoticeDate?.stage || (nextDate === fam.next_date ? fam.next_stage : null);
    return {
      ...fam,
      next_date: nextDate,
      next_stage: nextStage,
      notice_count: Math.max(fNotices.length, fam.notice_count),
    };
  });
}

export type CuratedState = {
  data: CuratedData;
  families: Family[];
  todayIso: string;
  origin: "bundled" | "cache" | "network";
  endpoint: SnapshotEndpoint | null;
  checkedAt: string | null;
  status: "idle" | "loading" | "ok" | "error";
  lastFetchMs: number | null;
  error: string | null;
};

export function createCuratedStore(deps: {
  url: string;
  fallbackUrl?: string | null;
  fetchImpl: typeof fetch;
  storage: Pick<Storage, "getItem" | "setItem"> | null;
  now: () => number;
  bundled: CuratedData;
  baseFamilies: Family[];
  timeoutMs?: number;
  onUpdate?: (state: CuratedState) => void;
}) {
  const allowedUrls = [deps.url, ...(deps.fallbackUrl && deps.fallbackUrl !== deps.url ? [deps.fallbackUrl] : [])];
  let cacheEntries: Record<string, CacheEntry> = {};
  let hydratedDay = currentIstDateIso(deps.now());
  let state: CuratedState = {
    data: deps.bundled,
    families: enrichFamiliesFromCurated(deps.baseFamilies, deps.bundled, hydratedDay),
    todayIso: hydratedDay,
    origin: "bundled",
    endpoint: null,
    checkedAt: deps.bundled.generatedAt,
    status: "idle",
    lastFetchMs: null,
    error: null,
  };
  const listeners = new Set<() => void>();
  let inflight: Promise<void> | null = null;

  const emit = (next: Partial<CuratedState>) => {
    state = { ...state, ...next };
    deps.onUpdate?.(state);
    listeners.forEach((l) => l());
  };

  const stamp = (d: CuratedData) => (d.generatedAt ? Date.parse(d.generatedAt) : -Infinity);

  function rehydrateForDay(data: CuratedData, dayIso: string): CuratedData {
    return {
      ...data,
      board: data.board
        .map((m) => hydrateMilestone(m, dayIso))
        .sort((a, b) => a.daysLeft - b.daysLeft),
      archived: data.archived.map((m) => hydrateMilestone(m, dayIso)),
    };
  }

  function syncDay(): boolean {
    const today = currentIstDateIso(deps.now());
    if (today === hydratedDay) return false;
    hydratedDay = today;
    const nextData = rehydrateForDay(state.data, today);
    emit({
      data: nextData,
      families: enrichFamiliesFromCurated(deps.baseFamilies, nextData, today),
      todayIso: today,
    });
    return true;
  }

  function persistEntries(nowMs: number) {
    writeCacheEnvelope(deps.storage, CURATED_CACHE_KEY, cacheEntries, allowedUrls, nowMs);
  }

  function init() {
    const nowMs = deps.now();
    const today = currentIstDateIso(nowMs);
    hydratedDay = today;
    cacheEntries = readCacheEnvelope(
      deps.storage,
      CURATED_CACHE_KEY,
      LEGACY_CURATED_CACHE_KEY,
      allowedUrls,
      deps.url,
    );

    let bestData: CuratedData | null = null;
    let bestCheckedAt: string | null = null;
    let bestEndpoint: SnapshotEndpoint | null = null;

    for (const target of allowedUrls) {
      const entry = cacheEntries[target];
      if (!entry) continue;
      const parsed = parseCurated(entry.body, { nowMs });
      if (!parsed) {
        delete cacheEntries[target];
        continue;
      }
      if (!bestData || stamp(parsed) > stamp(bestData)) {
        bestData = parsed;
        bestCheckedAt = entry.checkedAt ?? parsed.generatedAt;
        bestEndpoint = target === deps.url ? "primary" : "fallback";
      }
    }

    if (bestData && stamp(bestData) > stamp(state.data)) {
      emit({
        data: bestData,
        families: enrichFamiliesFromCurated(deps.baseFamilies, bestData, today),
        todayIso: today,
        origin: "cache",
        endpoint: bestEndpoint,
        checkedAt: bestCheckedAt,
      });
    } else if (state.todayIso !== today) {
      const nextData = rehydrateForDay(state.data, today);
      emit({
        data: nextData,
        families: enrichFamiliesFromCurated(deps.baseFamilies, nextData, today),
        todayIso: today,
      });
    }
  }

  async function tryEndpoint(target: string, endpoint: SnapshotEndpoint): Promise<void> {
    const nowMs = deps.now();
    const today = currentIstDateIso(nowMs);
    const cached = cacheEntries[target];
    const cachedParsed = cached ? parseCurated(cached.body, { nowMs }) : null;
    const ifNoneMatch = cachedParsed && cached?.etag ? cached.etag : null;

    const reply = await fetchSnapshot(target, deps.fetchImpl, deps.timeoutMs ?? CURATED_FETCH_TIMEOUT_MS, {
      maxBytes: MAX_CURATED_BYTES,
      ifNoneMatch,
      nowMs,
    });

    if (reply.kind === "not-modified") {
      if (!cached || !cachedParsed || !ifNoneMatch) {
        throw new Error("304 without cached curated snapshot");
      }
      const nextCheckedAt = reply.checkedAt ?? cached.checkedAt ?? cachedParsed.generatedAt;
      const nextEtag = reply.etag ?? cached.etag;
      cacheEntries[target] = { etag: nextEtag, checkedAt: nextCheckedAt, body: cached.body };
      persistEntries(nowMs);

      const dayChanged = today !== hydratedDay;
      if (stamp(cachedParsed) >= stamp(state.data)) {
        const useData = state.origin === "bundled" ? cachedParsed : state.data;
        const nextData = dayChanged ? rehydrateForDay(useData, today) : useData;
        hydratedDay = today;
        emit({
          data: nextData,
          families: enrichFamiliesFromCurated(deps.baseFamilies, nextData, today),
          todayIso: today,
          origin: state.origin === "bundled" ? "cache" : state.origin,
          endpoint,
          checkedAt: nextCheckedAt,
          status: "ok",
          lastFetchMs: nowMs,
          error: null,
        });
      } else if (dayChanged) {
        hydratedDay = today;
        const nextData = rehydrateForDay(state.data, today);
        emit({
          data: nextData,
          families: enrichFamiliesFromCurated(deps.baseFamilies, nextData, today),
          todayIso: today,
          status: "ok",
          lastFetchMs: nowMs,
          error: null,
        });
      } else {
        emit({ status: "ok", lastFetchMs: nowMs, error: null });
      }
      return;
    }

    const parsed = parseCurated(reply.raw, { nowMs });
    if (!parsed) throw new Error("curated response failed validation");
    const effectiveCheckedAt = reply.checkedAt ?? parsed.generatedAt;

    if (stamp(parsed) >= stamp(state.data)) {
      hydratedDay = today;
      cacheEntries[target] = { etag: reply.etag, checkedAt: effectiveCheckedAt, body: reply.raw };
      persistEntries(nowMs);
      emit({
        data: parsed,
        families: enrichFamiliesFromCurated(deps.baseFamilies, parsed, today),
        todayIso: today,
        origin: "network",
        endpoint,
        checkedAt: effectiveCheckedAt,
        status: "ok",
        lastFetchMs: nowMs,
        error: null,
      });
    } else {
      const dayChanged = today !== hydratedDay;
      if (dayChanged) {
        hydratedDay = today;
        const nextData = rehydrateForDay(state.data, today);
        emit({
          data: nextData,
          families: enrichFamiliesFromCurated(deps.baseFamilies, nextData, today),
          todayIso: today,
          status: "ok",
          lastFetchMs: nowMs,
          error: null,
        });
      } else {
        emit({ status: "ok", lastFetchMs: nowMs, error: null });
      }
    }
  }

  async function refresh(): Promise<void> {
    if (inflight) return inflight;
    emit({ status: "loading" });
    inflight = (async () => {
      try {
        try {
          await tryEndpoint(deps.url, "primary");
        } catch (primaryErr) {
          if (deps.fallbackUrl && deps.fallbackUrl !== deps.url) {
            await tryEndpoint(deps.fallbackUrl, "fallback");
          } else {
            throw primaryErr;
          }
        }
      } catch (e) {
        syncDay();
        emit({ status: "error", error: e instanceof Error ? e.message : "unknown error" });
      } finally {
        inflight = null;
      }
    })();
    return inflight;
  }

  return {
    getSnapshot: () => state,
    subscribe(listener: () => void) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    init,
    refresh,
    syncDay,
  };
}

export const BUNDLED_FAMILIES = familiesJson as Family[];
