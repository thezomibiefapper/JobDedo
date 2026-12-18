import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Emblem, EmptyState, FitBadge, QualSelect, Stamp, StatePicker } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  SECTORS,
  SOURCES,
  STATES,
  fmtDate,
  useCuratedData,
  type Family,
} from "../lib/data";

const QUAL_TERMS: Record<string, string[]> = {
  "10th": ["10th", "matric"],
  "12th": ["12th"],
  iti_diploma: ["iti", "diploma"],
  graduate: ["graduate", "bachelor"],
  engineering: ["engineering", "b.tech", "b.e"],
  postgrad: ["post", "master", "mba", "mca", "phd"],
  medical: ["mbbs", "medical", "nursing"],
  teaching: ["b.ed", "tet"],
  law: ["law", "llb"],
};

export function SearchPage() {
  const app = useApp();
  const curated = useCuratedData();
  const [q, setQ] = useState(app.route.query.get("q") || "");
  const [sector, setSector] = useState(app.route.query.get("sector") || "");
  const [qualification, setQualification] = useState(
    app.route.query.get("qualification") || "",
  );
  const [stateFilter, setStateFilter] = useState(app.route.query.get("state") || "");
  const [category, setCategory] = useState<"all" | "exam" | "job">("all");
  const [sort, setSort] = useState<"soonest" | "az" | "most">("soonest");
  const [limit, setLimit] = useState(30);

  const results = useMemo(() => {
    const needle = q.trim().toLowerCase();
    const terms = QUAL_TERMS[qualification] || [];
    const rows = curated.families.filter((f) => {
      if (sector && f.sector !== sector) return false;
      if (category !== "all" && f.category !== category) return false;
      if (stateFilter && f.state_code !== stateFilter) return false;
      if (
        qualification &&
        !terms.some((t) => (f.qualification_level || "").toLowerCase().includes(t))
      )
        return false;
      if (!needle) return true;
      return (
        f.name.toLowerCase().includes(needle) ||
        f.org_abbr.toLowerCase().includes(needle) ||
        f.id.toLowerCase().includes(needle) ||
        (f.description || "").toLowerCase().includes(needle) ||
        (f.qualification_level || "").toLowerCase().includes(needle) ||
        f.sector.replace(/_/g, " ").includes(needle)
      );
    });
    return rows.sort((a, b) => {
      if (sort === "az") return a.name.localeCompare(b.name);
      if (sort === "most") return b.notice_count - a.notice_count;
      if (a.next_date && b.next_date) return a.next_date.localeCompare(b.next_date);
      if (a.next_date) return -1;
      if (b.next_date) return 1;
      return a.name.localeCompare(b.name);
    });
  }, [q, sector, qualification, stateFilter, category, sort, curated.families]);

  const activeCount = curated.families.filter((f) => f.notice_count > 0).length;
  const withDates = curated.families.filter((f) => f.next_date).length;
  const watchedCount = app.watched.length;

  return (
    <>
      <section className="page-head">
        <div>
          <div className="roll-no">Directory 03 · every page, every board</div>
          <h1>
            All <span className="hero-serif">{curated.families.length}</span> tracked boards &amp; drives
          </h1>
          <p className="lede" style={{ marginBottom: 0 }}>
            Central commissions, all 36 State &amp; UT boards, PSUs, banks, railways, defence,
            teaching and vetted campus drives. Search by acronym, organisation, state or
            qualification.
          </p>
        </div>
        <div className="page-head-stats">
          <div>
            <strong>{withDates}</strong>
            <span>with official dates</span>
          </div>
          <div>
            <strong>{STATES.length}</strong>
            <span>States &amp; UTs</span>
          </div>
          <div>
            <strong>{watchedCount}</strong>
            <span>on your watchlist</span>
          </div>
        </div>
      </section>

      <section className="search-shell" aria-label="Search the directory">
        <div className="search-line">
          <Icon name="search" size={20} />
          <input
            autoFocus
            type="search"
            value={q}
            placeholder={`Search ${curated.families.length} boards - try “SSC”, “Banking”, “Bihar”, “B.Tech”…`}
            onChange={(e) => {
              setQ(e.target.value);
              setLimit(30);
            }}
            aria-label="Search tracked exam boards"
          />
          {q && (
            <button
              type="button"
              className="icon-btn"
              onClick={() => setQ("")}
              aria-label="Clear search"
            >
              <Icon name="close" size={16} />
            </button>
          )}
        </div>
        <div className="search-filters">
          <div className="segmented">
            {(["all", "exam", "job"] as const).map((c) => (
              <button
                key={c}
                type="button"
                className={`tab sm ${category === c ? "active" : ""}`}
                onClick={() => {
                  setCategory(c);
                  setLimit(30);
                }}
              >
                {c === "all" ? "All boards" : c === "exam" ? "Exams" : "Jobs"}
              </button>
            ))}
          </div>
          <select
            className="state-select"
            value={sector}
            onChange={(e) => {
              setSector(e.target.value);
              setLimit(30);
            }}
            aria-label="Sector filter"
          >
            <option value="">All 11 sectors</option>
            {SECTORS.map((s) => (
              <option key={s.code} value={s.code}>
                {s.label.replace("&amp;", "&")}
              </option>
            ))}
          </select>
          <QualSelect value={qualification} onChange={setQualification} />
          <StatePicker value={stateFilter} onChange={setStateFilter} />
          <select
            className="state-select"
            value={sort}
            onChange={(e) => setSort(e.target.value as typeof sort)}
            aria-label="Sort results"
          >
            <option value="soonest">Soonest deadline</option>
            <option value="az">A → Z</option>
            <option value="most">Most notices</option>
          </select>
        </div>
      </section>

      <div className="results-meta">
        <span className="counter-mono">
          {results.length} board{results.length === 1 ? "" : "s"} found
          {q ? ` for “${q}”` : ""}
        </span>
        <div className="results-meta-right">
          <span className="counter-mono">
            <Icon name="stamp" size={13} /> {activeCount} with official cycles
          </span>
          {(q || sector || qualification || stateFilter || category !== "all") && (
            <button
              type="button"
              className="text-btn"
              onClick={() => {
                setQ("");
                setSector("");
                setQualification("");
                setStateFilter("");
                setCategory("all");
              }}
            >
              Reset search
            </button>
          )}
        </div>
      </div>

      {results.length === 0 ? (
        <EmptyState
          action={
            <button
              type="button"
              className="btn-secondary"
              onClick={() => {
                setQ("");
                setSector("");
                setQualification("");
                setStateFilter("");
                setCategory("all");
              }}
            >
              Clear every filter
            </button>
          }
        >
          No tracked board matches that combination. Try the acronym only (“UPSC”, “KPSC”) or a
          broader sector.
        </EmptyState>
      ) : (
        <ul className="search-results">
          {results.slice(0, limit).map((f) => (
            <SearchRow key={f.id} family={f} query={q} todayIso={curated.todayIso} />
          ))}
        </ul>
      )}

      {results.length > limit && (
        <div className="load-more">
          <button
            type="button"
            className="btn-secondary"
            onClick={() => setLimit((n) => n + 30)}
          >
            Show {Math.min(30, results.length - limit)} more boards
            <Icon name="arrow" size={14} />
          </button>
          <span className="counter-mono">
            Showing {limit} of {results.length}
          </span>
        </div>
      )}

      <section className="section-block" aria-labelledby="quick-states">
        <div className="section-head">
          <div>
            <h2 id="quick-states">Jump to a State / UT board</h2>
            <p className="hint">PSCs, police boards, staff selection &amp; teaching boards.</p>
          </div>
          <span className="counter-mono">28 States · 8 UTs</span>
        </div>
        <div className="state-chip-grid">
          {STATES.map((s) => (
            <button
              key={s.code}
              type="button"
              className={`state-chip ${stateFilter === s.code ? "on" : ""}`}
              onClick={() => {
                setStateFilter(stateFilter === s.code ? "" : s.code);
                setSector("");
                setLimit(30);
              }}
            >
              <strong>{s.code}</strong>
              <span>{s.label.replace(/\s*\(.*\)$/, "")}</span>
            </button>
          ))}
        </div>
      </section>

      <section className="section-block" aria-labelledby="feed-h">
        <div className="section-head">
          <div>
            <h2 id="feed-h">Prefer a machine-readable feed?</h2>
            <p className="hint">
              Every public date is available as JSON, RSS and a standards-compliant calendar.
            </p>
          </div>
          <Stamp tone="verified">Free · no key</Stamp>
        </div>
        <div className="feed-grid">
          <a className="dir-link" href="#/calendar">
            <span>
              <Icon name="calendar" size={15} /> Calendar (.ics)
            </span>
            <span className="counter-mono">{curated.milestones.length} events</span>
          </a>
          <a className="dir-link" href="#/sources">
            <span>
              <Icon name="list" size={15} /> Source audit log
            </span>
            <span className="counter-mono">{SOURCES.length} sources</span>
          </a>
          <button type="button" className="dir-link" onClick={() => app.openDialog("slip")}>
            <span>
              <Icon name="target" size={15} /> Eligibility engine
            </span>
            <span className="counter-mono">Local only</span>
          </button>
        </div>
      </section>
    </>
  );
}

function SearchRow({
  family: f,
  query,
  todayIso,
}: {
  family: Family;
  query: string;
  todayIso: string;
}) {
  const app = useApp();
  const watched = app.watched.includes(f.id);
  const highlight = (text: string) => {
    const needle = query.trim();
    if (!needle) return text;
    const i = text.toLowerCase().indexOf(needle.toLowerCase());
    if (i < 0) return text;
    return (
      <>
        {text.slice(0, i)}
        <mark>{text.slice(i, i + needle.length)}</mark>
        {text.slice(i + needle.length)}
      </>
    );
  };
  const days =
    f.next_date && f.next_date >= todayIso
      ? Math.round(
          (new Date(`${f.next_date}T00:00:00+05:30`).getTime() -
            new Date(`${todayIso}T00:00:00+05:30`).getTime()) /
            86_400_000,
        )
      : null;

  return (
    <li className="search-row">
      <Emblem
        src={familyEmblem(f)}
        size={50}
      />
      <div className="search-row-main">
        <div className="search-row-top">
          <a href={`#/exam/${f.id}`} className="search-row-title">
            {highlight(f.name)}
          </a>
          {f.notice_count > 0 ? (
            <Stamp tone="verified">Official cycle</Stamp>
          ) : (
            <Stamp tone="reported">Watchlist</Stamp>
          )}
        </div>
        <div className="search-row-meta counter-mono">
          {f.org_abbr} · {f.sector.replace(/_/g, " ")}
          {f.state_code ? ` · ${f.state_code}` : " · All India"}
          {f.qualification_level ? ` · ${f.qualification_level}` : ""}
        </div>
        {f.description && <p className="search-row-desc">{f.description}</p>}
        <div className="search-row-tags">
          <FitBadge family={f} profile={app.profile} />
          <span className="source-chip">{f.category === "job" ? "Job" : "Exam"}</span>
          <span className="source-chip">{f.notice_count} notices</span>
        </div>
      </div>
      <div className="search-row-side">
        {f.next_date ? (
          <>
            <span className="counter-mono">Next milestone</span>
            <strong>{fmtDate(f.next_date)}</strong>
            <span className="counter-mono">{days !== null && days >= 0 ? `${days} days left` : "Logged"}</span>
          </>
        ) : (
          <span className="counter-mono">No official date yet</span>
        )}
        <div className="search-row-actions">
          <a className="btn-cta btn-sm" href={`#/exam/${f.id}`}>
            Open hub
          </a>
          <button
            type="button"
            className={`icon-btn ${watched ? "is-watched" : ""}`}
            onClick={() => app.toggleWatch(f.id)}
            aria-label={watched ? `Stop watching ${f.name}` : `Watch ${f.name}`}
            title={watched ? "Watching" : "Watch this exam"}
          >
            <Icon name={watched ? "check" : "bell"} size={16} />
          </button>
        </div>
      </div>
    </li>
  );
}

function familyEmblem(f: Family): string {
  if (f.sector === "police_defence") return "/static/img/emblem-defence.jpg";
  if (f.sector === "banking" || f.sector === "railway")
    return "/static/img/emblem-banking.jpg";
  if (f.sector === "engineering" || f.sector === "psu")
    return "/static/img/emblem-engineering.jpg";
  if (f.sector === "teaching" || f.sector === "medical")
    return "/static/img/emblem-academia.jpg";
  return "/static/img/emblem-officer.jpg";
}
