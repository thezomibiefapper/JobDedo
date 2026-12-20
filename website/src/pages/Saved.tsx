import { useMemo } from "react";
import { Icon } from "../components/Icon";
import { Emblem, EmptyState, Stamp } from "../components/Bits";
import { OmrStrip } from "../components/OmrStrip";
import { useApp } from "../lib/store";
import {
  emblemForFamily,
  fmtDate,
  useCuratedData,
  type Milestone,
} from "../lib/data";

export function SavedPage() {
  const app = useApp();
  const curated = useCuratedData();
  const savedMilestones = useMemo(
    () => curated.milestones.filter((m) => app.saved.includes(m.id)),
    [app.saved, curated.milestones],
  );
  const watched = app.watched
    .map((id) => curated.familyById.get(id))
    .filter((f): f is NonNullable<typeof f> => Boolean(f));
  const savedCount = new Set(savedMilestones.map((m) => m.id)).size;
  const reminderCount = app.reminders.length;
  const nearest = [...savedMilestones].sort((a, b) => a.date.localeCompare(b.date))[0];

  return (
    <div className="saved-page">
      <section className="page-head saved-head">
        <div>
          <div className="roll-no">Saved desk · your personal answer sheet</div>
          <h1>
            Everything you <span className="hero-serif">saved</span>, in one quiet place.
          </h1>
          <p className="lede" style={{ marginBottom: 0 }}>
            Bookmarks, OMR reminders and watchlisted exams. Stored in this browser - copy your
            private sync code to move them across devices.
          </p>
        </div>
        <div className="page-head-stats">
          <div>
            <strong>{savedCount}</strong>
            <span>saved notices</span>
          </div>
          <div>
            <strong>{reminderCount}</strong>
            <span>reminders</span>
          </div>
          <div>
            <strong>{watched.length}</strong>
            <span>watched exams</span>
          </div>
        </div>
      </section>

      <div className="saved-toolbar">
        <div className="saved-account">
          {app.account ? (
            <>
              <span className="account-avatar large">
                {app.account.picture ? (
                  <img src={app.account.picture} alt="" referrerPolicy="no-referrer" />
                ) : (
                  app.account.name.slice(0, 2).toUpperCase()
                )}
                <i className="account-verified-dot" />
              </span>
              <div>
                <strong>{app.account.name}</strong>
                <span className="counter-mono">
                  {app.account.provider === "google" ? "Google connected" : "Device account"} ·
                  sync ready
                </span>
              </div>
              <Stamp tone="verified">Desk connected</Stamp>
            </>
          ) : (
            <>
              <span className="account-avatar large guest">
                <Icon name="user" size={20} />
              </span>
              <div>
                <strong>Your desk is private on this device</strong>
                <span className="counter-mono">
                  Optional sign-in, or use a sync code to move reminders.
                </span>
              </div>
              <button type="button" className="btn-cta btn-sm" onClick={() => app.openDialog("account")}>
                Sign in
              </button>
            </>
          )}
        </div>
        <button type="button" className="btn-secondary btn-sm" onClick={() => app.openDialog("slip")}>
          <Icon name="target" size={14} /> {app.profile ? "Edit candidate slip" : "Fill candidate slip"}
        </button>
      </div>

      <section className="section-block" style={{ marginTop: "1rem" }} aria-labelledby="saved-h">
        <div className="section-head">
          <div>
            <h2 id="saved-h">Saved deadlines</h2>
            <p className="hint">
              {nearest
                ? `Nearest saved deadline: ${nearest.displayTitle} on ${fmtDate(nearest.date)} (${nearest.daysLeft} days).`
                : "Tap Save on any board card to pin it here."}
            </p>
          </div>
          <span className="counter-mono">{savedMilestones.length} milestones</span>
        </div>

        {savedMilestones.length === 0 ? (
          <EmptyState
            action={
              <div className="side-actions">
                <a className="btn-cta" href="#/">
                  Browse the verified board
                </a>
                <a className="btn-secondary" href="#/search">
                  Search {curated.families.length} boards
                </a>
              </div>
            }
          >
            You haven&apos;t saved anything yet. Bookmark an exam or job and it will appear here with
            its OMR strip, ready for a reminder.
          </EmptyState>
        ) : (
          <ol className="rows saved-rows">
            {savedMilestones.map((m) => (
              <SavedRow key={`${m.id}-${m.date}`} milestone={m} />
            ))}
          </ol>
        )}
      </section>

      <div className="saved-grid">
        <section className="section-block" id="reminders" style={{ marginTop: 0 }} aria-labelledby="rem-h">
          <div className="section-head">
            <div>
              <h2 id="rem-h">Your reminders</h2>
              <p className="hint">Quiet nudges at 09:00 IST. Stored in your browser.</p>
            </div>
            <span className="counter-mono">{reminderCount} armed</span>
          </div>
          {app.reminders.length === 0 ? (
            <EmptyState
              action={
                <a className="btn-secondary btn-sm" href="#/">
                  Pick a date from the board
                </a>
              }
            >
              No reminders yet. Tap an OMR bubble on any milestone and choose “Remind”.
            </EmptyState>
          ) : (
            <ul className="reminder-list">
              {app.reminders.map((r) => {
                const resolvedSlug =
                  curated.milestones.find((m) => m.id === r.noticeId)?.slug ||
                  curated.archived.find((m) => m.id === r.noticeId)?.slug ||
                  (curated.notices[r.noticeId] ? r.noticeId : null);
                return (
                <li key={`${r.noticeId}-${r.date}`}>
                  <span className="reminder-date">
                    <strong>{fmtDate(r.date).split(" ")[0]}</strong>
                    <small>{fmtDate(r.date).split(" ").slice(1).join(" ")}</small>
                  </span>
                  <div>
                    {resolvedSlug ? (
                      <a href={`#/notice/${resolvedSlug}`}>{r.title}</a>
                    ) : (
                      <strong>{r.title}</strong>
                    )}
                    <span className="counter-mono">
                      {r.daysBefore} days before · {r.channel} · {r.contact || "this device"}
                    </span>
                  </div>
                  <button
                    type="button"
                    className="icon-btn"
                    onClick={() => app.removeReminder(r.noticeId, r.date)}
                    aria-label={`Remove reminder for ${r.title}`}
                  >
                    <Icon name="close" size={15} />
                  </button>
                </li>
                );
              })}
            </ul>
          )}
        </section>

        <section className="section-block" style={{ marginTop: 0 }} aria-labelledby="watch-h">
          <div className="section-head">
            <div>
              <h2 id="watch-h">Watched exams</h2>
              <p className="hint">We&apos;ll surface new official notices first.</p>
            </div>
            <span className="counter-mono">{watched.length} exams</span>
          </div>
          {watched.length === 0 ? (
            <EmptyState
              action={
                <a className="btn-secondary btn-sm" href="#/search">
                  Find an exam
                </a>
              }
            >
              No watched exams. Pick a board and tap the bell to add it here.
            </EmptyState>
          ) : (
            <ul className="watch-list">
              {watched.map((f) => (
                <li key={f.id}>
                  <Emblem src={emblemForFamily(f.id, f.sector)} size={38} />
                  <div>
                    <a href={`#/exam/${f.id}`}>{f.name}</a>
                    <span className="counter-mono">
                      {f.org_abbr} · {f.next_date ? `next ${fmtDate(f.next_date)}` : "watch next cycle"}
                    </span>
                  </div>
                  <button
                    type="button"
                    className="icon-btn"
                    onClick={() => app.toggleWatch(f.id)}
                    aria-label={`Stop watching ${f.name}`}
                  >
                    <Icon name="close" size={14} />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      <div className="saved-sync-card">
        <div>
          <Icon name="refresh" size={20} />
          <div>
            <strong>{app.account ? "Your desk is ready for another device." : "Never lose a deadline."}</strong>
            <p>
              {app.account
                ? "Copy your private sync code in the account sheet, then paste it on your phone."
                : "Copy a private sync code to move your saved sheet, slip and reminders to your phone."}
            </p>
          </div>
        </div>
        <button type="button" className="btn-cta btn-sm" onClick={() => app.openDialog("account")}>
          {app.account ? "Open sync code" : "Create my desk"} <Icon name="arrow" size={13} />
        </button>
      </div>
    </div>
  );
}

function SavedRow({ milestone }: { milestone: Milestone }) {
  const app = useApp();
  const curated = useCuratedData();
  const family = curated.familyById.get(milestone.family);
  return (
    <li className={`row ${milestone.daysLeft <= 10 ? "is-urgent" : ""}`}>
      <div className="row-meta">
        <div className="row-head">
          <Emblem src={milestone.emblem} size={50} />
          <div className="row-title">
            <div className="row-eyebrow">
              <span className={`kind-dot ${milestone.kind}`} /> {milestone.kind}
              {family ? ` · ${family.org_abbr}` : ""}
            </div>
            <h3>
              <a href={`#/notice/${milestone.slug}`}>{milestone.displayTitle}</a>
            </h3>
            <div className="org-line">
              {milestone.orgLine} · {milestone.qualification}
            </div>
          </div>
          <div className={`days-count ${milestone.daysLeft <= 10 ? "urgent" : ""}`}>
            <span className="days-num">{milestone.daysNum}</span>
            <span className="days-sub">{milestone.daysSub}</span>
          </div>
        </div>
        <div className="row-tags">
          <Stamp tone="verified">Saved</Stamp>
          <span className="source-chip">{fmtDate(milestone.date)}</span>
          <span className="source-chip">{milestone.mode}</span>
        </div>
      </div>
      <div className="perforated-sm" />
      <OmrStrip milestone={milestone} dense />
      <button
        type="button"
        className="saved-remove"
        onClick={() => app.toggleSaved(milestone.id)}
        aria-label={`Remove ${milestone.displayTitle} from saved`}
      >
        <Icon name="close" size={12} /> Remove
      </button>
    </li>
  );
}
