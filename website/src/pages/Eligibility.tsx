import { useEffect, useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Emblem, EmptyState, Stamp } from "../components/Bits";
import { ProfileForm, normalizeProfile } from "../components/ProfileForm";
import { useApp } from "../lib/store";
import {
  INTEL,
  checkEligibility,
  defaultCutoffIso,
  emblemForFamily,
  fmtDate,
  requiredQualification,
  samePrepUnlocks,
  specForFamily,
  syllabusFit,
  useCuratedData,
  vectorFor,
  type CandidateProfile,
} from "../lib/data";
import {
  ageOnDate,
  categoryChip,
  categoryLabel,
  categoryRelaxation,
  degreeLabel,
  degreeShort,
  degreeStream,
  degreesForLevel,
  profileLevel,
} from "../lib/degrees";

export function EligibilityPage() {
  const app = useApp();
  const curated = useCuratedData();
  const [tab, setTab] = useState<"eligibility" | "overlap">(
    app.route.query.get("tab") === "overlap" ? "overlap" : "eligibility",
  );
  const [draft, setDraft] = useState<CandidateProfile>(() => normalizeProfile(app.profile));
  const [onlyMatches, setOnlyMatches] = useState(false);
  const [savedFlash, setSavedFlash] = useState(false);
  const [open, setOpen] = useState(true);

  useEffect(() => {
    setDraft(normalizeProfile(app.profile));
  }, [app.profile]);

  const active = normalizeProfile(draft);
  const age = ageOnDate(
    active.dob || "2002-07-15",
    active.ageCutoff || defaultCutoffIso(curated.todayIso),
  );

  const liveFamilies = useMemo(() => {
    const ids = Array.from(new Set(curated.milestones.map((m) => m.family)));
    return ids
      .map((id) => curated.familyById.get(id))
      .filter((f): f is NonNullable<typeof f> => Boolean(f));
  }, [curated.milestones, curated.familyById]);

  const matches = useMemo(
    () =>
      liveFamilies
        .map((family) => {
          const result = checkEligibility(family, active, curated.todayIso);
          const milestone = curated.milestones
            .filter((m) => m.family === family.id && m.daysLeft >= 0)
            .sort((a, b) => a.date.localeCompare(b.date))[0];
          return { family, result, milestone };
        })
        .sort(
          (a, b) =>
            Number(b.result.eligible) - Number(a.result.eligible) || b.result.fit - a.result.fit,
        ),
    [active, liveFamilies, curated.milestones, curated.todayIso],
  );

  const eligibleCount = matches.filter((m) => m.result.eligible).length;
  const total = liveFamilies.length;
  const shown = onlyMatches ? matches.filter((m) => m.result.eligible) : matches;
  const dirty = JSON.stringify(normalizeProfile(app.profile)) !== JSON.stringify(active);
  const hasSaved = Boolean(app.profile);

  const save = () => {
    app.saveProfile({
      ...active,
      age: age.years,
      name: active.name.trim(),
    });
    setSavedFlash(true);
    app.showToast(`${degreeShort(active.degree)} slip saved - ${eligibleCount}/${total} board families fit`);
    window.setTimeout(() => setSavedFlash(false), 2400);
  };

  return (
    <div className="elig-page">
      <section className="elig-head">
        <div>
          <div className="hero-kicker">
            <span className="live-dot" /> Eligibility &amp; syllabus radar
          </div>
          <h1>
            Eligibility &amp; <span className="hero-serif">overlap</span>.
          </h1>
          <p className="lede">
            Check your real age margin, choose the exact degree, and see which exams actually fit.
            Then find the second exam your current prep already covers.
          </p>
        </div>
        <div className="elig-head-side">
          <div className="elig-head-fit">
            <span className={`elig-check ${eligibleCount ? "ok" : ""}`}>
              <Icon name="check" size={19} />
            </span>
            <div>
              <div className="roll-no">My eligibility</div>
              <strong>
                {eligibleCount}/{total} <small>FIT</small>
              </strong>
            </div>
          </div>
          <div className="elig-head-actions">
            <button type="button" className="btn-secondary btn-sm" onClick={() => setOnlyMatches((v) => !v)}>
              {onlyMatches ? "Show all boards" : "Show eligible only"}
            </button>
            {app.account ? (
              <Stamp tone="verified">Synced to {app.account.name.split(" ")[0]}</Stamp>
            ) : (
              <button type="button" className="text-btn" onClick={() => app.openDialog("account")}>
                Sign in to save across devices <Icon name="arrow" size={12} />
              </button>
            )}
          </div>
        </div>
      </section>

      <div className="desk-tabs">
        <div className="segmented">
          <button
            type="button"
            className={`tab ${tab === "eligibility" ? "active" : ""}`}
            onClick={() => setTab("eligibility")}
          >
            <Icon name="target" size={14} /> My eligibility
          </button>
          <button
            type="button"
            className={`tab ${tab === "overlap" ? "active" : ""}`}
            onClick={() => setTab("overlap")}
          >
            <Icon name="spark" size={14} /> Syllabus overlap
          </button>
        </div>
        <span className="counter-mono">
          <Icon name="lock" size={12} /> Runs in this tab · no login wall
        </span>
      </div>

      {tab === "eligibility" ? (
        <>
          <section className={`elig-card ${open ? "is-open" : ""}`}>
            <button
              type="button"
              className="elig-card-head"
              onClick={() => setOpen((v) => !v)}
              aria-expanded={open}
            >
              <span className={`elig-check ${eligibleCount ? "ok" : ""}`}>
                <Icon name="check" size={18} />
              </span>
              <div>
                <div className="roll-no">Candidate slip · live</div>
                <h2>{hasSaved ? "My eligibility" : "Build my eligibility"}</h2>
              </div>
              <span className={`elig-fit-pill ${eligibleCount ? "ok" : ""}`}>
                <b>{eligibleCount}</b>/{total} FIT
              </span>
              <span className={`elig-collapse ${open ? "open" : ""}`}>
                <Icon name="chevron" size={17} />
              </span>
            </button>

            {open && (
              <div className="elig-card-body">
                <ProfileForm value={active} onChange={setDraft} showMatch={false} />
                <div className="elig-age-strip">
                  <div>
                    <span className="pf-mini-label">Age on cut-off</span>
                    <strong>
                      {age.years} years · {age.months} months · {age.days} days
                    </strong>
                  </div>
                  <div>
                    <span className="pf-mini-label">Degree / stream</span>
                    <strong>
                      {degreeShort(active.degree)} · {degreeStream(active.degree)}
                    </strong>
                  </div>
                  <div>
                    <span className="pf-mini-label">Category</span>
                    <strong>{categoryLabel(active.category)} · +{categoryRelaxation(active.category)} yrs</strong>
                  </div>
                  <div>
                    <span className="pf-mini-label">Home state</span>
                    <strong>{active.state || "All India"}</strong>
                  </div>
                </div>

                <div className="elig-save-row">
                  <div className="elig-save-note">
                    <Icon name="shield" size={14} />
                    <span>
                      {hasSaved
                        ? dirty
                          ? "You changed the slip - save to update the board."
                          : "Your saved slip is current. Everything is computed locally."
                        : "Nothing saved yet. Save once and the board remembers your slip."}
                    </span>
                  </div>
                  <div className="side-actions">
                    <button
                      type="button"
                      className={`btn-cta ${savedFlash ? "is-saved-flash" : ""}`}
                      onClick={save}
                    >
                      <Icon name={savedFlash ? "check" : "target"} size={15} />
                      {savedFlash ? "Slip saved" : dirty || !hasSaved ? "Save & match me" : "Re-save slip"}
                    </button>
                    <button
                      type="button"
                      className="btn-secondary"
                      onClick={() => setDraft(normalizeProfile(app.profile))}
                    >
                      Reset
                    </button>
                  </div>
                </div>
              </div>
            )}
          </section>

          <section className="elig-match-board" aria-labelledby="match-h">
            <div className="section-head">
              <div>
                <h2 id="match-h">Exam eligibility &amp; age margin</h2>
                <p className="hint">
                  Official qualification gate + category age relaxation. Match is not a guarantee -
                  physical standards, attempts and document rules still apply.
                </p>
              </div>
              <div className="elig-match-tools">
                <span className="counter-mono">
                  {shown.length} of {total} families
                </span>
                <button
                  type="button"
                  className={`tab sm ${onlyMatches ? "active" : ""}`}
                  onClick={() => setOnlyMatches((v) => !v)}
                >
                  {onlyMatches ? "All" : "Eligible only"}
                </button>
              </div>
            </div>

            {shown.length === 0 ? (
              <EmptyState
                action={
                  <button type="button" className="btn-secondary" onClick={() => setOnlyMatches(false)}>
                    Show all family checks
                  </button>
                }
              >
                Nothing on the live board matches this exact combination yet. Change your degree,
                category or age, or use the Career Compass to close one gap.
              </EmptyState>
            ) : (
              <ul className="elig-match-list">
                {shown.map(({ family, result, milestone }) => {
                  const spec = specForFamily(family.id, family.sector);
                  const relax = spec.eligibility?.noCategoryRelaxation ? 0 : categoryRelaxation(active.category);
                  const minAge = spec.eligibility?.minAge ?? 18;
                  const window =
                    spec.eligibility?.maxAgeGeneral == null
                      ? `${minAge}+ yrs (no max)`
                      : `${minAge}–${spec.eligibility.maxAgeGeneral + relax} yrs`;
                  return (
                    <li key={family.id} className={`elig-match ${result.eligible ? "ok" : "locked"}`}>
                      <Emblem src={emblemForFamily(family.id, family.sector)} size={48} />
                      <div className="elig-match-main">
                        <div className="elig-match-top">
                          <a href={`#/exam/${family.id}`}>{family.name}</a>
                          {result.eligible ? (
                            <span className="elig-status ok">
                              <Icon name="check" size={11} /> YOU CAN APPLY
                            </span>
                          ) : (
                            <span className="elig-status no">
                              <Icon name="lock" size={11} /> NOT ELIGIBLE
                            </span>
                          )}
                          {result.eligible && result.fit > 0 && (
                            <span className="elig-fit-inline">{result.fit}% syllabus fit</span>
                          )}
                        </div>
                        <div className="elig-match-meta">
                          <span>{family.org_abbr}</span>
                          <span>{family.sector.replace(/_/g, " ")}</span>
                          <span>Age {window}</span>
                          <span>Min: {requiredQualification(family)}</span>
                        </div>
                        <div className="elig-match-reason">
                          <span className={`reason-dot ${result.eligible ? "ok" : "no"}`} />
                          {result.reason}
                          {milestone ? ` · ${milestone.displayTitle} on ${fmtDate(milestone.date)}` : " · watch next cycle"}
                        </div>
                      </div>
                      <div className="elig-match-side">
                        {milestone ? (
                          <>
                            <span className="counter-mono">Apply / exam date</span>
                            <strong>{fmtDate(milestone.date)}</strong>
                            <div className="elig-match-actions">
                              {milestone.daysLeft > 1 && (
                                <button
                                  type="button"
                                  className="mini-link"
                                  onClick={() => app.openReminder(milestone)}
                                >
                                  <Icon name="bell" size={12} /> Remind
                                </button>
                              )}
                              <a className="mini-link" href={`#/exam/${family.id}`}>
                                Hub <Icon name="chevron" size={12} />
                              </a>
                              <button
                                type="button"
                                className="mini-link is-construction"
                                disabled
                                title="PYQs are under construction"
                              >
                                PYQs · Under construction
                              </button>
                            </div>
                          </>
                        ) : (
                          <>
                            <span className="counter-mono">No live date</span>
                            <strong>Watch cycle</strong>
                            <a className="mini-link" href={`#/exam/${family.id}`}>
                              Open hub <Icon name="chevron" size={12} />
                            </a>
                          </>
                        )}
                      </div>
                    </li>
                  );
                })}
              </ul>
            )}
            <p className="elig-footnote">
              <Icon name="stamp" size={13} /> “Eligible” means the published qualification + age gate
              pass. Always verify attempts, physical standards, relaxations and documents on the
              official notice.
            </p>
          </section>

          <section className="elig-how" aria-labelledby="how-h">
            <div className="section-head">
              <div>
                <h2 id="how-h">Why specify your degree?</h2>
                <p className="hint">“Graduate” hides the detail that changes an actual application.</p>
              </div>
              <Stamp tone="verified">Official rules only</Stamp>
            </div>
            <div className="elig-how-grid">
              <div>
                <span>01</span>
                <strong>B.A. vs B.Tech vs B.Com.</strong>
                <p>
                  Post-graduate, engineering, medical, law and teaching doors differ. We map your
                  exact degree, not a generic label.
                </p>
              </div>
              <div>
                <span>02</span>
                <strong>DOB, not a guessed age.</strong>
                <p>
                  Age is calculated against the cut-off date you choose, in IST calendar days, with
                  OBC +3 and SC/ST +5 applied locally.
                </p>
              </div>
              <div>
                <span>03</span>
                <strong>Final year is a real status.</strong>
                <p>
                  Many exams allow final-year candidates. Mark it and we show “Final-year eligible -
                  verify” instead of a false rejection.
                </p>
              </div>
            </div>
          </section>

          {app.profile && (
            <div className="elig-to-career">
              <div>
                <Icon name="compass" size={20} />
                <div>
                  <strong>Your degree is more than an eligibility checkbox.</strong>
                  <p>
                    See the open degrees, free skills and exams that fit{" "}
                    {degreeLabel(active.degree)} - with official links.
                  </p>
                </div>
              </div>
              <a className="btn-cta btn-sm" href="#/career">
                Open Career Compass <Icon name="arrow" size={13} />
              </a>
            </div>
          )}
        </>
      ) : (
        <OverlapRadar profile={active} onEdit={() => app.openDialog("slip")} />
      )}
    </div>
  );
}

function OverlapRadar({ profile, onEdit }: { profile: CandidateProfile; onEdit: () => void }) {
  const curated = useCuratedData();
  const [targetId, setTargetId] = useState(profile.targetExam || "upsc-cse");
  const [compareId, setCompareId] = useState("gate");
  const targetVector = vectorFor(targetId, curated.familyById.get(targetId)?.sector);
  const maxTarget = Math.max(...Object.values(targetVector), 1);
  const compareVector = vectorFor(compareId, curated.familyById.get(compareId)?.sector);
  const compareFit = syllabusFit(compareId, targetId);
  const unlocks = samePrepUnlocks(targetId);

  return (
    <section className="radar-shell" aria-labelledby="radar-h">
      <div className="radar-head">
        <div>
          <div className="roll-no">Prep radar · 12 domains</div>
          <h2 id="radar-h">What your next exam already covers.</h2>
          <p className="hint">
            We compare weighted domain vectors, not marketing copy. Use it to stack a second
            attempt without restarting from zero.
          </p>
        </div>
        <label className="radar-select">
          <span className="counter-mono">Your target exam</span>
          <select
            className="state-select"
            value={targetId}
            onChange={(e) => setTargetId(e.target.value)}
          >
            {curated.families.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name} ({f.org_abbr})
              </option>
            ))}
          </select>
        </label>
      </div>

      <div className="radar-grid">
        <div className="radar-domains">
          <div className="roll-no">Target syllabus weight</div>
          {Object.entries(targetVector)
            .sort((a, b) => b[1] - a[1])
            .map(([key, val]) => (
              <div key={key} className="domain-row">
                <div className="domain-row-head">
                  <span>{INTEL.domains[key] || key}</span>
                  <span className="counter-mono">{val}%</span>
                </div>
                <div className="domain-track">
                  <span style={{ width: `${(val / maxTarget) * 100}%` }} />
                </div>
              </div>
            ))}
          <div className="radar-note">
            <Icon name="spark" size={15} />
            <p>
              Domain weights are editorial planning estimates for{" "}
              <strong>{curated.familyById.get(targetId)?.name}</strong>, not an official marking scheme.
              Verify the syllabus PDF on the conducting body&apos;s site.
            </p>
          </div>
        </div>

        <div className="radar-unlocks">
          <div className="roll-no">Same prep unlocks</div>
          <ul className="unlock-list">
            {unlocks.map((u) => (
              <li key={u.family.id}>
                <a href={`#/exam/${u.family.id}`} className="unlock-row">
                  <Emblem src={emblemForFamily(u.family.id, u.family.sector)} size={42} />
                  <div className="unlock-main">
                    <strong>{u.family.name.split(" (")[0]}</strong>
                    <div className="counter-mono">
                      {u.family.org_abbr} · {u.family.sector.replace(/_/g, " ")}
                    </div>
                    <div className="fit-meter">
                      <span style={{ width: `${u.fit}%` }} />
                    </div>
                  </div>
                  <span className="unlock-pct">{u.fit}%</span>
                </a>
              </li>
            ))}
            {!unlocks.length && <li className="empty-state">Pick a target exam with a syllabus profile.</li>}
          </ul>
        </div>
      </div>

      <div className="compare-block">
        <div className="section-head">
          <div>
            <h3>Compare two syllabi</h3>
            <p className="hint">Domain-by-domain, what carries over and what doesn&apos;t.</p>
          </div>
          <div className="compare-selects">
            <select
              className="state-select"
              value={compareId}
              onChange={(e) => setCompareId(e.target.value)}
            >
              {curated.families.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                </option>
              ))}
            </select>
            <span className="counter-mono">vs {curated.familyById.get(targetId)?.org_abbr}</span>
          </div>
        </div>
        <div className="compare-headline">
          <strong>{compareFit}% overlap</strong>
          <span>
            between {curated.familyById.get(compareId)?.name} and {curated.familyById.get(targetId)?.name}
          </span>
          <div className="fit-meter big">
            <span style={{ width: `${compareFit}%` }} />
          </div>
        </div>
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Domain</th>
                <th>{curated.familyById.get(targetId)?.org_abbr} weight</th>
                <th>{curated.familyById.get(compareId)?.org_abbr} weight</th>
                <th>Carry-over</th>
              </tr>
            </thead>
            <tbody>
              {Object.keys(INTEL.domains).map((key) => {
                const a = targetVector[key] || 0;
                const b = compareVector[key] || 0;
                const shared = Math.min(a, b);
                return (
                  <tr key={key}>
                    <td>{INTEL.domains[key]}</td>
                    <td>{a}%</td>
                    <td>{b}%</td>
                    <td>
                      <div className="domain-track slim">
                        <span style={{ width: `${Math.min(100, shared * 4)}%` }} />
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>

      <div className="watch-band radar-cta">
        <div className="watch-band-copy">
          <h2>Your slip: {degreeShort(profile.degree)} · {profileLevelLabel(profile)}</h2>
          <p className="hint">
            {profile.finalYear ? "Final year · " : ""}
            {categoryChip(profile.category)} · {profile.state || "All India"}. Update it once and both
            the board and this radar follow.
          </p>
        </div>
        <div className="watch-form">
          <button type="button" className="btn-cta" onClick={onEdit}>
            <Icon name="target" size={15} /> Refine my slip
          </button>
          <a className="btn-secondary" href={`#/exam/${targetId}`}>
            Open {curated.familyById.get(targetId)?.org_abbr} hub
          </a>
        </div>
      </div>

      <div className="radar-career-link">
        <Icon name="compass" size={18} />
        <span>
          Not sure which second exam to stack? <a href="#/career">Ask Career Compass</a> for the
          lowest-cost next move.
        </span>
      </div>
    </section>
  );
}

function profileLevelLabel(profile: CandidateProfile): string {
  return degreesForLevel(profileLevel(profile)).find((d) => d.code === profile.degree)?.short || "degree";
}
