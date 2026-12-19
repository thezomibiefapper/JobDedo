import { useEffect, useSyncExternalStore } from "react";
import { shouldPollNow } from "./live";
import sourcesJson from "../data/sources.json";
import statesJson from "../data/states.json";
import qualsJson from "../data/qualifications.json";
import sectorsJson from "../data/sectors.json";
import intelJson from "../data/exam-intel.json";
import {
  BUNDLED_FAMILIES,
  CURATED_HIDDEN_POLL_MS,
  CURATED_POLL_MS,
  CURATED_VISIBILITY_DEBOUNCE_MS,
  DEFAULT_CURATED_URL,
  bundledCuratedSeed,
  createCuratedStore,
  currentIstDateIso,
  cutoffPresets,
  cycleYearForIst,
  defaultCutoffIso,
  provenanceLabel,
  type CuratedHistoryEntry,
  type CuratedProvenance,
  type CuratedState,
  type Family,
  type Milestone,
  type Notice,
  type NoticeDate,
  type RecentItem,
  type UnclassifiedNotice,
} from "./curated";
import {
  ageInYears,
  categoryRelaxation,
  degreeLabel,
  degreeStream,
  levelRank,
  profileLevel,
  type QualLevel,
} from "./degrees";

export {
  currentIstDateIso,
  cutoffPresets,
  cycleYearForIst,
  defaultCutoffIso,
  provenanceLabel,
  type CuratedHistoryEntry,
  type CuratedProvenance,
  type CuratedState,
  type Family,
  type Milestone,
  type Notice,
  type NoticeDate,
  type RecentItem,
  type UnclassifiedNotice,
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

function addDaysIso(iso: string, days: number): string {
  const ms = new Date(`${iso}T00:00:00+05:30`).getTime() + days * 86_400_000;
  return new Date(ms + 5.5 * 3600_000).toISOString().slice(0, 10);
}

export const SITE_TODAY = currentIstDateIso();
const dynamicTickerHorizon = addDaysIso(SITE_TODAY, 300);
export const MAX_TICKER_DATE =
  dynamicTickerHorizon > "2027-09-30" ? dynamicTickerHorizon : "2027-09-30";

export const STATES = statesJson as { code: string; label: string }[];
export const QUALIFICATIONS = qualsJson as { code: string; label: string }[];
export const SECTORS = sectorsJson as { code: string; label: string }[];
export const SOURCES = sourcesJson as Source[];

function activeBoardFor(board: Milestone[]): Milestone[] {
  const active = board.filter((m) => m.daysLeft >= 0);
  return active.length > 0 ? active : board;
}

export let RECENT: RecentItem[] = [];
export let NOTICES: Record<string, Notice> = {};
export let FAMILIES: Family[] = [];
export let MILESTONES: Milestone[] = [];
export let UNIQUE_NOTICES: Milestone[] = [];
export let FAMILY_BY_ID = new Map<string, Family>();
export let NOTICE_BY_SLUG: Record<string, Notice> = NOTICES;

function syncModuleExports(state: CuratedState) {
  RECENT = state.data.recent;
  NOTICES = state.data.notices;
  NOTICE_BY_SLUG = state.data.notices;
  FAMILIES = state.families;
  MILESTONES = activeBoardFor(state.data.board);
  UNIQUE_NOTICES = Array.from(new Map(MILESTONES.map((m) => [m.slug, m])).values());
  FAMILY_BY_ID = new Map(FAMILIES.map((f) => [f.id, f]));
}

let curatedStore: ReturnType<typeof createCuratedStore> | null = null;
let curatedTimerStarted = false;

function getCuratedStore() {
  if (!curatedStore) {
    const envUrl = (import.meta as { env?: Record<string, string | undefined> }).env
      ?.VITE_CURATED_DATA_URL;
    let storage: Storage | null = null;
    try {
      storage = typeof localStorage !== "undefined" ? localStorage : null;
    } catch {
      storage = null;
    }
    curatedStore = createCuratedStore({
      url: envUrl || DEFAULT_CURATED_URL,
      fallbackUrl: envUrl && envUrl !== DEFAULT_CURATED_URL ? DEFAULT_CURATED_URL : null,
      fetchImpl: (...args) => fetch(...args),
      storage,
      now: () => Date.now(),
      bundled: bundledCuratedSeed(),
      baseFamilies: BUNDLED_FAMILIES,
      onUpdate: syncModuleExports,
    });
    curatedStore.init();
    syncModuleExports(curatedStore.getSnapshot());
  }
  return curatedStore;
}

// Hydrate module-level exports immediately from bundled snapshot + cache
syncModuleExports(getCuratedStore().getSnapshot());

function startCuratedPolling(store: ReturnType<typeof createCuratedStore>) {
  if (curatedTimerStarted || typeof window === "undefined") return;
  curatedTimerStarted = true;
  store.syncDay();
  void store.refresh();
  window.setInterval(() => {
    store.syncDay();
  }, 60_000);
  window.setInterval(() => {
    store.syncDay();
    const vis = typeof document === "undefined" ? "visible" : document.visibilityState;
    if (shouldPollNow(vis, store.getSnapshot().lastFetchMs, Date.now(), CURATED_HIDDEN_POLL_MS)) {
      void store.refresh();
    }
  }, CURATED_POLL_MS);
  document.addEventListener("visibilitychange", () => {
    store.syncDay();
    const s = store.getSnapshot();
    if (
      document.visibilityState === "visible" &&
      (!s.lastFetchMs || Date.now() - s.lastFetchMs > CURATED_VISIBILITY_DEBOUNCE_MS)
    ) {
      void store.refresh();
    }
  });
}

export function useCuratedData() {
  const store = getCuratedStore();
  const state = useSyncExternalStore(store.subscribe, store.getSnapshot, store.getSnapshot);
  useEffect(() => startCuratedPolling(store), [store]);
  const milestones = activeBoardFor(state.data.board);
  const uniqueMilestones = Array.from(new Map(milestones.map((m) => [m.slug, m])).values());
  const familyById = new Map(state.families.map((f) => [f.id, f]));
  return {
    ...state,
    notices: state.data.notices,
    milestones,
    allMilestones: state.data.board,
    uniqueMilestones,
    recent: state.data.recent,
    events: state.data.events,
    unclassified: state.data.unclassified,
    archived: state.data.archived,
    staleOverrides: state.data.staleOverrides,
    stats: state.data.stats,
    familyById,
    refresh: store.refresh,
  };
}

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
  application_start: "Application opens",
  application_end: "Application closes",
  notification: "Notification",
  exam: "Exam",
  result: "Result",
  admit_card: "Admit card",
  interview: "Interview",
  answer_key: "Answer key",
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

export function daysUntil(iso: string, from = currentIstDateIso()): number {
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

export function noticeStageAndDate(notice: Notice, todayIso = currentIstDateIso()): {
  stage: string;
  date: string;
  days: number;
} | null {
  const upcoming = [...notice.dates]
    .filter((d) => daysUntil(d.date, todayIso) >= 0)
    .sort((a, b) => a.date.localeCompare(b.date));
  const picked = upcoming[0] || notice.dates[notice.dates.length - 1];
  if (!picked) return null;
  return {
    stage: picked.stage,
    date: picked.date,
    days: Math.max(0, daysUntil(picked.date, todayIso)),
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
    allowedStreams?: string[];
    qualificationSummary?: string;
    minAge?: number;
    maxAgeGeneral?: number | null;
    noCategoryRelaxation?: boolean;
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
  category: "general" | "ews" | "obc" | "sc" | "st" | "sc_st" | "pwbd";
  state: string;
  targetExam: string;
};

export function specForFamily(familyId: string, sector?: string): IntelSpec {
  const direct = INTEL.specificSpecs[familyId];
  if (direct) return direct;
  const arch = SECTOR_ARCHETYPE[sector || FAMILY_BY_ID.get(familyId)?.sector || "central"];
  return INTEL.fallbackSpecs[arch] || INTEL.fallbackSpecs.OFFICER;
}

export function profileAge(profile: CandidateProfile | null, todayIso = currentIstDateIso()): number {
  if (!profile) return 0;
  if (profile.dob) return ageInYears(profile.dob, profile.ageCutoff || defaultCutoffIso(todayIso));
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

const STREAM_LABEL: Record<string, string> = {
  engineering: "Engineering (B.E./B.Tech/Diploma)",
  medical: "Medical / Nursing (MBBS/B.Sc Nursing)",
  law: "Law (LL.B.)",
  teaching: "Teaching (B.Ed / D.El.Ed)",
  science: "Science (PCM / PCB)",
};

export function checkEligibility(
  family: Family,
  profile: CandidateProfile | null,
  todayIso = currentIstDateIso(),
): EligibilityResult {
  if (!profile) return { eligible: false, reason: "Add your slip", fit: 0 };
  const spec = specForFamily(family.id, family.sector);
  const req = spec.eligibility || {};
  const official = officialNoticeFor(family.id);
  const minQual = req.minQualification || "graduate";
  const noticeRank = minimumRankForNotice(official?.qualification);
  const need = Math.max(noticeRank ?? 0, QUAL_RANK[minQual] ?? 4);
  const level: QualLevel = profileLevel(profile);
  const have = levelRank(level);
  const stream = profile.degree ? degreeStream(profile.degree) : (profile.stream || "any");
  const allowedStreams = req.allowedStreams;
  const streamOk =
    !allowedStreams ||
    allowedStreams.length === 0 ||
    allowedStreams.includes(stream);

  const ageMin = req.minAge ?? 18;
  const relax = req.noCategoryRelaxation ? 0 : categoryRelaxation(profile.category);
  const ageMax = req.maxAgeGeneral == null ? null : req.maxAgeGeneral + relax;
  const cutoffIso = profile.ageCutoff || defaultCutoffIso(todayIso);
  let ageValid = false;
  let age = 0;
  if (profile.dob) {
    const dobMs = new Date(`${profile.dob}T00:00:00+05:30`).getTime();
    const cutoffMs = new Date(`${cutoffIso}T00:00:00+05:30`).getTime();
    if (!Number.isNaN(dobMs) && !Number.isNaN(cutoffMs) && dobMs <= cutoffMs) {
      age = ageInYears(profile.dob, cutoffIso);
      ageValid = true;
    }
  } else if (typeof profile.age === "number" && profile.age > 0) {
    age = profile.age;
    ageValid = true;
  }

  const qualOk = have >= need;
  const ageOk = ageValid && age >= ageMin && (ageMax === null || age <= ageMax);
  const fit = syllabusFit(family.id, profile.targetExam, family.sector);
  let reason =
    ageMax === null
      ? `Qualification & age match (${ageMin}+ yrs, no upper limit)`
      : `Qualification & age match (${ageMin}–${ageMax} yrs)`;
  if (!qualOk) {
    reason = `Needs ${
      official?.qualification?.toLowerCase().includes("post graduate") || need === 5
        ? "Post Graduate"
        : minQual.replace(/_/g, " ")
    }`;
  } else if (!streamOk) {
    const needed = allowedStreams.map((s) => STREAM_LABEL[s] || s).join(" or ");
    reason = `Needs ${needed}`;
  } else if (!ageValid) {
    reason = "Enter a valid DOB before cut-off";
  } else if (!ageOk) {
    reason =
      ageMax === null
        ? `Minimum age ${ageMin} yrs`
        : req.noCategoryRelaxation
          ? `Age window ${ageMin}–${ageMax} (no category relaxation)`
          : `Age window ${ageMin}–${ageMax}`;
  } else if (profile.finalYear && have === need) {
    reason = "Final-year eligible · verify";
  }
  return { eligible: qualOk && streamOk && ageOk, reason, fit };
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

function escapeIcsText(raw: string): string {
  return String(raw || "")
    .replace(/\r\n/g, "\n")
    .replace(/\r/g, " ")
    .replace(/\\/g, "\\\\")
    .replace(/\n/g, "\\n")
    .replace(/,/g, "\\,")
    .replace(/;/g, "\\;");
}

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
    const summary = `${r.displayTitle} - ${r.orgLine.split(" · ")[1] || "Deadline"}`;
    const desc = `${r.title}. ${r.note}`;
    lines.push(
      "BEGIN:VEVENT",
      `UID:${escapeIcsText(r.id)}-${date}@jobdedo`,
      `DTSTAMP:${dt}`,
      `DTSTART;VALUE=DATE:${date}`,
      `SUMMARY:${escapeIcsText(summary)}`,
      `DESCRIPTION:${escapeIcsText(desc)}`,
      `URL:${r.officialUrl || "https://upsc.gov.in/"}`,
      "BEGIN:VALARM",
      "TRIGGER:-P10D",
      "ACTION:DISPLAY",
      `DESCRIPTION:${escapeIcsText(`${r.displayTitle} closes in 10 days`)}`,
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
