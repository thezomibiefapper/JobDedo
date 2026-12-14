import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Emblem, Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  FAMILY_BY_ID,
  MILESTONES,
  SITE_TODAY,
  daysUntil,
  downloadText,
  fmtDate,
  icsForMilestones,
  stageLabel,
} from "../lib/data";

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
  const [year, setYear] = useState(2026);
  const [month, setMonth] = useState(11); // December
  const [kind, setKind] = useState<"all" | "exam" | "job">("all");
  const [selected, setSelected] = useState("2026-12-14");
  const [savedOnly, setSavedOnly] = useState(app.route.query.get("saved") === "1");

  const rows = useMemo(
    () =>
      MILESTONES.filter(
        (m) =>
          (kind === "all" || m.kind === kind) &&
          (!savedOnly || app.saved.includes(m.id)),
      ),
    [kind, savedOnly, app.saved],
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
            <span className="counter-mono">Academic cycle</span>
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
              setYear(2026);
              setMonth(11);
              setSelected(SITE_TODAY);
            }}
          >
            Today
          </button>
        </div>
        <div className="calendar-toolbar-right">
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
              const isToday = iso === SITE_TODAY;
              const isSelected = iso === selected;
              return (
                <button
                  key={iso}
                  type="button"
                  role="gridcell"
                  className={`cal-cell ${isToday ? "today" : ""} ${isSelected ? "selected" : ""} ${
                    events.length ? "has-events" : ""
                  }`}
                  onClick={() => setSelected(iso)}
                  aria-label={`${day} ${MONTHS[month]} ${year}, ${events.length} events`}
                  aria-pressed={isSelected}
                >
                  <span className="cal-date">
                    {day}
                    {isToday && <i className="cal-today-dot" />}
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
              <i className="omr-dot today" /> Today · {fmtDate(SITE_TODAY)}
            </span>
            <span className="counter-mono">All dates in IST</span>
          </div>
        </div>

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
                        {family?.org_abbr} · {m.orgLine.split(" · ")[1] || stageLabel("exam")}
                      </div>
                      <div className="selected-event-actions">
                        <button
                          type="button"
                          className="text-btn"
                          onClick={() => app.openReminder(m)}
                        >
                          <Icon name="bell" size={12} /> Remind
                        </button>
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
                .filter((m) => daysUntil(m.date) >= 0)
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
        {[
          [2026, 11],
          [2027, 0],
          [2027, 1],
          [2027, 2],
          [2027, 3],
          [2027, 4],
          [2027, 5],
          [2027, 6],
          [2027, 7],
          [2027, 8],
        ].map(([y, mo]) => {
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
