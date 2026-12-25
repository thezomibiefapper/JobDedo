import assert from "node:assert/strict";
import test from "node:test";
import {
  buildAndroidFeedPayload,
  collectFeed,
  handleFetch,
  parseOfficialHtmlItems,
  parseRssItems,
  type Env,
  type FeedSource,
} from "../src/index.ts";

const RSS_SAMPLE = `<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel>
  <item>
    <title>UPSC Civil Services Prelims Notification 2027</title>
    <link>https://upsc.gov.in/exams/cse-2027.pdf</link>
    <description>Official recruitment notice for CSE 2027.</description>
    <pubDate>Thu, 24 Dec 2026 08:30:00 GMT</pubDate>
  </item>
  <item>
    <title>PM Kisan Yojana 20th Installment Update</title>
    <link>https://example.org/yojana</link>
    <description>Not an exam</description>
  </item>
</channel></rss>`;

const HTML_SAMPLE = `
<html><body>
  <nav><a href="/login">Candidate Login Portal Page</a></nav>
  <main>
    <a href="/notices/gate-2027-schedule.pdf">GATE 2027 Official Exam Schedule Notification</a>
    <a href="javascript:alert(1)">Recruitment Notification Bad Link</a>
  </main>
</body></html>`;

test("parseRssItems extracts valid items, classifies family/kind, clamps future pubDates, and blocks noise", () => {
  const officialSrc: FeedSource = { id: "upsc", name: "UPSC", url: "https://upsc.gov.in/rss-feed/", kind: "rss", official: true };
  const aggSrc: FeedSource = { id: "freejobalert", name: "FreeJobAlert", url: "https://www.freejobalert.com/feed/", kind: "rss", official: false };

  const noisyXml = `${RSS_SAMPLE.replace("</channel></rss>", "")}<item><title>Union Public Service Commission</title><link>https://upsc.gov.in/notice1</link><description>26 Dec 2099 Combined Medical Services Notification 2027</description><pubDate>Sat, 26 Dec 2099 08:30:00 GMT</pubDate></item></channel></rss>`;
  const offItems = parseRssItems(officialSrc, noisyXml);
  assert.equal(offItems.length, 2);
  assert.equal(offItems[0].item_type, "official_notice");
  assert.equal(offItems[0].family_id, "upsc-cse");
  assert.equal(offItems[0].kind, "exam");
  assert.equal(offItems[0].verificationStatus, "OFFICIAL_SOURCE");
  assert.equal(offItems[0].published_at, "2026-12-24");
  assert.equal(offItems[1].title, "Combined Medical Services Notification 2027");
  assert.equal(offItems[1].published_at, null);

  const aggItems = parseRssItems(aggSrc, RSS_SAMPLE);
  assert.equal(aggItems.length, 1);
  assert.equal(aggItems[0].item_type, "verified_news");
  assert.equal(aggItems[0].family_id, "upsc-cse");
});

test("parseOfficialHtmlItems strips nav boilerplate, resolves relative URLs, upgrades same-host http, and rejects javascript:", () => {
  const src: FeedSource = { id: "gate", name: "GATE", url: "https://gate2027.iitm.ac.in/", kind: "html", official: true };
  const sample = `${HTML_SAMPLE}<a href="http://gate2027.iitm.ac.in/corrigendum.pdf">GATE 2027 Official Corrigendum Notice</a>`;
  const items = parseOfficialHtmlItems(src, sample);
  assert.equal(items.length, 2);
  assert.equal(items[0].official_url, "https://gate2027.iitm.ac.in/notices/gate-2027-schedule.pdf");
  assert.equal(items[1].official_url, "https://gate2027.iitm.ac.in/corrigendum.pdf");
});

test("buildAndroidFeedPayload dedupes, puts official first, and conforms to schemaVersion 1", () => {
  const officialSrc: FeedSource = { id: "upsc", name: "UPSC", url: "https://upsc.gov.in/rss-feed/", kind: "rss", official: true };
  const items = parseRssItems(officialSrc, RSS_SAMPLE);
  const payload = buildAndroidFeedPayload([...items, items[0]], 2, 2, "2026-12-24T15:00:00Z");
  assert.equal(payload.schemaVersion, 1);
  assert.equal(payload.items.length, 1);
  assert.equal(payload.contentHash.length, 16);
});

test("handleFetch supports refresh auth, 200 JSON, ETag 304, and health", async () => {
  const kv = new Map<string, string>();
  const env: Env = {
    REFRESH_SECRET: "super-secret-refresh-token-123456",
    ANDROID_FEED_KV: {
      async get(key: string, type?: string) {
        const v = kv.get(key) ?? null;
        return v && type === "json" ? JSON.parse(v) : v;
      },
      async put(key: string, value: string) {
        kv.set(key, value);
      },
    } as unknown as KVNamespace,
  };

  const mockFetch: typeof fetch = async () => new Response(RSS_SAMPLE, { status: 200 });

  const unauth = await handleFetch(new Request("https://worker.test/v1/refresh", { method: "POST" }), env, mockFetch);
  assert.equal(unauth.status, 401);

  const okRefresh = await handleFetch(
    new Request("https://worker.test/v1/refresh", {
      method: "POST",
      headers: { Authorization: "Bearer super-secret-refresh-token-123456" },
    }),
    env,
    mockFetch,
  );
  assert.equal(okRefresh.status, 200);
  const refreshed = (await okRefresh.json()) as { etag: string; itemCount: number };
  assert.ok(refreshed.itemCount >= 1);

  const feedRes = await handleFetch(new Request("https://worker.test/v1/android-feed"), env, mockFetch);
  assert.equal(feedRes.status, 200);
  const etag = feedRes.headers.get("ETag");
  assert.ok(etag);
  const body = (await feedRes.json()) as { schemaVersion: number; items: unknown[] };
  assert.equal(body.schemaVersion, 1);

  const notMod = await handleFetch(
    new Request("https://worker.test/v1/android-feed", { headers: { "If-None-Match": etag! } }),
    env,
    mockFetch,
  );
  assert.equal(notMod.status, 304);

  const health = await handleFetch(new Request("https://worker.test/health"), env, mockFetch);
  assert.equal(health.status, 200);
  const hJson = (await health.json()) as { ok: boolean; service: string };
  assert.equal(hJson.ok, true);
  assert.equal(hJson.service, "jobdedo-android-feed");
});

test("collectFeed survives partial failures", async () => {
  const sources: FeedSource[] = [
    { id: "ok", name: "OK", url: "https://upsc.gov.in/rss-feed/", kind: "rss", official: true },
    { id: "bad", name: "Bad", url: "https://broken.example/feed", kind: "rss", official: true },
  ];
  const mockFetch: typeof fetch = async (input) => {
    if (String(input).includes("broken")) return new Response("down", { status: 503 });
    return new Response(RSS_SAMPLE, { status: 200 });
  };
  const payload = await collectFeed(sources, mockFetch);
  assert.equal(payload.sourcesChecked, 2);
  assert.equal(payload.sourcesSucceeded, 1);
  assert.equal(payload.items.length, 1);
});
