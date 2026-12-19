/**
 * Live data layer.
 *
 * Reads `live.json` from the Cloudflare Worker edge (primary, conditional GET with semantic ETag +
 * X-JobDedo-Checked-At heartbeat) and falls back cleanly to GitHub Pages when the Worker is unavailable.
 *
 * Guarantees:
 *  - every field is validated; invalid notices are dropped individually, an invalid document is rejected whole
 *  - URLs must be http(s) without credentials (no javascript:, no data:)
 *  - timeout + UTF-8 byte cap bound every request; failures keep whatever data is already on screen
 *  - per-URL ETag/checkedAt/body caching (never sends one endpoint's ETag to the other)
 *  - the newest of {bundled snapshot, last good cache, network} always wins; future timestamps are refused
 *  - freshness is computed from the publisher's own timestamp, so the UI can never claim "updated" falsely
 */
import { useEffect, useState, useSyncExternalStore } from "react";
import fallbackJson from "../data/generated/live.fallback.json";
import bundledNewsJson from "../data/news-feed.json";

export const DEFAULT_LIVE_URL = "https://thezomibiefapper.github.io/JobDedo/live.json";
export const CACHE_KEY = "jobdedo.live.v2";
export const LEGACY_CACHE_KEY = "jobdedo.live.v1";
export const MAX_BYTES = 1_800_000;
export const FETCH_TIMEOUT_MS = 8_000;
export const VISIBLE_POLL_MS = 60_000;
export const HIDDEN_POLL_MS = 5 * 60_000;
export const VISIBILITY_DEBOUNCE_MS = 30_000;
export const REFRESH_EVERY_MS = VISIBLE_POLL_MS;
const FUTURE_TOLERANCE_MS = 60 * 60_000;
const MAX_ETAG_LENGTH = 256;

const utf8Encoder = new TextEncoder();

export type SourceState = "ok" | "failing" | "degraded" | "pending" | "discovery" | "paused";
export type NoticeKind = "notification" | "admit_card" | "result" | "answer_key" | "corrigendum" | "other";
export type SnapshotEndpoint = "primary" | "fallback";
const SOURCE_STATES: readonly SourceState[] = ["ok", "failing", "degraded", "pending", "discovery", "paused"];
const NOTICE_KINDS: readonly NoticeKind[] = ["notification", "admit_card", "result", "answer_key", "corrigendum", "other"];
const NEWS_STATUSES = ["TRIPLE_VERIFIED", "DOUBLE_VERIFIED"] as const;

export interface LiveSource {
  id: string;
  status: SourceState;
  lastAttemptAt: string | null;
  lastSuccessAt: string | null;
  lastChangeAt: string | null;
  consecutiveFailures: number;
  itemsSeen: number;
}

export interface LiveNotice {
  id: string;
  sourceId: string;
  sourceName: string;
  title: string;
  url: string;
  kind: NoticeKind;
  publishedOn: string | null;
  firstSeenAt: string;
  lastSeenAt: string;
  backfill: boolean;
  relaxedTls: boolean;
  /** Dates read from the notice's own document (PDF/page). Never guessed; see scripts/pipeline/detail.py. */
  docDates: DocDate[];
  vacancies: string | null;
  revision: boolean;
}

export type DocStage = "application_start" | "application_end" | "exam" | "admit_card" | "result" | "answer_key";
export interface DocDate {
  stage: DocStage;
  date: string;
  confidence: "official" | "reported" | "expected";
}
const DOC_STAGES: readonly DocStage[] = ["application_start", "application_end", "exam", "admit_card", "result", "answer_key"];
export const DOC_STAGE_LABEL: Record<DocStage, string> = {
  application_start: "Apply from", application_end: "Apply by", exam: "Exam", admit_card: "Admit card", result: "Result", answer_key: "Answer key",
};

function parseDocDates(raw: unknown): DocDate[] {
  if (!Array.isArray(raw)) return [];
  const out: DocDate[] = [];
  for (const d of raw.slice(0, 12)) {
    if (!isObj(d) || !DOC_STAGES.includes(d.stage as DocStage) || typeof d.date !== "string" || !DATE_ONLY.test(d.date)) continue;
    if (Number.isNaN(Date.parse(d.date + "T00:00:00Z"))) continue;
    const confidence = d.confidence === "official" || d.confidence === "reported" || d.confidence === "expected" ? d.confidence : "reported";
    out.push({ stage: d.stage as DocStage, date: d.date, confidence });
  }
  return out;
}

export interface NewsItem {
  id: string;
  title: string;
  category: string;
  conductingBody: string;
  officialDomain: string;
  officialUrl: string;
  discoveredOn: string[];
  googleCrossChecked: boolean;
  googleEvidenceTitle?: string;
  officialPortalLive: boolean;
  verificationStatus: string;
  checkedAt: string;
  firstSeenAt?: string;
  lastVerifiedAt?: string;
  carried?: boolean;
}

export interface LiveStats {
  sourcesTotal: number;
  sourcesOk: number;
  sourcesFailing: number;
  sourcesDegraded: number;
  sourcesPending: number;
  noticesTotal: number;
  newLast24h: number;
  newsItems: number;
}

export interface LiveData {
  /** UTC ISO timestamp of the last successful pipeline run, or null for the never-updated bundled seed. */
  generatedAt: string | null;
  lastChangeAt: string | null;
  contentHash: string;
  stats: LiveStats;
  notices: LiveNotice[];
  sources: Record<string, LiveSource>;
  news: { lastCheckedIst: string; items: NewsItem[] };
}

// ------------------------------------------------------------------------------------------ validation
const ISO_Z = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/;
const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/;

const isObj = (v: unknown): v is Record<string, unknown> => typeof v === "object" && v !== null && !Array.isArray(v);
const str = (v: unknown, max = 400): string | null => (typeof v === "string" && v.trim() ? v.trim().slice(0, max) : null);
const num = (v: unknown): number => (typeof v === "number" && Number.isFinite(v) && v >= 0 ? Math.floor(v) : 0);
const iso = (v: unknown): string | null => {
  if (typeof v !== "string" || !ISO_Z.test(v)) return null;
  const ms = Date.parse(v);
  if (Number.isNaN(ms)) return null;
  return new Date(ms).toISOString().replace(/\.\d{3}Z$/, "Z") === v ? v : null;
};

export function validCheckedAtHeader(raw: string | null | undefined, nowMs: number): string | null {
  const cleaned = raw?.trim();
  if (!cleaned || !iso(cleaned)) return null;
  if (Date.parse(cleaned) > nowMs + FUTURE_TOLERANCE_MS) return null;
  return cleaned;
}

function cleanEtagHeader(raw: string | null | undefined): string | null {
  const cleaned = raw?.trim();
  if (!cleaned || cleaned.length > MAX_ETAG_LENGTH) return null;
  return cleaned;
}

/** http(s) only, no credentials. Returns the normalised URL or null. */
export function safeUrl(value: unknown): string | null {
  if (typeof value !== "string" || value.length > 2048) return null;
  try {
    const u = new URL(value);
    if ((u.protocol !== "https:" && u.protocol !== "http:") || u.username || u.password) return null;
    return u.toString();
  } catch {
    return null;
  }
}

function parseNotice(raw: unknown): LiveNotice | null {
  if (!isObj(raw)) return null;
  const url = safeUrl(raw.url);
  const id = str(raw.id, 64);
  const title = str(raw.title, 300);
  const sourceId = str(raw.sourceId, 64);
  const firstSeenAt = iso(raw.firstSeenAt);
  if (!url || !id || !title || !sourceId || !firstSeenAt) return null;
  const kind = NOTICE_KINDS.includes(raw.kind as NoticeKind) ? (raw.kind as NoticeKind) : "other";
  const published = typeof raw.publishedOn === "string" && DATE_ONLY.test(raw.publishedOn) ? raw.publishedOn : null;
  return {
    id, sourceId, title, url, kind,
    sourceName: str(raw.sourceName, 120) ?? sourceId,
    publishedOn: published,
    firstSeenAt,
    lastSeenAt: iso(raw.lastSeenAt) ?? firstSeenAt,
    backfill: raw.backfill === true,
    relaxedTls: raw.integrity === "relaxed-tls",
    docDates: parseDocDates(raw.docDates),
    vacancies: isObj(raw.docInfo) ? str(raw.docInfo.vacancies, 40) : null,
    revision: isObj(raw.docInfo) && raw.docInfo.revision === true,
  };
}

function parseSource(raw: unknown): LiveSource | null {
  if (!isObj(raw)) return null;
  const id = str(raw.id, 64);
  if (!id || !SOURCE_STATES.includes(raw.status as SourceState)) return null;
  return {
    id, status: raw.status as SourceState,
    lastAttemptAt: iso(raw.lastAttemptAt), lastSuccessAt: iso(raw.lastSuccessAt), lastChangeAt: iso(raw.lastChangeAt),
    consecutiveFailures: num(raw.consecutiveFailures), itemsSeen: num(raw.itemsSeen),
  };
}

function parseNewsItem(raw: unknown): NewsItem | null {
  if (!isObj(raw)) return null;
  const officialUrl = safeUrl(raw.officialUrl ?? raw.official_url);
  const id = str(raw.id, 120);
  const title = str(raw.title, 300);
  const category = str(raw.category, 60);
  const body = str(raw.conductingBody, 80);
  const status = typeof raw.verificationStatus === "string" ? raw.verificationStatus : "";
  if (!officialUrl || !id || !title || !category || !body || !(NEWS_STATUSES as readonly string[]).includes(status)) return null;
  let domain = str(raw.officialDomain, 120);
  if (!domain) domain = new URL(officialUrl).hostname;
  return {
    id, title, category, conductingBody: body, officialDomain: domain, officialUrl,
    discoveredOn: Array.isArray(raw.discoveredOn) ? raw.discoveredOn.map((x) => str(x, 40)).filter((x): x is string => !!x).slice(0, 6) : [],
    googleCrossChecked: raw.googleCrossChecked === true,
    googleEvidenceTitle: str(raw.googleEvidenceTitle, 160) ?? undefined,
    officialPortalLive: raw.officialPortalLive === true,
    verificationStatus: status,
    checkedAt: str(raw.checkedAt, 40) ?? "",
    firstSeenAt: iso(raw.firstSeenAt) ?? undefined,
    lastVerifiedAt: iso(raw.lastVerifiedAt) ?? undefined,
    carried: raw.carried === true,
  };
}

export interface ParseOptions {
  /** The bundled seed legitimately has no timestamp yet. */
  allowNullTimestamp?: boolean;
  nowMs?: number;
}

/** Validate an untrusted `live.json`. Returns null when the document as a whole cannot be trusted. */
export function parseLive(raw: unknown, opts: ParseOptions = {}): LiveData | null {
  if (!isObj(raw) || raw.schemaVersion !== 1) return null;
  const nowMs = opts.nowMs ?? Date.now();
  const generatedAt = iso(raw.generatedAt);
  if (!generatedAt && !(opts.allowNullTimestamp && raw.generatedAt === null)) return null;
  if (generatedAt && Date.parse(generatedAt) > nowMs + FUTURE_TOLERANCE_MS) return null; // refuse "future" data
  if (!Array.isArray(raw.notices) || !Array.isArray(raw.sources)) return null;

  const notices: LiveNotice[] = [];
  const seen = new Set<string>();
  let rejected = 0;
  for (const item of raw.notices.slice(0, 600)) {
    const n = parseNotice(item);
    if (!n || seen.has(n.id)) {
      rejected += 1;
      continue;
    }
    seen.add(n.id);
    notices.push(n);
  }
  if (raw.notices.length >= 6 && rejected > raw.notices.length / 2) return null; // mostly garbage: distrust all of it

  const sources: Record<string, LiveSource> = {};
  for (const item of raw.sources.slice(0, 400)) {
    const s = parseSource(item);
    if (s) sources[s.id] = s;
  }
  if (raw.sources.length > 0 && Object.keys(sources).length === 0) return null;

  const newsRaw = isObj(raw.news) ? raw.news : null;
  const newsItems = newsRaw && Array.isArray(newsRaw.items) ? newsRaw.items.slice(0, 80).map(parseNewsItem).filter((x): x is NewsItem => !!x) : [];
  const rawStats = isObj(raw.stats) ? raw.stats : {};
  const stats: LiveStats = {
    sourcesTotal: num(rawStats.sourcesTotal), sourcesOk: num(rawStats.sourcesOk), sourcesFailing: num(rawStats.sourcesFailing),
    sourcesDegraded: num(rawStats.sourcesDegraded), sourcesPending: num(rawStats.sourcesPending),
    noticesTotal: notices.length, newLast24h: num(rawStats.newLast24h), newsItems: newsItems.length,
  };
  return {
    generatedAt,
    lastChangeAt: iso(raw.lastChangeAt),
    contentHash: str(raw.contentHash, 40) ?? "",
    stats,
    notices: notices.sort((a, b) => (b.publishedOn ?? b.firstSeenAt.slice(0, 10)).localeCompare(a.publishedOn ?? a.firstSeenAt.slice(0, 10)) || b.firstSeenAt.localeCompare(a.firstSeenAt)),
    sources,
    news: { lastCheckedIst: newsRaw ? (str(newsRaw.lastCheckedIst, 40) ?? "") : "", items: newsItems },
  };
}

export type BadgeTone = "ok" | "warn" | "bad" | "idle" | "off";

/** What to show for a source row. "Healthy" is only ever shown when the pipeline really saw it succeed. */
export function sourceBadge(state: SourceState | undefined, tier: number, enabled: boolean): { text: string; tone: BadgeTone } {
  if (!enabled) return { text: "Paused", tone: "off" };
  if (tier !== 1) return { text: "Cross-check only", tone: "idle" };
  switch (state) {
    case "ok": return { text: "Healthy", tone: "ok" };
    case "failing": return { text: "Retrying", tone: "warn" };
    case "degraded": return { text: "Degraded", tone: "bad" };
    case "paused": return { text: "Paused", tone: "off" };
    case "discovery": return { text: "Cross-check only", tone: "idle" };
    default: return { text: "Not scanned yet", tone: "idle" };
  }
}

export const NOTICE_KIND_LABEL: Record<NoticeKind, string> = {
  notification: "Notification", admit_card: "Admit card", result: "Result", answer_key: "Answer key", corrigendum: "Corrigendum", other: "Notice",
};

// ------------------------------------------------------------------------------------------ freshness
export type Freshness = { state: "fresh" | "delayed" | "stale" | "unknown"; ageMinutes: number | null; label: string };

export function relativeTime(isoTs: string | null, nowMs: number): string {
  if (!isoTs) return "never";
  const diffMin = Math.max(0, Math.round((nowMs - Date.parse(isoTs)) / 60_000));
  if (diffMin < 1) return "just now";
  if (diffMin < 60) return `${diffMin} min ago`;
  const h = Math.floor(diffMin / 60);
  if (h < 48) return `${h} h ago`;
  return `${Math.floor(h / 24)} days ago`;
}

/** fresh <= 15m (fast lane + Worker heartbeat), delayed <= 60m, stale beyond that. */
export function freshness(checkedAt: string | null, nowMs: number): Freshness {
  if (!checkedAt || !iso(checkedAt)) {
    return { state: "unknown", ageMinutes: null, label: "waiting for the first automatic update" };
  }
  const age = Math.max(0, Math.round((nowMs - Date.parse(checkedAt)) / 60_000));
  const label = relativeTime(checkedAt, nowMs);
  if (age <= 15) return { state: "fresh", ageMinutes: age, label };
  if (age <= 60) return { state: "delayed", ageMinutes: age, label };
  return { state: "stale", ageMinutes: age, label };
}

/** "2027-01-20" -> "20 Jan 2027" (the date is already an IST calendar date; no timezone maths). */
export function formatDay(day: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(day);
  if (!m) return day;
  const names = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  return `${Number(m[3])} ${names[Number(m[2]) - 1] ?? m[2]} ${m[1]}`;
}

export function formatIst(isoTs: string | null): string {
  if (!isoTs) return "not yet";
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Asia/Kolkata", day: "2-digit", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit", hour12: false,
  }).formatToParts(new Date(isoTs));
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? "";
  return `${get("day")} ${get("month")} ${get("year")}, ${get("hour")}:${get("minute")} IST`;
}

// ------------------------------------------------------------------------------------------ conditional fetch
export type SnapshotFetchResult =
  | { kind: "ok"; raw: unknown; etag: string | null; checkedAt: string | null; generatedAtFromHeader: string | null }
  | { kind: "not-modified"; etag: string | null; checkedAt: string | null };

async function readTextBounded(res: Response, maxBytes: number): Promise<string> {
  const body = (res as { body?: ReadableStream<Uint8Array> | null }).body;
  if (body && typeof body.getReader === "function") {
    const reader = body.getReader();
    const decoder = new TextDecoder("utf-8");
    let total = 0;
    let out = "";
    try {
      for (;;) {
        const { done, value } = await reader.read();
        if (done) break;
        if (value) {
          total += value.byteLength;
          if (total > maxBytes) {
            await reader.cancel().catch(() => {});
            throw new Error("response too large");
          }
          out += decoder.decode(value, { stream: true });
        }
      }
      out += decoder.decode();
      return out;
    } finally {
      reader.releaseLock();
    }
  }
  const text = await res.text();
  if (utf8Encoder.encode(text).byteLength > maxBytes) {
    throw new Error("response too large");
  }
  return text;
}

export async function fetchSnapshot(
  url: string,
  fetchImpl: typeof fetch,
  timeoutMs: number,
  options: { maxBytes?: number; ifNoneMatch?: string | null; nowMs?: number } = {},
): Promise<SnapshotFetchResult> {
  const maxBytes = options.maxBytes ?? MAX_BYTES;
  const nowMs = options.nowMs ?? Date.now();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const headers: Record<string, string> = { Accept: "application/json" };
  const inm = cleanEtagHeader(options.ifNoneMatch);
  if (inm) headers["If-None-Match"] = inm;

  try {
    const res = await fetchImpl(url, {
      signal: controller.signal,
      cache: "no-cache",
      credentials: "omit",
      referrerPolicy: "no-referrer",
      headers,
    });
    const etag = cleanEtagHeader(res.headers?.get?.("etag"));
    const checkedAt = validCheckedAtHeader(res.headers?.get?.("x-jobdedo-checked-at"), nowMs);
    if (res.status === 304) {
      return { kind: "not-modified", etag: etag ?? inm, checkedAt };
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const declaredRaw = res.headers?.get?.("content-length");
    if (declaredRaw) {
      const declared = Number(declaredRaw);
      if (Number.isFinite(declared) && declared > maxBytes) throw new Error("response too large");
    }
    const text = await readTextBounded(res, maxBytes);
    const generatedAtFromHeader = validCheckedAtHeader(res.headers?.get?.("x-jobdedo-generated-at"), nowMs);
    return { kind: "ok", raw: JSON.parse(text), etag, checkedAt, generatedAtFromHeader };
  } finally {
    clearTimeout(timer);
  }
}

export async function fetchLiveJson(
  url: string,
  fetchImpl: typeof fetch,
  timeoutMs: number,
  fallbackUrl?: string | null,
): Promise<unknown> {
  try {
    const res = await fetchSnapshot(url, fetchImpl, timeoutMs, { maxBytes: MAX_BYTES });
    if (res.kind !== "ok") throw new Error("unexpected 304 without cache");
    return res.raw;
  } catch (err) {
    if (fallbackUrl && fallbackUrl !== url) {
      const res = await fetchSnapshot(fallbackUrl, fetchImpl, timeoutMs, { maxBytes: MAX_BYTES });
      if (res.kind !== "ok") throw new Error("unexpected 304 without cache");
      return res.raw;
    }
    throw err;
  }
}

// ------------------------------------------------------------------------------------------ cache envelope
export interface CacheEntry {
  etag: string | null;
  checkedAt: string | null;
  body: unknown;
}

interface CacheEnvelopeV2 {
  v: 2;
  savedAt: string;
  entries: Record<string, CacheEntry>;
}

export function readCacheEnvelope(
  storage: Pick<Storage, "getItem" | "setItem"> | null,
  key: string,
  legacyKey: string,
  allowedUrls: string[],
  defaultUrl: string,
): Record<string, CacheEntry> {
  const allowed = new Set(allowedUrls.filter(Boolean));
  try {
    const rawV2 = storage?.getItem(key);
    if (rawV2) {
      const parsed = JSON.parse(rawV2) as Partial<CacheEnvelopeV2>;
      if (parsed && parsed.v === 2 && isObj(parsed.entries)) {
        const out: Record<string, CacheEntry> = {};
        for (const [entryUrl, entry] of Object.entries(parsed.entries)) {
          if (!allowed.has(entryUrl) || !isObj(entry) || entry.body === undefined) continue;
          out[entryUrl] = {
            etag: cleanEtagHeader(typeof entry.etag === "string" ? entry.etag : null),
            checkedAt: iso(entry.checkedAt),
            body: entry.body,
          };
        }
        return out;
      }
    }
    const rawLegacy = storage?.getItem(legacyKey);
    if (rawLegacy) {
      const legacyBody = JSON.parse(rawLegacy);
      if (isObj(legacyBody)) {
        return {
          [defaultUrl]: {
            etag: null,
            checkedAt: iso(legacyBody.generatedAt),
            body: legacyBody,
          },
        };
      }
    }
  } catch {
    return {};
  }
  return {};
}

export function writeCacheEnvelope(
  storage: Pick<Storage, "getItem" | "setItem"> | null,
  key: string,
  entries: Record<string, CacheEntry>,
  allowedUrls: string[],
  nowMs: number,
): void {
  const allowed = new Set(allowedUrls.filter(Boolean));
  const bounded: Record<string, CacheEntry> = {};
  for (const [entryUrl, entry] of Object.entries(entries)) {
    if (!allowed.has(entryUrl)) continue;
    bounded[entryUrl] = entry;
  }
  const envelope: CacheEnvelopeV2 = {
    v: 2,
    savedAt: new Date(nowMs).toISOString().replace(/\.\d{3}Z$/, "Z"),
    entries: bounded,
  };
  try {
    storage?.setItem(key, JSON.stringify(envelope));
  } catch {
    /* storage full or blocked: the cache is only an optimisation */
  }
}

// ------------------------------------------------------------------------------------------ the store
export type LoadStatus = "idle" | "loading" | "ok" | "error";
export interface LiveState {
  data: LiveData;
  origin: "bundled" | "cache" | "network";
  endpoint: SnapshotEndpoint | null;
  checkedAt: string | null;
  status: LoadStatus;
  lastFetchMs: number | null;
  error: string | null;
}

export interface StoreDeps {
  url: string;
  fallbackUrl?: string | null;
  fetchImpl: typeof fetch;
  storage: Pick<Storage, "getItem" | "setItem"> | null;
  now: () => number;
  bundled: LiveData;
  timeoutMs?: number;
}

const stamp = (d: LiveData) => (d.generatedAt ? Date.parse(d.generatedAt) : -Infinity);

export function bundledSeed(nowMs: number = Date.now()): LiveData {
  const base = parseLive(fallbackJson, { allowNullTimestamp: true, nowMs });
  const news = parseLive({ schemaVersion: 1, generatedAt: null, notices: [], sources: [{ id: "x", status: "ok" }], news: bundledNewsJson }, { allowNullTimestamp: true, nowMs });
  const empty: LiveData = {
    generatedAt: null, lastChangeAt: null, contentHash: "", notices: [], sources: {}, news: { lastCheckedIst: "", items: [] },
    stats: { sourcesTotal: 0, sourcesOk: 0, sourcesFailing: 0, sourcesDegraded: 0, sourcesPending: 0, noticesTotal: 0, newLast24h: 0, newsItems: 0 },
  };
  const seed = base ?? empty;
  return { ...seed, news: news?.news ?? seed.news, stats: { ...seed.stats, newsItems: (news?.news.items.length ?? 0) } };
}

export function createLiveStore(deps: StoreDeps) {
  const allowedUrls = [deps.url, ...(deps.fallbackUrl && deps.fallbackUrl !== deps.url ? [deps.fallbackUrl] : [])];
  let cacheEntries: Record<string, CacheEntry> = {};
  let state: LiveState = {
    data: deps.bundled,
    origin: "bundled",
    endpoint: null,
    checkedAt: deps.bundled.generatedAt,
    status: "idle",
    lastFetchMs: null,
    error: null,
  };
  const listeners = new Set<() => void>();
  let inflight: Promise<void> | null = null;
  const emit = (next: Partial<LiveState>) => {
    state = { ...state, ...next };
    listeners.forEach((l) => l());
  };

  function persistEntries(nowMs: number) {
    writeCacheEnvelope(deps.storage, CACHE_KEY, cacheEntries, allowedUrls, nowMs);
  }

  function init() {
    const nowMs = deps.now();
    cacheEntries = readCacheEnvelope(deps.storage, CACHE_KEY, LEGACY_CACHE_KEY, allowedUrls, deps.url);
    let bestData: LiveData | null = null;
    let bestCheckedAt: string | null = null;
    let bestEndpoint: SnapshotEndpoint | null = null;

    for (const target of allowedUrls) {
      const entry = cacheEntries[target];
      if (!entry) continue;
      const parsed = parseLive(entry.body, { nowMs });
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
        origin: "cache",
        endpoint: bestEndpoint,
        checkedAt: bestCheckedAt,
      });
    }
  }

  async function tryEndpoint(target: string, endpoint: SnapshotEndpoint): Promise<void> {
    const nowMs = deps.now();
    const cached = cacheEntries[target];
    const cachedParsed = cached ? parseLive(cached.body, { nowMs }) : null;
    const ifNoneMatch = cachedParsed && cached?.etag ? cached.etag : null;

    const reply = await fetchSnapshot(target, deps.fetchImpl, deps.timeoutMs ?? FETCH_TIMEOUT_MS, {
      maxBytes: MAX_BYTES,
      ifNoneMatch,
      nowMs,
    });

    if (reply.kind === "not-modified") {
      if (!cached || !cachedParsed || !ifNoneMatch) {
        throw new Error("304 without cached snapshot");
      }
      const nextCheckedAt = reply.checkedAt ?? cached.checkedAt ?? cachedParsed.generatedAt;
      const nextEtag = reply.etag ?? cached.etag;
      cacheEntries[target] = { etag: nextEtag, checkedAt: nextCheckedAt, body: cached.body };
      persistEntries(nowMs);
      if (stamp(cachedParsed) >= stamp(state.data)) {
        emit({
          data: state.origin === "bundled" ? cachedParsed : state.data,
          origin: state.origin === "bundled" ? "cache" : state.origin,
          endpoint,
          checkedAt: nextCheckedAt,
          status: "ok",
          lastFetchMs: nowMs,
          error: null,
        });
      } else {
        emit({ status: "ok", lastFetchMs: nowMs, error: null });
      }
      return;
    }

    const parsed = parseLive(reply.raw, { nowMs });
    if (!parsed) throw new Error("response failed validation");
    const effectiveCheckedAt = reply.checkedAt ?? parsed.generatedAt;

    if (stamp(parsed) >= stamp(state.data)) {
      cacheEntries[target] = { etag: reply.etag, checkedAt: effectiveCheckedAt, body: reply.raw };
      persistEntries(nowMs);
      emit({
        data: parsed,
        origin: "network",
        endpoint,
        checkedAt: effectiveCheckedAt,
        status: "ok",
        lastFetchMs: nowMs,
        error: null,
      });
    } else {
      // Server returned an older body than what we hold: keep the newer current data and its checkedAt/origin.
      emit({ status: "ok", lastFetchMs: nowMs, error: null });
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
  };
}

// ------------------------------------------------------------------------------------------ React glue
let singleton: ReturnType<typeof createLiveStore> | null = null;
let timerStarted = false;

function getStore() {
  if (!singleton) {
    const envUrl = (import.meta as { env?: Record<string, string | undefined> }).env?.VITE_LIVE_DATA_URL;
    let storage: Storage | null = null;
    try {
      storage = typeof localStorage !== "undefined" ? localStorage : null;
    } catch {
      storage = null; // blocked by privacy settings
    }
    singleton = createLiveStore({
      url: envUrl || DEFAULT_LIVE_URL,
      fallbackUrl: envUrl && envUrl !== DEFAULT_LIVE_URL ? DEFAULT_LIVE_URL : null,
      fetchImpl: (...args) => fetch(...args),
      storage,
      now: () => Date.now(),
      bundled: bundledSeed(),
    });
    singleton.init();
  }
  return singleton;
}

export function shouldPollNow(
  visibilityState: string,
  lastFetchMs: number | null,
  nowMs: number,
  hiddenPollMs: number = HIDDEN_POLL_MS,
): boolean {
  if (visibilityState !== "hidden") return true;
  return lastFetchMs === null || nowMs - lastFetchMs >= hiddenPollMs;
}

function startPolling(store: ReturnType<typeof createLiveStore>) {
  if (timerStarted || typeof window === "undefined") return;
  timerStarted = true;
  void store.refresh();
  window.setInterval(() => {
    const vis = typeof document === "undefined" ? "visible" : document.visibilityState;
    if (shouldPollNow(vis, store.getSnapshot().lastFetchMs, Date.now(), HIDDEN_POLL_MS)) {
      void store.refresh();
    }
  }, VISIBLE_POLL_MS);
  document.addEventListener("visibilitychange", () => {
    const s = store.getSnapshot();
    if (
      document.visibilityState === "visible" &&
      (!s.lastFetchMs || Date.now() - s.lastFetchMs > VISIBILITY_DEBOUNCE_MS)
    ) {
      void store.refresh();
    }
  });
}

export function useLiveData() {
  const store = getStore();
  const state = useSyncExternalStore(store.subscribe, store.getSnapshot, store.getSnapshot);
  useEffect(() => startPolling(store), [store]);
  const nowMs = useNow();
  const effectiveCheckedAt = state.checkedAt ?? state.data.generatedAt;
  return {
    ...state,
    checkedAt: effectiveCheckedAt,
    nowMs,
    freshness: freshness(effectiveCheckedAt, nowMs),
    refresh: store.refresh,
  };
}

/** Re-render every minute so "12 min ago" labels never go stale on screen. */
export function useNow(intervalMs = 60_000): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), intervalMs);
    return () => window.clearInterval(id);
  }, [intervalMs]);
  return now;
}
