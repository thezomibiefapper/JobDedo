/**
 * Standalone 5-minute Android Feed Edge Worker for JobDedo.
 *
 * Completely independent of the website and GitHub Actions:
 * - Runs on a 5-minute cron directly fetching verified live RSS feeds + fast official govt portals
 * - Produces strict `schemaVersion: 1` JSON matching `AndroidFeedContract.kt`
 * - Stores the latest snapshot + ETag in Cloudflare KV (`ANDROID_FEED_KV`)
 * - Serves `GET /v1/android-feed` and `GET /android-feed.json` with ETag/304 & CORS
 * - Website or any client may read from this Android-owned feed later.
 */

export interface Env {
  ANDROID_FEED_KV?: KVNamespace;
  REFRESH_SECRET?: string;
}

export interface FeedSource {
  id: string;
  name: string;
  url: string;
  kind: "rss" | "html";
  official: boolean;
  officialDomains?: string[];
}

export interface AndroidFeedItem {
  id: string;
  item_type: "official_notice" | "verified_news";
  source_id: string;
  title: string;
  official_url: string;
  summary: string;
  published_at: string | null;
  verificationStatus: "OFFICIAL_SOURCE" | "REPORTED";
}

export interface AndroidFeedPayload {
  schemaVersion: 1;
  generatedAt: string;
  contentHash: string;
  sourcesChecked: number;
  sourcesSucceeded: number;
  items: AndroidFeedItem[];
}

export const SCHEMA_VERSION = 1;
export const MAX_FEED_ITEMS = 250;
export const MAX_BODY_BYTES = 1_500_000;
const FETCH_TIMEOUT_MS = 10_000;
const KV_SNAPSHOT_KEY = "android-feed-v1";
const KV_META_KEY = "android-feed-meta-v1";
const USER_AGENT = "jobalert-android/2.0 (Independent Student Utility)";

export const ANDROID_FEED_SOURCES: FeedSource[] = [
  // Verified live HTTP 200 RSS feeds
  { id: "upsc", name: "UPSC Official RSS", url: "https://upsc.gov.in/rss-feed/", kind: "rss", official: true, officialDomains: ["upsc.gov.in"] },
  { id: "freejobalert", name: "FreeJobAlert", url: "https://www.freejobalert.com/feed/", kind: "rss", official: false },
  { id: "indgovtjobs", name: "IndGovtJobs", url: "https://www.indgovtjobs.in/feeds/posts/default?alt=rss", kind: "rss", official: false },
  { id: "testbook", name: "Testbook News", url: "https://testbook.com/news/feed/", kind: "rss", official: false },
  { id: "sarkariresult", name: "SarkariResult", url: "https://www.sarkariresult.com/feed/", kind: "rss", official: false },
  { id: "rojgarresult", name: "RojgarResult", url: "https://www.rojgarresult.com/feed/", kind: "rss", official: false },
  { id: "vacancyjobalert", name: "VacancyJobAlert", url: "https://vacancyjobalert.com/feed/", kind: "rss", official: false },
  // Live-verified fast Tier-1 official HTML portals
  { id: "gate", name: "GATE", url: "https://gate2027.iitm.ac.in/", kind: "html", official: true, officialDomains: ["iitm.ac.in", "iitd.ac.in"] },
  { id: "ugcnet", name: "UGC NET", url: "https://ugcnet.nta.ac.in/", kind: "html", official: true, officialDomains: ["nta.ac.in", "nta.nic.in"] },
  { id: "csirnet", name: "CSIR NET", url: "https://csirnet.nta.ac.in/", kind: "html", official: true, officialDomains: ["nta.ac.in", "nta.nic.in"] },
  { id: "cuet", name: "CUET", url: "https://cuet.nta.nic.in/", kind: "html", official: true, officialDomains: ["nta.nic.in", "nta.ac.in"] },
  { id: "ctet", name: "CTET", url: "https://ctet.nic.in/", kind: "html", official: true, officialDomains: ["ctet.nic.in"] },
  { id: "pgcil", name: "POWERGRID", url: "https://www.powergrid.in/job-opportunities", kind: "html", official: true, officialDomains: ["powergrid.in"] },
  { id: "esic", name: "ESIC", url: "https://esic.gov.in/recruitments", kind: "html", official: true, officialDomains: ["esic.gov.in"] },
  { id: "dsssb", name: "DSSSB", url: "https://dsssb.delhi.gov.in/", kind: "html", official: true, officialDomains: ["delhi.gov.in"] },
  { id: "opsc", name: "OPSC", url: "https://www.opsc.gov.in/", kind: "html", official: true, officialDomains: ["opsc.gov.in"] },
  { id: "ukpsc", name: "UKPSC", url: "https://psc.uk.gov.in/", kind: "html", official: true, officialDomains: ["uk.gov.in"] },
  { id: "sci", name: "Supreme Court", url: "https://www.sci.gov.in/recruitments/", kind: "html", official: true, officialDomains: ["sci.gov.in"] },
  { id: "rbi", name: "RBI", url: "https://www.rbi.org.in/", kind: "html", official: true, officialDomains: ["rbi.org.in"] },
  { id: "isro", name: "ISRO", url: "https://www.isro.gov.in/", kind: "html", official: true, officialDomains: ["isro.gov.in"] },
  { id: "indian-army", name: "Indian Army", url: "https://joinindianarmy.nic.in/", kind: "html", official: true, officialDomains: ["joinindianarmy.nic.in"] },
];

const BOILERPLATE_RE = /<(script|style|nav|header|footer|aside|noscript)\b[^>]*>[\s\S]*?<\/\1>/gi;
const ANCHOR_RE = /<a\s+[^>]*href=["']([^"'#]+)["'][^>]*>([\s\S]*?)<\/a>/gi;
const EXAM_KW = [
  "notification", "admit card", "result", "answer key", "schedule",
  "recruitment", "advt", "corrigendum", "scorecard", "vacancy", "vacancies",
];
const BLOCKED_TEXT = [
  "login", "sign up", "privacy", "terms", "contact us",
  "about us", "sitemap", "feedback", "rti", "skip to main",
];
const BLOCKED_RSS_NOISE = [
  "yojana", "e-kyc", "pm kisan", "ration card", "scholarship", "pension",
  "ayushman", "ladli", "abua awas", "aadhaar update", "pan card",
];

function nowIsoZ(date: Date = new Date()): string {
  return date.toISOString().replace(/\.\d{3}Z$/, "Z");
}

function decodeXmlEntities(raw: string): string {
  return raw
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n: string) => String.fromCharCode(Number(n)));
}

function stripTags(raw: string, maxLen = 220): string {
  const cleaned = decodeXmlEntities(raw)
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  return cleaned.length > maxLen ? `${cleaned.slice(0, maxLen - 1).trim()}…` : cleaned;
}

export function isSafeHttpUrl(raw: string): boolean {
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > 2048) return false;
  try {
    const u = new URL(trimmed);
    return (u.protocol === "https:" || u.protocol === "http:") && !!u.hostname && !u.username && !u.password;
  } catch {
    return false;
  }
}

export function parseDateIso(raw: string): string | null {
  const clean = stripTags(raw, 80);
  if (!clean) return null;
  if (/^\d{4}-\d{2}-\d{2}/.test(clean)) return clean.slice(0, 10);
  const ms = Date.parse(clean);
  if (Number.isNaN(ms)) return null;
  return new Date(ms).toISOString().slice(0, 10);
}

function extractTag(block: string, names: string[]): string {
  for (const name of names) {
    const re = new RegExp(`<${name}\\b[^>]*>([\\s\\S]*?)<\\/${name}>`, "i");
    const m = block.match(re);
    if (m && m[1]) return m[1];
  }
  return "";
}

function extractLink(block: string): string {
  const atomHref = block.match(/<link\b[^>]*rel=["']alternate["'][^>]*href=["']([^"']+)["'][^>]*\/?>/i)
    ?? block.match(/<link\b[^>]*href=["']([^"']+)["'][^>]*\/?>/i);
  if (atomHref && atomHref[1]) return decodeXmlEntities(atomHref[1]).trim();
  return stripTags(extractTag(block, ["link"]), 2048);
}

export function parseRssItems(source: FeedSource, xml: string, maxItems = 20): AndroidFeedItem[] {
  const blocks = xml.match(/<(item|entry)\b[\s\S]*?<\/\1>/gi) ?? [];
  const out: AndroidFeedItem[] = [];
  for (const block of blocks) {
    if (out.length >= maxItems) break;
    const title = stripTags(extractTag(block, ["title"]), 180);
    const link = extractLink(block);
    if (title.length < 8 || !isSafeHttpUrl(link)) continue;
    const lower = title.toLowerCase();
    if (!source.official && BLOCKED_RSS_NOISE.some((w) => lower.includes(w))) continue;
    const summary = stripTags(extractTag(block, ["description", "summary", "content:encoded", "content"]), 240);
    const pubRaw = extractTag(block, ["pubDate", "published", "updated", "dc:date"]);
    out.push({
      id: `${source.id}-${fnvHex(`${link}|${title}`)}`,
      item_type: source.official ? "official_notice" : "verified_news",
      source_id: source.id,
      title,
      official_url: link,
      summary: summary || `${source.name} update. Confirm on official portal.`,
      published_at: parseDateIso(pubRaw),
      verificationStatus: source.official ? "OFFICIAL_SOURCE" : "REPORTED",
    });
  }
  return out;
}

export function parseOfficialHtmlItems(source: FeedSource, html: string, maxItems = 15): AndroidFeedItem[] {
  const cleaned = html.replace(BOILERPLATE_RE, " ");
  const out: AndroidFeedItem[] = [];
  const seen = new Set<string>();
  for (const m of cleaned.matchAll(ANCHOR_RE)) {
    if (out.length >= maxItems) break;
    const rawHref = decodeXmlEntities(m[1]).trim();
    const title = stripTags(m[2], 160);
    if (title.length < 18) continue;
    const lower = title.toLowerCase();
    if (BLOCKED_TEXT.some((b) => lower.includes(b))) continue;
    if (!EXAM_KW.some((k) => lower.includes(k))) continue;
    let resolved = "";
    try {
      const base = new URL(source.url);
      const u = new URL(rawHref, source.url);
      // Upgrade same-host http:// links to https:// when the official source itself uses HTTPS.
      if (base.protocol === "https:" && u.protocol === "http:" && u.hostname === base.hostname) {
        u.protocol = "https:";
      }
      resolved = u.toString();
    } catch {
      continue;
    }
    if (!isSafeHttpUrl(resolved)) continue;
    const dedup = `${resolved}|${lower}`;
    if (seen.has(dedup)) continue;
    seen.add(dedup);
    out.push({
      id: `${source.id}-${fnvHex(dedup)}`,
      item_type: "official_notice",
      source_id: source.id,
      title,
      official_url: resolved,
      summary: `Detected directly on ${source.name} official portal.`,
      published_at: null,
      verificationStatus: "OFFICIAL_SOURCE",
    });
  }
  return out;
}

function fnvHex(input: string): string {
  let h = 0x811c9dc5;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return (h >>> 0).toString(16).padStart(8, "0");
}

async function sha256Hex(text: string): Promise<string> {
  const bytes = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function constantTimeEqual(a: string, b: string): boolean {
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  let diff = ab.length ^ bb.length;
  const max = Math.max(ab.length, bb.length);
  for (let i = 0; i < max; i++) diff |= (ab[i] ?? 0) ^ (bb[i] ?? 0);
  return diff === 0;
}

export function buildAndroidFeedPayload(
  rawItems: AndroidFeedItem[],
  sourcesChecked: number,
  sourcesSucceeded: number,
  generatedAt: string = nowIsoZ(),
): AndroidFeedPayload {
  const seen = new Set<string>();
  const deduped: AndroidFeedItem[] = [];
  // Official notices always come first.
  const ordered = [...rawItems].sort((a, b) => Number(b.item_type === "official_notice") - Number(a.item_type === "official_notice"));
  for (const item of ordered) {
    if (deduped.length >= MAX_FEED_ITEMS) break;
    const key = `${item.official_url.toLowerCase()}|${item.title.toLowerCase()}`;
    if (seen.has(key)) continue;
    seen.add(key);
    deduped.push(item);
  }
  const hashBasis = JSON.stringify(deduped.map((i) => [i.id, i.title, i.official_url, i.published_at]));
  return {
    schemaVersion: SCHEMA_VERSION,
    generatedAt,
    contentHash: fnvHex(hashBasis) + fnvHex(hashBasis.split("").reverse().join("")),
    sourcesChecked,
    sourcesSucceeded,
    items: deduped,
  };
}

export async function collectFeed(
  sources: FeedSource[] = ANDROID_FEED_SOURCES,
  fetchImpl: typeof fetch = fetch,
): Promise<AndroidFeedPayload> {
  let succeeded = 0;
  const collected: AndroidFeedItem[] = [];
  const results = await Promise.allSettled(
    sources.map(async (source) => {
      const res = await fetchImpl(source.url, {
        headers: {
          "User-Agent": USER_AGENT,
          Accept: source.kind === "rss"
            ? "application/rss+xml, application/atom+xml, application/xml, text/xml"
            : "text/html, */*",
        },
        signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const text = (await res.text()).slice(0, 800_000);
      return source.kind === "rss"
        ? parseRssItems(source, text)
        : parseOfficialHtmlItems(source, text);
    }),
  );
  for (const r of results) {
    if (r.status === "fulfilled") {
      succeeded++;
      collected.push(...r.value);
    }
  }
  return buildAndroidFeedPayload(collected, sources.length, succeeded);
}

let memBody: string | null = null;
let memEtag: string | null = null;
let memCheckedAt: string | null = null;
let memCount = 0;
let memSourcesOk = 0;

async function refreshAndStore(env: Env, fetchImpl: typeof fetch = fetch): Promise<{ etag: string; payload: AndroidFeedPayload }> {
  const payload = await collectFeed(ANDROID_FEED_SOURCES, fetchImpl);
  if (payload.sourcesSucceeded === 0 || payload.items.length === 0) {
    throw new Error("no items collected; keeping previous snapshot");
  }
  const body = JSON.stringify(payload);
  if (new TextEncoder().encode(body).byteLength > MAX_BODY_BYTES) {
    throw new Error("snapshot exceeded MAX_BODY_BYTES");
  }
  const etag = `"${await sha256Hex(body)}"`;
  const checkedAt = nowIsoZ();
  memBody = body;
  memEtag = etag;
  memCheckedAt = checkedAt;
  memCount = payload.items.length;
  memSourcesOk = payload.sourcesSucceeded;
  if (env.ANDROID_FEED_KV) {
    await env.ANDROID_FEED_KV.put(KV_SNAPSHOT_KEY, body);
    await env.ANDROID_FEED_KV.put(
      KV_META_KEY,
      JSON.stringify({ etag, checkedAt, generatedAt: payload.generatedAt, itemCount: payload.items.length, sourcesOk: payload.sourcesSucceeded }),
    );
  }
  return { etag, payload };
}

function corsHeaders(extra: Record<string, string> = {}): Headers {
  return new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "public, max-age=60",
    "X-Content-Type-Options": "nosniff",
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Expose-Headers": "ETag, X-JobDedo-Checked-At, X-JobDedo-Generated-At, X-JobDedo-Content-Hash",
    ...extra,
  });
}

export async function handleFetch(request: Request, env: Env, fetchImpl: typeof fetch = fetch): Promise<Response> {
  const url = new URL(request.url);
  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
        "Access-Control-Allow-Headers": "If-None-Match, Authorization",
      },
    });
  }

  if (url.pathname === "/v1/refresh" && request.method === "POST") {
    const secret = env.REFRESH_SECRET ?? "";
    const auth = request.headers.get("Authorization") ?? "";
    if (!secret || secret.length < 24 || !constantTimeEqual(auth, `Bearer ${secret}`)) {
      return new Response(JSON.stringify({ error: "unauthorized" }), { status: 401, headers: corsHeaders() });
    }
    const { etag, payload } = await refreshAndStore(env, fetchImpl);
    return new Response(
      JSON.stringify({ ok: true, etag, itemCount: payload.items.length, sourcesOk: payload.sourcesSucceeded, generatedAt: payload.generatedAt }),
      { status: 200, headers: corsHeaders() },
    );
  }

  if (request.method !== "GET" && request.method !== "HEAD") {
    return new Response(JSON.stringify({ error: "method_not_allowed" }), { status: 405, headers: corsHeaders() });
  }

  if (url.pathname === "/health") {
    let meta: { generatedAt?: string; checkedAt?: string; itemCount?: number; sourcesOk?: number } | null = null;
    if (env.ANDROID_FEED_KV) {
      meta = await env.ANDROID_FEED_KV.get(KV_META_KEY, "json");
    } else if (memCheckedAt) {
      meta = { checkedAt: memCheckedAt, itemCount: memCount, sourcesOk: memSourcesOk };
    }
    return new Response(JSON.stringify({ ok: true, service: "jobdedo-android-feed", ...(meta ?? {}) }), { status: 200, headers: corsHeaders() });
  }

  if (url.pathname === "/v1/android-feed" || url.pathname === "/android-feed.json") {
    let body = memBody;
    let etag = memEtag;
    let checkedAt = memCheckedAt;
    if (env.ANDROID_FEED_KV) {
      const [kvBody, kvMeta] = await Promise.all([
        env.ANDROID_FEED_KV.get(KV_SNAPSHOT_KEY),
        env.ANDROID_FEED_KV.get<{ etag?: string; checkedAt?: string }>(KV_META_KEY, "json"),
      ]);
      if (kvBody) {
        body = kvBody;
        etag = kvMeta?.etag ?? `"${await sha256Hex(kvBody)}"`;
        checkedAt = kvMeta?.checkedAt ?? null;
      }
    }
    if (!body || !etag) {
      return new Response(JSON.stringify({ error: "feed_not_ready" }), { status: 503, headers: corsHeaders() });
    }
    const inm = request.headers.get("If-None-Match")?.trim();
    const extra: Record<string, string> = { ETag: etag };
    if (checkedAt) extra["X-JobDedo-Checked-At"] = checkedAt;
    if (inm && (inm === "*" || inm.replace(/^W\//, "") === etag)) {
      return new Response(null, { status: 304, headers: corsHeaders(extra) });
    }
    return new Response(request.method === "HEAD" ? null : body, { status: 200, headers: corsHeaders(extra) });
  }

  return new Response(JSON.stringify({ error: "not_found" }), { status: 404, headers: corsHeaders() });
}

const worker: ExportedHandler<Env> = {
  fetch(request: Request, env: Env): Promise<Response> {
    return handleFetch(request, env);
  },
  scheduled(_controller: ScheduledController, env: Env, ctx: ExecutionContext): void {
    ctx.waitUntil(refreshAndStore(env));
  },
};

export default worker;
