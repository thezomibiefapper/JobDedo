import { describe, expect, it, vi } from "vitest";
import {
  CACHE_KEY,
  HIDDEN_POLL_MS,
  LEGACY_CACHE_KEY,
  MAX_BYTES,
  VISIBLE_POLL_MS,
  bundledSeed,
  createLiveStore,
  formatDay,
  formatIst,
  freshness,
  parseLive,
  relativeTime,
  safeUrl,
  shouldPollNow,
  validCheckedAtHeader,
  type LiveData,
} from "./live";

const NOW = Date.parse("2026-12-15T10:00:00Z");
const ETAG_1 = `"${"1".repeat(64)}"`;
const ETAG_2 = `"${"2".repeat(64)}"`;

function notice(over: Record<string, unknown> = {}) {
  return {
    id: "n1", sourceId: "upsc", sourceName: "UPSC", title: "Notification of Civil Services Examination 2027",
    url: "https://upsc.gov.in/a.pdf", kind: "notification", publishedOn: "2026-12-14", firstSeenAt: "2026-12-15T04:00:00Z",
    lastSeenAt: "2026-12-15T09:00:00Z", backfill: false, integrity: "verified-tls", linkKind: "notice", dates: [], ...over,
  };
}
function doc(over: Record<string, unknown> = {}) {
  return {
    schemaVersion: 1, generatedAt: "2026-12-15T09:17:00Z", lastChangeAt: "2026-12-15T04:00:00Z", contentHash: "abc",
    stats: { sourcesTotal: 46, sourcesOk: 44, sourcesFailing: 1, sourcesDegraded: 1, sourcesPending: 0, noticesTotal: 1, newLast24h: 1, newsItems: 0 },
    notices: [notice()],
    sources: [{ id: "upsc", status: "ok", lastAttemptAt: "2026-12-15T09:17:00Z", lastSuccessAt: "2026-12-15T09:17:00Z", consecutiveFailures: 0, itemsSeen: 5 }],
    news: { lastCheckedIst: "15 Dec 2026, 14:47 IST", items: [] },
    ...over,
  };
}
const parse = (raw: unknown, opts = {}) => parseLive(raw, { nowMs: NOW, ...opts });

describe("parseLive", () => {
  it("accepts a valid document and normalises it", () => {
    const d = parse(doc())!;
    expect(d.generatedAt).toBe("2026-12-15T09:17:00Z");
    expect(d.notices).toHaveLength(1);
    expect(d.notices[0]).toMatchObject({ kind: "notification", relaxedTls: false, sourceName: "UPSC" });
    expect(d.sources.upsc.status).toBe("ok");
    expect(d.stats.noticesTotal).toBe(1);
  });

  it.each([
    ["wrong schema version", { schemaVersion: 2 }],
    ["missing timestamp", { generatedAt: undefined }],
    ["null timestamp", { generatedAt: null }],
    ["non-ISO timestamp", { generatedAt: "yesterday" }],
    ["invalid calendar date", { generatedAt: "2026-02-30T00:00:00Z" }],
    ["timestamp far in the future", { generatedAt: "2027-06-01T00:00:00Z" }],
    ["notices not a list", { notices: {} }],
    ["sources not a list", { sources: "x" }],
  ])("rejects: %s", (_label, over) => {
    expect(parse(doc(over))).toBeNull();
  });

  it("rejects non-objects", () => {
    for (const bad of [null, undefined, 5, "x", [], true]) expect(parse(bad)).toBeNull();
  });

  it("allows a null timestamp only for the bundled seed", () => {
    expect(parse(doc({ generatedAt: null }), { allowNullTimestamp: true })?.generatedAt).toBeNull();
  });

  it("drops notices with dangerous or malformed URLs", () => {
    const bad = ["javascript:alert(1)", "data:text/html,hi", "ftp://x.gov.in/a", "https://user:pw@x.gov.in/", "not a url", "", 5, null];
    const d = parse(doc({ notices: [notice(), ...bad.map((u, i) => notice({ id: `b${i}`, url: u }))] }))!;
    expect(d).toBeNull();
    const mild = parse(doc({ notices: [notice({ id: "a" }), notice({ id: "b" }), notice({ id: "c" }), notice({ id: "d", url: "javascript:alert(1)" })] }))!;
    expect(mild.notices.map((n) => n.id).sort()).toEqual(["a", "b", "c"]);
  });

  it("drops duplicates, missing fields, and fixes unknown kinds", () => {
    const d = parse(doc({
      notices: [notice({ id: "a" }), notice({ id: "a" }), notice({ id: "b", title: "" }), notice({ id: "c", kind: "weird" }), notice({ id: "d", firstSeenAt: "nope" }), notice({ id: "e" })],
    }))!;
    expect(d.notices.map((n) => n.id).sort()).toEqual(["a", "c", "e"]);
    expect(d.notices.find((n) => n.id === "c")!.kind).toBe("other");
  });

  it("truncates oversized strings and ignores bad publishedOn", () => {
    const d = parse(doc({ notices: [notice({ title: "x".repeat(5000), publishedOn: "14/12/2026" })] }))!;
    expect(d.notices[0].title.length).toBe(300);
    expect(d.notices[0].publishedOn).toBeNull();
  });

  it("sorts newest published first, falling back to first-seen date", () => {
    const d = parse(doc({ notices: [
      notice({ id: "old", publishedOn: "2026-12-01" }), notice({ id: "new", publishedOn: "2026-12-14" }),
      notice({ id: "unknown", publishedOn: null, firstSeenAt: "2026-12-15T01:00:00Z" }),
    ] }))!;
    expect(d.notices.map((n) => n.id)).toEqual(["unknown", "new", "old"]);
  });

  it("marks relaxed-TLS notices", () => {
    expect(parse(doc({ notices: [notice({ integrity: "relaxed-tls" })] }))!.notices[0].relaxedTls).toBe(true);
  });

  it("ignores sources with invalid status but rejects a document with no valid source at all", () => {
    const d = parse(doc({ sources: [{ id: "a", status: "ok" }, { id: "b", status: "great" }, { status: "ok" }] }))!;
    expect(Object.keys(d.sources)).toEqual(["a"]);
    expect(parse(doc({ sources: [{ id: "b", status: "great" }] }))).toBeNull();
  });

  it("validates news items individually", () => {
    const good = {
      id: "i1", title: "UPSC Notification of Civil Services Examination, 2027", category: "Notification", conductingBody: "UPSC",
      officialUrl: "https://upsc.gov.in/x", verificationStatus: "DOUBLE_VERIFIED", checkedAt: "15 Dec 2026, 09:30 IST",
    };
    const d = parse(doc({ news: { lastCheckedIst: "x", items: [good, { ...good, id: "i2", officialUrl: "javascript:1" }, { ...good, id: "i3", verificationStatus: "UNVERIFIED_HELD" }, "junk"] } }))!;
    expect(d.news.items.map((i) => i.id)).toEqual(["i1"]);
    expect(d.news.items[0].officialDomain).toBe("upsc.gov.in");
  });
});

describe("document dates", () => {
  it("keeps valid dates, drops bad stages/dates, caps the list", () => {
    const d = parse(doc({ notices: [notice({
      docDates: [
        { stage: "application_end", date: "2027-01-20", confidence: "official" },
        { stage: "exam", date: "2027-05-22", confidence: "expected" },
        { stage: "bogus", date: "2027-01-01", confidence: "official" },
        { stage: "exam", date: "20/01/2027", confidence: "official" },
        { stage: "exam", date: "2027-13-45", confidence: "official" },
        { stage: "result", date: "2027-06-01", confidence: "who knows" },
      ],
      docInfo: { vacancies: "979 Posts", revision: true },
    })] }))!;
    expect(d.notices[0].docDates.map((x) => `${x.stage}:${x.date}:${x.confidence}`)).toEqual([
      "application_end:2027-01-20:official", "exam:2027-05-22:expected", "result:2027-06-01:reported",
    ]);
    expect(d.notices[0].vacancies).toBe("979 Posts");
    expect(d.notices[0].revision).toBe(true);
  });
  it("tolerates missing or malformed fields", () => {
    for (const bad of [undefined, null, "x", 5, {}, [null, 1, "a"]]) {
      expect(parse(doc({ notices: [notice({ docDates: bad, docInfo: bad })] }))!.notices[0].docDates).toEqual([]);
    }
  });
  it("formats IST calendar days without timezone shifts", () => {
    expect(formatDay("2027-01-20")).toBe("20 Jan 2027");
    expect(formatDay("2026-12-01")).toBe("1 Dec 2026");
    expect(formatDay("garbage")).toBe("garbage");
  });
});

describe("source badge", () => {
  it("never claims Healthy unless the pipeline saw the source succeed", async () => {
    const { sourceBadge } = await import("./live");
    expect(sourceBadge("ok", 1, true)).toEqual({ text: "Healthy", tone: "ok" });
    expect(sourceBadge(undefined, 1, true).text).toBe("Not scanned yet");
    expect(sourceBadge("pending", 1, true).text).toBe("Not scanned yet");
    expect(sourceBadge("failing", 1, true).tone).toBe("warn");
    expect(sourceBadge("degraded", 1, true).tone).toBe("bad");
    expect(sourceBadge("ok", 1, false).text).toBe("Paused");
    expect(sourceBadge("ok", 2, true).text).toBe("Cross-check only");
  });
});

describe("safeUrl & header validation", () => {
  it.each([
    ["https://upsc.gov.in/a b.pdf?x=1#y", "https://upsc.gov.in/a%20b.pdf?x=1#y"],
    ["http://old.nic.in/x", "http://old.nic.in/x"],
  ])("accepts %s", (input, out) => expect(safeUrl(input)).toBe(out));
  it.each(["javascript:alert(1)", "JaVaScRiPt:alert(1)", "data:text/html,x", "vbscript:x", "file:///etc/passwd", "//evil.com", "https://a:b@x.in/", "https://" + "a".repeat(3000), 42, null, undefined])("rejects %s", (input) => {
    expect(safeUrl(input)).toBeNull();
  });
  it("validates X-JobDedo-Checked-At strictly", () => {
    expect(validCheckedAtHeader("2026-12-15T09:55:00Z", NOW)).toBe("2026-12-15T09:55:00Z");
    expect(validCheckedAtHeader("2026-12-15T12:00:00Z", NOW)).toBeNull(); // > 60 min in future
    expect(validCheckedAtHeader("2026-02-30T00:00:00Z", NOW)).toBeNull();
    expect(validCheckedAtHeader("yesterday", NOW)).toBeNull();
  });
});

describe("freshness & polling", () => {
  const at = (minutesAgo: number) => new Date(NOW - minutesAgo * 60_000).toISOString().replace(/\.\d{3}Z$/, "Z");
  it("is fresh within 15 min, delayed within 60 min, stale beyond", () => {
    expect(freshness(at(5), NOW).state).toBe("fresh");
    expect(freshness(at(15), NOW).state).toBe("fresh");
    expect(freshness(at(16), NOW).state).toBe("delayed");
    expect(freshness(at(60), NOW).state).toBe("delayed");
    expect(freshness(at(61), NOW).state).toBe("stale");
    expect(freshness(null, NOW)).toMatchObject({ state: "unknown", ageMinutes: null });
    expect(freshness("bad", NOW)).toMatchObject({ state: "unknown", ageMinutes: null });
  });
  it("uses visible/hidden poll thresholds", () => {
    expect(VISIBLE_POLL_MS).toBe(60_000);
    expect(HIDDEN_POLL_MS).toBe(300_000);
    expect(shouldPollNow("visible", NOW - 10_000, NOW)).toBe(true);
    expect(shouldPollNow("hidden", NOW - 60_000, NOW)).toBe(false);
    expect(shouldPollNow("hidden", NOW - 300_000, NOW)).toBe(true);
    expect(shouldPollNow("hidden", null, NOW)).toBe(true);
  });
  it("formats relative times", () => {
    expect(relativeTime(at(0), NOW)).toBe("just now");
    expect(relativeTime(at(12), NOW)).toBe("12 min ago");
    expect(relativeTime(at(60 * 3), NOW)).toBe("3 h ago");
    expect(relativeTime(at(60 * 24 * 3), NOW)).toBe("3 days ago");
    expect(relativeTime(null, NOW)).toBe("never");
  });
  it("never shows negative ages when the device clock is behind", () => {
    expect(freshness(at(-30), NOW)).toMatchObject({ state: "fresh", ageMinutes: 0 });
  });
  it("formats IST", () => {
    expect(formatIst("2026-12-15T04:00:00Z")).toBe("15 Dec 2026, 09:30 IST");
    expect(formatIst(null)).toBe("not yet");
  });
});

describe("bundled seed", () => {
  it("is a valid, honest starting point", () => {
    const now = Date.now();
    const seed = bundledSeed(now);
    expect(Object.keys(seed.sources).length).toBe(72);
    expect(seed.sources["upsc"]).toBeTruthy();
    if (seed.generatedAt === null) {
      expect(seed.sources["upsc"].status).toBe("pending");
      expect(freshness(seed.generatedAt, now).state).toBe("unknown");
    } else {
      expect(Date.parse(seed.generatedAt)).toBeLessThanOrEqual(now);
      expect(freshness(seed.generatedAt, now).state).not.toBe("unknown");
    }
    expect(seed.news.items.length).toBeGreaterThan(0);
  });
});

// ------------------------------------------------------------------------------------------ store
function makeStore(over: Partial<Parameters<typeof createLiveStore>[0]> = {}) {
  const mem = new Map<string, string>();
  const storage = { getItem: (k: string) => mem.get(k) ?? null, setItem: (k: string, v: string) => void mem.set(k, v) };
  const store = createLiveStore({
    url: "https://worker.example/v1/live",
    fetchImpl: vi.fn(),
    storage,
    now: () => NOW,
    bundled: bundledSeed(NOW),
    timeoutMs: 50,
    ...over,
  });
  return { store, mem, storage };
}
const okResponse = (body: unknown, extra: Record<string, string> = {}) =>
  Promise.resolve({
    ok: true,
    status: 200,
    headers: new Headers(extra),
    text: () => Promise.resolve(JSON.stringify(body)),
  } as unknown as Response);

describe("live store", () => {
  it("loads, validates, caches v2 envelope with ETag/checkedAt, and handles 304 without parsing body", async () => {
    let clock = NOW;
    const textSpy = vi.fn(() => Promise.resolve("should-not-read"));
    const fetchImpl = vi
      .fn()
      .mockImplementationOnce(() =>
        okResponse(doc(), { ETag: ETAG_1, "X-JobDedo-Checked-At": "2026-12-15T09:59:00Z" }),
      )
      .mockImplementationOnce(() =>
        Promise.resolve({
          ok: false,
          status: 304,
          headers: new Headers({ ETag: ETAG_1, "X-JobDedo-Checked-At": "2026-12-15T10:01:00Z" }),
          text: textSpy,
        } as unknown as Response),
      );
    const { store, mem } = makeStore({ fetchImpl, now: () => clock });
    await store.refresh();
    const s1 = store.getSnapshot();
    expect(s1.origin).toBe("network");
    expect(s1.endpoint).toBe("primary");
    expect(s1.status).toBe("ok");
    expect(s1.checkedAt).toBe("2026-12-15T09:59:00Z");
    const env = JSON.parse(mem.get(CACHE_KEY)!);
    expect(env.v).toBe(2);
    expect(env.entries["https://worker.example/v1/live"].etag).toBe(ETAG_1);
    const [, init1] = fetchImpl.mock.calls[0] as unknown as [string, RequestInit];
    expect(init1).toMatchObject({ cache: "no-cache", credentials: "omit", referrerPolicy: "no-referrer" });

    clock = NOW + 60_000;
    await store.refresh();
    const [, init2] = fetchImpl.mock.calls[1] as unknown as [string, RequestInit];
    expect((init2.headers as Record<string, string>)["If-None-Match"]).toBe(ETAG_1);
    expect(textSpy).not.toHaveBeenCalled();
    expect(store.getSnapshot()).toMatchObject({
      status: "ok",
      endpoint: "primary",
      checkedAt: "2026-12-15T10:01:00Z",
    });
  });

  it("falls back to secondary URL on failure and never sends primary ETag to fallback", async () => {
    const fetchImpl = vi.fn((url: string, init?: RequestInit) => {
      const inm = (init?.headers as Record<string, string>)?.["If-None-Match"];
      if (url === "https://worker.example/v1/live") {
        if (fetchImpl.mock.calls.length === 1) {
          return okResponse(doc(), { ETag: ETAG_1, "X-JobDedo-Checked-At": "2026-12-15T09:55:00Z" });
        }
        return Promise.reject(new TypeError("worker down"));
      }
      expect(inm).not.toBe(ETAG_1);
      if (!inm) {
        return okResponse(doc({ generatedAt: "2026-12-15T09:30:00Z" }), { ETag: ETAG_2 });
      }
      expect(inm).toBe(ETAG_2);
      return Promise.resolve({
        ok: false,
        status: 304,
        headers: new Headers({ ETag: ETAG_2 }),
        text: () => Promise.resolve(""),
      } as unknown as Response);
    });
    const { store } = makeStore({
      fallbackUrl: "https://pages.example/live.json",
      fetchImpl: fetchImpl as unknown as typeof fetch,
    });
    await store.refresh();
    expect(store.getSnapshot().endpoint).toBe("primary");
    await store.refresh(); // primary fails -> fallback 200 (never sends ETAG_1)
    expect(store.getSnapshot()).toMatchObject({
      status: "ok",
      endpoint: "fallback",
      checkedAt: "2026-12-15T09:30:00Z",
    });
    await store.refresh(); // primary fails -> fallback 304 using ETAG_2
    expect(store.getSnapshot()).toMatchObject({ status: "ok", endpoint: "fallback" });
  });

  it("keeps the previous data when the network fails, the status is bad, or the body is invalid", async () => {
    for (const fetchImpl of [
      vi.fn(() => Promise.reject(new TypeError("offline"))),
      vi.fn(() => Promise.resolve({ ok: false, status: 503, headers: new Headers(), text: () => Promise.resolve("") } as unknown as Response)),
      vi.fn(() => okResponse({ schemaVersion: 1, evil: true })),
      vi.fn(() => Promise.resolve({ ok: true, status: 200, headers: new Headers(), text: () => Promise.resolve("<html>captive portal</html>") } as unknown as Response)),
    ]) {
      const { store } = makeStore({ fetchImpl });
      const before = store.getSnapshot().data;
      await store.refresh();
      expect(store.getSnapshot().status).toBe("error");
      expect(store.getSnapshot().data).toBe(before);
      expect(store.getSnapshot().origin).toBe("bundled");
    }
  });

  it("aborts a hanging request after the timeout", async () => {
    const fetchImpl = vi.fn((_url: string, init?: RequestInit) => new Promise<Response>((_res, rej) => init?.signal?.addEventListener("abort", () => rej(new DOMException("aborted", "AbortError")))));
    const { store } = makeStore({ fetchImpl: fetchImpl as unknown as typeof fetch, timeoutMs: 20 });
    await store.refresh();
    expect(store.getSnapshot().status).toBe("error");
  });

  it("refuses oversized responses using UTF-8 byte length", async () => {
    const headerBig = vi.fn(() => okResponse(doc(), { "content-length": String(MAX_BYTES + 1) }));
    const s1 = makeStore({ fetchImpl: headerBig });
    await s1.store.refresh();
    expect(s1.store.getSnapshot()).toMatchObject({ status: "error", error: "response too large" });

    const utf8Text = JSON.stringify({ pad: "🚀".repeat(500_000) });
    expect(utf8Text.length).toBeLessThan(MAX_BYTES);
    expect(new TextEncoder().encode(utf8Text).byteLength).toBeGreaterThan(MAX_BYTES);
    const utf8Big = vi.fn(() =>
      Promise.resolve({ ok: true, status: 200, headers: new Headers(), text: () => Promise.resolve(utf8Text) } as unknown as Response),
    );
    const s2 = makeStore({ fetchImpl: utf8Big });
    await s2.store.refresh();
    expect(s2.store.getSnapshot()).toMatchObject({ status: "error", error: "response too large" });
  });

  it("shares one in-flight request between concurrent refreshes", async () => {
    const fetchImpl = vi.fn(() => okResponse(doc()));
    const { store } = makeStore({ fetchImpl });
    await Promise.all([store.refresh(), store.refresh(), store.refresh()]);
    expect(fetchImpl).toHaveBeenCalledTimes(1);
  });

  it("migrates legacy v1 cache and tolerates corrupted or throwing storage", () => {
    const cached = doc({ generatedAt: "2026-12-15T08:00:00Z" });
    const { store, mem } = makeStore();
    mem.set(LEGACY_CACHE_KEY, JSON.stringify(cached));
    store.init();
    expect(store.getSnapshot()).toMatchObject({ origin: "cache", checkedAt: "2026-12-15T08:00:00Z" });
    expect(store.getSnapshot().data.generatedAt).toBe("2026-12-15T08:00:00Z");

    const corrupt = makeStore();
    corrupt.mem.set(CACHE_KEY, "{broken");
    corrupt.store.init();
    expect(corrupt.store.getSnapshot().origin).toBe("bundled");

    const throwing = makeStore({ storage: { getItem: () => { throw new Error("blocked"); }, setItem: () => { throw new Error("blocked"); } } });
    throwing.store.init();
    expect(throwing.store.getSnapshot().origin).toBe("bundled");
  });

  it("never replaces newer data with an older server response", async () => {
    const fetchImpl = vi.fn(() => okResponse(doc({ generatedAt: "2026-12-15T06:00:00Z" }), { "X-JobDedo-Checked-At": "2026-12-15T09:59:00Z" }));
    const { store, mem } = makeStore({ fetchImpl });
    mem.set(CACHE_KEY, JSON.stringify({
      v: 2,
      savedAt: "2026-12-15T09:00:00Z",
      entries: {
        "https://worker.example/v1/live": {
          etag: ETAG_1,
          checkedAt: "2026-12-15T09:00:00Z",
          body: doc({ generatedAt: "2026-12-15T09:00:00Z" }),
        },
      },
    }));
    store.init();
    await store.refresh();
    expect(store.getSnapshot().data.generatedAt).toBe("2026-12-15T09:00:00Z");
    expect(store.getSnapshot().checkedAt).toBe("2026-12-15T09:00:00Z");
    expect(store.getSnapshot().status).toBe("ok");
  });

  it("survives a cache write failure after a good fetch", async () => {
    const { store } = makeStore({ fetchImpl: vi.fn(() => okResponse(doc())), storage: { getItem: () => null, setItem: () => { throw new Error("quota"); } } });
    await store.refresh();
    expect(store.getSnapshot().origin).toBe("network");
  });

  it("notifies subscribers and supports unsubscribe", async () => {
    const { store } = makeStore({ fetchImpl: vi.fn(() => okResponse(doc())) });
    const listener = vi.fn();
    const off = store.subscribe(listener);
    await store.refresh();
    expect(listener).toHaveBeenCalled();
    const calls = listener.mock.calls.length;
    off();
    await store.refresh();
    expect(listener.mock.calls.length).toBe(calls);
  });
});

describe("types", () => {
  it("LiveData shape is stable", () => {
    const d: LiveData = parse(doc())!;
    expect(Object.keys(d).sort()).toEqual(["contentHash", "generatedAt", "lastChangeAt", "news", "notices", "sources", "stats"]);
  });
});
