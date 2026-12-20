import { useEffect, useMemo, useState } from "react";
import { Icon } from "./Icon";
import { Stamp } from "./Bits";
import {
  downloadText,
  fmtDate,
  icsForMilestones,
  useCuratedData,
  type Milestone,
} from "../lib/data";
import { useApp } from "../lib/store";

const LEAD_OPTIONS = [30, 14, 7, 3];

export function OmrStrip({ milestone, dense = false }: { milestone: Milestone; dense?: boolean }) {
  const app = useApp();
  const canRemind = milestone.daysLeft > 1;
  const leads = useMemo(() => {
    const days = milestone.daysLeft;
    if (days <= 1) return [];
    const valid = LEAD_OPTIONS.filter((d) => d < days);
    if (valid.length >= 2) return valid;
    const scaled = [days - 1, Math.max(2, Math.ceil((days - 1) / 2))];
    return Array.from(new Set(scaled)).filter((d) => d >= 2 && d < days).sort((a, b) => b - a);
  }, [milestone.daysLeft]);
  const defaultLead = leads[Math.floor((leads.length - 1) / 2)] || leads[0] || 0;
  const [picked, setPicked] = useState<number>(defaultLead);
  useEffect(() => {
    setPicked((prev) => (leads.includes(prev) ? prev : defaultLead));
  }, [leads, defaultLead]);
  const saved = app.isSaved(milestone.id);
  const reminder = app.reminders.find(
    (r) => r.noticeId === milestone.id && r.date === milestone.date,
  );
  const curated = useCuratedData();
  const family = curated.familyById.get(milestone.family);

  const leadDate = () => {
    const baseMs = new Date(`${milestone.date}T00:00:00+05:30`).getTime();
    if (Number.isNaN(baseMs)) return fmtDate(milestone.date);
    const d = new Date(baseMs - picked * 86_400_000);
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
    app.showToast("Calendar file downloaded - opens in Google / Apple Calendar");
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

      {canRemind ? (
        <>
          <div className="strip" role="group" aria-label={`Reminder lead time for ${milestone.displayTitle}`}>
            <span className="today" title="Today" aria-hidden="true">
              T
            </span>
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
            <span
              className="deadline"
              title={`Deadline · ${fmtDate(milestone.date)}`}
              aria-hidden="true"
            >
              ●
            </span>
          </div>
          <div className="strip-legend" aria-hidden="true">
            <span>Today</span>
            <span>Reminder bubbles</span>
            <span>{fmtDate(milestone.date)}</span>
          </div>
        </>
      ) : (
        <div className="strip-closing-note">
          {milestone.daysLeft < 0
            ? `Closed ${Math.abs(milestone.daysLeft)}d ago · check portal`
            : milestone.daysLeft === 0
              ? "Closes today · apply directly"
              : "Closes tomorrow · apply directly"}
        </div>
      )}

      <div className="row-actions">
        {canRemind && (
          <button
            type="button"
            className="btn-cta btn-sm"
            onClick={() =>
              app.openReminder({
                noticeId: milestone.id,
                familyId: milestone.family,
                title: milestone.title,
                when: `${fmtDate(milestone.date)} (${milestone.orgLine.split(" · ")[1] || "Deadline"})`,
                date: milestone.date,
                days: picked,
              })
            }
          >
            <Icon name="bell" size={15} />
            {reminder ? "Edit reminder" : `Remind ${picked}d`}
          </button>
        )}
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
        <button
          type="button"
          className="mini-link is-construction"
          disabled
          title="PYQs are under construction"
        >
          PYQs · Under construction
        </button>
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
