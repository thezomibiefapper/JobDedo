import { useEffect, useMemo, useRef, useState } from "react";
import { Icon } from "../components/Icon";
import { Emblem, Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  CAREER_VERIFIED_ON,
  EXAM_LADDER,
  PATHWAYS,
  examAgeWindow,
  scorePathways,
  type Budget,
  type CareerGoal,
  type CareerInput,
  type ScoredPathway,
} from "../lib/career";
import {
  DEGREES,
  QUAL_LEVELS,
  categoryChip,
  categoryRelaxation,
  defaultDegreeForLevel,
  degreeLabel,
  degreeLevel,
  degreeShort,
  degreeStream,
  ageOnDate,
  degreesForLevel,
  levelRank,
  type QualLevel,
} from "../lib/degrees";
import {
  FAMILY_BY_ID,
  MILESTONES,
  downloadText,
  emblemForFamily,
  fmtDate,
  profileAge,
} from "../lib/data";
import { askCareerAI, localCareerAnswer, type AIContext } from "../lib/ai";
import { normalizeProfile } from "../components/ProfileForm";

const GOALS: { code: CareerGoal; label: string; hint: string; icon: "shield" | "stamp" | "spark" | "wallet" }[] = [
  { code: "govt", label: "Government exam", hint: "SSC, UPSC, banking, railways", icon: "shield" },
  { code: "degree", label: "A real degree", hint: "Open / distance university", icon: "stamp" },
  { code: "skill", label: "Quick skill + income", hint: "Free courses & apprenticeships", icon: "spark" },
  { code: "private", label: "Private / campus job", hint: "Portfolio and skills first", icon: "wallet" },
];

const BUDGETS: { code: Budget; label: string }[] = [
  { code: "zero", label: "₹0 to start" },
  { code: "low", label: "Low-cost only" },
  { code: "any", label: "Any official route" },
];

export function CareerPage() {
  const app = useApp();
  const query = app.route.query;
  const normalized = normalizeProfile(app.profile);
  const hasProfile = Boolean(app.profile);

  const [level, setLevel] = useState<QualLevel>(degreeLevel(normalized.degree));
  const [degree, setDegree] = useState<string>(
    normalized.degree || defaultDegreeForLevel(degreeLevel(normalized.degree)),
  );
  const [age, setAge] = useState<number>(() => {
    if (hasProfile) return profileAge(app.profile) || 18;
    const dob = normalized.dob || "2002-07-15";
    const cutoff = normalized.ageCutoff || "2027-08-01";
    return ageOnDate(dob, cutoff).years || 18;
  });
  const [goal, setGoal] = useState<CareerGoal>(
    (query.get("goal") as CareerGoal) || "govt",
  );
  const [budget, setBudget] = useState<Budget>("low");
  const [mode, setMode] = useState<CareerInput["mode"]>("any");
  const [category, setCategory] = useState<string>(normalized.category || "general");
  const [state, setState] = useState(normalized.state || "");
  const [question, setQuestion] = useState(query.get("q") || "");
  const focusPathway = query.get("focus") || "";
  const [aiAnswer, setAiAnswer] = useState("");
  const [aiState, setAiState] = useState<"idle" | "loading" | "done" | "error" | "fallback">("idle");
  const [aiError, setAiError] = useState("");
  const aiRef = useRef<HTMLDivElement>(null);

  const focusedPathway = focusPathway
    ? PATHWAYS.find((p) => p.id === focusPathway) || null
    : null;

  useEffect(() => {
    if (!focusPathway) return;
    const timer = window.setTimeout(() => {
      const el = document.getElementById(`focus-pathway-${focusPathway}`);
      if (el) {
        el.scrollIntoView({ behavior: "smooth", block: "center" });
        el.classList.add("is-focused");
        window.setTimeout(() => el.classList.remove("is-focused"), 2600);
      }
    }, 300);
    return () => window.clearTimeout(timer);
  }, [focusPathway]);

  useEffect(() => {
    if (!app.profile) return;
    const p = normalizeProfile(app.profile);
    setLevel(degreeLevel(p.degree));
    setDegree(p.degree || defaultDegreeForLevel(degreeLevel(p.degree)));
    setAge(profileAge(app.profile) || ageOnDate(p.dob || "2002-07-15", p.ageCutoff || "2027-08-01").years || 18);
    setCategory(p.category);
    setState(p.state || "");
  }, [app.profile]);

  const input: CareerInput = {
    level,
    stream: degreeStream(degree),
    age,
    category,
    state,
    goal,
    budget,
    mode,
  };

  const scored = useMemo(() => scorePathways(input), [input]);
  const degreeRoutes = scored.filter((s) =>
    ["degree", "open-school"].includes(s.pathway.category),
  );
  const skillRoutes = scored.filter((s) =>
    ["skill", "apprenticeship"].includes(s.pathway.category),
  );

  const examMatches = useMemo(() => {
    const relax = categoryRelaxation(category);
    return EXAM_LADDER.filter((e) => {
      if (!e.levels.includes(level)) return false;
      if (!e.streams.includes("any") && !e.streams.includes(degreeStream(degree))) return false;
      const [, max] = examAgeWindow(e, relax);
      return age >= e.ageMin && age <= max;
    })
      .map((e) => {
        const family = FAMILY_BY_ID.get(e.familyId);
        const [min, max] = examAgeWindow(e, relax);
        const milestone = MILESTONES.filter((m) => m.family === e.familyId)
          .filter((m) => m.date >= "2026-12-14")
          .sort((a, b) => a.date.localeCompare(b.date))[0];
        const entryRank = Math.min(...e.levels.map((l) => levelRank(l)));
        return {
          ...e,
          family,
          milestone,
          window: `${min}–${max} yrs`,
          levelGap: levelRank(level) - entryRank,
          levelLabel: e.levels.map((l) => l.replace(/_/g, " ")).join(" / "),
        };
      })
      .sort((a, b) => {
        if (a.levelGap !== b.levelGap) return a.levelGap - b.levelGap;
        const aMargin = a.ageMax - age;
        const bMargin = b.ageMax - age;
        if (Math.abs(aMargin - bMargin) > 3) return bMargin - aMargin;
        return Number(Boolean(b.milestone)) - Number(Boolean(a.milestone));
      });
  }, [level, degree, age, category]);

  const top = scored[0];
  const nextMove = degreeRoutes[0] || skillRoutes[0] || top;
  const profileFit = goal === "govt" && examMatches[0]
    ? Math.max(58, Math.min(96, 66 + Math.min(3, examMatches.length) * 8))
    : nextMove?.fit || 60;
  const allVisible = [...scored].slice(0, 8);

  const planText = useMemo(() => {
    const lines = [
      "JOBDEDO · CAREER COMPASS",
      `Built ${new Date().toLocaleDateString("en-IN")} · verified pathway data ${CAREER_VERIFIED_ON}`,
      "",
      `STARTING POINT: ${degreeLabel(degree)} · ${age} years · ${categoryChip(category)} · ${state || "All India"}`,
      `GOAL: ${GOALS.find((g) => g.code === goal)?.label || goal} · BUDGET: ${BUDGETS.find((b) => b.code === budget)?.label}`,
      "",
      "EXAMS THAT CURRENTLY FIT YOUR PROFILE",
      ...(examMatches.length
        ? examMatches.slice(0, 5).map(
            (e) => `- ${e.title} (${e.org}) · age window ${e.window}\n  ${e.why}\n  ${e.officialUrl}`,
          )
        : ["- No tracked exam fits yet. Use a qualification step below first."]),
      "",
      "NEXT QUALIFICATION / DEGREE ROUTES",
      ...(degreeRoutes.length
        ? degreeRoutes.slice(0, 5).map(
            (d) => `- ${d.pathway.title} · ${d.pathway.provider}\n  ${d.pathway.eligibilityNote}\n  ${d.pathway.officialUrl}`,
          )
        : ["- No matching route in the verified list. Adjust your budget or level."]),
      "",
      "FREE SKILL STACK",
      ...(skillRoutes.length
        ? skillRoutes.slice(0, 4).map(
            (d) => `- ${d.pathway.title} · ${d.pathway.provider}\n  ${d.pathway.officialUrl}`,
          )
        : ["- Add a free skill from NPTEL / SWAYAM / Skill India."]),
      "",
      "MONEY REALITY",
      "You can start for ₹0: NIOS study resources, NPTEL and SWAYAM courses are free to learn. Open-university admission fees are low but not zero. Never pay an agent; verify every fee on the official portal.",
      "",
      "VERIFY BEFORE YOU PAY",
      "Official dates, fees and eligibility change by cycle. Always confirm on the conducting body's own site. JobDedo does not guarantee admission, selection or funding.",
    ];
    return lines.join("\n");
  }, [degree, age, category, state, goal, budget, examMatches, degreeRoutes, skillRoutes]);

  const aiContext: AIContext = {
    profile: {
      name: normalized.name,
      degreeLabel: degreeLabel(degree),
      stream: degreeStream(degree),
      age,
      category: categoryChip(category),
      state: state || "All India",
      level,
      goal,
      budget,
    },
    verifiedPathways: allVisible.map((s) => ({
      title: s.pathway.title,
      provider: s.pathway.provider,
      officialUrl: s.pathway.officialUrl,
      eligibilityNote: s.pathway.eligibilityNote,
      cost: s.pathway.cost,
    })),
    eligibleExams: examMatches.slice(0, 8).map((e) => ({
      title: e.title,
      org: e.org,
      officialUrl: e.officialUrl,
      why: e.why,
    })),
  };

  const ask = async (q?: string) => {
    const prompt = (q ?? question).trim();
    if (!prompt) {
      aiRef.current?.scrollIntoView({ behavior: "smooth", block: "center" });
      return;
    }
    setQuestion(prompt);
    setAiState("loading");
    setAiError("");
    setAiAnswer("");
    try {
      const answer = await askCareerAI(prompt, aiContext);
      setAiAnswer(answer);
      setAiState("done");
    } catch {
      setAiAnswer(localCareerAnswer(prompt, aiContext));
      setAiError(
        "The optional AI is unavailable right now. Here is the same advice built from our official list.",
      );
      setAiState("fallback");
    }
  };

  const setLevelAndDegree = (next: QualLevel) => {
    setLevel(next);
    setDegree(defaultDegreeForLevel(next));
  };

  const categoryOptions = ["general", "ews", "obc", "sc", "st"];

  return (
    <div className="career-page">
      <section className="career-hero">
        <div className="career-hero-copy">
          <div className="hero-kicker">
            <span className="live-dot" /> Career Compass · free · no sign-up wall
          </div>
          <h1>
            You did the degree.
            <br />
            Now <span className="hero-serif">play</span> the next move.
          </h1>
          <p className="lede">
            Tell us exactly what you&apos;ve finished - B.Com., B.Tech, 12th Arts, a diploma.
            We&apos;ll show the exams that fit, the low-cost degrees that don&apos;t need you to
            quit, and the free skills that start today.
          </p>
          <div className="career-hero-actions">
            <a className="btn-cta" href="#/career#compass-plan">
              <Icon name="compass" size={16} /> Build my next move
            </a>
            <button
              type="button"
              className="btn-secondary"
              onClick={() => app.openDialog("slip")}
            >
              <Icon name="target" size={15} /> Refine my full slip
            </button>
          </div>
          <div className="career-proof">
            <span>
              <Icon name="shield" size={13} /> Official domains only
            </span>
            <span>
              <Icon name="wallet" size={13} /> ₹0 to start
            </span>
            <span>
              <Icon name="sparkles" size={13} /> Optional free AI
            </span>
          </div>
        </div>

        <div className="compass-card" aria-hidden="true">
          <div className="compass-dial">
            <div className="compass-ring ring-a" />
            <div className="compass-ring ring-b" />
            <div className="compass-needle" />
            <span className="compass-tick n">NEXT</span>
            <span className="compass-tick e">EXAMS</span>
            <span className="compass-tick s">DEGREES</span>
            <span className="compass-tick w">SKILLS</span>
            <div className="compass-core">
              <span>{profileFit}%</span>
              <small>fit</small>
            </div>
          </div>
          <div className="compass-caption">
            <div className="roll-no">Compass reading</div>
            <strong>{nextMove?.pathway.providerShort || "IGNOU"} + {examMatches[0]?.org || "SSC"}</strong>
            <span>Best starting combination for your slip</span>
          </div>
          <div className="compass-note">
            <Icon name="sparkles" size={13} />
            {degreeShort(degree)} · {age} yrs · {categoryChip(category)}
          </div>
          <p className="compass-method">Plan fit is an editorial score, not an official ranking.</p>
        </div>
      </section>

      {focusedPathway && (
        <section className="career-search-result" aria-label="Career option from search">
          <div className="section-head">
            <div>
              <div className="roll-no">From your search</div>
              <h2>{focusedPathway.title}</h2>
            </div>
            <a className="text-btn" href="#/career">
              Clear search <Icon name="close" size={13} />
            </a>
          </div>
          <div id={`focus-pathway-${focusedPathway.id}`} className="pathway-card career-search-card is-focused">
            <div className="pathway-card-head">
              <span className={`provider-mark ${focusedPathway.category}`}>
                {focusedPathway.providerShort.slice(0, 3).toUpperCase()}
              </span>
              <div>
                <strong>{focusedPathway.title}</strong>
                <span>{focusedPathway.provider}</span>
              </div>
              <Stamp tone="verified">Official source</Stamp>
            </div>
            <p>{focusedPathway.why}</p>
            <div className="pathway-meta">
              <span>{focusedPathway.modes.join(" / ")}</span>
              <span>{focusedPathway.duration}</span>
              <span className={focusedPathway.costClass === "free" ? "free" : ""}>
                {focusedPathway.costClass === "free" ? "Free to learn" : "Official fee"}
              </span>
            </div>
            <div className="career-search-eligibility">
              <strong>Eligibility</strong>
              <span>{focusedPathway.eligibilityNote}</span>
            </div>
            <div className="career-search-steps">
              <strong>How to start</strong>
              <ol>
                {focusedPathway.steps.map((step) => (
                  <li key={step}>{step}</li>
                ))}
              </ol>
            </div>
            <div className="pathway-actions">
              <a className="btn-cta btn-sm" href={focusedPathway.officialUrl} target="_blank" rel="noopener noreferrer">
                Open official page <Icon name="external" size={13} />
              </a>
              {focusedPathway.admissionsUrl && (
                <a className="btn-secondary btn-sm" href={focusedPathway.admissionsUrl} target="_blank" rel="noopener noreferrer">
                  Admissions <Icon name="arrow" size={12} />
                </a>
              )}
              <span className="pathway-verified">
                Verified {focusedPathway.verifiedOn} · {focusedPathway.sourceLabel}
              </span>
            </div>
          </div>
        </section>
      )}

      <section className="career-setup" id="compass-plan" aria-labelledby="setup-h">
        <div className="career-guide-bar" aria-label="How Career Compass works">
          <div className="career-guide-step">
            <span>1</span>
            <strong>Pick your education</strong>
          </div>
          <div className="career-guide-step">
            <span>2</span>
            <strong>Choose your goal</strong>
          </div>
          <div className="career-guide-step">
            <span>3</span>
            <strong>Get your roadmap &amp; free AI plan</strong>
          </div>
        </div>
        <div className="career-setup-head">
          <div>
            <div className="roll-no">Step 1 · Your current profile</div>
            <h2 id="setup-h">Where are you right now?</h2>
          </div>
          <button type="button" className="text-btn" onClick={() => app.openDialog("slip")}>
            {hasProfile ? "Edit saved slip" : "Save this as my slip"} <Icon name="arrow" size={13} />
          </button>
        </div>

        <div className="career-controls">
          <div className="career-control-block">
            <span className="control-label">Completed</span>
            <div className="pf-chips">
              {QUAL_LEVELS.map((l) => (
                <button
                  key={l.code}
                  type="button"
                  className={`pf-chip ${level === l.code ? "on" : ""}`}
                  onClick={() => setLevelAndDegree(l.code)}
                >
                  {l.label}
                </button>
              ))}
            </div>
          </div>

          <label className="career-control-block">
            <span className="control-label">Exact degree / qualification</span>
            <select
              className="state-select"
              value={degree}
              onChange={(e) => {
                setDegree(e.target.value);
                const d = DEGREES.find((x) => x.code === e.target.value);
                if (d) setLevel(d.level);
              }}
            >
              {degreesForLevel(level).map((d) => (
                <option key={d.code} value={d.code}>
                  {d.label}
                </option>
              ))}
            </select>
          </label>

          <label className="career-control-block">
            <span className="control-label">Age on 1 Aug 2027</span>
            <input
              type="number"
              min={14}
              max={65}
              value={age}
              onChange={(e) => setAge(Number(e.target.value) || 18)}
              className="career-number"
            />
          </label>

          <div className="career-control-block career-control-category">
            <span className="control-label">Category</span>
            <div className="pf-chips">
              {categoryOptions.map((c) => (
                <button
                  key={c}
                  type="button"
                  className={`pf-chip ${category === c ? "on" : ""}`}
                  onClick={() => setCategory(c)}
                >
                  {categoryChip(c)}
                </button>
              ))}
            </div>
          </div>

          <div className="career-control-block career-control-wide career-goal-block">
            <span className="control-label">What do you want next?</span>
            <div className="career-goal-grid">
              {GOALS.map((g) => (
                <button
                  key={g.code}
                  type="button"
                  className={`career-goal ${goal === g.code ? "on" : ""}`}
                  onClick={() => setGoal(g.code)}
                >
                  <Icon name={g.icon} size={17} />
                  <span>
                    <strong>{g.label}</strong>
                    <small>{g.hint}</small>
                  </span>
                </button>
              ))}
            </div>
          </div>

          <div className="career-control-block career-control-wide">
            <span className="control-label">Money &amp; mode</span>
            <div className="career-inline">
              <div className="pf-chips">
                {BUDGETS.map((b) => (
                  <button
                    key={b.code}
                    type="button"
                    className={`pf-chip ${budget === b.code ? "on" : ""}`}
                    onClick={() => setBudget(b.code)}
                  >
                    {b.label}
                  </button>
                ))}
              </div>
              <select
                className="state-select"
                value={mode}
                onChange={(e) => setMode(e.target.value as CareerInput["mode"])}
              >
                <option value="any">Any study mode</option>
                <option value="distance">Distance / open</option>
                <option value="online">Online / free</option>
                <option value="regular">Regular class</option>
              </select>
            </div>
          </div>
        </div>
      </section>

      <section className="career-best" aria-labelledby="best-h">
        <div className="career-best-main">
          <div className="roll-no">Step 02 · your best next move</div>
          <h2 id="best-h">
            {goal === "govt"
              ? examMatches[0]
                ? `Sit ${examMatches[0].title} - your profile fits the window.`
                : `Close one gap, then an exam opens.`
              : nextMove
                ? nextMove.pathway.title
                : "Start with a free skill while you decide."}
          </h2>
          <p>
            {goal === "govt" && examMatches[0]
              ? `${examMatches[0].why} Your age fits the ${examMatches[0].window} window (${categoryChip(category)}). Always confirm dates on the official portal.`
              : nextMove
                ? nextMove.pathway.why
                : "Your current combination has no direct verified route - pick a free skill or an open-schooling step to unlock more."}
          </p>
          <div className="career-best-tags">
            {goal === "govt" && examMatches[0] ? (
              <>
                <Stamp tone="verified">{examMatches[0].org} official</Stamp>
                <span className="source-chip">Age window {examMatches[0].window}</span>
                <span className="source-chip">No agent needed</span>
                {examMatches[0].milestone && (
                  <span className="source-chip">Next: {fmtDate(examMatches[0].milestone.date)}</span>
                )}
              </>
            ) : nextMove ? (
              <>
                <Stamp tone="verified">{nextMove.pathway.providerShort}</Stamp>
                <span className="source-chip">{nextMove.pathway.modes.join(" / ")}</span>
                <span className="source-chip">{nextMove.pathway.duration}</span>
                <span className="source-chip">Verify fee</span>
              </>
            ) : null}
          </div>
          <div className="career-best-actions">
            {goal === "govt" && examMatches[0] ? (
              <a
                className="btn-cta"
                href={
                  examMatches[0].family
                    ? `#/exam/${examMatches[0].familyId}`
                    : examMatches[0].officialUrl
                }
                target={examMatches[0].family ? undefined : "_blank"}
                rel="noopener noreferrer"
              >
                Open {examMatches[0].org} route <Icon name="arrow" size={14} />
              </a>
            ) : nextMove ? (
              <a
                className="btn-cta"
                href={nextMove.pathway.officialUrl}
                target="_blank"
                rel="noopener noreferrer"
              >
                Open official page <Icon name="external" size={14} />
              </a>
            ) : null}
            <a className="btn-secondary" href="#/career#ai-counselor">
              <Icon name="sparkles" size={15} /> Ask the free AI
            </a>
          </div>
        </div>
        <div className="career-best-side">
          <div className="fit-dial">
            <span>{profileFit}<small>%</small></span>
            <p>profile fit</p>
          </div>
          <div className="career-best-facts">
            <div>
              <span>Eligible exams</span>
              <strong>{examMatches.length}</strong>
            </div>
            <div>
              <span>Degree routes</span>
              <strong>{degreeRoutes.length}</strong>
            </div>
            <div>
              <span>Free skills</span>
              <strong>{skillRoutes.length}</strong>
            </div>
          </div>
        </div>
      </section>

      <section className="career-plan" aria-labelledby="plan-h">
        <div className="section-head">
          <div>
            <div className="roll-no">Step 03 · a plan you can actually start</div>
            <h2 id="plan-h">Your 90-day → 3-year route</h2>
            <p className="hint">
              Built from your level, stream, age and budget. No hidden agents, no paid coaching
              referrals.
            </p>
          </div>
          <button
            type="button"
            className="btn-secondary btn-sm"
            onClick={() => {
              downloadText("jobdedo-career-plan.txt", planText, "text/plain");
              app.showToast("Career plan downloaded - official links included");
            }}
          >
            <Icon name="download" size={14} /> Download plan
          </button>
        </div>

        <div className="plan-rail">
          <article className="plan-step">
            <span className="plan-step-num">01</span>
            <div className="roll-no">Now · 0–3 months</div>
            <h3>{examMatches[0]?.title || "Close your eligibility gap"}</h3>
            <p>
              {examMatches[0]?.why ||
                "Use a free skill or an open-schooling step first. Every later door needs this one."}
            </p>
            <div className="plan-step-list">
              {examMatches.slice(0, 2).map((e) => (
                <a
                  key={e.familyId}
                  href={e.family ? `#/exam/${e.familyId}` : e.officialUrl}
                  target={e.family ? undefined : "_blank"}
                  rel="noopener noreferrer"
                >
                  {e.title} <span>{e.org}</span>
                </a>
              ))}
              {skillRoutes[0] && (
                <a href={skillRoutes[0].pathway.officialUrl} target="_blank" rel="noopener noreferrer">
                  {skillRoutes[0].pathway.title.split(" - ")[0]} <span>free</span>
                </a>
              )}
              {!examMatches.length && !skillRoutes.length && <span className="plan-empty">Adjust budget or level.</span>}
            </div>
            <a className="plan-cta" href="#/career#ai-counselor">
              Make this week&apos;s checklist <Icon name="arrow" size={13} />
            </a>
          </article>

          <article className="plan-step">
            <span className="plan-step-num">02</span>
            <div className="roll-no">3–12 months</div>
            <h3>{degreeRoutes[0]?.pathway.title.split(" - ")[0] || "Build one verifiable skill"}</h3>
            <p>
              {degreeRoutes[0]?.pathway.eligibilityNote ||
                "A short, free skill with an official certificate makes your next application stronger."}
            </p>
            <div className="plan-step-list">
              {degreeRoutes.slice(0, 2).map((d) => (
                <a key={d.pathway.id} href={d.pathway.officialUrl} target="_blank" rel="noopener noreferrer">
                  {d.pathway.providerShort} · {d.pathway.cost.split(";")[0]}{" "}
                  <span>{d.pathway.modes.join(" / ")}</span>
                </a>
              ))}
              {skillRoutes.slice(0, 2).map((d) => (
                <a key={d.pathway.id} href={d.pathway.officialUrl} target="_blank" rel="noopener noreferrer">
                  {d.pathway.providerShort} {d.pathway.costClass === "free" ? "free" : ""}{" "}
                  <span>official</span>
                </a>
              ))}
            </div>
            <a className="plan-cta" href="#degrees">
              Compare open degrees <Icon name="arrow" size={13} />
            </a>
          </article>

          <article className="plan-step">
            <span className="plan-step-num">03</span>
            <div className="roll-no">1–3 years</div>
            <h3>Stack the second door</h3>
            <p>
              Once the qualification lands, the same prep can unlock a second exam. Use the syllabus
              overlap radar instead of starting from zero.
            </p>
            <div className="plan-step-list">
              <a href="#/eligibility?tab=overlap">
                Syllabus overlap radar <span>free</span>
              </a>
              <a href="#/calendar">
                Full deadline calendar <span>IST</span>
              </a>
              <a href="#/saved">
                Your saved desk <span>syncable</span>
              </a>
            </div>
            <a className="plan-cta" href="#/eligibility?tab=overlap">
              Open the radar <Icon name="arrow" size={13} />
            </a>
          </article>
        </div>

        <div className="money-reality">
          <Icon name="wallet" size={18} />
          <div>
            <strong>Money reality, no optimism tax.</strong>
            <p>
              NIOS study material, NPTEL and SWAYAM are free to learn. Open-university admission
              fees are low but not zero - the official fee table is the only truth. Government
              exams may charge a small application fee; many categories get a waiver. Never pay an
              agent for a government scheme, admission or exam form.
            </p>
          </div>
        </div>
      </section>

      <section className="career-paths" id="degrees" aria-labelledby="degrees-h">
        <div className="section-head">
          <div>
            <div className="roll-no">Degree routes · open &amp; distance providers</div>
            <h2 id="degrees-h">A degree without quitting your life.</h2>
            <p className="hint">
              These are the official open/distance routes for your level. Fees and eligibility
              change by cycle - the last verification date is printed on every card. Confirm your
              specific programme is UGC-DEB recognised before paying.
            </p>
          </div>
          <span className="counter-mono">{degreeRoutes.length} matches</span>
        </div>
        <div className="degree-grid">
          {degreeRoutes.map((item) => (
            <PathwayCard key={item.pathway.id} item={item} />
          ))}
          {!degreeRoutes.length && (
            <div className="career-empty">
              <Icon name="compass" size={22} />
              <p>
                No open-degree match at this level/budget. Try “Any official route” or start with
                NIOS Senior Secondary.
              </p>
              <button type="button" className="btn-secondary btn-sm" onClick={() => setBudget("any")}>
                Show all official routes
              </button>
            </div>
          )}
        </div>
        <p className="career-footnote">
          <Icon name="shield" size={13} /> JobDedo is not an admission agent. Links go to NIOS,
          IGNOU, DUSOL or the state open university&apos;s own domain. Never pay a middleman.
        </p>
      </section>

      <section className="career-paths" id="skills" aria-labelledby="skills-h">
        <div className="section-head">
          <div>
            <div className="roll-no">Free stack · start while you decide</div>
            <h2 id="skills-h">Skills that cost nothing to learn.</h2>
            <p className="hint">
              Free courses, government apprenticeships and certificates. Fees only appear if you
              choose an optional proctored exam.
            </p>
          </div>
          <span className="counter-mono">{skillRoutes.length} free matches</span>
        </div>
        <div className="skill-grid">
          {skillRoutes.map((item) => (
            <PathwayCard key={item.pathway.id} item={item} compact />
          ))}
        </div>
      </section>

      <section className="exam-ladder" aria-labelledby="ladder-h">
        <div className="section-head">
          <div>
            <div className="roll-no">Exam ladder · matched to your profile</div>
            <h2 id="ladder-h">The exams your slip currently opens.</h2>
            <p className="hint">
              Windows shown are the commonly published age range for each exam plus the{" "}
              {categoryChip(category)} relaxation. They are a planning guide, not a guarantee -
              the current official notice controls age, attempts and qualifications.
            </p>
          </div>
          <span className="counter-mono">{examMatches.length} fit</span>
        </div>
        {examMatches.length ? (
          <div className="exam-match-grid">
            {examMatches.map((e) => (
              <article className="exam-match-card" key={e.familyId}>
                <div className="exam-match-head">
                  <Emblem src={emblemForFamily(e.familyId)} size={42} />
                  <div>
                    <h3>{e.title}</h3>
                    <div className="counter-mono">
                      {e.org} · age {e.window}
                    </div>
                  </div>
                  <Stamp tone="verified">Open</Stamp>
                </div>
                <p>{e.why}</p>
                <div className="exam-match-foot">
                  <span className="counter-mono">
                    {e.milestone ? `Next ${fmtDate(e.milestone.date)}` : "Watch next cycle"}
                  </span>
                  <div>
                    {e.family && (
                      <a className="mini-link" href={`#/exam/${e.familyId}`}>
                        Hub <Icon name="chevron" size={12} />
                      </a>
                    )}
                    <a className="mini-link" href={e.officialUrl} target="_blank" rel="noopener noreferrer">
                      Official <Icon name="external" size={12} />
                    </a>
                  </div>
                </div>
              </article>
            ))}
          </div>
        ) : (
          <div className="career-empty">
            <Icon name="shield" size={22} />
            <p>
              No tracked exam fits this exact level, stream and age. The fastest unlock is an
              open-schooling or degree step below.
            </p>
          </div>
        )}
      </section>

      <section className="ai-counselor" id="ai-counselor" ref={aiRef} aria-labelledby="ai-h">
        <div className="ai-head">
          <div className="ai-mark">
            <Icon name="sparkles" size={24} />
          </div>
          <div>
            <div className="roll-no">Optional · free for you</div>
            <h2 id="ai-h">Ask the Career Compass AI.</h2>
            <p>
              It reads only the verified options above - no paid token bill for JobDedo, and no
              invented dates or fees. Puter&apos;s free user-pays model may ask you to sign in on
              your first question.
            </p>
          </div>
          <span className="ai-free-badge">₹0 AI</span>
        </div>

        <div className="ai-chips">
          {[
            "What can I do with B.Com and no money?",
            "Best govt exam after 12th Arts?",
            "Is IGNOU valid for UPSC and SSC?",
            "I have 2 years; build a backup plan.",
          ].map((q) => (
            <button key={q} type="button" onClick={() => ask(q)} disabled={aiState === "loading"}>
              {q}
            </button>
          ))}
        </div>

        <form
          className="ai-form"
          onSubmit={(e) => {
            e.preventDefault();
            ask();
          }}
        >
          <Icon name="sparkles" size={18} />
          <input
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            placeholder="Ask like you would ask a smart senior - “I'm 24, B.Com, no money. What now?”"
            aria-label="Ask the free AI career counselor"
            disabled={aiState === "loading"}
          />
          <button type="submit" className="btn-cta" disabled={aiState === "loading" || !question.trim()}>
            {aiState === "loading" ? (
              <>
                <span className="tiny-spinner" /> Thinking
              </>
            ) : (
              <>
                Ask free AI <Icon name="arrow" size={14} />
              </>
            )}
          </button>
        </form>

        <div className="ai-answer">
          <div className="ai-answer-head">
            <span className="roll-no">Your compass notes</span>
            {aiState === "done" ? (
              <Stamp tone="verified">AI draft · verify</Stamp>
            ) : aiState === "fallback" ? (
              <Stamp tone="reported">Offline plan · verified data</Stamp>
            ) : (
              <Stamp tone="reported">Verified plan first</Stamp>
            )}
          </div>
          {aiState === "loading" && (
            <div className="ai-loading">
              <span /><span /><span />
              <p>Reading your level, stream, age and the official option list…</p>
            </div>
          )}
          {(aiState === "error" || aiState === "fallback") && (
            <div className="ai-error">
              <Icon name="shield" size={16} />
              <p>{aiError}</p>
            </div>
          )}
          {(aiState === "done" || aiState === "fallback") && aiAnswer && (
            <div className="ai-response">{aiAnswer}</div>
          )}
          {aiState === "idle" && (
            <div className="ai-draft">
              <p className="ai-draft-lead">
                <strong>Your no-AI plan is ready.</strong> Ask a question above for a warmer, more
                personal version. The facts stay anchored to the same official list.
              </p>
              <pre>{planText.split("\n").slice(0, 14).join("\n")}</pre>
              <button
                type="button"
                className="btn-secondary btn-sm"
                onClick={() => {
                  downloadText("jobdedo-career-plan.txt", planText, "text/plain");
                  app.showToast("Plan downloaded");
                }}
              >
                <Icon name="download" size={14} /> Download this plan
              </button>
            </div>
          )}
          <p className="ai-disclaimer">
            <Icon name="shield" size={12} /> AI can make mistakes even with guardrails. For anything
            involving money, eligibility or a deadline, the official portal wins. JobDedo has no
            paid server; AI is optional and user-pays through Puter.
          </p>
        </div>
      </section>

      <section className="career-verify" aria-labelledby="verify-h">
        <div className="section-head">
          <div>
            <h2 id="verify-h">What is verified, and what is not.</h2>
            <p className="hint">Last pathway check: {CAREER_VERIFIED_ON}.</p>
          </div>
          <Stamp tone="verified">Official sources</Stamp>
        </div>
        <div className="verify-grid">
          <div>
            <Icon name="check" size={15} />
            <strong>Real institutions, real domains</strong>
            <p>
              Every degree/skill card links to the provider&apos;s own site: nios.ac.in, ignou.ac.in,
              sol.du.ac.in, wbnsou.ac.in, baou.edu.in, braou.ac.in, tnou.ac.in, nptel.ac.in,
              swayam.gov.in, apprenticeshipindia.gov.in.
            </p>
          </div>
          <div>
            <Icon name="check" size={15} />
            <strong>Stable facts only</strong>
            <p>
              We state stable rules (e.g. IGNOU&apos;s January/July cycles; B.Ed. is January-only
              per IGNOU regional guidance) and avoid inventing cycle dates. Fees are quoted only
              where the official page states them.
            </p>
          </div>
          <div>
            <Icon name="refresh" size={15} />
            <strong>What can change</strong>
            <p>
              Fees, seat counts, eligibility, admission windows and exam dates change. Always
              re-check the official notification before paying. We do not guarantee admission,
              selection, funding or a job.
            </p>
          </div>
          <div>
            <Icon name="shield" size={15} />
            <strong>No paid referral</strong>
            <p>
              No coaching commissions, no lead-selling, no agent links. JobDedo is a planning tool,
              not an admission consultancy.
            </p>
          </div>
        </div>
        <div className="source-row-list">
          {["IGNOU", "DUSOL", "NIOS", "NSOU", "BAOU", "BRAOU", "TNOU"].map((name) => {
            const route = PATHWAYS.find((p) => p.providerShort === name);
            if (!route) return null;
            return (
              <a key={name} href={route.officialUrl} target="_blank" rel="noopener noreferrer">
                {name} official <Icon name="external" size={11} />
              </a>
            );
          })}
        </div>
      </section>

      <div className="career-bottom-cta">
        <div>
          <div className="roll-no">You don&apos;t need a ₹50,000 counsellor.</div>
          <h2>You need a clear next move and an official link.</h2>
          <p>Save the plan, put the dates on your calendar, and come back when the cycle drops.</p>
        </div>
        <div className="side-actions">
          <button
            type="button"
            className="btn-cta"
            onClick={() => {
              downloadText("jobdedo-career-plan.txt", planText, "text/plain");
              app.showToast("Plan saved to your downloads");
            }}
          >
            <Icon name="download" size={15} /> Download my plan
          </button>
          <a className="btn-secondary" href="#/calendar">
            Open calendar <Icon name="calendar" size={14} />
          </a>
          <button type="button" className="btn-secondary" onClick={() => app.openDialog("account")}>
            <Icon name="bookmark" size={14} /> Sync this desk
          </button>
        </div>
      </div>
    </div>
  );
}

function PathwayCard({ item, compact = false }: { item: ScoredPathway; compact?: boolean }) {
  const p = item.pathway;
  return (
    <article id={`pathway-${p.id}`} className={`pathway-card ${compact ? "compact" : ""}`}>
      <div className="pathway-card-head">
        <span className={`provider-mark ${p.category}`}>{p.providerShort.slice(0, 3).toUpperCase()}</span>
        <div className="pathway-title-wrap">
          <strong>{p.title}</strong>
          <span>{p.provider}</span>
        </div>
        <span className="pathway-fit">{item.fit}% match</span>
      </div>

      <p className="pathway-summary">{p.why}</p>

      <div className="pathway-meta">
        <span>{p.modes.join(" / ")}</span>
        <span>{p.duration}</span>
        <span className={p.costClass === "free" ? "free" : ""}>
          {p.costClass === "free" ? "Free to learn" : "Low cost"}
        </span>
      </div>

      <dl className="pathway-specs">
        <div>
          <dt>Fee</dt>
          <dd>{p.cost}</dd>
        </div>
        <div>
          <dt>Eligibility</dt>
          <dd>{p.eligibilityNote}</dd>
        </div>
      </dl>

      <div className="pathway-actions">
        <a className="btn-cta btn-sm" href={p.officialUrl} target="_blank" rel="noopener noreferrer">
          Official page <Icon name="external" size={13} />
        </a>
        {p.admissionsUrl && p.admissionsUrl !== p.officialUrl && (
          <a className="mini-link" href={p.admissionsUrl} target="_blank" rel="noopener noreferrer">
            Admissions <Icon name="arrow" size={12} />
          </a>
        )}
        <span className="pathway-verified">Checked {p.verifiedOn}</span>
      </div>
    </article>
  );
}
