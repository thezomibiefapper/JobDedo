import { useMemo } from "react";
import { Icon } from "./Icon";
import { StatePicker } from "./Bits";
import {
  checkEligibility,
  cutoffPresets,
  defaultCutoffIso,
  useCuratedData,
  type CandidateProfile,
} from "../lib/data";
import {
  DEGREES,
  QUAL_LEVELS,
  ageOnDate,
  categoryChip,
  defaultDegreeForLevel,
  degreeLabel,
  degreeShort,
  degreeStream,
  degreesForLevel,
  type QualLevel,
} from "../lib/degrees";

export const PROFILE_CUTOFF_DEFAULT = defaultCutoffIso();
export const PROFILE_DOB_DEFAULT = "2002-07-15";

export function emptyProfile(): CandidateProfile {
  const cutoff = defaultCutoffIso();
  return {
    name: "",
    qualification: "graduate",
    degree: "ba",
    stream: "arts",
    dob: PROFILE_DOB_DEFAULT,
    ageCutoff: cutoff,
    finalYear: false,
    age: ageOnDate(PROFILE_DOB_DEFAULT, cutoff).years,
    category: "general",
    state: "",
    targetExam: "upsc-cse",
  };
}

export function normalizeProfile(p: CandidateProfile | null): CandidateProfile {
  if (!p) return emptyProfile();
  const level = (p.qualification as QualLevel) || "graduate";
  const degree = p.degree || defaultDegreeForLevel(level);
  const dob = p.dob || PROFILE_DOB_DEFAULT;
  const ageCutoff = p.ageCutoff || defaultCutoffIso();
  return {
    ...p,
    degree,
    qualification: p.qualification || level,
    stream: p.stream || degreeStream(degree),
    dob,
    ageCutoff,
    age: ageOnDate(dob, ageCutoff).years || p.age,
    finalYear: Boolean(p.finalYear),
  };
}

export function ProfileForm({
  value,
  onChange,
  showTarget = true,
  showMatch = true,
}: {
  value: CandidateProfile;
  onChange: (next: CandidateProfile) => void;
  showTarget?: boolean;
  showMatch?: boolean;
}) {
  const curated = useCuratedData();
  const defaultCutoff = defaultCutoffIso(curated.todayIso);
  const profile = normalizeProfile(value);
  const age = ageOnDate(profile.dob || PROFILE_DOB_DEFAULT, profile.ageCutoff || defaultCutoff);
  const level = profile.qualification as QualLevel;
  const degreeOptions = degreesForLevel(level);
  const targetOptions = curated.families.filter((f) => f.next_date).concat(
    curated.families.filter((f) => !f.next_date),
  );
  const eligible = useMemo(() => {
    const ids = new Set(curated.milestones.map((m) => m.family));
    return Array.from(ids).filter((id) => {
      const family = curated.familyById.get(id);
      return family ? checkEligibility(family, profile).eligible : false;
    }).length;
  }, [profile, curated.milestones, curated.familyById]);
  const totalFamilies = new Set(curated.milestones.map((m) => m.family)).size;

  const setLevel = (next: QualLevel) => {
    const degree = defaultDegreeForLevel(next);
    onChange({
      ...profile,
      qualification: next,
      degree,
      stream: degreeStream(degree),
    });
  };

  const setDegree = (code: string) => {
    onChange({
      ...profile,
      degree: code,
      qualification: DEGREES.find((d) => d.code === code)?.level || level,
      stream: degreeStream(code),
    });
  };

  const [dobY, dobM, dobD] = (profile.dob || PROFILE_DOB_DEFAULT).split("-").map(Number);
  const updateDob = (y: number, m: number, d: number) => {
    const maxDay = new Date(y, m, 0).getDate();
    const clampedD = Math.min(d, maxDay);
    const dob = `${y}-${String(m).padStart(2, "0")}-${String(clampedD).padStart(2, "0")}`;
    onChange({
      ...profile,
      dob,
      age: ageOnDate(dob, profile.ageCutoff || PROFILE_CUTOFF_DEFAULT).years,
    });
  };

  const CUTOFF_PRESETS = cutoffPresets(curated.todayIso);
  const maxBirthYear = (Number(curated.todayIso.slice(0, 4)) || 2026) - 14;
  const MONTHS_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  const YEARS = Array.from({ length: 48 }, (_, i) => maxBirthYear - i);
  const DAYS = Array.from({ length: 31 }, (_, i) => i + 1);

  return (
    <div className="profile-form">
      <div className="pf-row pf-dates">
        <div className="pf-field">
          <span>Date of birth</span>
          <div className="pf-dob-selects">
            <select
              aria-label="Birth day"
              value={dobD || 15}
              onChange={(e) => updateDob(dobY || 2002, dobM || 7, Number(e.target.value))}
            >
              {DAYS.map((d) => (
                <option key={d} value={d}>
                  {d}
                </option>
              ))}
            </select>
            <select
              aria-label="Birth month"
              value={dobM || 7}
              onChange={(e) => updateDob(dobY || 2002, Number(e.target.value), dobD || 15)}
            >
              {MONTHS_SHORT.map((name, idx) => (
                <option key={name} value={idx + 1}>
                  {name}
                </option>
              ))}
            </select>
            <select
              aria-label="Birth year"
              value={dobY || 2002}
              onChange={(e) => updateDob(Number(e.target.value), dobM || 7, dobD || 15)}
            >
              {YEARS.map((y) => (
                <option key={y} value={y}>
                  {y}
                </option>
              ))}
            </select>
          </div>
        </div>
        <div className="pf-field">
          <span>Age cut-off date</span>
          <div className="pf-chips pf-cutoff-chips">
            {CUTOFF_PRESETS.map((p) => (
              <button
                key={p.iso}
                type="button"
                className={`pf-chip ${profile.ageCutoff === p.iso ? "on" : ""}`}
                onClick={() =>
                  onChange({
                    ...profile,
                    ageCutoff: p.iso,
                    age: ageOnDate(profile.dob || PROFILE_DOB_DEFAULT, p.iso).years,
                  })
                }
              >
                {p.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      <div className="pf-age-card">
        <div>
          <span className="pf-mini-label">Age on {formatCutoff(profile.ageCutoff || defaultCutoff)}</span>
          <strong>
            {age.years} <small>years</small> · {age.months} <small>months</small> · {age.days}{" "}
            <small>days</small>
          </strong>
        </div>
        <span className={`pf-fit ${eligible > 0 ? "ok" : ""}`}>
          <b>{eligible}</b>/{totalFamilies} FIT
        </span>
      </div>

      <div className="pf-field">
        <span>Category (DoPT age relaxation)</span>
        <div className="pf-chips">
          {[
            ["general", "GEN"],
            ["ews", "EWS"],
            ["obc", "OBC +3y"],
            ["sc", "SC +5y"],
            ["st", "ST +5y"],
            ["pwbd", "PwBD +10y"],
          ].map(([code, label]) => (
            <button
              key={code}
              type="button"
              className={`pf-chip ${profile.category === code ? "on" : ""}`}
              onClick={() => onChange({ ...profile, category: code as CandidateProfile["category"] })}
              aria-pressed={profile.category === code}
            >
              {label}
            </button>
          ))}
        </div>
        <span className="pf-help">
          Current selection: {categoryChip(profile.category)}. Relaxation is applied locally; always
          verify the official notice.
        </span>
      </div>

      <div className="pf-field">
        <span>Highest qualification</span>
        <div className="pf-chips pf-levels">
          {QUAL_LEVELS.map((l) => (
            <button
              key={l.code}
              type="button"
              className={`pf-chip ${level === l.code ? "on" : ""}`}
              onClick={() => setLevel(l.code)}
              aria-pressed={level === l.code}
              title={l.hint}
            >
              {l.label}
            </button>
          ))}
        </div>
      </div>

      <div className="pf-field">
        <span>
          Specify your degree <em>- “Graduate” is not enough</em>
        </span>
        <div className="pf-degrees">
          {degreeOptions.map((d) => (
            <button
              key={d.code}
              type="button"
              className={`pf-degree ${profile.degree === d.code ? "on" : ""}`}
              onClick={() => setDegree(d.code)}
              aria-pressed={profile.degree === d.code}
              title={d.label}
            >
              <strong>{d.short}</strong>
              <span>{d.label.replace(/^.*-\s*/, "")}</span>
            </button>
          ))}
        </div>
        <div className="pf-selected">
          <Icon name="stamp" size={13} />
          Selected: <strong>{degreeLabel(profile.degree)}</strong>
          <span>· {degreeStream(profile.degree)} stream</span>
          {["graduate", "postgrad"].includes(profile.qualification) && (
            <label className="pf-final">
              <input
                type="checkbox"
                checked={profile.finalYear}
                onChange={(e) => onChange({ ...profile, finalYear: e.target.checked })}
              />
              <span>Final year / result awaited</span>
            </label>
          )}
        </div>
      </div>

      <div className="pf-row">
        <div className="pf-field">
          <span>Home State / UT (optional)</span>
          <StatePicker
            value={profile.state}
            onChange={(state) => onChange({ ...profile, state })}
            allLabel="All India"
            placeholder="Find your State / UT…"
          />
        </div>
        {showTarget && (
          <label className="pf-field">
            <span>Primary target exam</span>
            <select
              value={profile.targetExam}
              onChange={(e) => onChange({ ...profile, targetExam: e.target.value })}
            >
              {targetOptions.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                  {f.org_abbr ? ` (${f.org_abbr})` : ""}
                </option>
              ))}
            </select>
          </label>
        )}
      </div>

      <label className="pf-field">
        <span>Your name (optional, never public)</span>
        <input
          value={profile.name}
          onChange={(e) => onChange({ ...profile, name: e.target.value })}
          placeholder="Aarav Sharma"
          autoComplete="name"
        />
      </label>

      {showMatch && (
        <div className="pf-note">
          <Icon name="shield" size={14} />
          <span>
            This slip stays in <code>localStorage</code>. It never asks for your phone, Aadhaar or
            OTP. Match: <strong>{degreeShort(profile.degree)}</strong>, {age.years} years,{" "}
            {categoryChip(profile.category)}, {profile.state || "All India"}.
          </span>
        </div>
      )}
    </div>
  );
}

function formatCutoff(iso: string): string {
  if (!iso) return "the cut-off";
  return new Date(`${iso}T00:00:00+05:30`).toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "Asia/Kolkata",
  });
}
