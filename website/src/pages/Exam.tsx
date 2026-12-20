import { useState } from "react";
import { Icon } from "../components/Icon";
import { AdmitHeader } from "../components/Admit";
import { Emblem, FitBadge, Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  INTEL,
  SOURCES,
  daysUntil,
  downloadText,
  emblemForFamily,
  fmtDate,
  icsForMilestones,
  papersForFamily,
  provenanceLabel,
  samePrepUnlocks,
  specForFamily,
  stageLabel,
  useCuratedData,
  vectorFor,
  type Notice,
} from "../lib/data";
import { formatIst } from "../lib/live";

export function ExamPage({ id }: { id: string }) {
  const app = useApp();
  const curated = useCuratedData();
  const family = curated.familyById.get(id);
  const [paper, setPaper] = useState(app.route.query.get("paper") || "");
  const [tab, setTab] = useState<"syllabus" | "pattern" | "about">("syllabus");

  if (!family) {
    return (
      <section className="admit-card" style={{ marginTop: "1.5rem" }}>
        <div className="roll-no">404 · Family ID not tracked</div>
        <h1 className="admit-title">That exam hub isn&apos;t on file.</h1>
        <p className="hint">
          We track {curated.families.length} boards and drives. Search by acronym, organisation or state to find yours.
        </p>
        <div className="actions" style={{ justifyContent: "flex-start" }}>
          <a className="btn-cta" href="#/search">
            Search {curated.families.length} boards
          </a>
          <a className="btn-secondary" href="#/">
            Back to the board
          </a>
        </div>
      </section>
    );
  }

  const spec = specForFamily(family.id, family.sector);
  const emblem = emblemForFamily(family.id, family.sector);
  const notices = Object.values(curated.notices).filter((n) => n.family === family.id);
  const milestones = curated.milestones
    .filter((m) => m.family === family.id)
    .sort((a, b) => a.date.localeCompare(b.date));
  const papers = papersForFamily(family);
  const unlocks = samePrepUnlocks(family.id);
  const vector = vectorFor(family.id, family.sector);
  const maxDomain = Math.max(...Object.values(vector), 1);
  const source = SOURCES.find((s) => s.id === family.org_id);
  const officialUrl = notices[0]?.official_url || source?.homepage || "";
  const activeMilestone =
    milestones.find((m) => daysUntil(m.date, curated.todayIso) >= 0) || milestones[0];
  const days = activeMilestone ? Math.max(0, daysUntil(activeMilestone.date, curated.todayIso)) : 0;
  const activePaper = papers.find((p) => p.code === paper);
  const watched = app.watched.includes(family.id);
  const crossFamilyUpcoming = curated.milestones
    .filter((m) => m.family !== family.id && daysUntil(m.date, curated.todayIso) >= 0)
    .sort((a, b) => a.date.localeCompare(b.date))
    .slice(0, 3);
  const archived = notices.filter(
    (n) => n.dates.length > 0 && n.dates.every((d) => daysUntil(d.date, curated.todayIso) < 0),
  );
  const revisions = notices.flatMap((n) =>
    (n.revisions || []).map((r) => ({ notice: n, ...r })),
  );

  const onCalendar = () => {
    downloadText(
      `jobdedo-${family.id}.ics`,
      icsForMilestones(milestones.length ? milestones : activeMilestone ? [activeMilestone] : []),
    );
    app.showToast("Exam calendar downloaded");
  };

  return (
    <>
      <div className="breadcrumb">
        <a href="#/">
          <Icon name="home" size={13} /> All deadlines
        </a>
        <span>/</span>
        <span>{family.sector.replace(/_/g, " ")}</span>
        <span>/</span>
        <span>Exam hub</span>
      </div>

      <AdmitHeader
        emblem={emblem}
        roll={`Roll No / Family ID: ${family.id} · ${family.org_abbr}`}
        title={family.name}
        description={family.description || spec.roleTagline}
        tags={[
          INTEL.archetypes[spec.archetype]?.label || spec.archetype,
          spec.roleTagline || "",
          family.qualification_level || "",
        ].filter(Boolean)}
        stamp={notices.length ? "One official cycle" : "Watchlist"}
        actions={
          <>
            {officialUrl && (
              <a
                className="btn-cta"
                href={officialUrl}
                target="_blank"
                rel="noopener noreferrer"
              >
                Open official site <Icon name="external" size={14} />
              </a>
            )}
            <button type="button" className="btn-secondary" onClick={onCalendar}>
              <Icon name="download" size={15} /> Download .ics calendar
            </button>
            <button type="button" className="btn-secondary" onClick={() => app.openDialog("slip")}>
              <Icon name="target" size={15} /> Check eligibility
            </button>
            <button type="button" className="btn-secondary" onClick={() => setTab("syllabus")}>
              Syllabus &amp; prep
            </button>
            <a className="mini-link" href="#/sources">
              See all sources <Icon name="arrow" size={13} />
            </a>
            <span className="counter-mono">
              Checked {curated.data.generatedAt ? formatIst(curated.data.generatedAt) : fmtDate(curated.todayIso)}
            </span>
          </>
        }
      >
        <div className="notice-headline-strip">
          <div>
            <span className="counter-mono">Pay / scale</span>
            <strong className="mono-small">{spec.payScaleHint || "As per official rules"}</strong>
            <span className="counter-mono">Approx., before allowances</span>
          </div>
          <div>
            <span className="counter-mono">Next milestone</span>
            <strong>{activeMilestone ? fmtDate(activeMilestone.date) : "Watch this cycle"}</strong>
            <span className="counter-mono">
              {activeMilestone ? `${activeMilestone.daysLeft} days left` : "No date yet"}
            </span>
          </div>
          <div>
            <span className="counter-mono">Days left</span>
            <strong className="notice-count">{activeMilestone ? days : "-"}</strong>
            <span className="counter-mono">As on {fmtDate(curated.todayIso)}</span>
          </div>
          <div>
            <span className="counter-mono">Your fit</span>
            <strong className="mono-small">
              {app.profile ? <FitBadge family={family} profile={app.profile} /> : "Slip not filled"}
            </strong>
            <span className="counter-mono">Qualification &amp; age</span>
            <button
              type="button"
              className="mini-link is-construction"
              style={{ marginTop: "0.45rem" }}
              disabled
              title="PYQs are under construction"
            >
              PYQs · Under construction
            </button>
          </div>
        </div>
      </AdmitHeader>

      {papers.length > 0 && (
        <div className="filter-bar paper-tabs" aria-label="Filter by paper">
          <span className="counter-mono">Paper:</span>
          <button
            type="button"
            className={`tab sm ${!paper ? "active" : ""}`}
            onClick={() => setPaper("")}
          >
            All papers
          </button>
          {papers.map((p) => (
            <button
              key={p.code}
              type="button"
              className={`tab sm ${paper === p.code ? "active" : ""}`}
              onClick={() => setPaper(p.code)}
            >
              {p.code}
            </button>
          ))}
          {activePaper && (
            <span className="counter-mono paper-desc">
              {activePaper.code} · {activePaper.name}
            </span>
          )}
        </div>
      )}

      {unlocks.length > 0 && (
        <section className="section-block unlocks-block" aria-labelledby="unlocks-h">
          <div className="section-head">
            <div>
              <h2 id="unlocks-h">Same prep unlocks</h2>
              <p className="hint">
                Your {INTEL.archetypes[spec.archetype]?.label || "exam"} syllabus already covers
                these boards.
              </p>
            </div>
            <a href="#/eligibility?tab=overlap" className="counter-mono inline-a">
              Full 12-domain overlap radar →
            </a>
          </div>
          <div className="unlocks-strip">
            {unlocks.slice(0, 4).map((u) => (
              <a key={u.family.id} className="unlock-card" href={`#/exam/${u.family.id}`}>
                <Emblem src={emblemForFamily(u.family.id, u.family.sector)} size={44} />
                <div className="unlock-info">
                  <strong>{u.family.name.split(" (")[0]}</strong>
                  <span className="counter-mono">{u.family.org_abbr}</span>
                  <div className="fit-meter">
                    <span style={{ width: `${u.fit}%` }} />
                  </div>
                  <span className="counter-mono">{u.fit}% overlap</span>
                </div>
              </a>
            ))}
          </div>
        </section>
      )}

      <div className="grid-2col">
        <div>
          <section className="section-block" style={{ marginTop: 0 }} aria-labelledby="cycle-h">
            <div className="section-head">
              <div>
                <h2 id="cycle-h">Current cycle timeline</h2>
                <p className="hint">Official dates only, in IST.</p>
              </div>
              <span className="counter-mono">{notices.length} active notice{notices.length === 1 ? "" : "s"}</span>
            </div>
            {notices.length === 0 ? (
              <div className="empty-state-block">
                <p className="empty-state">
                  No active cycle dates yet. Watch this exam to get the notification the moment it
                  drops.
                </p>
                <button
                  type="button"
                  className="btn-cta"
                  onClick={() => app.toggleWatch(family.id)}
                >
                  <Icon name={watched ? "check" : "bell"} size={15} />
                  {watched ? "Watching this exam" : "Watch this exam"}
                </button>
              </div>
            ) : (
              notices.map((n) => {
                const noticeMilestones = milestones
                  .filter((m) => m.slug === n.slug)
                  .sort((a, b) => a.date.localeCompare(b.date));
                const noticeMilestone =
                  noticeMilestones.find((m) => daysUntil(m.date, curated.todayIso) >= 0) ||
                  noticeMilestones[0];
                const sortedNoticeDates = [...n.dates].sort((a, b) => a.date.localeCompare(b.date));
                const noticeNextDate =
                  sortedNoticeDates.find((d) => daysUntil(d.date, curated.todayIso) >= 0) ||
                  sortedNoticeDates[0];
                const canRemindNotice = Boolean(noticeMilestone?.date || noticeNextDate?.date);
                return (
                <article key={n.slug} className="cycle-block">
                  <h3>
                    <a href={`#/notice/${n.slug}`}>{n.title}</a>
                  </h3>
                  <div className="counter-mono">
                    {n.org} · {n.qualification || "See notice"} ·{" "}
                    <span className="status-official">{provenanceLabel(n.provenance, n.docCheckedAt)}</span>
                  </div>
                  <ul className="timeline">
                    {[...n.dates]
                      .sort((a, b) => a.date.localeCompare(b.date))
                      .map((d) => (
                        <li
                          key={`${d.stage}-${d.date}`}
                          className={`${d.confidence === "official" ? "official" : ""} ${
                            daysUntil(d.date, curated.todayIso) < 0 ? "past" : ""
                          }`}
                        >
                          <div className="timeline-date">
                            {fmtDate(d.date)}
                            <Stamp tone="verified">{d.stage === "exam" ? "exam day" : stageLabel(d.stage)}</Stamp>
                          </div>
                          <div className="timeline-stage">{stageLabel(d.stage)}</div>
                          {d.note && <div className="note-line">{d.note}</div>}
                        </li>
                      ))}
                  </ul>
                  <div className="row-actions">
                    <button
                      type="button"
                      className="btn-secondary btn-sm"
                      disabled={!canRemindNotice}
                      title={
                        canRemindNotice
                          ? "Set a reminder for this notice"
                          : "No official date published yet"
                      }
                      onClick={() => {
                        if (noticeMilestone && noticeMilestone.date) {
                          app.openReminder(noticeMilestone);
                        } else if (noticeNextDate && noticeNextDate.date) {
                          const daysToNotice = Math.max(
                            0,
                            daysUntil(noticeNextDate.date, curated.todayIso),
                          );
                          app.openReminder({
                            noticeId: n.slug,
                            familyId: family.id,
                            title: n.title,
                            when: `${fmtDate(noticeNextDate.date)} (${stageLabel(noticeNextDate.stage)})`,
                            date: noticeNextDate.date,
                            days: daysToNotice >= 10 ? 10 : Math.max(1, daysToNotice),
                          });
                        }
                      }}
                    >
                      <Icon name="bell" size={14} /> {canRemindNotice ? "Set reminder" : "No date yet"}
                    </button>
                    <a className="mini-link" href={`#/notice/${n.slug}`}>
                      Open full notice <Icon name="chevron" size={13} />
                    </a>
                  </div>
                </article>
                );
              })
            )}
          </section>

          <section className="section-block" aria-labelledby="prep-h">
            <div className="section-head">
              <div>
                <h2 id="prep-h">Syllabus &amp; prep desk</h2>
                <p className="hint">
                  Domain weights are editorial estimates for planning, not an official marking
                  scheme.
                </p>
              </div>
              <div className="segmented mini-seg">
                {(["syllabus", "pattern", "about"] as const).map((t) => (
                  <button
                    key={t}
                    type="button"
                    className={`tab sm ${tab === t ? "active" : ""}`}
                    onClick={() => setTab(t)}
                  >
                    {t === "syllabus" ? "Syllabus" : t === "pattern" ? "Pattern" : "Rules"}
                  </button>
                ))}
              </div>
            </div>

            {tab === "syllabus" && (
              <>
                <div className="domain-grid">
                  {Object.entries(vector)
                    .sort((a, b) => b[1] - a[1])
                    .map(([key, val]) => (
                      <div className="domain-row" key={key}>
                        <div className="domain-row-head">
                          <span>{INTEL.domains[key] || key}</span>
                          <span className="counter-mono">{val}%</span>
                        </div>
                        <div className="domain-track">
                          <span style={{ width: `${(val / maxDomain) * 100}%` }} />
                        </div>
                      </div>
                    ))}
                </div>
                {spec.syllabusUnits && (
                  <div className="syllabus-list">
                    {spec.syllabusUnits.map((u) => (
                      <details key={u.id} className="syllabus-unit">
                        <summary>
                          <span>{u.title}</span>
                          <span className="counter-mono">{u.weightageHint}</span>
                        </summary>
                        <p>{u.subtopics}</p>
                      </details>
                    ))}
                  </div>
                )}
                {!spec.syllabusUnits && (
                  <p className="inline-note">
                    <Icon name="spark" size={13} /> Domain weights above are enough to plan an
                    overlap-first week. Official subject list lives on the conducting body&apos;s
                    syllabus page.
                  </p>
                )}
                {spec.officialSyllabusUrl && (
                  <a
                    className="btn-secondary btn-sm"
                    href={spec.officialSyllabusUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    Official syllabus <Icon name="external" size={13} />
                  </a>
                )}
              </>
            )}

            {tab === "pattern" && (
              <div className="table-wrap">
                {spec.pattern ? (
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>Paper</th>
                        <th>Mode</th>
                        <th>Marks</th>
                        <th>Duration</th>
                        <th>Negative</th>
                      </tr>
                    </thead>
                    <tbody>
                      {spec.pattern.map((p) => (
                        <tr key={p.name}>
                          <td>{p.name}</td>
                          <td>{p.mode}</td>
                          <td>{p.marks}</td>
                          <td>{p.duration}</td>
                          <td>{p.negativeMarking}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                ) : (
                  <p className="empty-state">
                    Pattern not summarised for this board yet. The official notification holds the
                    authoritative scheme.
                  </p>
                )}
              </div>
            )}

            {tab === "about" && (
              <div className="rules-grid">
                <div>
                  <span className="counter-mono">Minimum qualification</span>
                  <strong>{spec.eligibility?.qualificationSummary || family.qualification_level}</strong>
                </div>
                <div>
                  <span className="counter-mono">Age window</span>
                  <strong>
                    {spec.eligibility?.maxAgeGeneral == null
                      ? `${spec.eligibility?.minAge ?? 18}+ yrs · No upper limit`
                      : `${spec.eligibility?.minAge ?? 18}–${spec.eligibility.maxAgeGeneral} yrs (${
                          spec.eligibility?.noCategoryRelaxation ? "no relaxation" : "General"
                        })`}
                  </strong>
                  <small>{spec.eligibility?.ageCutoffRule}</small>
                </div>
                <div>
                  <span className="counter-mono">Attempts</span>
                  <strong>{spec.eligibility?.attemptsGeneral || "As per official rules"}</strong>
                </div>
                <div>
                  <span className="counter-mono">Application fee</span>
                  <strong>{spec.eligibility?.applicationFee || "See official notice"}</strong>
                </div>
                {spec.eligibility?.specialRequirements?.map((r) => (
                  <div key={r}>
                    <span className="counter-mono">Requirement</span>
                    <strong>{r}</strong>
                  </div>
                ))}
              </div>
            )}
          </section>

          <section className="section-block" aria-labelledby="changes-h">
            <div className="section-head">
              <h2 id="changes-h">Change history</h2>
              <span className="counter-mono">
                {revisions.length} revision{revisions.length === 1 ? "" : "s"}
              </span>
            </div>
            {revisions.length === 0 ? (
              <p className="empty-state">
                No date or status changes recorded for this exam cycle. When an official date moves,
                the revision is logged here.
              </p>
            ) : (
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Notice</th>
                      <th>Change</th>
                      <th>Previous</th>
                      <th>Updated</th>
                    </tr>
                  </thead>
                  <tbody>
                    {revisions.map((r, idx) => (
                      <tr key={`${r.notice.slug}-${r.field}-${idx}`}>
                        <td>
                          <a href={`#/notice/${r.notice.slug}`}>{r.notice.title}</a>
                        </td>
                        <td>{r.field}</td>
                        <td>{r.old_val || "-"}</td>
                        <td>{r.new_val}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            {archived.length > 0 && (
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Archived cycle</th>
                      <th>Dates</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {archived.map((n) => (
                      <tr key={n.slug}>
                        <td>
                          <a href={`#/notice/${n.slug}`}>{n.title}</a>
                        </td>
                        <td>
                          {n.dates.map((d) => `${stageLabel(d.stage)}: ${fmtDate(d.date)}`).join(" · ")}
                        </td>
                        <td>{n.status}</td>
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
              <span className="roll-no">Family slip</span>
              <Stamp tone="verified">Official</Stamp>
            </div>
            <h3>{family.org_abbr} · {family.name.split(" (")[0]}</h3>
            <div className="big-emblem">
              <Emblem src={emblem} size={72} />
              <div>
                <div className="counter-mono">Next deadline</div>
                <div className="side-next">
                  {activeMilestone ? fmtDate(activeMilestone.date) : "Watch this cycle"}
                </div>
                <div className="counter-mono">
                  {activeMilestone ? `${days} days left` : "No official date yet"}
                </div>
              </div>
            </div>
            <div className="side-actions">
              <button
                type="button"
                className="btn-cta"
                disabled={!activeMilestone}
                title={
                  activeMilestone
                    ? "Set a reminder for the next milestone"
                    : "No official date published yet"
                }
                onClick={() => activeMilestone && app.openReminder(activeMilestone)}
              >
                <Icon name="bell" size={15} /> {activeMilestone ? "Set reminder" : "No date yet"}
              </button>
              <button
                type="button"
                className={`btn-secondary ${watched ? "is-saved" : ""}`}
                onClick={() => app.toggleWatch(family.id)}
              >
                <Icon name={watched ? "check" : "bell"} size={15} />
                {watched ? "Watching" : "Watch exam"}
              </button>
            </div>
            <div className="perforated-sm" />
            <dl className="micro-facts">
              <div>
                <dt>Organisation</dt>
                <dd>{family.org_abbr}</dd>
              </div>
              <div>
                <dt>Sector</dt>
                <dd>{family.sector.replace(/_/g, " ")}</dd>
              </div>
              <div>
                <dt>Qualification</dt>
                <dd>{family.qualification_level || "See notice"}</dd>
              </div>
              <div>
                <dt>Notices on board</dt>
                <dd>{family.notice_count}</dd>
              </div>
            </dl>
            {source && (
              <a
                className="btn-secondary"
                style={{ width: "100%" }}
                href={source.homepage}
                target="_blank"
                rel="noopener noreferrer"
              >
                Visit {family.org_abbr} <Icon name="external" size={13} />
              </a>
            )}
          </div>

          <div className="side-card">
            <div className="side-card-head">
              <span className="roll-no">Verified notices</span>
              <a className="mini-link" href="#/">
                Board <Icon name="arrow" size={12} />
              </a>
            </div>
            <ul className="side-notice-list">
              {notices.map((n: Notice) => (
                <li key={n.slug}>
                  <a href={`#/notice/${n.slug}`}>{n.title}</a>
                  <span className="counter-mono">
                    {n.dates[0] ? fmtDate(n.dates[0].date) : "Awaiting date"} · {n.application_mode}
                  </span>
                </li>
              ))}
              {!notices.length && <li className="empty-state">No notice on the board yet.</li>}
            </ul>
          </div>

          <div className="side-card">
            <div className="side-card-head">
              <span className="roll-no">Next up across India</span>
            </div>
            <ul className="side-notice-list">
              {crossFamilyUpcoming.map((m) => (
                <li key={`${m.id}-${m.date}`}>
                  <a href={`#/notice/${m.slug}`}>{m.displayTitle}</a>
                  <span className="counter-mono">
                    {fmtDate(m.date)} · {m.daysLeft === 0 ? "today" : `${m.daysLeft}d left`}
                  </span>
                </li>
              ))}
              {crossFamilyUpcoming.length === 0 && (
                <li className="empty-state">No other upcoming deadlines on file.</li>
              )}
            </ul>
            <a className="text-btn" href="#/calendar">
              Open calendar <Icon name="arrow" size={13} />
            </a>
          </div>
        </aside>
      </div>

      <section className="watch-band" aria-labelledby="exam-watch-h">
        <div className="watch-band-copy">
          <h2 id="exam-watch-h">
            <Icon name="bell" size={20} /> Never miss this cycle
          </h2>
          <p className="hint">
            {watched
              ? "You're watching this exam in this browser. Export the .ics calendar for deadline alerts."
              : "Watch this exam to pin it to your Saved desk in this browser, or download the .ics calendar for 10-day alerts."}
          </p>
        </div>
        <div className="watch-form">
          <button
            type="button"
            className="btn-cta"
            onClick={() => {
              if (!watched) app.toggleWatch(family.id);
              else app.showToast("Already on your watchlist");
            }}
          >
            <Icon name={watched ? "check" : "bell"} size={15} />
            {watched ? "Watching this exam" : "Watch this exam"}
          </button>
          <a className="btn-secondary" href="#/search">
            Explore {curated.families.length} tracked boards
          </a>
          <span className="counter-mono">Zero login · no OTP · no ads</span>
        </div>
      </section>
    </>
  );
}
