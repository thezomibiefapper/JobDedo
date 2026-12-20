import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import {
  Emblem,
  EmptyState,
  FitBadge,
  Modal,
  QualSelect,
  SectionHead,
  StatePicker,
  Stamp,
} from "../components/Bits";
import { OmrStrip } from "../components/OmrStrip";
import { Mascot } from "../components/Mascot";
import { useApp } from "../lib/store";
import {
  SECTORS,
  SOURCES,
  STATES,
  checkEligibility,
  fmtDate,
  profileAge,
  profileDegreeLabel,
  provenanceLabel,
  shortDate,
  useCuratedData,
  type Milestone,
} from "../lib/data";
import { formatIst, useLiveData } from "../lib/live";

const QUAL_MATCH: Record<string, string[]> = {
  "10th": ["10th", "Matric"],
  "12th": ["12th"],
  iti_diploma: ["ITI", "Diploma"],
  graduate: ["Graduate"],
  engineering: ["Engineering", "B.Tech", "B.E."],
  postgrad: ["Post Graduate"],
  medical: ["Medical", "Nursing", "MBBS"],
  teaching: ["B.Ed", "TET"],
  law: ["Law", "LLB"],
};

export function BoardPage() {
  const app = useApp();
  const curated = useCuratedData();
  const live = useLiveData();
  const MILESTONES = curated.milestones;
  const FAMILIES = curated.families;
  const FAMILY_BY_ID = curated.familyById;
  const RECENT = curated.recent;
  const heroStops = useMemo(() => MILESTONES.filter((m) => m.daysLeft > 0).slice(0, 13), [MILESTONES]);
  const lastScanStamp = live.data.generatedAt || curated.data.generatedAt;
  const tickerItems = useMemo(() => {
    const upcoming = MILESTONES.filter((m) => m.daysLeft >= 0);
    return (upcoming.length > 5 ? upcoming.slice(2, 6) : upcoming.slice(0, 4));
  }, [MILESTONES]);

  const q = app.route.query;
  const [kind, setKind] = useState<"all" | "exam" | "job">(
    (q.get("category") as "all" | "exam" | "job") || "all",
  );
  const [stateFilter, setStateFilter] = useState(q.get("state") || "");
  const [qualification, setQualification] = useState(q.get("qualification") || "");
  const [sector, setSector] = useState(q.get("sector") || "");
  const [mode, setMode] = useState(q.get("mode") || "");
  const [eligibleOnly, setEligibleOnly] = useState(q.get("eligible") === "1");
  const [savedOnly, setSavedOnly] = useState(false);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [showAllRecent, setShowAllRecent] = useState(false);
  const [showStates, setShowStates] = useState(false);
  const [watchFamily, setWatchFamily] = useState("upsc-cse");
  const [watchMsg, setWatchMsg] = useState("");

  const eligibleIds = useMemo(() => {
    if (!app.profile) return new Set<string>();
    return new Set(
      MILESTONES.filter((m) => {
        const family = FAMILY_BY_ID.get(m.family);
        return family ? checkEligibility(family, app.profile).eligible : false;
      }).map((m) => m.family),
    );
  }, [app.profile, MILESTONES, FAMILY_BY_ID]);

  const rows = useMemo(() => {
    return MILESTONES.filter((m) => {
      if (kind !== "all" && m.kind !== kind) return false;
      if (stateFilter && m.state !== stateFilter) return false;
      if (sector && m.sector !== sector) return false;
      if (mode && m.mode !== mode) return false;
      if (qualification) {
        const terms = QUAL_MATCH[qualification] || [];
        if (!terms.some((t) => m.qualification.toLowerCase().includes(t.toLowerCase())))
          return false;
      }
      if (eligibleOnly && !eligibleIds.has(m.family)) return false;
      if (savedOnly && !app.isSaved(m.id)) return false;
      return true;
    });
  }, [MILESTONES, kind, stateFilter, sector, mode, qualification, eligibleOnly, savedOnly, eligibleIds, app]);

  const activeFilters = [
    stateFilter && {
      key: "state",
      label: STATES.find((s) => s.code === stateFilter)?.label.split(" (")[0] || stateFilter,
      clear: () => setStateFilter(""),
    },
    qualification && {
      key: "qual",
      label: `Qual: ${qualification.replace(/_/g, " ")}`,
      clear: () => setQualification(""),
    },
    sector && {
      key: "sector",
      label: SECTORS.find((s) => s.code === sector)?.label.replace(/\s*\(\d+\)$/, "") || sector,
      clear: () => setSector(""),
    },
    mode && { key: "mode", label: mode, clear: () => setMode("") },
  ].filter(Boolean) as { key: string; label: string; clear: () => void }[];

  const clearAll = () => {
    setStateFilter("");
    setQualification("");
    setSector("");
    setMode("");
    setKind("all");
    setEligibleOnly(false);
    setSavedOnly(false);
  };

  const scrollToBoard = () =>
    document.getElementById("sheet")?.scrollIntoView({ behavior: "smooth", block: "start" });

  const toggleEligible = () => {
    if (!app.profile) {
      app.openDialog("slip");
      return;
    }
    setEligibleOnly((v) => !v);
    setSavedOnly(false);
    window.setTimeout(scrollToBoard, 60);
  };

  const sectorCount = (code: string) => FAMILIES.filter((f) => f.sector === code).length;

  const onWatch = (e: React.FormEvent) => {
    e.preventDefault();
    const family = FAMILY_BY_ID.get(watchFamily);
    if (!family) return;
    if (!app.watched.includes(watchFamily)) app.toggleWatch(watchFamily);
    setWatchMsg(`Watching ${family.org_abbr} ${family.name}. You'll see new verified notices first.`);
  };

  return (
    <>
      <section className="hero" aria-labelledby="hero-h">
        <div className="hero-copy">
          <p className="hero-kicker">
            <span className="live-dot" />
            <mark className="hero-kicker-highlight">unemployment no more please</mark>
          </p>
          <h1 id="hero-h">
            Know <span className="hero-serif">before</span>
            <br />
            it closes.
          </h1>
          <p className="hero-sub">Get timely job updates, always.</p>
          <p className="lede">
            Govt exams, all 36 State &amp; UT boards, PSUs, Banking, Railways, Defence, Teaching
            &amp; vetted campus drives - checked daily against official portals.{" "}
            <strong>No ads.</strong> Fill a bubble on the strip; we remind you on time.
          </p>
          <div className="hero-actions">
            <button
              type="button"
              className="btn-cta hero-cta"
              onClick={() => (app.profile ? scrollToBoard() : app.openDialog("slip"))}
            >
              <Icon name="target" size={16} />
              {app.profile ? "Find my eligible exams" : "Fill my candidate slip"}
            </button>
            <button type="button" className="btn-secondary hero-cta" onClick={scrollToBoard}>
              Browse deadlines <Icon name="arrow" size={15} />
            </button>
          </div>
          <dl className="hero-stats">
            <div>
              <dt>{MILESTONES.length}</dt>
              <dd>open milestones</dd>
            </div>
            <div>
              <dt>{FAMILIES.length}</dt>
              <dd>boards &amp; drives</dd>
            </div>
            <div>
              <dt>36</dt>
              <dd>States &amp; UTs</dd>
            </div>
            <div>
              <dt>0</dt>
              <dd>ads, ever</dd>
            </div>
          </dl>
          <div className="hero-strip-wrap">
            <div className="hero-strip-pills" aria-label="Upcoming exam deadlines">
              <span className="hero-pill is-today">
                <span className="hero-pill-dot" />
                <strong>Today</strong>
                <span>{shortDate(curated.todayIso)}</span>
              </span>
              {heroStops.slice(0, 3).map((m) => (
                <a
                  key={m.slug + m.date}
                  href={`#/notice/${m.slug}`}
                  className={`hero-pill ${m.daysLeft <= 10 ? "is-hot" : ""}`}
                >
                  <span className="hero-pill-dot" />
                  <strong>{m.orgLine.split(" · ")[0]}</strong>
                  <span>{m.daysLeft <= 0 ? "Today" : `${m.daysLeft}d`}</span>
                </a>
              ))}
            </div>
          </div>
        </div>

        <div className="hero-visual-col">
          <div className="hero-free-callout" aria-label="100% free">
            <span>100% free</span>
            <svg viewBox="0 0 180 18" fill="none" aria-hidden="true">
              <path
                d="M4 13C48 4 118 3 176 11"
                stroke="currentColor"
                strokeWidth="3.2"
                strokeLinecap="round"
              />
            </svg>
          </div>
          <Mascot />
        </div>
      </section>

      <nav className="start-strip" aria-label="How JobDedo works">
        <a href="#/eligibility" className="start-step">
          <span className="start-num">01</span>
          <span className="start-copy">
            <strong>Make your honest slip</strong>
            <small>DOB + exact degree + category</small>
          </span>
          <Icon name="arrow" size={14} />
        </a>
        <a href="#/eligibility" className="start-step">
          <span className="start-num">02</span>
          <span className="start-copy">
            <strong>See what actually fits</strong>
            <small>Age margin &amp; qualification gate</small>
          </span>
          <Icon name="arrow" size={14} />
        </a>
        <a href="#/career" className="start-step start-step-feature">
          <span className="start-num">03</span>
          <span className="start-copy">
            <strong>Ask what&apos;s next</strong>
            <small>IGNOU, DUSOL, NIOS &amp; free skills</small>
          </span>
          <span className="start-new">NEW</span>
          <Icon name="arrow" size={14} />
        </a>
      </nav>

      <section className="ticker-band" aria-labelledby="ticker-h">
        <div className="ticker-band-head">
          <h2 id="ticker-h">
            <Icon name="stamp" size={15} /> Notice-board log
          </h2>
          <div className="ticker-head-meta">
            <a href="#/sources" className="ticker-sources-link">
              {SOURCES.length} official sources · Last scan {lastScanStamp ? formatIst(lastScanStamp) : "waiting"}
            </a>
            <span className="stamp verified">Checked hourly</span>
          </div>
        </div>
        <ul className="ticker-list ticker-inline">
          {tickerItems.map((m) => (
            <li key={`${m.slug}-ticker`} className={`ticker-item ${m.daysLeft <= 10 ? "is-hot" : ""}`}>
              <a href={`#/notice/${m.slug}`}>{m.displayTitle}</a>
              <div className="ticker-meta">
                {m.daysLeft <= 10 ? `Closing in ${Math.max(0, m.daysLeft)}d` : m.orgLine.split(" · ")[1]} ·{" "}
                {fmtDate(m.date)}
              </div>
            </li>
          ))}
        </ul>
      </section>

      <div className={`slip-banner ${app.profile ? "is-set" : ""}`}>
        <div className="slip-banner-mark">
          <Icon name={app.profile ? "user" : "target"} size={20} />
        </div>
        <div className="slip-banner-main">
          <strong>
            {app.profile
              ? `Slip ready, ${app.profile.name ? app.profile.name.split(" ")[0] : "aspirant"} - ${eligibleIds.size} board families fit you.`
              : "One honest slip. Every exam door, checked."}
          </strong>
          <div className="counter-mono">
            {app.profile
              ? `${profileDegreeLabel(app.profile)} · age ${profileAge(app.profile)} · ${app.profile.state || "All India"} · target ${FAMILY_BY_ID.get(app.profile.targetExam)?.org_abbr || "exam"}`
              : "DOB, exact degree, category and state. No phone, no OTP, no login wall."}
          </div>
        </div>
        <div className="slip-banner-actions">
          <button
            type="button"
            className="btn-cta btn-sm"
            onClick={() => (app.profile ? setEligibleOnly((v) => !v) : app.openDialog("slip"))}
          >
            <Icon name={app.profile ? "check" : "target"} size={14} />
            {app.profile ? (eligibleOnly ? "Show all" : "Show my matches") : "Make my slip"}
          </button>
          <a className="btn-secondary btn-sm" href="#/eligibility">
            Eligibility desk <Icon name="arrow" size={13} />
          </a>
        </div>
      </div>

      <section id="sheet" className="sheet" aria-labelledby="sheet-h">
        <div className="sheet-head">
          <div>
            <div className="roll-no">
              Board 01 · all cycles · {lastScanStamp ? `updated ${formatIst(lastScanStamp)}` : "bundled cycle"}
            </div>
            <h2 id="sheet-h">Verified Jobs &amp; Exams Board</h2>
            <p className="hint">
              100% official schedules across India - tap any OMR day bubble to set your reminder.
            </p>
          </div>
          <div className="sheet-count">
            <span id="board-count" className="counter-mono">
              {rows.length} of {MILESTONES.length} milestones
            </span>
            <span className="counter-mono">{savedOnly ? "Saved sheet" : "Live paper"}</span>
          </div>
        </div>

        <div className="board-controls">
          <div className="ctrl-left">
            <div className="segmented" role="group" aria-label="Job or exam">
              {(["all", "exam", "job"] as const).map((k) => (
                <button
                  key={k}
                  type="button"
                  className={`tab ${kind === k ? "active" : ""}`}
                  onClick={() => setKind(k)}
                  aria-pressed={kind === k}
                >
                  {k === "all" ? "All" : k === "exam" ? "Exams" : "Jobs"}
                </button>
              ))}
            </div>
            <button
              type="button"
              className={`tab ${eligibleOnly ? "active" : ""}`}
              onClick={toggleEligible}
              aria-pressed={eligibleOnly}
              title="Match my candidate slip"
            >
              <Icon name="check" size={14} /> Eligible
              {app.profile && <span className="tab-count">{eligibleIds.size}</span>}
            </button>
            <button
              type="button"
              className={`tab ${savedOnly ? "active" : ""}`}
              onClick={() => {
                setSavedOnly((v) => !v);
                setEligibleOnly(false);
              }}
              aria-pressed={savedOnly}
              title="Show bookmarked exams & jobs"
            >
              <Icon name="bookmark" size={14} /> Saved
              {app.saved.length > 0 && <span className="tab-count">{app.saved.length}</span>}
            </button>
          </div>
          <div className="ctrl-right">
            <StatePicker value={stateFilter} onChange={setStateFilter} />
            <button
              type="button"
              className={`btn-secondary filter-btn ${activeFilters.length ? "has-filters" : ""}`}
              onClick={() => setFiltersOpen(true)}
            >
              <Icon name="filter" size={15} /> Filters
              {activeFilters.length > 0 && <span className="tab-count">{activeFilters.length}</span>}
            </button>
          </div>
        </div>

        {(activeFilters.length > 0 || savedOnly || eligibleOnly) && (
          <div className="active-filters">
            <span className="counter-mono">On the paper:</span>
            {activeFilters.map((f) => (
              <button key={f.key} type="button" className="filter-pill" onClick={f.clear}>
                {f.label} <Icon name="close" size={11} />
              </button>
            ))}
            {savedOnly && (
              <button type="button" className="filter-pill" onClick={() => setSavedOnly(false)}>
                Saved only <Icon name="close" size={11} />
              </button>
            )}
            {eligibleOnly && (
              <button type="button" className="filter-pill" onClick={() => setEligibleOnly(false)}>
                My eligibility <Icon name="close" size={11} />
              </button>
            )}
            <button type="button" className="text-btn clear-link" onClick={clearAll}>
              Clear all
            </button>
          </div>
        )}

        {rows.length === 0 ? (
          <EmptyState
            action={
              <button type="button" className="btn-secondary" onClick={clearAll}>
                Reset all filters
              </button>
            }
          >
            No upcoming jobs or exams match this filter yet.{" "}
            {stateFilter
              ? `The ${MILESTONES.length} live milestones are central & all-India cycles; browse the ${FAMILIES.length} state boards in Search.`
              : "Try a wider qualification or sector, or reset the paper."}
          </EmptyState>
        ) : (
          <ol className="rows" id="board-rows">
            {rows.map((m) => (
              <MilestoneRow key={`${m.id}-${m.date}`} milestone={m} />
            ))}
          </ol>
        )}

        <div className="sheet-foot">
          <span className="counter-mono">
            <Icon name="stamp" size={13} /> Official dates only · no sample notices
          </span>
          <a href="#/calendar" className="mini-link">
            Open the full calendar <Icon name="arrow" size={13} />
          </a>
        </div>
      </section>

      <section className="career-spotlight" aria-labelledby="career-spotlight-h">
        <div className="career-spotlight-copy">
          <div className="roll-no">New · free Career Compass</div>
          <h2 id="career-spotlight-h">
            Done with a degree?
            <br />
            <span className="hero-serif">Now what?</span>
          </h2>
          <p>
            Get a real next move, not a motivational quote. We match your exact degree and age to
            official exams, low-cost open degrees at IGNOU / DUSOL / NIOS, and free skills you can
            start today. No counsellor fees. No invented dates.
          </p>
          <div className="career-spotlight-actions">
            <a className="btn-cta" href="#/career">
              <Icon name="compass" size={16} /> Find my next move
            </a>
            <span className="counter-mono">
              <Icon name="wallet" size={12} /> ₹0 to start
            </span>
          </div>
        </div>
        <div className="career-spotlight-visual" aria-hidden="true">
          <div className="career-node node-now">
            <span>NOW</span>
            <strong>Your degree</strong>
            <small>B.Com · B.Tech · 12th</small>
          </div>
          <div className="career-path-line" />
          <div className="career-node node-mid">
            <span>NEXT 3–12 MONTHS</span>
            <strong>One verified door</strong>
            <small>IGNOU / DUSOL / free skill</small>
          </div>
          <div className="career-path-line" />
          <div className="career-node node-end">
            <span>THEN</span>
            <strong>Exam + backup</strong>
            <small>Official deadline on radar</small>
          </div>
          <span className="career-spot-visual-free">FREE · NO LOGIN</span>
        </div>
      </section>

      <section className="section-block" aria-labelledby="latest-h">
        <SectionHead
          id="latest-h"
          title="New notifications"
          right={
            <span className="counter-mono">
              {RECENT.length} recent ·{" "}
              <a href="#/search" className="inline-a">
                Browse all
              </a>
            </span>
          }
        />
        <ul className="notice-list">
          {RECENT.slice(0, showAllRecent ? RECENT.length : 6).map((r) => {
            const n = Object.values(milestoneNotices(MILESTONES)).find((x) => x.slug === r.slug);
            return (
              <li className="notice-row" key={r.slug}>
                <div className="notice-row-main">
                  <a className="notice-row-title" href={`#/notice/${r.slug}`}>
                    {r.title}
                  </a>
                  <div className="notice-row-sub">
                    {r.sub} · <span>{provenanceLabel(r.provenance, r.docCheckedAt)}</span>
                  </div>
                </div>
                <div className="notice-row-actions">
                  <Stamp tone={r.provenance?.startsWith("official_notice") ? "verified" : "reported"}>
                    {r.provenance?.startsWith("official_notice") ? "official notice" : "curated"}
                  </Stamp>
                  {n && (
                    <a className="btn-secondary btn-sm" href={`#/exam/${n.family}`}>
                      Hub
                    </a>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
        <button
          type="button"
          className="text-btn notice-more"
          onClick={() => setShowAllRecent((v) => !v)}
        >
          {showAllRecent ? "Show fewer" : `Show all ${RECENT.length} notifications`}
          <Icon name={showAllRecent ? "arrow" : "arrow"} size={13} />
        </button>

        {curated.unclassified.length > 0 && (
          <div style={{ marginTop: "1.25rem" }}>
            <SectionHead
              title="New, unclassified official notices"
              hint="Newly detected on official portals; awaiting family assignment instead of guessing."
              right={<span className="counter-mono">{curated.unclassified.length} items</span>}
            />
            <ul className="notice-list">
              {curated.unclassified.slice(0, 6).map((u) => (
                <li className="notice-row" key={u.id}>
                  <div className="notice-row-main">
                    <a
                      className="notice-row-title"
                      href={u.url}
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      {u.title}
                    </a>
                    <div className="notice-row-sub">
                      {u.sourceName} · {provenanceLabel(u.provenance, u.docCheckedAt)}
                    </div>
                  </div>
                  <div className="notice-row-actions">
                    <Stamp tone="reported">unclassified</Stamp>
                  </div>
                </li>
              ))}
            </ul>
          </div>
        )}
      </section>

      <section className="section-block" aria-labelledby="dir-h">
        <SectionHead
          id="dir-h"
          title="Browse by sector, qualification & all 36 States / UTs"
          right={<span className="counter-mono">{FAMILIES.length} tracked boards &amp; drives</span>}
        />
        <div className="dir-grid">
          {SECTORS.map((s) => (
            <button
              key={s.code}
              type="button"
              className={`dir-link ${sector === s.code ? "on" : ""}`}
              onClick={() => {
                setSector(s.code);
                setKind("all");
                window.setTimeout(scrollToBoard, 60);
              }}
            >
              <strong>{s.label.replace(/\s*\(\d+\)$/, "").replace("&amp;", "&")}</strong>
              <span className="counter-mono">{sectorCount(s.code)}</span>
            </button>
          ))}
        </div>
        <div className="sector-bar">
          <span className="counter-mono">By qualification:</span>
          {[
            ["10th", "10th Pass"],
            ["12th", "12th Pass / Inter"],
            ["iti_diploma", "ITI / Diploma"],
            ["graduate", "Any Graduate"],
            ["engineering", "B.E. / B.Tech"],
            ["postgrad", "Post Graduate"],
            ["medical", "MBBS / Nursing"],
            ["teaching", "B.Ed / TET"],
            ["law", "LLB / Law"],
          ].map(([code, label]) => (
            <button
              key={code}
              type="button"
              className={`tab sm ${qualification === code ? "active" : ""}`}
              onClick={() => {
                setQualification(qualification === code ? "" : code);
                setSector("");
                window.setTimeout(scrollToBoard, 60);
              }}
            >
              {label}
            </button>
          ))}
        </div>
        <div className="states-fold">
          <button
            type="button"
            className="text-btn"
            onClick={() => setShowStates((v) => !v)}
            aria-expanded={showStates}
          >
            <Icon name={showStates ? "chevron" : "arrow"} size={13} />
            All 28 States &amp; 8 Union Territories (PSCs, Police, SSC, Teaching)
          </button>
          {showStates && (
            <div className="dir-grid state-dir">
              {STATES.map((s) => (
                <button
                  key={s.code}
                  type="button"
                  className="dir-link"
                  onClick={() => {
                    setStateFilter(s.code);
                    setSector("");
                    setKind("all");
                    setShowStates(false);
                    window.setTimeout(scrollToBoard, 60);
                  }}
                >
                  <span>{s.label}</span>
                  <span className="counter-mono">{s.code}</span>
                </button>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="watch-band" aria-labelledby="watch-h">
        <div className="watch-band-copy">
          <h2 id="watch-h">
            <Icon name="bell" size={20} /> Watch an exam
          </h2>
          <p className="hint">
            Save this exam to your watchlist in this browser. Live alerts are not sent yet - check
            the board or download .ics calendar reminders.
          </p>
        </div>
        <form className="watch-form" onSubmit={onWatch}>
          <div className="field-inline">
            <label htmlFor="quick-family">Exam or recruitment</label>
            <select
              id="quick-family"
              value={watchFamily}
              onChange={(e) => {
                setWatchFamily(e.target.value);
                setWatchMsg("");
              }}
            >
              {FAMILIES.filter((f) => f.next_date).map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name} ({f.org_abbr})
                </option>
              ))}
            </select>
          </div>
          <div className="watch-submit">
            <button type="submit" className="btn-cta">
              {app.watched.includes(watchFamily) ? (
                <>
                  <Icon name="check" size={15} /> Watching
                </>
              ) : (
                <>Watch exam</>
              )}
            </button>
            <span className="counter-mono">
              {app.watched.length ? `${app.watched.length} exams watched` : "Your watchlist is empty"}
            </span>
          </div>
        </form>
        {watchMsg && (
          <p className="form-msg ok" role="status">
            {watchMsg}
          </p>
        )}
      </section>

      <Modal
        open={filtersOpen}
        onClose={() => setFiltersOpen(false)}
        kicker="Narrow the paper"
        title="Filter jobs & exams"
        labelledBy="filter-title"
      >
        <div className="filter-modal-grid">
          <label className="field">
            <span>Qualification</span>
            <QualSelect value={qualification} onChange={setQualification} />
          </label>
          <label className="field">
            <span>Sector</span>
            <select
              className="state-select"
              value={sector}
              onChange={(e) => setSector(e.target.value)}
              style={{ width: "100%" }}
            >
              <option value="">All 11 Sectors</option>
              {SECTORS.map((s) => (
                <option key={s.code} value={s.code}>
                  {s.label.replace("&amp;", "&")}
                </option>
              ))}
            </select>
          </label>
          <div className="field">
            <span>State / UT (36)</span>
            <StatePicker value={stateFilter} onChange={setStateFilter} />
          </div>
          <label className="field">
            <span>Application mode</span>
            <select
              className="state-select"
              value={mode}
              onChange={(e) => setMode(e.target.value)}
              style={{ width: "100%" }}
            >
              <option value="">All Modes (Online &amp; Offline)</option>
              <option value="Online">Online Apply</option>
              <option value="Offline">Offline / Walk-In</option>
            </select>
          </label>
        </div>
        <p className="inline-note">
          <Icon name="lock" size={13} />
          Filters run entirely in this browser. Nothing is logged.
        </p>
        <div className="actions">
          <button type="button" className="text-btn" onClick={clearAll}>
            Reset all
          </button>
          <span className="spacer" />
          <button type="button" className="btn-secondary" onClick={() => setFiltersOpen(false)}>
            Close
          </button>
          <button
            type="button"
            className="btn-cta"
            onClick={() => {
              setFiltersOpen(false);
              window.setTimeout(scrollToBoard, 60);
            }}
          >
            Show {rows.length} milestones
          </button>
        </div>
      </Modal>
    </>
  );
}

function milestoneNotices(milestones: Milestone[]) {
  const out: Record<string, { slug: string; family: string }> = {};
  milestones.forEach((m) => {
    if (!out[m.slug]) out[m.slug] = { slug: m.slug, family: m.family };
  });
  return out;
}

function MilestoneRow({ milestone: m }: { milestone: Milestone }) {
  const app = useApp();
  const { familyById } = useCuratedData();
  const family = familyById.get(m.family);
  const sectorLabel = m.sector.replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
  const urgent = m.daysLeft <= 10;
  const prov = provenanceLabel(m.provenance, m.docCheckedAt);

  return (
    <li className={`row ${urgent ? "is-urgent" : ""}`} data-board-card>
      <div className="row-meta">
        <div className="row-head">
          <Emblem src={m.emblem} />
          <div className="row-title">
            <div className="row-eyebrow">
              <span className={`kind-dot ${m.kind}`} /> {m.kind === "exam" ? "Exam" : "Job"}
              <span className="dot-sep">·</span>
              {sectorLabel}
              {m.state ? ` · ${m.state}` : ""}
            </div>
            <h3>
              <a href={`#/notice/${m.slug}`} title={m.title}>
                {m.displayTitle}
              </a>
            </h3>
            <div className="org-line">
              {m.orgLine}
              {m.qualification ? ` · ${m.qualification}` : ""}
            </div>
          </div>
          <div className={`days-count ${urgent ? "urgent" : ""}`}>
            <span className="days-num">{m.daysNum}</span>
            <span className="days-sub">{m.daysSub}</span>
          </div>
        </div>
        <div className="row-tags">
          <Stamp tone={m.provenance?.startsWith("official_notice") ? "verified" : "reported"} title={prov}>
            {prov}
          </Stamp>
          {m.revised && <Stamp tone="saved">Revised</Stamp>}
          {m.qualification && <span className="source-chip">{m.qualification}</span>}
          <span className="source-chip">{sectorLabel}</span>
          {m.mode && <span className="source-chip muted">{m.mode}</span>}
          {family && <FitBadge family={family} profile={app.profile} />}
        </div>
      </div>

      <div className="perforated-sm" aria-hidden="true" />
      <OmrStrip milestone={m} />
    </li>
  );
}
