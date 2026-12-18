import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Emblem, Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  daysUntil,
  downloadText,
  checkEligibility,
  fmtDate,
  icsForMilestones,
  provenanceLabel,
  stageLabel,
  useCuratedData,
  type Milestone,
} from "../lib/data";

function googleCalendarUrl(m: Milestone): string {
  const ymd = m.date.replace(/-/g, "");
  const d = new Date(`${m.date}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + 1);
  const nextYmd = d.toISOString().slice(0, 10).replace(/-/g, "");
  const params = new URLSearchParams({
    action: "TEMPLATE",
    text: `${m.displayTitle} (${m.kind === "exam" ? "Exam" : "Deadline"})`,
    dates: `${ymd}/${nextYmd}`,
    details: `${m.orgLine}\nOfficial portal: ${m.officialUrl || "https://thezomibiefapper.github.io/JobDedo/"}`,
  });
  return `https://calendar.google.com/calendar/render?${params.toString()}`;
}

const MONTHS = [
  "January",
  "February",
  "March",
  "April",
  "May",
  "June",
  "July",
  "August",
  "September",
  "October",
  "November",
  "December",
];
const DOW = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

export function CalendarPage() {
  const app = useApp();
  const { milestones: MILESTONES, familyById: FAMILY_BY_ID, todayIso } = useCuratedData();
  const [year, setYear] = useState(() => Number(todayIso.slice(0, 4)) || 2026);
  const [month, setMonth] = useState(() => (Number(todayIso.slice(5, 7)) || 12) - 1);
  const [kind, setKind] = useState<"all" | "exam" | "job">("all");
  const [view, setView] = useState<"grid" | "agenda">("grid");
  const [urgency, setUrgency] = useState<"all" | "14d" | "clashes">("all");
  const [q, setQ] = useState("");
  const [eligibleOnly, setEligibleOnly] = useState(false);
  const [selected, setSelected] = useState(todayIso);
  const [savedOnly, setSavedOnly] = useState(app.route.query.get("saved") === "1");

  const baseRows = useMemo(() => {
    const needle = q.trim().toLowerCase();
    return MILESTONES.filter((m) => {
      if (kind !== "all" && m.kind !== kind) return false;
      if (savedOnly && !app.saved.includes(m.id)) return false;
      if (urgency === "14d" && (m.daysLeft < 0 || m.daysLeft > 14)) return false;
      if (eligibleOnly && app.profile) {
        const fam = FAMILY_BY_ID.get(m.family);
        if (fam && !checkEligibility(fam, app.profile).eligible) return false;
      }
      if (needle) {
        const fam = FAMILY_BY_ID.get(m.family);
        const hay = `${m.displayTitle} ${m.orgLine} ${fam?.org_abbr || ""} ${fam?.sector || ""}`.toLowerCase();
        if (!hay.includes(needle)) return false;
      }
      return true;
    });
  }, [MILESTONES, FAMILY_BY_ID, kind, savedOnly, urgency, eligibleOnly, q, app.saved, app.profile]);

  const clashDates = useMemo(() => {
    const counts = new Map<string, number>();
    baseRows.forEach((m) => counts.set(m.date, (counts.get(m.date) || 0) + 1));
    return new Set(Array.from(counts.entries()).filter(([, c]) => c >= 2).map(([d]) => d));
  }, [baseRows]);

  const rows = useMemo(
    () => (urgency === "clashes" ? baseRows.filter((m) => clashDates.has(m.date)) : baseRows),
    [baseRows, urgency, clashDates],
  );

  const byDate = useMemo(() => {
    const map = new Map<string, typeof rows>();
    rows.forEach((m) => {
      const list = map.get(m.date) || [];
      list.push(m);
      map.set(m.date, list);
    });
    return map;
  }, [rows]);

  const monthKey = `${year}-${String(month + 1).padStart(2, "0")}`;
  const monthRows = rows.filter((m) => m.date.startsWith(monthKey));
  const daysInMonth = new Date(year, month + 1, 0).getDate();
  const startDay = (new Date(year, month, 1).getDay() + 6) % 7;
  const cells: (number | null)[] = [
    ...Array.from({ length: startDay }, (): null => null),
    ...Array.from({ length: daysInMonth }, (_, i) => i + 1),
  ];
  while (cells.length % 7 !== 0) cells.push(null);

  const selectedRows = byDate.get(selected) || [];
  const shiftMonth = (delta: number) => {
    const d = new Date(year, month + delta, 1);
    setYear(d.getFullYear());
    setMonth(d.getMonth());
  };

  const exportAll = () => {
    downloadText("jobdedo-all-deadlines.ics", icsForMilestones(rows));
    app.showToast(`Calendar exported - ${rows.length} verified milestones`);
  };

  return (
    <>
      <section className="page-head">
        <div>
          <div className="roll-no">Desk 02 · month-by-month revision plan</div>
          <h1>
            The exam hall <span className="hero-serif">calendar</span>.
          </h1>
          <p className="lede" style={{ marginBottom: 0 }}>
            Every verified closing date, notification and exam day in one month grid. Export the
            whole cycle to Google, Apple or Samsung Calendar - with a built-in 10-day warning.
          </p>
        </div>
        <div className="page-head-stats">
          <div>
            <strong>{rows.length}</strong>
            <span>verified events</span>
          </div>
          <div>
            <strong>{monthRows.length}</strong>
            <span>this month</span>
          </div>
          <div>
            <strong>{Object.keys(byDate).length}</strong>
            <span>dated days</span>
          </div>
        </div>
      </section>

      <div className="calendar-toolbar">
        <div className="month-switcher">
          <button
            type="button"
            className="icon-btn bordered"
            onClick={() => shiftMonth(-1)}
            aria-label="Previous month"
          >
            <Icon name="chevron" size={16} className="flip-x" />
          </button>
          <div className="month-title">
            <span className="counter-mono">Timeline</span>
            <strong>
              {MONTHS[month]} {year}
            </strong>
          </div>
          <button
            type="button"
            className="icon-btn bordered"
            onClick={() => shiftMonth(1)}
            aria-label="Next month"
          >
            <Icon name="chevron" size={16} />
          </button>
          <button
            type="button"
            className="btn-secondary btn-sm"
            onClick={() => {
              setYear(Number(todayIso.slice(0, 4)) || 2026);
              setMonth((Number(todayIso.slice(5, 7)) || 1) - 1);
              setSelected(todayIso);
            }}
          >
            Today
          </button>
        </div>
        <div className="calendar-toolbar-right">
          <div className="segmented" role="group" aria-label="Calendar view">
            <button
              type="button"
              className={`tab sm ${view === "grid" ? "active" : ""}`}
              onClick={() => setView("grid")}
            >
              Grid
            </button>
            <button
              type="button"
              className={`tab sm ${view === "agenda" ? "active" : ""}`}
              onClick={() => setView("agenda")}
            >
              Agenda
            </button>
          </div>
          <div className="segmented">
            {(["all", "exam", "job"] as const).map((k) => (
              <button
                key={k}
                type="button"
                className={`tab sm ${kind === k ? "active" : ""}`}
                onClick={() => setKind(k)}
              >
                {k === "all" ? "All" : k === "exam" ? "Exams" : "Jobs"}
              </button>
            ))}
          </div>
          <button
            type="button"
            className={`tab sm ${savedOnly ? "active" : ""}`}
            onClick={() => setSavedOnly((v) => !v)}
            aria-pressed={savedOnly}
            title="Filter to the exams you saved"
          >
            <Icon name="bookmark" size={13} /> My saved {savedOnly ? `(${rows.length})` : ""}
          </button>
          <button type="button" className="btn-cta btn-sm" onClick={exportAll}>
            <Icon name="download" size={15} /> Export all (.ics)
          </button>
        </div>
      </div>

      <div className="cal-filter-strip">
        <label className="cal-search-box">
          <Icon name="search" size={15} />
          <input
            type="search"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Filter calendar by exam, org, or sector…"
            aria-label="Filter calendar"
          />
        </label>
        <div className="cal-quick-chips">
          <button
            type="button"
            className={`pf-chip ${urgency === "all" ? "on" : ""}`}
            onClick={() => setUrgency("all")}
          >
            All dates
          </button>
          <button
            type="button"
            className={`pf-chip ${urgency === "14d" ? "on" : ""}`}
            onClick={() => setUrgency("14d")}
          >
            Next 14 days
          </button>
          <button
            type="button"
            className={`pf-chip ${urgency === "clashes" ? "on" : ""}`}
            onClick={() => setUrgency("clashes")}
          >
            Same-day clashes ({clashDates.size})
          </button>
          {app.profile && (
            <button
              type="button"
              className={`pf-chip ${eligibleOnly ? "on" : ""}`}
              onClick={() => setEligibleOnly((v) => !v)}
            >
              Eligible for my slip
            </button>
          )}
        </div>
      </div>

      {clashDates.size > 0 && urgency !== "clashes" && (
        <div className="cal-clash-banner">
          <span>
            <strong>Same-day clash alert:</strong> {clashDates.size} date
            {clashDates.size === 1 ? "" : "s"} have multiple deadlines/exams on the same day.
          </span>
          <div className="cal-clash-jumps">
            {Array.from(clashDates)
              .sort()
              .slice(0, 4)
              .map((iso) => (
                <button
                  key={iso}
                  type="button"
                  className="mini-link"
                  onClick={() => {
                    const [yy, mm] = iso.split("-").map(Number);
                    setYear(yy);
                    setMonth(mm - 1);
                    setSelected(iso);
                  }}
                >
                  {fmtDate(iso)}
                </button>
              ))}
          </div>
        </div>
      )}

      {savedOnly && (
        <div className="calendar-saved-note">
          <Icon name="bookmark" size={14} />
          <span>
            Showing only the milestones you saved.{" "}
            {app.saved.length === 0
              ? "Your saved desk is empty - open the board and tap Save."
              : `${rows.length} milestone${rows.length === 1 ? "" : "s"} on the calendar.`}
          </span>
          {app.saved.length === 0 && (
            <a className="mini-link" href="#/">
              Open board <Icon name="arrow" size={12} />
            </a>
          )}
          {!app.account && (
            <button type="button" className="mini-link" onClick={() => app.openDialog("account")}>
              Sign in to sync this filter <Icon name="arrow" size={12} />
            </button>
          )}
        </div>
      )}

      <div className="calendar-layout">
        {view === "agenda" ? (
          <div className="calendar-card agenda-list-card">
            <div className="section-head" style={{ marginBottom: "1rem" }}>
              <div>
                <h2 style={{ margin: 0 }}>Upcoming Agenda</h2>
                <p className="hint" style={{ margin: "0.2rem 0 0" }}>
                  Chronological timeline with one-click Google Calendar &amp; clash indicators.
                </p>
              </div>
              <span className="counter-mono">{rows.length} events</span>
            </div>
            <div className="agenda-items">
              {rows
                .slice()
                .sort((a, b) => a.date.localeCompare(b.date))
                .map((m) => {
                  const fam = FAMILY_BY_ID.get(m.family);
                  const isSaved = app.isSaved(m.id);
                  const isClash = clashDates.has(m.date);
                  return (
                    <article key={`${m.id}-${m.date}-agenda`} className="agenda-row">
                      <div className={`agenda-date-box ${m.daysLeft <= 7 ? "hot" : ""}`}>
                        <strong>{fmtDate(m.date)}</strong>
                        <span>
                          {m.daysLeft <= 0
                            ? "Today"
                            : m.daysLeft === 1
                              ? "Tomorrow"
                              : `${m.daysLeft}d left`}
                        </span>
                      </div>
                      <div className="agenda-main">
                        <div className="agenda-title-line">
                          <a href={`#/notice/${m.slug}`}>{m.displayTitle}</a>
                          {isClash && <span className="cal-clash-pill">Same-day clash</span>}
                        </div>
                        <div className="agenda-sub">
                          {fam?.org_abbr || m.orgLine.split(" · ")[0]} ·{" "}
                          {m.orgLine.split(" · ")[1] || stageLabel(m.kind)} ·{" "}
                          {provenanceLabel(m.provenance, m.docCheckedAt)}
                        </div>
                        <div className="agenda-actions">
                          <a
                            className="mini-link"
                            href={googleCalendarUrl(m)}
                            target="_blank"
                            rel="noopener noreferrer"
                          >
                            Google Cal <Icon name="external" size={11} />
                          </a>
                          <button
                            type="button"
                            className="mini-link"
                            onClick={() => {
                              downloadText(`jobdedo-${m.slug}.ics`, icsForMilestones([m]));
                              app.showToast("Event added to .ics download");
                            }}
                          >
                            .ics
                          </button>
                          <button
                            type="button"
                            className="mini-link"
                            onClick={() => app.toggleSaved(m.id)}
                          >
                            {isSaved ? "Saved" : "Save"}
                          </button>
                          {m.daysLeft > 1 && (
                            <button
                              type="button"
                              className="mini-link"
                              onClick={() => app.openReminder(m)}
                            >
                              Remind
                            </button>
                          )}
                          <button
                            type="button"
                            className="mini-link is-construction"
                            disabled
                            title="PYQs are under construction"
                          >
                            PYQs · Under construction
                          </button>
                        </div>
                      </div>
                    </article>
                  );
                })}
              {rows.length === 0 && (
                <p className="empty-state">No milestones match these filters.</p>
              )}
            </div>
          </div>
        ) : (
        <div className="calendar-card">
          <div className="calendar-grid" role="grid" aria-label={`${MONTHS[month]} ${year}`}>
            {DOW.map((d) => (
              <div key={d} className="cal-dow" role="columnheader">
                {d}
              </div>
            ))}
            {cells.map((day, i) => {
              if (!day) return <div key={`empty-${i}`} className="cal-cell empty" aria-hidden="true" />;
              const iso = `${year}-${String(month + 1).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
              const events = byDate.get(iso) || [];
              const isToday = iso === todayIso;
              const isSelected = iso === selected;
              const isClash = events.length >= 2;
              return (
                <button
                  key={iso}
                  type="button"
                  role="gridcell"
                  className={`cal-cell ${isToday ? "today" : ""} ${isSelected ? "selected" : ""} ${
                    events.length ? "has-events" : ""
                  } ${isClash ? "is-clash" : ""}`}
                  onClick={() => setSelected(iso)}
                  aria-label={`${day} ${MONTHS[month]} ${year}, ${events.length} ${
                    events.length === 1 ? "event" : "events"
                  }`}
                  aria-pressed={isSelected}
                >
                  <span className="cal-date">
                    {day}
                    {isToday && <i className="cal-today-dot" />}
                    {isClash && <em className="cal-clash-dot">{events.length}</em>}
                  </span>
                  <div className="cal-events">
                    {events.slice(0, 2).map((e) => (
                      <span key={`${e.id}-${e.date}`} className={`cal-event ${e.kind}`}>
                        <i className="omr-dot" />
                        {e.displayTitle}
                      </span>
                    ))}
                    {events.length > 2 && (
                      <span className="cal-more">+{events.length - 2} more</span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
          <div className="calendar-legend">
            <span>
              <i className="omr-dot exam" /> Exam day
            </span>
            <span>
              <i className="omr-dot job" /> Application / result
            </span>
            <span>
              <i className="omr-dot today" /> Today · {fmtDate(todayIso)}
            </span>
            <span className="counter-mono">All dates in IST</span>
          </div>
        </div>
        )}

        <aside className="calendar-side">
          <div className="side-card sticky-card">
            <div className="side-card-head">
              <span className="roll-no">Selected date</span>
              <Stamp tone="verified">Official</Stamp>
            </div>
            <h3>{fmtDate(selected)}</h3>
            <div className="counter-mono">
              {selectedRows.length
                ? `${selectedRows.length} verified milestone${selectedRows.length === 1 ? "" : "s"}`
                : "No verified milestone on this day"}
            </div>
            <div className="selected-events">
              {selectedRows.map((m) => {
                const family = FAMILY_BY_ID.get(m.family);
                return (
                  <article key={`${m.id}-${m.date}`} className="selected-event">
                    <Emblem src={m.emblem} size={40} />
                    <div>
                      <a href={`#/notice/${m.slug}`}>{m.displayTitle}</a>
                      <div className="counter-mono">
                        {family?.org_abbr} · {m.orgLine.split(" · ")[1] || stageLabel("exam")} ·{" "}
                        {provenanceLabel(m.provenance, m.docCheckedAt)}
                      </div>
                      <div className="selected-event-actions">
                        {m.daysLeft > 1 && (
                          <button
                            type="button"
                            className="text-btn"
                            onClick={() => app.openReminder(m)}
                          >
                            <Icon name="bell" size={12} /> Remind
                          </button>
                        )}
                        <a
                          className="text-btn"
                          href={googleCalendarUrl(m)}
                          target="_blank"
                          rel="noopener noreferrer"
                        >
                          <Icon name="calendar" size={12} /> Google Cal
                        </a>
                        <button
                          type="button"
                          className="text-btn"
                          onClick={() => {
                            downloadText(`jobdedo-${m.slug}.ics`, icsForMilestones([m]));
                            app.showToast("Event added to .ics download");
                          }}
                        >
                          <Icon name="download" size={12} /> .ics
                        </button>
                        <button
                          type="button"
                          className="text-btn"
                          onClick={() => app.toggleSaved(m.id)}
                        >
                          <Icon name="bookmark" size={12} /> {app.isSaved(m.id) ? "Saved" : "Save"}
                        </button>
                      </div>
                    </div>
                  </article>
                );
              })}
              {!selectedRows.length && (
                <p className="empty-state">
                  Pick a day with an OMR dot. Quiet days are good revision days.
                </p>
              )}
            </div>
            <button type="button" className="btn-secondary" style={{ width: "100%" }} onClick={exportAll}>
              <Icon name="calendar" size={15} /> Export {rows.length} dates
            </button>
            <p className="inline-note">
              <Icon name="clock" size={13} /> 10-day alarms are embedded in each calendar event.
            </p>
          </div>

          <div className="side-card">
            <div className="side-card-head">
              <span className="roll-no">Next 5 deadlines</span>
              <a href="#/" className="mini-link">
                Board <Icon name="arrow" size={12} />
              </a>
            </div>
            <ul className="next-deadlines">
              {rows
                .slice()
                .sort((a, b) => a.date.localeCompare(b.date))
                .filter((m) => daysUntil(m.date, todayIso) >= 0)
                .slice(0, 5)
                .map((m) => (
                  <li key={`${m.id}-next`}>
                    <span className={`next-days ${m.daysLeft <= 10 ? "hot" : ""}`}>
                      {m.daysLeft}
                      <small>d</small>
                    </span>
                    <div>
                      <a href={`#/notice/${m.slug}`}>{m.displayTitle}</a>
                      <div className="counter-mono">
                        {m.orgLine.split(" · ")[1]} · {fmtDate(m.date)}
                      </div>
                    </div>
                  </li>
                ))}
            </ul>
          </div>
        </aside>
      </div>

      <section className="month-strip" aria-label="Cycle months">
        {Array.from({ length: 10 }, (_, idx) => {
          const baseY = Number(todayIso.slice(0, 4)) || 2026;
          const baseM = (Number(todayIso.slice(5, 7)) || 1) - 1;
          const d = new Date(baseY, baseM + idx, 1);
          return [d.getFullYear(), d.getMonth()] as const;
        }).map(([y, mo]) => {
          const key = `${y}-${String(mo + 1).padStart(2, "0")}`;
          const count = rows.filter((m) => m.date.startsWith(key)).length;
          return (
            <button
              key={key}
              type="button"
              className={`month-chip ${month === mo && year === y ? "on" : ""}`}
              onClick={() => {
                setYear(y);
                setMonth(mo);
              }}
            >
              <strong>{MONTHS[mo].slice(0, 3)}</strong>
              <span>{String(y).slice(2)}</span>
              <i>{count} {count === 1 ? "event" : "events"}</i>
            </button>
          );
        })}
      </section>
    </>
  );
}
