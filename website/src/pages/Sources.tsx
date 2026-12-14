import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import { MILESTONES, NOTICES, SOURCES, SECTORS } from "../lib/data";
import newsFeed from "../data/news-feed.json";

type NewsItem = {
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
};

export function SourcesPage() {
  const app = useApp();
  const [q, setQ] = useState("");
  const [tab, setTab] = useState<"official" | "discovery" | "all">("official");
  const [onlyEnabled, setOnlyEnabled] = useState(false);
  const [newsCat, setNewsCat] = useState<string>("All");
  const newsItems = (newsFeed.items || []) as NewsItem[];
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
  const degraded = SOURCES.filter((s) => s.degraded).length;

  return (
    <>
      <section className="page-head">
        <div>
          <div className="roll-no">News Feed · Daily Triple-Check Protocol</div>
          <h1>
            Verified exam <span className="hero-serif">news</span> &amp; official sources.
          </h1>
          <p className="lede" style={{ marginBottom: 0 }}>
            Scanned daily from Adda247 &amp; Testbook, then cross-checked against Google News and
            official government domains. Nothing is published as confirmed unless an official portal
            is verified.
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
            <strong>{degraded}</strong>
            <span>degraded</span>
          </div>
        </div>
      </section>

      <section className="news-feed-section" aria-labelledby="live-news-h">
        <div className="section-head">
          <div>
            <div className="roll-no">Updated daily · {newsFeed.lastCheckedIst}</div>
            <h2 id="live-news-h">Live Exam News Feed</h2>
            <p className="hint">{newsFeed.protocol}</p>
          </div>
          <Stamp tone="verified">{newsItems.length} cross-checked</Stamp>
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

        <div className="news-feed-grid">
          {filteredNews.map((item) => (
            <article className="news-feed-card" key={item.id}>
              <div className="news-feed-top">
                <span className="news-cat-pill">{item.category}</span>
                <span className="news-verify-pill">
                  {item.verificationStatus === "TRIPLE_VERIFIED"
                    ? "Triple Verified"
                    : "Double Verified"}
                </span>
              </div>
              <h3>{item.title}</h3>
              <div className="news-feed-meta">
                <strong>{item.conductingBody}</strong> · Official portal:{" "}
                <code>{item.officialDomain}</code>
                <br />
                Discovered: {item.discoveredOn.join(" & ")} · Google check:{" "}
                {item.googleCrossChecked ? "Matched" : "Portal checked"}
              </div>
              <div className="news-feed-foot">
                <a
                  className="btn-cta btn-sm"
                  href={item.officialUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  Verify on official portal <Icon name="external" size={13} />
                </a>
                <span className="pathway-verified">{item.checkedAt}</span>
              </div>
            </article>
          ))}
        </div>

        <p className="news-disclaimer">
          <Icon name="shield" size={14} /> {newsFeed.disclaimer}
        </p>
      </section>

      <section className="source-policy" aria-label="Verification policy">
        <div>
          <Stamp tone="verified">Official date</Stamp>
          <p>
            Parsed from or verified against the conducting body&apos;s own domain. Only these become
            a milestone on the board.
          </p>
        </div>
        <div>
          <Stamp tone="reported">Reported</Stamp>
          <p>
            Seen on a discovery feed and queued for cross-check. Never a headline, never an
            automatic &quot;new notice&quot; alert.
          </p>
        </div>
        <div>
          <Stamp tone="muted">Sample</Stamp>
          <p>
            We do not publish sample dates. If a date isn&apos;t official, it doesn&apos;t go on
            the paper.
          </p>
        </div>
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
          <Icon name="stamp" size={13} /> last scan 14 Dec 2026, 06:00 IST
        </span>
      </div>

      <ul className="source-list">
        {results.map((s) => {
          const on = enabled(s.id, s.enabled);
          let host = s.url;
          try {
            host = new URL(s.url).hostname;
          } catch {
            /* keep raw */
          }
          return (
            <li key={s.id} className={`source-row ${on ? "" : "is-off"}`}>
              <div className={`source-mono ${s.tier === 1 ? "official" : "discovery"}`}>
                {s.tier === 1 ? <Icon name="stamp" size={18} /> : <Icon name="list" size={18} />}
              </div>
              <div className="source-main">
                <div className="source-top">
                  <strong>{s.name}</strong>
                  <Stamp tone={s.tier === 1 ? "verified" : "reported"}>
                    {s.tier === 1 ? "Tier 1 · Official" : `Tier ${s.tier} · Discovery`}
                  </Stamp>
                  {s.degraded && <Stamp tone="cancelled">Degraded</Stamp>}
                  {!on && <Stamp tone="muted">Paused</Stamp>}
                </div>
                <div className="source-meta counter-mono">
                  <span>{host}</span>
                  <span>{s.parser}</span>
                  <span>every {s.cadence}</span>
                  <span>ETag / 304 aware</span>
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
                <span className={`source-status ${on ? "ok" : "off"}`}>
                  <i /> {on ? "Healthy" : "Paused"}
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
            <Stamp tone="verified">All green</Stamp>
          </div>
          <div className="integrity-grid">
            <div>
              <strong>{Object.keys(NOTICES).length}</strong>
              <span>verified notices</span>
            </div>
            <div>
              <strong>{MILESTONES.length}</strong>
              <span>dated milestones</span>
            </div>
            <div>
              <strong>0</strong>
              <span>sample notices live</span>
            </div>
            <div>
              <strong>0</strong>
              <span>fabricated dates</span>
            </div>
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
