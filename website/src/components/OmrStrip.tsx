import { useMemo, useState } from "react";
import { Icon } from "./Icon";
import { Stamp } from "./Bits";
import {
  FAMILY_BY_ID,
  downloadText,
  fmtDate,
  icsForMilestones,
  type Milestone,
} from "../lib/data";
import { useApp } from "../lib/store";

const LEAD_OPTIONS = [30, 14, 7, 3, 1];

export function OmrStrip({ milestone, dense = false }: { milestone: Milestone; dense?: boolean }) {
  const app = useApp();
  const leads = useMemo(() => {
    const days = milestone.daysLeft;
    const valid = LEAD_OPTIONS.filter((d) => d < days);
    if (valid.length >= 3 || days < 2) return valid;
    const scaled = [days - 1, Math.max(1, Math.ceil((days - 1) / 2)), 1];
    return Array.from(new Set(scaled)).filter((d) => d > 0 && d < days).sort((a, b) => b - a);
  }, [milestone.daysLeft]);
  const [picked, setPicked] = useState<number>(
    leads[Math.floor((leads.length - 1) / 2)] || 1,
  );
  const saved = app.isSaved(milestone.id);
  const reminder = app.reminders.find((r) => r.noticeId === milestone.id);
  const family = FAMILY_BY_ID.get(milestone.family);

  const leadDate = () => {
    const d = new Date(`${milestone.date}T00:00:00+05:30`);
    d.setDate(d.getDate() - picked);
    return d.toLocaleDateString("en-IN", {
      day: "numeric",
      month: "short",
      year: "numeric",
      timeZone: "Asia/Kolkata",
    });
  };

  const onCalendar = () => {
    downloadText(
      `jobdedo-${milestone.slug}-${milestone.date}.ics`,
      icsForMilestones([milestone]),
    );
    app.showToast("Calendar file downloaded — opens in Google / Apple Calendar");
  };

  return (
    <div className="strip-col">
      <div className="strip-top">
        <span className="strip-readout">
          {picked
            ? `${picked} day${picked === 1 ? "" : "s"} before · ${leadDate()}`
            : `Deadline is ${fmtDate(milestone.date)}`}
        </span>
        {family && (
          <a href={`#/exam/${family.id}`} className="mini-link">
            Exam hub <Icon name="chevron" size={12} />
          </a>
        )}
      </div>

      <div className="strip" role="group" aria-label={`Reminder lead time for ${milestone.displayTitle}`}>
        <button type="button" className="today" title="Today" aria-label="Today" tabIndex={-1}>
          T
        </button>
        {leads.length === 0 && (
          <span className="strip-closing">Closes today · arm a same-day nudge</span>
        )}
        {leads.map((d) => (
          <button
            type="button"
            key={d}
            className={picked === d ? "pick" : ""}
            aria-pressed={picked === d}
            title={`${d} days before the deadline`}
            onClick={() => setPicked(d)}
          >
            {d}d
          </button>
        ))}
        <span className="strip-track" aria-hidden="true" />
        <button
          type="button"
          className="deadline"
          title={`Deadline · ${fmtDate(milestone.date)}`}
          aria-label={`Deadline ${fmtDate(milestone.date)}`}
        >
          ●
        </button>
      </div>
      <div className="strip-legend" aria-hidden="true">
        <span>Today</span>
        <span>Reminder bubbles</span>
        <span>{fmtDate(milestone.date)}</span>
      </div>

      <div className="row-actions">
        <button
          type="button"
          className="btn-cta btn-sm"
          onClick={() => app.openReminder({ ...milestone, daysLeft: milestone.daysLeft })}
        >
          <Icon name="bell" size={15} />
          {reminder
            ? "Edit reminder"
            : milestone.daysLeft <= 0
              ? "Remind me"
              : `Remind ${picked}d`}
        </button>
        <button
          type="button"
          className={`btn-secondary btn-sm save-btn ${saved ? "is-saved" : ""}`}
          aria-pressed={saved}
          onClick={() => app.toggleSaved(milestone.id)}
        >
          <Icon name="bookmark" size={14} />
          {saved ? "Saved" : "Save"}
        </button>
        <button type="button" className="btn-secondary btn-sm" onClick={onCalendar}>
          <Icon name="download" size={14} />
          Cal (.ics)
        </button>
        {!dense && milestone.officialUrl && (
          <a
            className="mini-link official-link"
            href={milestone.officialUrl}
            target="_blank"
            rel="noopener noreferrer"
          >
            Official <Icon name="external" size={13} />
          </a>
        )}
        {reminder && (
          <Stamp tone="saved" title="Reminder stored in this browser">
            Reminder set
          </Stamp>
        )}
      </div>
      {milestone.note && <p className="note-line">{milestone.note}</p>}
    </div>
  );
}
