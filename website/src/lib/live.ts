/**
 * Live data layer.
 *
 * The hourly GitHub Action publishes `live.json` (news + latest official notices + per-source health) to a
 * static host. This module loads it in the browser and makes sure a bad, slow, huge or malicious response can
 * never break the site:
 *
 *  - every field is validated; invalid notices are dropped individually, an invalid document is rejected whole
 *  - URLs must be http(s) without credentials (no javascript:, no data:)
 *  - a timeout + size cap bound the request; failures keep whatever data is already on screen
 *  - the newest of {bundled snapshot, last good cache, network} always wins; future timestamps are refused
 *  - freshness is computed from the publisher's own timestamp, so the UI can never claim "updated" falsely
 */
import { useEffect, useState, useSyncExternalStore } from "react";
import fallbackJson from "../data/generated/live.fallback.json";
import bundledNewsJson from "../data/news-feed.json";

export const DEFAULT_LIVE_URL = "https://thezomibiefapper.github.io/JobDedo/live.json";
export const CACHE_KEY = "jobdedo.live.v1";
export const MAX_BYTES = 2_000_000;
export const FETCH_TIMEOUT_MS = 8_000;
export const REFRESH_EVERY_MS = 10 * 60_000;
const FUTURE_TOLERANCE_MS = 60 * 60_000;

export type SourceState = "ok" | "failing" | "degraded" | "pending" | "discovery" | "paused";
export type NoticeKind = "notification" | "admit_card" | "result" | "answer_key" | "corrigendum" | "other";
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
const iso = (v: unknown): string | null => (typeof v === "string" && ISO_Z.test(v) && !Number.isNaN(Date.parse(v)) ? v : null);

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

/** fresh <= 3h (the pipeline runs hourly), delayed <= 12h, stale beyond that. */
export function freshness(generatedAt: string | null, nowMs: number): Freshness {
  if (!generatedAt) return { state: "unknown", ageMinutes: null, label: "waiting for the first automatic update" };
  const age = Math.max(0, Math.round((nowMs - Date.parse(generatedAt)) / 60_000));
  const label = relativeTime(generatedAt, nowMs);
  if (age <= 180) return { state: "fresh", ageMinutes: age, label };
  if (age <= 720) return { state: "delayed", ageMinutes: age, label };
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

// ------------------------------------------------------------------------------------------ the store
export type LoadStatus = "idle" | "loading" | "ok" | "error";
export interface LiveState {
  data: LiveData;
  origin: "bundled" | "cache" | "network";
  status: LoadStatus;
  lastFetchMs: number | null;
  error: string | null;
}

export interface StoreDeps {
  url: string;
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

export async function fetchLiveJson(
  url: string,
  fetchImpl: typeof fetch,
  timeoutMs: number,
  fallbackUrl?: string | null,
): Promise<unknown> {
  const attempt = async (target: string) => {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const res = await fetchImpl(target, {
        signal: controller.signal, cache: "no-cache", credentials: "omit", referrerPolicy: "no-referrer",
        headers: { Accept: "application/json" },
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const declared = Number(res.headers?.get?.("content-length") ?? 0);
      if (declared > MAX_BYTES) throw new Error("response too large");
      const text = await res.text();
      if (text.length > MAX_BYTES) throw new Error("response too large");
      return JSON.parse(text);
    } finally {
      clearTimeout(timer);
    }
  };
  try {
    return await attempt(url);
  } catch (err) {
    if (fallbackUrl && fallbackUrl !== url) {
      return await attempt(fallbackUrl);
    }
    throw err;
  }
}

export function createLiveStore(deps: StoreDeps & { fallbackUrl?: string | null }) {
  let state: LiveState = { data: deps.bundled, origin: "bundled", status: "idle", lastFetchMs: null, error: null };
  const listeners = new Set<() => void>();
  let inflight: Promise<void> | null = null;
  const emit = (next: Partial<LiveState>) => {
    state = { ...state, ...next };
    listeners.forEach((l) => l());
  };

  function readCache(): LiveData | null {
    try {
      const raw = deps.storage?.getItem(CACHE_KEY);
      return raw ? parseLive(JSON.parse(raw), { nowMs: deps.now() }) : null;
    } catch {
      return null;
    }
  }
  function writeCache(raw: unknown) {
    try {
      deps.storage?.setItem(CACHE_KEY, JSON.stringify(raw));
    } catch {
      /* storage full or blocked: the cache is only an optimisation */
    }
  }

  function init() {
    const cached = readCache();
    if (cached && stamp(cached) > stamp(state.data)) emit({ data: cached, origin: "cache" });
  }

  async function refresh(): Promise<void> {
    if (inflight) return inflight;
    emit({ status: "loading" });
    inflight = (async () => {
      try {
        const raw = await fetchLiveJson(
          deps.url,
          deps.fetchImpl,
          deps.timeoutMs ?? FETCH_TIMEOUT_MS,
          deps.fallbackUrl ?? null,
        );
        const parsed = parseLive(raw, { nowMs: deps.now() });
        if (!parsed) throw new Error("response failed validation");
        if (stamp(parsed) >= stamp(state.data)) {
          emit({ data: parsed, origin: "network", status: "ok", lastFetchMs: deps.now(), error: null });
          writeCache(raw);
        } else {
          emit({ status: "ok", lastFetchMs: deps.now(), error: null }); // server is older than what we hold: keep ours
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
    // The site is hosted statically (Cloudflare Pages), where /api/* is only the SPA fallback HTML.
    // Load the published feed directly; set VITE_LIVE_DATA_URL to point at another or a same-origin endpoint.
    singleton = createLiveStore({
      url: envUrl || DEFAULT_LIVE_URL,
      fallbackUrl: envUrl ? DEFAULT_LIVE_URL : null,
      fetchImpl: (...args) => fetch(...args),
      storage, now: () => Date.now(), bundled: bundledSeed(),
    });
    singleton.init();
  }
  return singleton;
}

function startPolling(store: ReturnType<typeof createLiveStore>) {
  if (timerStarted || typeof window === "undefined") return;
  timerStarted = true;
  void store.refresh();
  window.setInterval(() => {
    if (typeof document === "undefined" || document.visibilityState === "visible") void store.refresh();
  }, REFRESH_EVERY_MS);
  document.addEventListener("visibilitychange", () => {
    const s = store.getSnapshot();
    if (document.visibilityState === "visible" && (!s.lastFetchMs || Date.now() - s.lastFetchMs > 5 * 60_000)) void store.refresh();
  });
}

export function useLiveData() {
  const store = getStore();
  const state = useSyncExternalStore(store.subscribe, store.getSnapshot, store.getSnapshot);
  useEffect(() => startPolling(store), [store]);
  const nowMs = useNow();
  return { ...state, nowMs, freshness: freshness(state.data.generatedAt, nowMs), refresh: store.refresh };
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
