import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import fallbackJson from "../data/generated/live.fallback.json";

const NOW = Date.now();
const iso = (minAgo: number) => new Date(NOW - minAgo * 60_000).toISOString().replace(/\.\d{3}Z$/, "Z");

function liveDoc() {
  return {
    schemaVersion: 1, generatedAt: iso(12), lastChangeAt: iso(90), contentHash: "h",
    stats: { sourcesTotal: 46, sourcesOk: 45, sourcesFailing: 0, sourcesDegraded: 1, sourcesPending: 0, noticesTotal: 2, newLast24h: 1, newsItems: 0 },
    notices: [
      { id: "a", sourceId: "upsc", sourceName: "UPSC", title: "Notification of Civil Services Examination 2027", url: "https://upsc.gov.in/cse.pdf",
        kind: "notification", publishedOn: null, firstSeenAt: iso(30), lastSeenAt: iso(5), backfill: false, integrity: "verified-tls", linkKind: "notice",
        docDates: [{ stage: "application_end", date: "2027-01-20", confidence: "official" }, { stage: "exam", date: "2027-05-22", confidence: "expected" }],
        docInfo: { vacancies: "979 Posts" } },
      { id: "b", sourceId: "ssc", sourceName: "SSC", title: "Admit Card for CGL Tier-II 2026 Examination", url: "https://ssc.gov.in/x.pdf",
        kind: "admit_card", publishedOn: "2026-12-10", firstSeenAt: iso(5000), lastSeenAt: iso(5), backfill: true, integrity: "relaxed-tls", linkKind: "notice" },
    ],
    sources: [{ id: "upsc", status: "ok", lastAttemptAt: iso(12), lastSuccessAt: iso(12), consecutiveFailures: 0, itemsSeen: 5 },
              { id: "ssc", status: "degraded", lastAttemptAt: iso(12), lastSuccessAt: iso(900), consecutiveFailures: 4, itemsSeen: 0 }],
    news: { lastCheckedIst: "15 Dec 2026, 14:47 IST", items: [] },
  };
}

async function mount() {
  vi.resetModules();
  const { AppProvider } = await import("../lib/store");
  const { SourcesPage } = await import("./Sources");
  return render(<AppProvider><SourcesPage /></AppProvider>);
}

beforeEach(() => {
  localStorage.clear();
});
afterEach(() => cleanup());

describe("Sources page with live data", () => {
  it("renders official notices, document dates and honest status from the network", async () => {
    vi.stubGlobal("fetch", vi.fn(() => Promise.resolve({ ok: true, status: 200, headers: new Headers(), text: () => Promise.resolve(JSON.stringify(liveDoc())) })));
    await mount();
    await waitFor(() => expect(screen.getByText("Notification of Civil Services Examination 2027")).toBeTruthy());
    expect(screen.getByText("Apply by:", { exact: false })).toBeTruthy();
    expect(screen.getByText("20 Jan 2027")).toBeTruthy();
    expect(screen.getByText("979 Posts")).toBeTruthy();
    expect(screen.getByText("site certificate could not be verified")).toBeTruthy();
    expect(screen.getAllByText(/Live data · checked 12 min ago/).length).toBeGreaterThan(0);
    expect(screen.getByText("1 need attention")).toBeTruthy();
    expect(screen.queryByText("All green")).toBeNull();
    const link = screen.getByText("Notification of Civil Services Examination 2027").closest("a")!;
    expect(link.getAttribute("rel")).toBe("noopener noreferrer");
    expect(link.getAttribute("target")).toBe("_blank");
  });

  it("still renders honestly when the data host is unreachable", async () => {
    vi.stubGlobal("fetch", vi.fn(() => Promise.reject(new TypeError("offline"))));
    await mount();
    if (fallbackJson.generatedAt === null) {
      await waitFor(() => expect(screen.getAllByText(/first automatic scan hasn't finished|Automatic updates starting soon/).length).toBeGreaterThan(0));
      expect(screen.queryByText("Healthy")).toBeNull();            // never claims health it has not seen
      expect(screen.getAllByText("Not scanned yet").length).toBeGreaterThan(0);
    } else {
      await waitFor(() => expect(screen.getAllByText(/showing saved data/).length).toBeGreaterThan(0));
    }
    expect(screen.queryByText("All green")).toBeNull();
  });
});
