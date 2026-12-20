/* Detailed Indian qualification model - levels stay compatible with the
   existing notice data, while degree/stream make eligibility honest. */

export type QualLevel = "10th" | "12th" | "iti_diploma" | "graduate" | "postgrad";

export type DegreeOption = {
  code: string;
  label: string;
  short: string;
  level: QualLevel;
  stream: "arts" | "commerce" | "science" | "computer" | "engineering" | "medical" | "law" | "teaching" | "management" | "any";
  professional?: boolean;
  group: "school" | "vocational" | "ug" | "pg";
};

export const DEGREES: DegreeOption[] = [
  { code: "10th", label: "Class 10 / Matriculation", short: "10th", level: "10th", stream: "any", group: "school" },
  { code: "12th-arts", label: "Class 12 - Arts / Humanities", short: "12th Arts", level: "12th", stream: "arts", group: "school" },
  { code: "12th-commerce", label: "Class 12 - Commerce", short: "12th Commerce", level: "12th", stream: "commerce", group: "school" },
  { code: "12th-science", label: "Class 12 - Science (PCM / PCB)", short: "12th Science", level: "12th", stream: "science", group: "school" },
  { code: "iti", label: "ITI Trade Certificate", short: "ITI", level: "iti_diploma", stream: "any", group: "vocational" },
  { code: "diploma", label: "Polytechnic Diploma", short: "Diploma", level: "iti_diploma", stream: "engineering", group: "vocational" },
  { code: "ba", label: "B.A. - Bachelor of Arts", short: "B.A.", level: "graduate", stream: "arts", group: "ug" },
  { code: "bcom", label: "B.Com. - Bachelor of Commerce", short: "B.Com.", level: "graduate", stream: "commerce", group: "ug" },
  { code: "bsc", label: "B.Sc. - Bachelor of Science", short: "B.Sc.", level: "graduate", stream: "science", group: "ug" },
  { code: "bca", label: "BCA - Computer Applications", short: "BCA", level: "graduate", stream: "computer", group: "ug" },
  { code: "bba", label: "BBA / BMS - Management", short: "BBA", level: "graduate", stream: "management", group: "ug" },
  { code: "btech", label: "B.E. / B.Tech - Engineering", short: "B.Tech", level: "graduate", stream: "engineering", professional: true, group: "ug" },
  { code: "mbbs", label: "MBBS / BDS - Medicine & Dentistry", short: "MBBS", level: "graduate", stream: "medical", professional: true, group: "ug" },
  { code: "nursing", label: "B.Sc. Nursing / Allied Health", short: "Nursing", level: "graduate", stream: "medical", professional: true, group: "ug" },
  { code: "llb", label: "LLB - Law", short: "LLB", level: "graduate", stream: "law", professional: true, group: "ug" },
  { code: "bed", label: "B.Ed / D.El.Ed - Teaching", short: "B.Ed", level: "graduate", stream: "teaching", professional: true, group: "ug" },
  { code: "other-ug", label: "Other Bachelor's degree", short: "Other UG", level: "graduate", stream: "any", group: "ug" },
  { code: "ma", label: "M.A. - Master of Arts", short: "M.A.", level: "postgrad", stream: "arts", group: "pg" },
  { code: "mcom", label: "M.Com. - Master of Commerce", short: "M.Com.", level: "postgrad", stream: "commerce", group: "pg" },
  { code: "msc", label: "M.Sc. - Master of Science", short: "M.Sc.", level: "postgrad", stream: "science", group: "pg" },
  { code: "mba", label: "MBA / PGDM - Management", short: "MBA", level: "postgrad", stream: "management", group: "pg" },
  { code: "mca", label: "MCA - Computer Applications", short: "MCA", level: "postgrad", stream: "computer", group: "pg" },
  { code: "mtech", label: "M.E. / M.Tech", short: "M.Tech", level: "postgrad", stream: "engineering", professional: true, group: "pg" },
  { code: "md", label: "MD / MS / PG Medical", short: "MD/MS", level: "postgrad", stream: "medical", professional: true, group: "pg" },
  { code: "llm", label: "LLM - Master of Law", short: "LLM", level: "postgrad", stream: "law", professional: true, group: "pg" },
  { code: "med", label: "M.Ed - Master of Education", short: "M.Ed", level: "postgrad", stream: "teaching", professional: true, group: "pg" },
  { code: "phd", label: "Ph.D / Research", short: "Ph.D", level: "postgrad", stream: "any", group: "pg" },
  { code: "other-pg", label: "Other Master's degree", short: "Other PG", level: "postgrad", stream: "any", group: "pg" },
];

export const DEGREE_BY_CODE = new Map(DEGREES.map((d) => [d.code, d]));

export const QUAL_LEVELS: { code: QualLevel; label: string; hint: string }[] = [
  { code: "10th", label: "10th", hint: "Matriculation" },
  { code: "12th", label: "12th", hint: "Senior secondary" },
  { code: "iti_diploma", label: "Diploma", hint: "ITI / Polytechnic" },
  { code: "graduate", label: "Graduate", hint: "Bachelor's degree" },
  { code: "postgrad", label: "Post Graduate", hint: "Master's / PhD" },
];

export const LEVEL_RANK: Record<QualLevel, number> = {
  "10th": 1,
  "12th": 2,
  iti_diploma: 3,
  graduate: 4,
  postgrad: 5,
};

export const LEVEL_LABEL: Record<QualLevel, string> = {
  "10th": "10th pass",
  "12th": "12th pass",
  iti_diploma: "Diploma / ITI",
  graduate: "Graduate",
  postgrad: "Post Graduate",
};

export function degreeLevel(code: string | undefined | null): QualLevel {
  return DEGREE_BY_CODE.get(code || "")?.level || "graduate";
}

export function degreeLabel(code: string | undefined | null): string {
  return DEGREE_BY_CODE.get(code || "")?.label || "Graduate";
}

export function degreeShort(code: string | undefined | null): string {
  return DEGREE_BY_CODE.get(code || "")?.short || "Graduate";
}

export function degreeStream(code: string | undefined | null): DegreeOption["stream"] {
  return DEGREE_BY_CODE.get(code || "")?.stream || "any";
}

export function isProfessionalDegree(code: string | undefined | null): boolean {
  return Boolean(DEGREE_BY_CODE.get(code || "")?.professional);
}

export function levelRank(level: QualLevel): number {
  return LEVEL_RANK[level] || 4;
}

export function degreesForLevel(level: QualLevel): DegreeOption[] {
  return DEGREES.filter((d) => d.level === level);
}

export function defaultDegreeForLevel(level: QualLevel): string {
  if (level === "10th") return "10th";
  if (level === "12th") return "12th-arts";
  if (level === "iti_diploma") return "diploma";
  if (level === "postgrad") return "ma";
  return "ba";
}

/** Precise age as on a cutoff date, in IST calendar terms. */
function parseIsoParts(iso: string): { y: number; m: number; d: number } | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso.trim());
  if (!match) return null;
  const y = Number(match[1]);
  const m = Number(match[2]);
  const d = Number(match[3]);
  const check = new Date(Date.UTC(y, m - 1, d));
  if (
    check.getUTCFullYear() !== y ||
    check.getUTCMonth() !== m - 1 ||
    check.getUTCDate() !== d
  ) {
    return null;
  }
  return { y, m, d };
}

export function ageOnDate(dob: string, cutoff: string): { years: number; months: number; days: number } {
  if (!dob || !cutoff) return { years: 0, months: 0, days: 0 };
  const a = parseIsoParts(dob);
  const b = parseIsoParts(cutoff);
  if (!a || !b) return { years: 0, months: 0, days: 0 };
  if (Date.UTC(a.y, a.m - 1, a.d) > Date.UTC(b.y, b.m - 1, b.d)) {
    return { years: 0, months: 0, days: 0 };
  }
  let years = b.y - a.y;
  let months = b.m - a.m;
  let days = b.d - a.d;
  if (days < 0) {
    months -= 1;
    days += new Date(Date.UTC(b.y, b.m - 1, 0)).getUTCDate();
  }
  if (months < 0) {
    years -= 1;
    months += 12;
  }
  return { years, months, days };
}

export function ageInYears(dob: string, cutoff: string): number {
  return ageOnDate(dob, cutoff).years;
}

export function monthsToCutoff(dob: string, cutoff: string): number {
  const age = ageOnDate(dob, cutoff);
  return age.years * 12 + age.months;
}

export function isoAgeCutoff(years: number, from = new Date()): string {
  try {
    const parts = new Intl.DateTimeFormat("en-CA", {
      timeZone: "Asia/Kolkata",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).formatToParts(from);
    const y = Number(parts.find((p) => p.type === "year")?.value);
    const m = parts.find((p) => p.type === "month")?.value;
    const d = parts.find((p) => p.type === "day")?.value;
    if (Number.isFinite(y) && m && d) return `${y + years}-${m}-${d}`;
  } catch {
    // Fallback if Intl timeZone is unavailable
  }
  const ist = new Date(from.getTime() + 5.5 * 3600_000).toISOString();
  const y = Number(ist.slice(0, 4)) + years;
  return `${y}-${ist.slice(5, 7)}-${ist.slice(8, 10)}`;
}

export function categoryRelaxation(category: string): number {
  if (category === "pwbd") return 10;
  if (category === "obc") return 3;
  if (category === "sc" || category === "st" || category === "sc_st") return 5;
  return 0;
}

export function categoryLabel(category: string): string {
  if (category === "pwbd") return "PwBD";
  if (category === "obc") return "OBC-NCL";
  if (category === "sc") return "SC";
  if (category === "st") return "ST";
  if (category === "sc_st") return "SC / ST";
  if (category === "ews") return "EWS";
  return "General";
}

export function categoryChip(category: string): string {
  if (category === "pwbd") return "PwBD +10y";
  if (category === "obc") return "OBC +3y";
  if (category === "sc") return "SC +5y";
  if (category === "st") return "ST +5y";
  if (category === "sc_st") return "SC/ST +5y";
  if (category === "ews") return "EWS";
  return "GEN";
}

export function profileLevel(profile: { qualification?: string; degree?: string } | null): QualLevel {
  if (profile?.degree) return degreeLevel(profile.degree);
  const q = profile?.qualification as QualLevel | undefined;
  if (q && LEVEL_RANK[q]) return q;
  return "graduate";
}
