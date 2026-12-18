import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import { SOURCES, SECTORS, useCuratedData } from "../lib/data";
import { FreshnessChip } from "../components/Fresh";
import {
  DOC_STAGE_LABEL, NOTICE_KIND_LABEL, formatDay, formatIst, relativeTime, sourceBadge, useLiveData,
  type NoticeKind,
} from "../lib/live";

const ORG_PALETTE: Record<string, { bg: string; fg: string; code: string }> = {
  "ssc.gov.in": { bg: "#9f1239", fg: "#ffffff", code: "SSC" },
  "upsc.gov.in": { bg: "#1e293b", fg: "#fde047", code: "UPSC" },
  "ibps.in": { bg: "#0f766e", fg: "#ffffff", code: "IBPS" },
  "www.ibps.in": { bg: "#0f766e", fg: "#ffffff", code: "IBPS" },
  "sbi.co.in": { bg: "#1d4ed8", fg: "#ffffff", code: "SBI" },
  "sbi.bank.in": { bg: "#1d4ed8", fg: "#ffffff", code: "SBI" },
  "rbi.org.in": { bg: "#1e3a8a", fg: "#facc15", code: "RBI" },
  "www.rbi.org.in": { bg: "#1e3a8a", fg: "#facc15", code: "RBI" },
  "nta.ac.in": { bg: "#4338ca", fg: "#ffffff", code: "NTA" },
  "exams.nta.ac.in": { bg: "#4338ca", fg: "#ffffff", code: "NTA" },
  "indianrailways.gov.in": { bg: "#047857", fg: "#ffffff", code: "RRB" },
  "rrbapply.gov.in": { bg: "#047857", fg: "#ffffff", code: "RRB" },
  "ctet.nic.in": { bg: "#0369a1", fg: "#ffffff", code: "CTET" },
  "isro.gov.in": { bg: "#ea580c", fg: "#ffffff", code: "ISRO" },
  "drdo.gov.in": { bg: "#334155", fg: "#38bdf8", code: "DRDO" },
  "sebi.gov.in": { bg: "#1e40af", fg: "#ffffff", code: "SEBI" },
  "www.sebi.gov.in": { bg: "#1e40af", fg: "#ffffff", code: "SEBI" },
};

function DomainLogo({
  domain,
  label,
  size = 44,
}: {
  domain: string;
  label: string;
  size?: number;
}) {
  const [useSeal, setUseSeal] = useState(false);
  const cleanHost = domain.replace(/^https?:\/\//, "").split("/")[0].toLowerCase();
  const preset = ORG_PALETTE[cleanHost];
  const fallbackCode =
    preset?.code ||
    label
      .replace(/[^A-Za-z0-9 ]/g, "")
      .split(/\s+/)
      .filter((w) => !["of", "and", "the", "for", "portal", "board"].includes(w.toLowerCase()))
      .slice(0, 2)
      .map((w) => w[0]?.toUpperCase() || "")
      .join("") ||
    cleanHost.slice(0, 3).toUpperCase();

  if (useSeal || !cleanHost) {
    return (
      <span
        className="domain-logo-fallback"
        style={{
          width: size,
          height: size,
          fontSize: fallbackCode.length >= 4 ? Math.max(10, Math.round(size * 0.25)) : Math.max(11, Math.round(size * 0.3)),
          background: preset?.bg || "linear-gradient(135deg, #0f766e 0%, #115e59 100%)",
          color: preset?.fg || "#ffffff",
        }}
        aria-hidden="true"
      >
        {fallbackCode}
      </span>
    );
  }

  return (
    <img
      className="domain-logo-img"
      src={`https://www.google.com/s2/favicons?domain=${encodeURIComponent(cleanHost)}&sz=128`}
      alt=""
      width={size}
      height={size}
      loading="lazy"
      onLoad={(e) => {
        if (e.currentTarget.naturalWidth <= 24) setUseSeal(true);
      }}
      onError={() => setUseSeal(true)}
    />
  );
}

export function SourcesPage() {
  const app = useApp();
  const [q, setQ] = useState("");
  const [tab, setTab] = useState<"official" | "discovery" | "all">("official");
  const [onlyEnabled, setOnlyEnabled] = useState(false);
  const [newsCat, setNewsCat] = useState<string>("All");
  const [refreshingPipeline, setRefreshingPipeline] = useState(false);
  const live = useLiveData();
  const curated = useCuratedData();
  const newsItems = live.data.news.items;
  const [noticeKind, setNoticeKind] = useState<"all" | NoticeKind>("all");
  const [noticeLimit, setNoticeLimit] = useState(12);
  const filteredNews = useMemo(() => {
    if (newsCat === "All") return newsItems;
    return newsItems.filter((item) => item.category === newsCat);
  }, [newsItems, newsCat]);

  const enabled = (id: string, fallback: boolean) =>
    app.sourceOverrides[id] ?? fallback;

  const results = useMemo(() => {
    const needle = q.trim().toLowerCase();
    return SOURCES.filter((s) => {
      if (tab === "official" && s.tier !== 1) return false;
      if (tab === "discovery" && s.tier === 1) return false;
      if (onlyEnabled && !enabled(s.id, s.enabled)) return false;
      if (!needle) return true;
      return (
        s.name.toLowerCase().includes(needle) ||
        s.id.toLowerCase().includes(needle) ||
        s.url.toLowerCase().includes(needle) ||
        s.parser.toLowerCase().includes(needle)
      );
    });
  }, [q, tab, onlyEnabled, app.sourceOverrides]);

  const enabledCount = SOURCES.filter((s) => enabled(s.id, s.enabled)).length;
  const officialCount = SOURCES.filter((s) => s.tier === 1).length;
  const discoveryCount = SOURCES.filter((s) => s.tier !== 1).length;
  const needAttention = SOURCES.filter((s) => {
    const st = live.data.sources[s.id]?.status;
    return s.tier === 1 && enabled(s.id, s.enabled) && (st === "failing" || st === "degraded");
  }).length;
  const defaultOn = useMemo(() => new Map(SOURCES.map((s) => [s.id, s.enabled])), []);
  const visibleNotices = useMemo(
    () => live.data.notices.filter((n) => enabled(n.sourceId, defaultOn.get(n.sourceId) ?? true)),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [live.data.notices, app.sourceOverrides, defaultOn],
  );
  const filteredNotices = useMemo(
    () => (noticeKind === "all" ? visibleNotices : visibleNotices.filter((n) => n.kind === noticeKind)),
    [visibleNotices, noticeKind],
  );
  const shownNotices = filteredNotices.slice(0, noticeLimit);
  const sampleNotices = Object.values(curated.notices).filter((n) => n.is_sample === true).length;

  const triggerRefresh = async () => {
    if (refreshingPipeline) return;
    setRefreshingPipeline(true);
    try {
      // Optional backend hook. The production site is static: scans run hourly on GitHub Actions,
      // so a manual click simply reloads the latest published scan.
      const refreshApi = (import.meta as { env?: Record<string, string | undefined> }).env
        ?.VITE_REFRESH_API_URL;
      if (refreshApi) {
        const res = await fetch(refreshApi, { method: "POST" });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
      }
      await Promise.all([live.refresh(), curated.refresh()]);
      if (live.error) {
        app.showToast("Could not load the latest scan. Check your connection and try again.");
      } else if (refreshApi) {
        app.showToast("Official sources re-scanned and board updated");
      } else {
        app.showToast("Reloaded the latest published scan (scans run every hour)");
      }
    } catch {
      app.showToast("Could not load the latest scan. Check your connection and try again.");
    } finally {
      setRefreshingPipeline(false);
    }
  };

  return (
    <>
      <section className="page-head">
        <div>
          <div className="roll-no">Live updates · checked every hour</div>
          <h1>
            Latest exam <span className="hero-serif">updates</span> &amp; official sources.
          </h1>
          <p className="lede" style={{ marginBottom: 0 }}>
            Admit cards, results, answer keys and new notifications, re-checked every hour and linked
            directly to the conducting body&apos;s official portal. <FreshnessChip />
          </p>
        </div>
        <div className="page-head-stats">
          <div>
            <strong>{enabledCount}</strong>
            <span>watching now</span>
          </div>
          <div>
            <strong>{officialCount}</strong>
            <span>tier-1 official</span>
          </div>
          <div>
            <strong>{needAttention}</strong>
            <span>need attention</span>
          </div>
        </div>
      </section>

      <section className="news-feed-section" aria-labelledby="live-news-h">
        <div className="section-head">
          <div>
            <div className="roll-no">Top stories · {live.data.news.lastCheckedIst || "waiting for the first update"}</div>
            <h2 id="live-news-h">Exam News Feed</h2>
          </div>
          <span className="counter-mono">{filteredNews.length} stories</span>
        </div>

        <div className="news-feed-filters" role="tablist" aria-label="Filter exam news">
          {["All", "Admit Card", "Result", "Notification", "Answer Key", "Exam Update"].map((cat) => (
            <button
              key={cat}
              type="button"
              className={`pf-chip ${newsCat === cat ? "on" : ""}`}
              onClick={() => setNewsCat(cat)}
            >
              {cat}
            </button>
          ))}
        </div>

        <div className="news-hscroll" role="region" aria-label="Horizontal exam news feed">
          {filteredNews.map((item) => {
            return (
              <a
                className="gnews-card"
                key={item.id}
                href={item.officialUrl}
                target="_blank"
                rel="noopener noreferrer"
              >
                <div className="gnews-thumb-wrap">
                  <div className="gnews-logo-plate">
                    <DomainLogo domain={item.officialDomain} label={item.conductingBody} size={56} />
                  </div>
                  <span className="gnews-cat">{item.category}</span>
                </div>
                <div className="gnews-body">
                  <div className="gnews-source">
                    <strong>{item.conductingBody}</strong>
                    <span>· {item.officialDomain}</span>
                  </div>
                  <h3>{item.title}</h3>
                  <div className="gnews-foot">
                    <span>{item.checkedAt}</span>
                    <span className="gnews-open">
                      Official <Icon name="external" size={12} />
                    </span>
                  </div>
                </div>
              </a>
            );
          })}
        </div>
      </section>

      <section className="live-notices" aria-labelledby="live-notices-h">
        <div className="section-head">
          <div>
            <div className="roll-no">
              Straight from official sites · checked {relativeTime(live.data.generatedAt, live.nowMs)}
            </div>
            <h2 id="live-notices-h">Latest official notices</h2>
          </div>
          <span className="counter-mono">
            {shownNotices.length} of {filteredNotices.length}
          </span>
        </div>
        <div className="news-feed-filters" role="tablist" aria-label="Filter notices by type">
          {(["all", "notification", "admit_card", "result", "answer_key", "corrigendum"] as const).map((k) => (
            <button
              key={k}
              type="button"
              className={`pf-chip ${noticeKind === k ? "on" : ""}`}
              onClick={() => {
                setNoticeKind(k);
                setNoticeLimit(12);
              }}
            >
              {k === "all" ? "All" : NOTICE_KIND_LABEL[k]}
            </button>
          ))}
        </div>
        {shownNotices.length === 0 ? (
          <p className="empty-state">
            {live.data.generatedAt
              ? "No notices of this type right now. We check every hour."
              : "The first automatic scan hasn't finished yet. Official notices will appear here as soon as it has."}
          </p>
        ) : (
          <ul className="live-notice-list">
            {shownNotices.map((n) => {
              const isNew = !n.backfill && live.nowMs - Date.parse(n.firstSeenAt) < 24 * 3_600_000;
              return (
                <li key={n.id} className="live-notice">
                  <span className="live-notice-kind">{NOTICE_KIND_LABEL[n.kind]}</span>
                  <div>
                    <a className="live-notice-title" href={n.url} target="_blank" rel="noopener noreferrer">
                      {n.title}
                    </a>
                    {n.docDates.length > 0 && (
                      <div className="live-notice-dates" title="Read from the official notice document. Always confirm on the official site.">
                        {n.docDates.slice(0, 4).map((d) => (
                          <span key={`${d.stage}-${d.date}`} className={`live-date ${d.confidence}`}>
                            {DOC_STAGE_LABEL[d.stage]}: <strong>{formatDay(d.date)}</strong>
                            {d.confidence === "expected" ? " (expected)" : ""}
                          </span>
                        ))}
                      </div>
                    )}
                    <div className="live-notice-meta">
                      <span>{n.sourceName}</span>
                      {n.vacancies && <span>{n.vacancies}</span>}
                      {n.revision && <span className="live-notice-warn">revises an earlier notice</span>}
                      <span>{n.publishedOn ? `listed ${n.publishedOn}` : `seen ${relativeTime(n.firstSeenAt, live.nowMs)}`}</span>
                      {isNew && <span className="live-notice-new">NEW</span>}
                      {n.relaxedTls && <span className="live-notice-warn">site certificate could not be verified</span>}
                    </div>
                  </div>
                  <a className="live-notice-open" href={n.url} target="_blank" rel="noopener noreferrer">
                    Official <Icon name="external" size={12} />
                  </a>
                </li>
              );
            })}
          </ul>
        )}
        {filteredNotices.length > noticeLimit && (
          <button type="button" className="btn-secondary live-more" onClick={() => setNoticeLimit((l) => l + 12)}>
            Show more
          </button>
        )}
      </section>

      <div className="source-toolbar">
        <div className="segmented">
          {(
            [
              ["official", `Official (${officialCount})`],
              ["discovery", `Discovery (${discoveryCount})`],
              ["all", `All sources (${SOURCES.length})`],
            ] as const
          ).map(([key, label]) => (
            <button
              key={key}
              type="button"
              className={`tab sm ${tab === key ? "active" : ""}`}
              onClick={() => setTab(key)}
            >
              {label}
            </button>
          ))}
        </div>
        <div className="source-toolbar-right">
          <div className="search-line compact">
            <Icon name="search" size={16} />
            <input
              type="search"
              placeholder="Filter by name, domain or parser…"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              aria-label="Search sources"
            />
          </div>
          <label className="switch-label">
            <input
              type="checkbox"
              checked={onlyEnabled}
              onChange={(e) => setOnlyEnabled(e.target.checked)}
            />
            <span>Enabled only</span>
          </label>
        </div>
      </div>

      <div className="results-meta">
        <span className="counter-mono">
          {results.length} source{results.length === 1 ? "" : "s"} on the scan sheet
        </span>
        <span className="counter-mono">
          <Icon name="stamp" size={13} /> last scan {formatIst(live.data.generatedAt)}
        </span>
      </div>

      <ul className="source-list">
        {results.map((s) => {
          const on = enabled(s.id, s.enabled);
          const ls = live.data.sources[s.id];
          const badge = sourceBadge(ls?.status, s.tier, on);
          let host = s.url;
          try {
            host = new URL(s.url).hostname;
          } catch {
            /* keep raw */
          }
          return (
            <li key={s.id} className={`source-row ${on ? "" : "is-off"}`}>
              <div className={`source-mono ${s.tier === 1 ? "official" : "discovery"}`}>
                <DomainLogo domain={host} label={s.name} size={34} />
              </div>
              <div className="source-main">
                <div className="source-top">
                  <strong>{s.name}</strong>
                  <Stamp tone={s.tier === 1 ? "verified" : "reported"}>
                    {s.tier === 1 ? "Tier 1 · Official" : `Tier ${s.tier} · Discovery`}
                  </Stamp>
                  {on && ls?.status === "degraded" && <Stamp tone="cancelled">Degraded</Stamp>}
                  {!on && <Stamp tone="muted">Paused</Stamp>}
                </div>
                <div className="source-meta counter-mono">
                  <span>{host}</span>
                  <span>{s.parser}</span>
                  <span>{s.tier === 1 ? `checks about every ${s.cadence}` : "cross-check signal"}</span>
                  <span>
                    {ls?.lastAttemptAt
                      ? `last checked ${relativeTime(ls.lastAttemptAt, live.nowMs)}`
                      : s.tier === 1
                        ? "not scanned yet"
                        : "used to confirm news"}
                  </span>
                </div>
                <div className="source-cats">
                  {(s.category || []).map((cat) => (
                    <span key={cat} className="source-chip">
                      {cat}
                    </span>
                  ))}
                  <span className="source-chip muted">
                    {SECTORS.find((x) => x.code === s.tier.toString())?.label ? "govt" : "verified"}
                  </span>
                </div>
              </div>
              <div className="source-side">
                <span className={`source-status ${badge.tone}`}>
                  <i /> {badge.text}
                </span>
                <a
                  className="mini-link"
                  href={s.homepage || s.url}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  Visit <Icon name="external" size={12} />
                </a>
                <button
                  type="button"
                  className={`switch ${on ? "on" : ""}`}
                  role="switch"
                  aria-checked={on}
                  aria-label={`${on ? "Pause" : "Enable"} ${s.name}`}
                  onClick={() => app.toggleSource(s.id, !on)}
                >
                  <span />
                </button>
              </div>
            </li>
          );
        })}
      </ul>

      {results.length === 0 && (
        <p className="empty-state">No source matches that filter. Try the domain or a tier.</p>
      )}

      <div className="grid-2col">
        <section className="section-block" style={{ marginTop: "1.5rem" }} aria-labelledby="integrity-h">
          <div className="section-head">
            <h2 id="integrity-h">Integrity checks</h2>
            {needAttention > 0 ? (
              <Stamp tone="cancelled">{needAttention} need attention</Stamp>
            ) : live.data.stats.sourcesOk > 0 ? (
              <Stamp tone="verified">All scanned sources healthy</Stamp>
            ) : (
              <Stamp tone="reported">Waiting for the first scan</Stamp>
            )}
          </div>
          <div className="integrity-grid">
            <div>
              <strong>{Object.keys(curated.notices).length}</strong>
              <span>verified notices</span>
            </div>
            <div>
              <strong>{curated.milestones.length}</strong>
              <span>dated milestones</span>
            </div>
            <div>
              <strong>{sampleNotices}</strong>
              <span>sample notices live</span>
            </div>
            <div>
              <strong>{live.data.stats.noticesTotal}</strong>
              <span>official notices tracked live</span>
            </div>
            {curated.unclassified.length > 0 && (
              <div>
                <strong>{curated.unclassified.length}</strong>
                <span>awaiting family match</span>
              </div>
            )}
            {curated.staleOverrides.length > 0 && (
              <div>
                <strong>{curated.staleOverrides.length}</strong>
                <span>stale editor overrides</span>
              </div>
            )}
          </div>
          <div className="side-actions" style={{ marginTop: "0.75rem" }}>
            <button
              type="button"
              className="btn-secondary btn-sm"
              onClick={triggerRefresh}
              disabled={refreshingPipeline}
            >
              <Icon name="refresh" size={13} />{" "}
              {refreshingPipeline ? "Checking for the latest scan…" : "Reload latest scan"}
            </button>
          </div>
          <p className="inline-note">
            <Icon name="lock" size={13} /> Source pauses are stored in this browser only. Publishing
            changes stay with the operator desk.
          </p>
        </section>

        <section className="section-block" style={{ marginTop: "1.5rem" }} aria-labelledby="policy-h">
          <div className="section-head">
            <h2 id="policy-h">Publisher policy</h2>
            <span className="counter-mono">No ads, no resale</span>
          </div>
          <p className="hint">
            We link to official notices and quote only the minimum needed to help you plan. We never
            mirror paid PDFs or sell data.
          </p>
          <div className="side-actions">
            <a className="btn-secondary" href="#/opt-out">
              Publisher opt-out
            </a>
            <a className="btn-secondary" href="#/about">
              Read our pledge
            </a>
          </div>
        </section>
      </div>
    </>
  );
}
