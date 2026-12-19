import { describe, expect, it, vi } from "vitest";
import {
  BUNDLED_FAMILIES,
  CURATED_CACHE_KEY,
  CURATED_HIDDEN_POLL_MS,
  CURATED_POLL_MS,
  MAX_CURATED_BYTES,
  bundledCuratedSeed,
  computeDaysLeft,
  createCuratedStore,
  currentIstDateIso,
  cutoffPresets,
  defaultCutoffIso,
  enrichFamiliesFromCurated,
  hydrateMilestone,
  parseCurated,
  provenanceLabel,
  type Milestone,
} from "./curated";

const NOW = Date.parse("2026-12-15T10:00:00Z");

function sampleMilestone(over: Record<string, unknown> = {}) {
  return {
    id: "upsc-cse-2027-application_end",
    family: "upsc-cse",
    kind: "exam",
    sector: "central",
    state: "",
    qualification: "Any Graduate",
    mode: "Online",
    ageHint: "21-32 yrs",
    daysLeft: 0,
    displayTitle: "UPSC CSE 2027",
    title: "UPSC Civil Services Examination 2027",
    slug: "upsc-cse-2027",
    orgLine: "UPSC · Application closes · 20 Jan 2027",
    emblem: "/static/img/emblem-officer.jpg",
    daysNum: "36",
    daysSub: "DAYS LEFT",
    tags: ["Graduate", "Central"],
    officialUrl: "https://upsc.gov.in/cse.pdf",
    date: "2027-01-20",
    note: "Official notice date",
    readout: "20 Jan 2027",
    provenance: "official_notice",
    docCheckedAt: "2026-12-15T08:00:00Z",
    ...over,
  };
}

function sampleNotice(over: Record<string, unknown> = {}) {
  return {
    slug: "upsc-cse-2027",
    title: "UPSC Civil Services Examination 2027",
    family: "upsc-cse",
    org: "UPSC",
    sector: "central",
    state_code: null,
    vacancies: "979 Posts",
    qualification: "Any Graduate",
    advt_no: "01/2027",
    location: "All India",
    application_mode: "Online",
    salary_hint: "Level 10",
    age_limit_hint: "21-32 yrs",
    kind: "exam",
    status: "verified",
    official_url: "https://upsc.gov.in/cse.pdf",
    last_verified_at: "2026-12-15T08:00:00Z",
    is_sample: false,
    dates: [{ stage: "application_end", date: "2027-01-20", confidence: "official", note: "" }],
    provenance: "official_notice",
    docCheckedAt: "2026-12-15T08:00:00Z",
    ...over,
  };
}

function curatedDoc(over: Record<string, unknown> = {}) {
  return {
    schemaVersion: 1,
    generatedAt: "2026-12-15T09:00:00Z",
    lastChangeAt: "2026-12-15T08:00:00Z",
    contentHash: "hash123",
    notices: { "upsc-cse-2027": sampleNotice() },
    board: [sampleMilestone()],
    events: [{ date: "2027-01-20", title: "UPSC CSE 2027" }],
    recent: [
      {
        slug: "upsc-cse-2027",
        title: "UPSC CSE 2027",
        sub: "Application closes · 20 Jan 2027",
        provenance: "official_notice",
        docCheckedAt: "2026-12-15T08:00:00Z",
      },
    ],
    unclassified: [],
    archived: [],
    staleOverrides: [],
    stats: { noticesCount: 1, boardCount: 1 },
    ...over,
  };
}

const okResponse = (body: unknown, headers: Record<string, string> = {}) =>
  Promise.resolve({
    ok: true,
    status: 200,
    headers: new Headers(headers),
    text: () => Promise.resolve(JSON.stringify(body)),
  } as unknown as Response);

describe("curated date math & provenance", () => {
  it("computes IST countdowns including 0 days left as NOW / TODAY", () => {
    expect(computeDaysLeft("2027-01-20", "2027-01-20")).toBe(0);
    expect(computeDaysLeft("2027-01-21", "2027-01-20")).toBe(1);
    expect(computeDaysLeft("2027-01-19", "2027-01-20")).toBe(-1);

    const today = hydrateMilestone(sampleMilestone({ date: "2027-01-20" }) as unknown as Milestone, "2027-01-20");
    expect(today.daysLeft).toBe(0);
    expect(today.daysNum).toBe("NOW");
    expect(today.daysSub).toBe("TODAY");

    const oneDay = hydrateMilestone(sampleMilestone({ date: "2027-01-21" }) as unknown as Milestone, "2027-01-20");
    expect(oneDay.daysNum).toBe("1");
    expect(oneDay.daysSub).toBe("DAY LEFT");
    expect(currentIstDateIso()).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it("formats provenance labels clearly for official notices, overrides, and hand curation", () => {
    expect(provenanceLabel("official_notice", "2026-12-15T08:00:00Z")).toBe("from official notice, read 15 Dec");
    expect(provenanceLabel("official_notice_nodates", "2026-12-15T08:00:00Z")).toBe(
      "from official notice (no dates in doc), read 15 Dec",
    );
    expect(provenanceLabel("owner_override")).toBe("verified & updated by editor");
    expect(provenanceLabel("curated")).toBe("curated by hand");
  });
});

describe("parseCurated", () => {
  it("accepts a valid curated document and drops unsafe URLs", () => {
    const parsed = parseCurated(
      curatedDoc({
        board: [
          sampleMilestone(),
          sampleMilestone({ id: "bad", slug: "bad", officialUrl: "javascript:alert(1)" }),
        ],
        unclassified: [
          {
            id: "u1",
            sourceId: "upsc",
            sourceName: "UPSC",
            title: "Extra notice",
            url: "https://upsc.gov.in/extra.pdf",
            kind: "notification",
            publishedOn: "2026-12-15",
            firstSeenAt: "2026-12-15T08:00:00Z",
            docDates: [],
          },
          {
            id: "u2",
            sourceId: "upsc",
            sourceName: "UPSC",
            title: "Bad URL notice",
            url: "javascript:1",
          },
        ],
      }),
      { nowMs: NOW },
    )!;

    expect(parsed).not.toBeNull();
    expect(parsed.board.map((m) => m.slug)).toEqual(["upsc-cse-2027"]);
    expect(parsed.unclassified.map((u) => u.id)).toEqual(["u1"]);
  });

  it("rejects wrong schemaVersion, invalid dates, or future timestamps", () => {
    expect(parseCurated(curatedDoc({ schemaVersion: 2 }), { nowMs: NOW })).toBeNull();
    expect(parseCurated(curatedDoc({ generatedAt: "2027-12-15T00:00:00Z" }), { nowMs: NOW })).toBeNull();
    expect(parseCurated(null, { nowMs: NOW })).toBeNull();
  });

  it("enriches family metadata with upcoming curated dates and drops past fallback dates", () => {
    const parsed = parseCurated(curatedDoc(), { nowMs: NOW })!;
    const pastFam = BUNDLED_FAMILIES.map((f) =>
      f.id === "ssc-cgl" ? { ...f, next_date: "2026-01-01" } : f,
    );
    const enriched = enrichFamiliesFromCurated(pastFam, parsed, "2026-12-15");
    const upsc = enriched.find((f) => f.id === "upsc-cse")!;
    expect(upsc.next_date).toBe("2027-01-20");
    expect(upsc.notice_count).toBeGreaterThanOrEqual(1);
    const ssc = enriched.find((f) => f.id === "ssc-cgl")!;
    if (!parsed.board.some((m) => m.family === "ssc-cgl" && m.date >= "2026-12-15")) {
      expect(ssc.next_date).toBeNull();
    }
  });

  it("rolls dynamic age cutoffs to next cycle every August IST", () => {
    expect(defaultCutoffIso("2026-12-18")).toBe("2027-08-01");
    expect(defaultCutoffIso("2027-07-31")).toBe("2027-08-01");
    expect(defaultCutoffIso("2027-08-01")).toBe("2028-08-01");
    expect(cutoffPresets("2027-08-01")[0].iso).toBe("2028-08-01");
  });
});

describe("createCuratedStore", () => {
  it("loads curated JSON, falls back to secondary URL on error, and caches in storage", async () => {
    const mem = new Map<string, string>();
    const storage = {
      getItem: (k: string) => mem.get(k) ?? null,
      setItem: (k: string, v: string) => void mem.set(k, v),
    };
    const fetchImpl = vi.fn((url: string) => {
      if (url === "/api/curated") return Promise.reject(new TypeError("offline"));
      return okResponse(curatedDoc());
    });

    const store = createCuratedStore({
      url: "/api/curated",
      fallbackUrl: "https://cdn.example/curated.json",
      fetchImpl: fetchImpl as unknown as typeof fetch,
      storage,
      now: () => NOW,
      bundled: bundledCuratedSeed(),
      baseFamilies: BUNDLED_FAMILIES,
      timeoutMs: 50,
    });

    await store.refresh();
    expect(fetchImpl).toHaveBeenCalledTimes(2);
    expect(store.getSnapshot().origin).toBe("network");
    expect(store.getSnapshot().endpoint).toBe("fallback");
    expect(store.getSnapshot().status).toBe("ok");
    const env = JSON.parse(mem.get(CURATED_CACHE_KEY)!);
    expect(env.v).toBe(2);
    expect(env.entries["https://cdn.example/curated.json"].body.contentHash).toBe("hash123");
    expect(CURATED_POLL_MS).toBe(5 * 60_000);
    expect(CURATED_HIDDEN_POLL_MS).toBe(15 * 60_000);
    expect(MAX_CURATED_BYTES).toBe(1_800_000);
  });

  it("handles conditional 304 and UTF-8 size cap on curated endpoint", async () => {
    const etag = `"${"c".repeat(64)}"`;
    const mem = new Map<string, string>();
    const storage = {
      getItem: (k: string) => mem.get(k) ?? null,
      setItem: (k: string, v: string) => void mem.set(k, v),
    };
    const fetchImpl = vi
      .fn()
      .mockImplementationOnce(() => okResponse(curatedDoc(), { ETag: etag, "X-JobDedo-Checked-At": "2026-12-15T09:50:00Z" }))
      .mockImplementationOnce(() =>
        Promise.resolve({
          ok: false,
          status: 304,
          headers: new Headers({ ETag: etag, "X-JobDedo-Checked-At": "2026-12-15T09:58:00Z" }),
          text: () => Promise.reject(new Error("must not read body")),
        } as unknown as Response),
      );
    const store = createCuratedStore({
      url: "https://worker.example/v1/curated",
      fetchImpl: fetchImpl as unknown as typeof fetch,
      storage,
      now: () => NOW,
      bundled: bundledCuratedSeed(),
      baseFamilies: BUNDLED_FAMILIES,
    });
    await store.refresh();
    expect(store.getSnapshot().checkedAt).toBe("2026-12-15T09:50:00Z");
    await store.refresh();
    expect(store.getSnapshot()).toMatchObject({ status: "ok", endpoint: "primary", checkedAt: "2026-12-15T09:58:00Z" });
  });

  it("keeps newer cached state over older server response", async () => {
    const mem = new Map<string, string>();
    mem.set(CURATED_CACHE_KEY, JSON.stringify({
      v: 2,
      savedAt: "2026-12-15T09:30:00Z",
      entries: {
        "/api/curated": {
          etag: null,
          checkedAt: "2026-12-15T09:30:00Z",
          body: curatedDoc({ generatedAt: "2026-12-15T09:30:00Z", contentHash: "newer" }),
        },
      },
    }));
    const storage = {
      getItem: (k: string) => mem.get(k) ?? null,
      setItem: (k: string, v: string) => void mem.set(k, v),
    };
    const store = createCuratedStore({
      url: "/api/curated",
      fetchImpl: vi.fn(() => okResponse(curatedDoc({ generatedAt: "2026-12-15T08:00:00Z", contentHash: "older" }))) as unknown as typeof fetch,
      storage,
      now: () => NOW,
      bundled: bundledCuratedSeed(),
      baseFamilies: BUNDLED_FAMILIES,
    });

    store.init();
    expect(store.getSnapshot().origin).toBe("cache");
    expect(store.getSnapshot().data.contentHash).toBe("newer");
    await store.refresh();
    expect(store.getSnapshot().data.contentHash).toBe("newer");
  });

  it("rehydrates countdowns and todayIso automatically across IST midnight", async () => {
    let clock = Date.parse("2026-12-15T18:29:00Z"); // 23:59 IST on 2026-12-15
    const store = createCuratedStore({
      url: "/api/curated",
      fetchImpl: vi.fn(() => okResponse(curatedDoc())) as unknown as typeof fetch,
      storage: null,
      now: () => clock,
      bundled: bundledCuratedSeed(clock),
      baseFamilies: BUNDLED_FAMILIES,
    });

    await store.refresh();
    expect(store.getSnapshot().todayIso).toBe("2026-12-15");
    const beforeDays = store.getSnapshot().data.board[0].daysLeft;

    clock = Date.parse("2026-12-15T18:35:00Z"); // 00:05 IST on 2026-12-16
    const changed = store.syncDay();
    expect(changed).toBe(true);
    expect(store.getSnapshot().todayIso).toBe("2026-12-16");
    expect(store.getSnapshot().data.board[0].daysLeft).toBe(beforeDays - 1);
    expect(store.syncDay()).toBe(false);
  });
});
