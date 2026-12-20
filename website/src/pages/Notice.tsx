import { Icon } from "../components/Icon";
import { AdmitHeader } from "../components/Admit";
import { Emblem, FitBadge, Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  SOURCES,
  daysUntil,
  downloadText,
  emblemForFamily,
  fmtDate,
  icsForMilestones,
  papersForFamily,
  profileAge,
  provenanceLabel,
  samePrepUnlocks,
  specForFamily,
  stageLabel,
  useCuratedData,
  type NoticeDate,
} from "../lib/data";
import { formatIst } from "../lib/live";

function fmtTimestamp(ts: string | null | undefined): string {
  if (!ts) return "-";
  if (/^\d{4}-\d{2}-\d{2}$/.test(ts)) return fmtDate(ts);
  if (Number.isNaN(Date.parse(ts))) return ts;
  return formatIst(ts);
}

export function NoticePage({ slug }: { slug: string }) {
  const app = useApp();
  const curated = useCuratedData();
  const notice = curated.notices[slug];
  if (!notice) {
    return (
      <section className="admit-card" style={{ marginTop: "1.5rem" }}>
        <div className="roll-no">404 · Notice not on the board</div>
        <h1 className="admit-title">This notice has moved or was never published.</h1>
        <p className="hint">
          We never fabricate a notice to fill a gap. Browse the verified board or search the{" "}
          {curated.families.length} tracked boards.
        </p>
        <div className="actions" style={{ justifyContent: "flex-start" }}>
          <a className="btn-cta" href="#/">
            Back to the board
          </a>
          <a className="btn-secondary" href="#/search">
            Search {curated.families.length} boards
          </a>
        </div>
      </section>
    );
  }

  const family = curated.familyById.get(notice.family);
  const spec = specForFamily(notice.family, notice.sector);
  const emblem = emblemForFamily(notice.family, notice.sector);
  const milestone = curated.milestones.find((m) => m.slug === notice.slug);
  const sortedDates = [...notice.dates].sort((a, b) => a.date.localeCompare(b.date));
  const next = sortedDates.find((d) => daysUntil(d.date, curated.todayIso) >= 0) || sortedDates[0];
  const days = next ? Math.max(0, daysUntil(next.date, curated.todayIso)) : 0;
  const saved = milestone ? app.isSaved(milestone.id) : false;
  const canRemind = Boolean(milestone?.date || next?.date);
  const reminderTargetId = milestone?.id || notice.slug;
  const reminderTargetDate = milestone?.date || next?.date;
  const reminder = reminderTargetDate
    ? app.reminders.find((r) => r.noticeId === reminderTargetId && r.date === reminderTargetDate)
    : undefined;
  const unlocks = samePrepUnlocks(notice.family);
  const papers = family ? papersForFamily(family) : [];
  const sourceLinks = notice.sources || [];
  const revisions = notice.revisions || [];
  const provenanceText = provenanceLabel(notice.provenance, notice.docCheckedAt);
  const officialHost = (() => {
    try {
      return new URL(notice.official_url).hostname;
    } catch {
      return "official portal";
    }
  })();

  const onIcs = () => {
    if (milestone) {
      downloadText(`jobdedo-${milestone.slug}.ics`, icsForMilestones([milestone]));
    } else if (next) {
      downloadText(
        `jobdedo-${notice.slug}.ics`,
        icsForMilestones([
          {
            id: notice.slug,
            family: notice.family,
            kind: notice.kind,
            sector: notice.sector,
            state: "",
            qualification: notice.qualification || "",
            mode: notice.application_mode || "",
            ageHint: notice.age_limit_hint || "",
            daysLeft: days,
            displayTitle: notice.title,
            title: notice.title,
            slug: notice.slug,
            orgLine: `${notice.org} · ${stageLabel(next.stage)} · ${fmtDate(next.date)}`,
            emblem,
            daysNum: String(days),
            daysSub: "DAYS LEFT",
            tags: [],
            officialUrl: notice.official_url,
            date: next.date,
            note: next.note,
            readout: "",
          },
        ]),
      );
    }
    app.showToast("Calendar file downloaded");
  };

  const openReminder = () => {
    if (milestone) {
      app.openReminder(milestone);
    } else if (next) {
      app.openReminder({
        noticeId: notice.slug,
        familyId: notice.family,
        title: notice.title,
        when: `${fmtDate(next.date)} (${stageLabel(next.stage)})`,
        date: next.date,
        days: days >= 10 ? 10 : 1,
      });
    }
  };

  return (
    <>
      <div className="breadcrumb">
        <a href="#/">
          <Icon name="home" size={13} /> All deadlines
        </a>
        <span>/</span>
        <a href={`#/exam/${notice.family}`}>{family?.org_abbr || notice.org}</a>
        <span>/</span>
        <span>Notice</span>
      </div>

      <AdmitHeader
        emblem={emblem}
        roll={`${notice.org} · ${family?.name || notice.family} · ${notice.kind} · ${
          notice.sector
        }${notice.state_code ? ` · ${notice.state_code}` : ""}`}
        title={notice.title}
        description={family?.description}
        tags={[
          notice.sector.replace(/_/g, " "),
          notice.application_mode || "Online",
          notice.vacancies || "",
          notice.qualification ? `Qualification: ${notice.qualification}` : "",
        ].filter(Boolean)}
        stamp={revisions.length ? "Revised · Official" : notice.status === "verified" ? "Verified official" : "Reported"}
        actions={
          <>
            <button
              type="button"
              className="btn-cta"
              disabled={!canRemind}
              title={canRemind ? undefined : "No official date published yet"}
              onClick={openReminder}
            >
              <Icon name="bell" size={15} />{" "}
              {canRemind ? (reminder ? "Edit reminder" : "Set reminder") : "No date yet"}
            </button>
            <button
              type="button"
              className={`btn-secondary ${saved ? "is-saved" : ""}`}
              disabled={!milestone}
              title={!milestone ? "Only active board milestones can be saved" : undefined}
              onClick={() => milestone && app.toggleSaved(milestone.id)}
            >
              <Icon name="bookmark" size={15} /> {saved ? "Saved" : "Save"}
            </button>
            <button type="button" className="btn-secondary" disabled={!canRemind} onClick={onIcs}>
              <Icon name="download" size={15} /> Cal (.ics)
            </button>
            <a
              className="btn-secondary"
              href={notice.official_url}
              target="_blank"
              rel="noopener noreferrer"
            >
              Official notice <Icon name="external" size={14} />
            </a>
            <a className="mini-link" href={`#/exam/${notice.family}`}>
              {family?.org_abbr} exam hub <Icon name="chevron" size={13} />
            </a>
          </>
        }
      >
        <div className="notice-headline-strip">
          <div>
            <span className="counter-mono">Next milestone</span>
            <strong>{next ? stageLabel(next.stage) : "Awaiting the next cycle"}</strong>
            <span className="counter-mono">
              {next ? `${fmtDate(next.date)} · ${next.confidence}` : "Watch for updates"}
            </span>
          </div>
          <div>
            <span className="counter-mono">Time left</span>
            <strong className="notice-count">
              {!next ? "-" : days === 0 ? "TODAY" : `${days} days`}
            </strong>
            <span className="counter-mono">As on {fmtDate(curated.todayIso)}</span>
          </div>
          <div>
            <span className="counter-mono">Source of truth</span>
            <strong className="mono-small">{officialHost}</strong>
            <span className="counter-mono">Official portal</span>
          </div>
          <div>
            <span className="counter-mono">Application fee</span>
            <strong className="mono-small">
              {spec.eligibility?.applicationFee || "See official notice"}
            </strong>
            <span className="counter-mono">Category relaxations apply</span>
          </div>
        </div>
      </AdmitHeader>

      <div className="grid-2col notice-grid">
        <div>
          <section className="section-block" style={{ marginTop: 0 }} aria-labelledby="dates-h">
            <div className="section-head">
              <div>
                <h2 id="dates-h">Official cycle timeline</h2>
                <p className="hint">Dates parsed from the conducting body. Nothing inferred.</p>
              </div>
              <span className="counter-mono">{notice.dates.length} milestones</span>
            </div>
            {sortedDates.length === 0 ? (
              <p className="empty-state">
                No dated milestone has been published yet. Watch this exam and we&apos;ll log the
                first official date.
              </p>
            ) : (
              <ul className="timeline notice-timeline">
                {sortedDates.map((d) => (
                  <TimelineItem key={`${d.stage}-${d.date}`} date={d} todayIso={curated.todayIso} />
                ))}
              </ul>
            )}
          </section>

          <section className="section-block" aria-labelledby="snapshot-h">
            <div className="section-head">
              <h2 id="snapshot-h">Notice snapshot</h2>
              <Stamp tone="verified">{provenanceText}</Stamp>
            </div>
            <div className="table-wrap">
              <table className="data-table">
                <tbody>
                  <Row label="Conducting body" value={notice.org} />
                  <Row label="Exam family" value={family?.name || notice.family} />
                  <Row label="Source provenance" value={provenanceText} />
                  <Row label="Advertisement no." value={notice.advt_no || "Not published"} />
                  <Row label="Vacancies / posts" value={notice.vacancies || "See official notice"} />
                  <Row label="Qualification" value={notice.qualification || "See official notice"} />
                  <Row label="Age window" value={notice.age_limit_hint || "See official notice"} />
                  <Row label="Pay / stipend" value={notice.salary_hint || "As per official rules"} />
                  <Row label="Location" value={notice.location || "All India"} />
                  <Row label="Application mode" value={notice.application_mode || "Online"} />
                  <Row
                    label="Last verified"
                    value={
                      notice.last_verified_at
                        ? fmtTimestamp(notice.last_verified_at)
                        : "Checks daily"
                    }
                  />
                </tbody>
              </table>
            </div>
          </section>

          <section className="section-block" aria-labelledby="elig-h">
            <div className="section-head">
              <div>
                <h2 id="elig-h">Eligibility, not guesswork</h2>
                <p className="hint">
                  Age &amp; qualification rules from the official notice; relaxations applied to
                  your category.
                </p>
              </div>
              <button type="button" className="btn-secondary btn-sm" onClick={() => app.openDialog("slip")}>
                Check my slip
              </button>
            </div>
            <div className="elig-summary">
              <div>
                <span className="counter-mono">Minimum qualification</span>
                <strong>{spec.eligibility?.qualificationSummary || notice.qualification}</strong>
              </div>
              <div>
                <span className="counter-mono">Age window</span>
                <strong>
                  {spec.eligibility?.maxAgeGeneral == null
                    ? `${spec.eligibility?.minAge ?? 18}+ yrs · No upper limit`
                    : `${spec.eligibility?.minAge ?? 18}–${spec.eligibility.maxAgeGeneral} yrs (${
                        spec.eligibility?.noCategoryRelaxation ? "no relaxation" : "Gen"
                      })`}
                </strong>
                <small>{spec.eligibility?.ageCutoffRule}</small>
              </div>
              <div>
                <span className="counter-mono">Attempts</span>
                <strong>{spec.eligibility?.attemptsGeneral || "As per official rules"}</strong>
              </div>
            </div>
            {notice.age_limit_hint && (
              <p className="note-line">
                <strong>Official age note:</strong> {notice.age_limit_hint}
              </p>
            )}
            {spec.eligibility?.specialRequirements && (
              <ul className="check-list">
                {spec.eligibility.specialRequirements.map((r) => (
                  <li key={r}>
                    <Icon name="check" size={13} /> {r}
                  </li>
                ))}
              </ul>
            )}
            {app.profile && family && (
              <p className="eligibility-verdict">
                <FitBadge family={family} profile={app.profile} />
                <span>
                  Checked against your slip: {app.profile.qualification.replace(/_/g, " ")}, age{" "}
                  {profileAge(app.profile, curated.todayIso)}. Always confirm on {officialHost}.
                </span>
              </p>
            )}
          </section>

          {papers.length > 0 && (
            <section className="section-block" aria-labelledby="papers-h">
              <div className="section-head">
                <h2 id="papers-h">Papers in this cycle</h2>
                <span className="counter-mono">{papers.length} options</span>
              </div>
              <div className="paper-grid">
                {papers.map((p) => (
                  <a key={p.code} href={`#/exam/${notice.family}?paper=${p.code}`} className="dir-link">
                    <strong>{p.code}</strong>
                    <span>{p.name}</span>
                  </a>
                ))}
              </div>
            </section>
          )}

          <section className="section-block" aria-labelledby="source-h">
            <div className="section-head">
              <h2 id="source-h">Where this came from</h2>
              <span className="counter-mono">Official &amp; discovery lineage</span>
            </div>
            <ul className="source-lineage">
              {sourceLinks.length === 0 && (
                <li>
                  <div>
                    <strong>{notice.org}</strong>
                    <div className="counter-mono">Parsed from the conducting body&apos;s domain.</div>
                  </div>
                  <a href={notice.official_url} target="_blank" rel="noopener noreferrer" className="mini-link">
                    {officialHost} <Icon name="external" size={13} />
                  </a>
                </li>
              )}
              {sourceLinks.map((s) => {
                const source = SOURCES.find((x) => x.id === s.source_id);
                return (
                  <li key={s.source_id + s.url}>
                    <div>
                      <strong>{source?.name || s.source_id}</strong>
                      <div className="counter-mono">
                        Tier {source?.tier || 1} · {source?.parser || "official"} · seen{" "}
                        {fmtTimestamp(s.seen_at)}
                      </div>
                    </div>
                    <a href={s.url} target="_blank" rel="noopener noreferrer" className="mini-link">
                      Open source <Icon name="external" size={13} />
                    </a>
                  </li>
                );
              })}
            </ul>
            <p className="inline-note">
              <Icon name="stamp" size={13} /> If an official date changes, we show the revision
              rather than silently editing history.
            </p>
            {revisions.length > 0 && (
              <div className="table-wrap" style={{ marginTop: "0.75rem" }}>
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Changed field</th>
                      <th>Previous</th>
                      <th>Revised</th>
                      <th>Logged</th>
                    </tr>
                  </thead>
                  <tbody>
                    {revisions.map((r, i) => (
                      <tr key={`${r.field}-${i}`}>
                        <td>{r.field}</td>
                        <td>{r.old_val || "-"}</td>
                        <td>{r.new_val}</td>
                        <td>{r.changed_at ? fmtTimestamp(r.changed_at) : "-"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>

        <aside>
          <div className="side-card sticky-card">
            <div className="side-card-head">
              <span className="roll-no">Action slip</span>
              <Stamp tone="verified">Official</Stamp>
            </div>
            <h3>{milestone ? milestone.displayTitle : notice.title}</h3>
            <div className="countdown-big">
              <span className="days-num">{!next ? "-" : days === 0 ? "NOW" : days}</span>
              <span className="days-sub">{!next ? "PENDING" : days === 0 ? "TODAY" : "DAYS LEFT"}</span>
            </div>
            <p className="counter-mono">
              {next ? `${stageLabel(next.stage)} · ${fmtDate(next.date)}` : "Next cycle pending"}
            </p>
            <div className="side-actions">
              <button
                type="button"
                className="btn-cta"
                disabled={!canRemind}
                title={canRemind ? undefined : "No official date published yet"}
                onClick={openReminder}
              >
                <Icon name="bell" size={15} />{" "}
                {canRemind ? (reminder ? "Edit reminder" : "Remind me") : "No date yet"}
              </button>
              <button type="button" className="btn-secondary" disabled={!canRemind} onClick={onIcs}>
                <Icon name="download" size={15} /> Add to calendar
              </button>
            </div>
            <div className="perforated-sm" />
            <dl className="micro-facts">
              <div>
                <dt>Qualification</dt>
                <dd>{notice.qualification || "See notice"}</dd>
              </div>
              <div>
                <dt>Age</dt>
                <dd>{notice.age_limit_hint || "See notice"}</dd>
              </div>
              <div>
                <dt>Mode</dt>
                <dd>{notice.application_mode || "Online"}</dd>
              </div>
              <div>
                <dt>Location</dt>
                <dd>{notice.location || "All India"}</dd>
              </div>
            </dl>
            <a
              className="btn-cta official-cta"
              href={notice.official_url}
              target="_blank"
              rel="noopener noreferrer"
            >
              Go to official notice <Icon name="external" size={14} />
            </a>
            <p className="side-disclaimer">
              JobDedo links out. Always confirm the fee &amp; closing time on {officialHost}.
            </p>
          </div>

          <div className="side-card">
            <div className="side-card-head">
              <span className="roll-no">Same prep unlocks</span>
              <a href="#/eligibility?tab=overlap" className="mini-link">
                Radar <Icon name="arrow" size={12} />
              </a>
            </div>
            <ul className="unlock-mini-list">
              {unlocks.map((u) => (
                <li key={u.family.id}>
                  <Emblem
                    src={emblemForFamily(u.family.id, u.family.sector)}
                    size={38}
                  />
                  <div>
                    <a href={`#/exam/${u.family.id}`}>{u.family.name.split(" (")[0]}</a>
                    <span className="counter-mono">{u.fit}% syllabus overlap</span>
                  </div>
                </li>
              ))}
              {!unlocks.length && (
                <li className="empty-state">Add your target exam to see overlap.</li>
              )}
            </ul>
          </div>

          <div className="side-card">
            <div className="side-card-head">
              <span className="roll-no">Watch this exam</span>
            </div>
            <p className="hint" style={{ marginTop: ".25rem" }}>
              Pin this exam to your Saved desk in this browser. No login required; alerts are not pushed yet.
            </p>
            <button
              type="button"
              className="btn-secondary"
              style={{ width: "100%" }}
              onClick={() => app.toggleWatch(notice.family)}
            >
              <Icon name={app.watched.includes(notice.family) ? "check" : "bell"} size={15} />
              {app.watched.includes(notice.family) ? "Watching - stop alerts" : "Watch this exam"}
            </button>
          </div>
        </aside>
      </div>
    </>
  );
}

function Row({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <tr>
      <th scope="row" style={{ width: "35%" }}>
        {label}
      </th>
      <td>{value}</td>
    </tr>
  );
}

function TimelineItem({ date, todayIso }: { date: NoticeDate; todayIso: string }) {
  const past = daysUntil(date.date, todayIso) < 0;
  return (
    <li className={`${date.confidence === "official" ? "official" : ""} ${past ? "past" : ""}`}>
      <div className="timeline-date">
        {fmtDate(date.date)}
        <Stamp tone={date.confidence === "official" ? "verified" : "reported"}>
          {date.confidence}
        </Stamp>
        {past && <span className="counter-mono timeline-past">logged</span>}
      </div>
      <div className="timeline-stage">{stageLabel(date.stage)}</div>
      {date.note && <div className="note-line">{date.note}</div>}
    </li>
  );
}
