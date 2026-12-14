import boardJson from "../data/board.json";
import noticesJson from "../data/notices.json";
import familiesJson from "../data/families.json";
import sourcesJson from "../data/sources.json";
import statesJson from "../data/states.json";
import qualsJson from "../data/qualifications.json";
import sectorsJson from "../data/sectors.json";
import recentJson from "../data/recent.json";
import intelJson from "../data/exam-intel.json";
import {
  ageInYears,
  categoryRelaxation,
  degreeLabel,
  degreeStream,
  levelRank,
  profileLevel,
  type QualLevel,
} from "./degrees";

export type NoticeDate = {
  stage: string;
  date: string;
  confidence: string;
  note: string;
};

export type Notice = {
  slug: string;
  title: string;
  family: string;
  org: string;
  sector: string;
  state_code: string | null;
  vacancies: string | null;
  qualification: string | null;
  advt_no: string | null;
  location: string | null;
  application_mode: string | null;
  salary_hint: string | null;
  age_limit_hint: string | null;
  kind: string;
  status: string;
  official_url: string;
  last_verified_at: string;
  is_sample: boolean;
  dates: NoticeDate[];
};

export type Family = {
  id: string;
  slug: string;
  name: string;
  org_id: string;
  org_abbr: string;
  org_kind: string;
  sector: string;
  state_code: string | null;
  qualification_level: string | null;
  category: string;
  description: string | null;
  papers_json: string | null;
  next_date: string | null;
  next_stage: string | null;
  notice_count: number;
};

export type Milestone = {
  id: string;
  family: string;
  kind: string;
  sector: string;
  state: string;
  qualification: string;
  mode: string;
  ageHint: string;
  daysLeft: number;
  displayTitle: string;
  title: string;
  slug: string;
  orgLine: string;
  emblem: string;
  daysNum: string;
  daysSub: string;
  tags: string[];
  officialUrl: string;
  date: string;
  note: string;
  readout: string;
};

export type Source = {
  id: string;
  name: string;
  homepage: string;
  url: string;
  kind: string;
  tier: number;
  category: string[];
  parser: string;
  cadence: string;
  enabled: boolean;
  url_verified: boolean;
  last_success: string | null;
  degraded: boolean;
};

function currentIstDateIso(): string {
  try {
    const parts = new Intl.DateTimeFormat("en-CA", {
      timeZone: "Asia/Kolkata",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).formatToParts(new Date());
    const y = parts.find((p) => p.type === "year")?.value;
    const m = parts.find((p) => p.type === "month")?.value;
    const d = parts.find((p) => p.type === "day")?.value;
    if (y && m && d) return `${y}-${m}-${d}`;
  } catch {
    // Fallback if Intl timeZone is unavailable
  }
  const ist = new Date(Date.now() + 5.5 * 3600_000);
  return ist.toISOString().slice(0, 10);
}

function addDaysIso(iso: string, days: number): string {
  const ms = new Date(`${iso}T00:00:00+05:30`).getTime() + days * 86_400_000;
  return new Date(ms + 5.5 * 3600_000).toISOString().slice(0, 10);
}

function computeDaysLeft(iso: string, fromIso: string): number {
  const a = new Date(`${iso}T00:00:00+05:30`).getTime();
  const b = new Date(`${fromIso}T00:00:00+05:30`).getTime();
  return Math.round((a - b) / 86_400_000);
}

export const SITE_TODAY = currentIstDateIso();
const dynamicTickerHorizon = addDaysIso(SITE_TODAY, 300);
export const MAX_TICKER_DATE =
  dynamicTickerHorizon > "2027-09-30" ? dynamicTickerHorizon : "2027-09-30";

export const STATES = statesJson as { code: string; label: string }[];
export const QUALIFICATIONS = qualsJson as { code: string; label: string }[];
export const SECTORS = sectorsJson as { code: string; label: string }[];
export const RECENT = recentJson as { slug: string; title: string; sub: string }[];
export const NOTICES = noticesJson as Record<string, Notice>;
export const FAMILIES = familiesJson as Family[];
export const SOURCES = sourcesJson as Source[];

const titleFixes: Record<string, string> = {
  "ugc-net": "UGC NET 2026",
  "ibps-rrb": "IBPS RRB 2026",
  "sbi-so": "SBI Specialist Officer 2026",
  "upsc-nda": "UPSC NDA & NA 2027",
  "upsc-cds": "UPSC CDS 2027",
  "rbi-grade-b": "RBI Grade B 2026",
  "ibps-clerk": "IBPS Clerk 2026",
  "upsc-cse": "UPSC CSE 2027",
  "jee-main": "JEE Main 2027",
  "upsc-ese": "UPSC ESE 2027",
  gate: "GATE 2027",
  "upsc-capf": "UPSC CAPF 2027",
};

const hydratedMilestones: Milestone[] = (boardJson as Milestone[])
  .map((m) => {
    const daysLeft = m.date ? computeDaysLeft(m.date, SITE_TODAY) : m.daysLeft;
    const daysNum =
      daysLeft === 0 ? "NOW" : daysLeft < 0 ? `${Math.abs(daysLeft)}` : String(daysLeft);
    const daysSub =
      daysLeft === 0
        ? "TODAY"
        : daysLeft === 1
          ? "DAY LEFT"
          : daysLeft < 0
            ? "DAYS AGO"
            : "DAYS LEFT";
    return {
      ...m,
      daysLeft,
      daysNum,
      daysSub,
      displayTitle: titleFixes[m.family] || m.displayTitle,
    };
  })
  .sort((a, b) => a.daysLeft - b.daysLeft);

const activeMilestones = hydratedMilestones.filter((m) => m.daysLeft >= 0);

export const MILESTONES: Milestone[] =
  activeMilestones.length > 0 ? activeMilestones : hydratedMilestones;

/** One row per distinct notice, for directory-style lists. */
export const UNIQUE_NOTICES = Array.from(
  new Map(MILESTONES.map((m) => [m.slug, m])).values(),
);

export const FAMILY_BY_ID = new Map(FAMILIES.map((f) => [f.id, f]));
export const NOTICE_BY_SLUG = NOTICES;

export const SECTOR_LABEL: Record<string, string> = {
  central: "Central Govt",
  state: "State Govt",
  psu: "PSU",
  banking: "Banking",
  railway: "Railways",
  police_defence: "Police & Defence",
  teaching: "Teaching",
  engineering: "Engineering",
  medical: "Medical",
  law_judiciary: "Law & Courts",
  private: "Private / Campus",
};

export const STAGE_LABEL: Record<string, string> = {
  application_begin: "Application opens",
  application_end: "Application closes",
  notification: "Notification",
  exam: "Exam",
  result: "Result",
  admit_card: "Admit card",
  interview: "Interview",
};

export function stateName(code: string): string {
  return STATES.find((s) => s.code === code)?.label || code;
}

export function fmtDate(iso: string): string {
  if (!iso) return "-";
  const d = new Date(`${iso}T00:00:00+05:30`);
  return d.toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "Asia/Kolkata",
  });
}

export function daysUntil(iso: string, from = SITE_TODAY): number {
  const a = new Date(`${iso}T00:00:00+05:30`).getTime();
  const b = new Date(`${from}T00:00:00+05:30`).getTime();
  return Math.round((a - b) / 86_400_000);
}

export function shortDate(iso: string): string {
  const d = new Date(`${iso}T00:00:00+05:30`);
  return d.toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    timeZone: "Asia/Kolkata",
  });
}

export function stageLabel(stage: string): string {
  return (
    STAGE_LABEL[stage] ||
    stage.replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase())
  );
}

export function emblemForFamily(familyId: string, sector?: string): string {
  const sec = sector || FAMILY_BY_ID.get(familyId)?.sector || "";
  const id = familyId.toLowerCase();
  if (
    sec === "police_defence" ||
    /(nda|cds|capf|afcat|agniveer|ssc-gd|constable|police|defence|army|navy|airforce)/.test(id)
  ) {
    return "/static/img/emblem-defence.jpg";
  }
  if (
    sec === "banking" ||
    sec === "railway" ||
    /(sbi|ibps|rbi|nabard|sebi|rrb|lic|bank|railway)/.test(id)
  ) {
    return "/static/img/emblem-banking.jpg";
  }
  if (
    sec === "engineering" ||
    sec === "psu" ||
    /(gate|ese|ies|isro|barc|drdo|psu|ssc-je|je|ae)/.test(id)
  ) {
    return "/static/img/emblem-engineering.jpg";
  }
  if (
    sec === "teaching" ||
    sec === "medical" ||
    /(ugc|net|ctet|tet|kvs|nvs|neet|aiims|teach|med)/.test(id)
  ) {
    return "/static/img/emblem-academia.jpg";
  }
  const found = MILESTONES.find((m) => m.family === familyId);
  if (found && !found.emblem.endsWith("emblem-officer.jpg")) return found.emblem;
  return "/static/img/emblem-officer.jpg";
}

export function noticeStageAndDate(notice: Notice): {
  stage: string;
  date: string;
  days: number;
} | null {
  const upcoming = [...notice.dates]
    .filter((d) => daysUntil(d.date) >= 0)
    .sort((a, b) => a.date.localeCompare(b.date));
  const picked = upcoming[0] || notice.dates[notice.dates.length - 1];
  if (!picked) return null;
  return {
    stage: picked.stage,
    date: picked.date,
    days: Math.max(0, daysUntil(picked.date)),
  };
}

export function noticesForFamily(familyId: string): Notice[] {
  return Object.values(NOTICES).filter((n) => n.family === familyId);
}

export function milestonesForFamily(familyId: string): Milestone[] {
  return MILESTONES.filter((m) => m.family === familyId);
}

/* ------------------------------- Eligibility ------------------------------ */

export const QUAL_RANK: Record<string, number> = {
  "10th": 1,
  "12th": 2,
  iti_diploma: 3,
  graduate: 4,
  engineering: 4,
  teaching: 4,
  law: 4,
  postgrad: 5,
  medical: 5,
};

export const QUAL_OPTIONS = [
  { code: "10th", label: "10th Pass", short: "10th" },
  { code: "12th", label: "12th Pass / Intermediate", short: "12th" },
  { code: "iti_diploma", label: "ITI / Diploma", short: "Diploma" },
  { code: "graduate", label: "Any Graduate", short: "Graduate" },
  { code: "engineering", label: "B.E. / B.Tech", short: "B.Tech" },
  { code: "postgrad", label: "Post Graduate / MBA / MCA / PhD", short: "Post Grad" },
  { code: "medical", label: "MBBS / Nursing / Medical", short: "Medical" },
  { code: "teaching", label: "B.Ed / D.El.Ed / TET", short: "B.Ed" },
  { code: "law", label: "LLB / Law", short: "LLB" },
];

export const SECTOR_ARCHETYPE: Record<string, string> = {
  central: "OFFICER",
  state: "OFFICER",
  psu: "PSU_ENERGY",
  banking: "BANKING",
  railway: "RAILWAY",
  police_defence: "DEFENCE",
  teaching: "ACADEMIA",
  engineering: "ENGINEERING",
  medical: "MEDICAL",
  law_judiciary: "LAW_JUDICIARY",
  private: "PRIVATE_TECH",
};

type IntelSpec = {
  archetype: string;
  roleTagline?: string;
  payScaleHint?: string;
  eligibility?: {
    minQualification?: string;
    qualificationSummary?: string;
    minAge?: number;
    maxAgeGeneral?: number;
    ageCutoffRule?: string;
    attemptsGeneral?: string;
    applicationFee?: string;
    specialRequirements?: string[];
  };
  pattern?: {
    name: string;
    mode: string;
    marks: string;
    duration: string;
    negativeMarking: string;
  }[];
  syllabusUnits?: {
    id: string;
    title: string;
    subtopics: string;
    weightageHint: string;
  }[];
  officialSyllabusUrl?: string;
};

export const INTEL = intelJson as unknown as {
  domains: Record<string, string>;
  archetypes: Record<string, { label: string; emblem: string }>;
  specificVectors: Record<string, Record<string, number>>;
  archetypeVectors: Record<string, Record<string, number>>;
  specificSpecs: Record<string, IntelSpec>;
  fallbackSpecs: Record<string, IntelSpec>;
};

export type CandidateProfile = {
  name: string;
  qualification: string;
  /** Detailed degree code, e.g. bcom, btech, mbbs. */
  degree?: string;
  stream?: string;
  dob?: string;
  ageCutoff?: string;
  finalYear?: boolean;
  age: number;
  category: "general" | "ews" | "obc" | "sc" | "st" | "sc_st";
  state: string;
  targetExam: string;
};

export function specForFamily(familyId: string, sector?: string): IntelSpec {
  const direct = INTEL.specificSpecs[familyId];
  if (direct) return direct;
  const arch = SECTOR_ARCHETYPE[sector || FAMILY_BY_ID.get(familyId)?.sector || "central"];
  return INTEL.fallbackSpecs[arch] || INTEL.fallbackSpecs.OFFICER;
}

export function profileAge(profile: CandidateProfile | null): number {
  if (!profile) return 0;
  if (profile.dob) return ageInYears(profile.dob, profile.ageCutoff || "2027-08-01");
  return profile.age || 0;
}

export function profileDegreeLabel(profile: CandidateProfile | null): string {
  if (!profile) return "Not set";
  return profile.degree ? degreeLabel(profile.degree) : profile.qualification.replace(/_/g, " ");
}

export function profileLevelOf(profile: CandidateProfile | null): QualLevel {
  return profileLevel(profile);
}

export function profileStreamOf(profile: CandidateProfile | null): string {
  return profile?.stream || (profile?.degree ? degreeStream(profile.degree) : "any");
}

export function requiredQualification(family: Family): string {
  const official = officialNoticeFor(family.id);
  if (official?.qualification) return official.qualification;
  const spec = specForFamily(family.id, family.sector);
  return (spec.eligibility?.minQualification || "Graduate").replace(/_/g, " ");
}

export type EligibilityResult = {
  eligible: boolean;
  reason: string;
  fit: number;
};

const noticeQualRankCache = new Map<string, number>();

/** The official notice qualification is more specific than the archetype default. */
function officialNoticeFor(familyId: string): Notice | undefined {
  return Object.values(NOTICES).find((n) => n.family === familyId);
}

function minimumRankForNotice(qualification: string | null | undefined): number | null {
  if (!qualification) return null;
  const cached = noticeQualRankCache.get(qualification);
  if (cached !== undefined) return cached;
  const q = qualification.toLowerCase();
  let rank = 4;
  if (/post graduate|master|m\.a|m\.sc|mba|phd/.test(q)) rank = 5;
  else if (/b\.?e|b\.?tech|engineering/.test(q)) rank = 4;
  else if (/graduate|bachelor|any degree/.test(q)) rank = 4;
  else if (/diploma|iti/.test(q)) rank = 3;
  else if (/12th|intermediate/.test(q)) rank = 2;
  else if (/10th|matric/.test(q)) rank = 1;
  noticeQualRankCache.set(qualification, rank);
  return rank;
}

export function checkEligibility(
  family: Family,
  profile: CandidateProfile | null,
): EligibilityResult {
  if (!profile) return { eligible: false, reason: "Add your slip", fit: 0 };
  const spec = specForFamily(family.id, family.sector);
  const req = spec.eligibility || {};
  const official = officialNoticeFor(family.id);
  const minQual = req.minQualification || "graduate";
  const noticeRank = minimumRankForNotice(official?.qualification);
  const need = noticeRank ?? QUAL_RANK[minQual] ?? 4;
  const level: QualLevel = profileLevel(profile);
  const have = levelRank(level);
  const ageMin = req.minAge ?? 18;
  const ageMax = (req.maxAgeGeneral ?? 32) + categoryRelaxation(profile.category);
  const ageNotRequired = /12th|10th/i.test(official?.qualification || "");
  const age = profile.dob
    ? ageInYears(profile.dob, profile.ageCutoff || "2027-08-01")
    : profile.age;
  const qualOk = have >= need;
  const ageOk = ageNotRequired || !age || (age >= ageMin && age <= ageMax);
  const fit = syllabusFit(family.id, profile.targetExam, family.sector);
  let reason = "Qualification & age match";
  if (!qualOk) {
    reason = `Needs ${
      official?.qualification?.toLowerCase().includes("post graduate") || need === 5
        ? "Post Graduate"
        : minQual.replace(/_/g, " ")
    }`;
  } else if (!ageOk) reason = `Age window ${ageMin}–${ageMax}`;
  else if (profile.finalYear && have === need) reason = "Final-year eligible · verify";
  return { eligible: qualOk && ageOk, reason, fit };
}

export function syllabusFit(familyId: string, targetId?: string, sector?: string): number {
  if (!targetId) return 0;
  const target = vectorFor(targetId, FAMILY_BY_ID.get(targetId)?.sector);
  const other = vectorFor(familyId, sector || FAMILY_BY_ID.get(familyId)?.sector);
  if (!target || !other) return 0;
  const keys = new Set([...Object.keys(target), ...Object.keys(other)]);
  let shared = 0;
  let total = 0;
  keys.forEach((k) => {
    const a = target[k] || 0;
    const b = other[k] || 0;
    shared += Math.min(a, b);
    total += Math.max(a, b);
  });
  return total ? Math.round((shared / total) * 100) : 0;
}

export function vectorFor(familyId: string, sector?: string): Record<string, number> {
  const direct = INTEL.specificVectors[familyId];
  if (direct) return direct;
  const arch = SECTOR_ARCHETYPE[sector || FAMILY_BY_ID.get(familyId)?.sector || "central"];
  return INTEL.archetypeVectors[arch] || INTEL.archetypeVectors.OFFICER || {};
}

export function samePrepUnlocks(targetId: string): { family: Family; fit: number }[] {
  return FAMILIES.map((f) => ({
    family: f,
    fit: syllabusFit(f.id, targetId, f.sector),
  }))
    .filter((x) => x.fit >= 45 && x.family.id !== targetId)
    .sort((a, b) => b.fit - a.fit)
    .slice(0, 6);
}

export function papersForFamily(family: Family): { code: string; name: string }[] {
  if (!family.papers_json) return [];
  try {
    return JSON.parse(family.papers_json);
  } catch {
    return [];
  }
}

/* --------------------------------- Calendars ------------------------------- */

export function icsForMilestones(rows: Milestone[], stamp = new Date()): string {
  const dt = stamp.toISOString().replace(/[-:]/g, "").split(".")[0] + "Z";
  const lines = [
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//JobDedo//Verified Deadlines//EN",
    "CALSCALE:GREGORIAN",
    "METHOD:PUBLISH",
  ];
  rows.forEach((r) => {
    const date = r.date.replace(/-/g, "");
    lines.push(
      "BEGIN:VEVENT",
      `UID:${r.id}-${r.date}@jobdedo`,
      `DTSTAMP:${dt}`,
      `DTSTART;VALUE=DATE:${date}`,
      `SUMMARY:${r.displayTitle} - ${r.orgLine.split(" · ")[1] || "Deadline"}`,
      `DESCRIPTION:${r.title}. ${r.note}`,
      `URL:${r.officialUrl || "https://upsc.gov.in/"}`,
      "BEGIN:VALARM",
      "TRIGGER:-P10D",
      "ACTION:DISPLAY",
      `DESCRIPTION:${r.displayTitle} closes in 10 days`,
      "END:VALARM",
      "END:VEVENT",
    );
  });
  lines.push("END:VCALENDAR");
  return lines.join("\r\n");
}

export function downloadText(filename: string, text: string, type = "text/calendar") {
  const blob = new Blob([text], { type: `${type};charset=utf-8` });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
