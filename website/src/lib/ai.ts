import { EXAM_LADDER, scorePathways, type CareerGoal, type ExamRoute } from "./career";
import { MILESTONES, fmtDate, type CandidateProfile } from "./data";
import { degreeLabel, degreeLevel, degreeStream, type QualLevel } from "./degrees";

export interface AiLink {
  label: string;
  url: string;
  internal?: boolean;
}

export interface AiReply {
  id: string;
  question: string;
  headline: string;
  summary: string;
  steps: { title: string; detail: string }[];
  links: AiLink[];
  followUps: string[];
}

function inferLevel(q: string, profile: CandidateProfile | null): QualLevel {
  const s = q.toLowerCase();
  if (/\b10th\b|matric|class\s*10/.test(s)) return "10th";
  if (/\b12th\b|class\s*12|hsc|inter/.test(s)) return "12th";
  if (/\bdiploma\b|polytechnic|iti\b/.test(s)) return "iti_diploma";
  if (/\bm\.?tech\b|\bm\.?a\b|\bm\.?com\b|\bm\.?sc\b|\bmba\b|\bmca\b|postgrad|masters/.test(s)) {
    return "postgrad";
  }
  if (/\bb\.?com\b|\bb\.?a\b|\bb\.?sc\b|\bb\.?tech\b|\bbca\b|\bbba\b|graduate|degree/.test(s)) {
    return "graduate";
  }
  return profile?.degree ? degreeLevel(profile.degree) : "graduate";
}

function inferGoal(q: string): CareerGoal {
  const s = q.toLowerCase();
  if (/skill|free|no money|₹0|0 budget|apprentice|nptel|swayam/.test(s)) return "skill";
  if (/ignou|dusol|nios|distance|open|degree|valid/.test(s)) return "degree";
  if (/backup|2 year|two year|stack|plan/.test(s)) return "govt";
  return "govt";
}

export function askJobDedoAI(question: string, profile: CandidateProfile | null): AiReply {
  const q = question.trim();
  const s = q.toLowerCase();
  const level = inferLevel(q, profile);
  const goal = inferGoal(q);
  const age = profile?.age || (/(\b\d{2}\b)/.test(s) ? Number(s.match(/\b(\d{2})\b/)?.[1]) : 22);
  const category = profile?.category || "general";

  const stream = profile?.degree ? degreeStream(profile.degree) : "any";
  const scored = scorePathways({
    level,
    stream,
    age,
    category,
    state: profile?.state || "",
    goal,
    budget: "any",
    mode: "any",
  });
  const degrees = scored.filter((x) => x.pathway.category === "degree" || x.pathway.category === "open-school").slice(0, 3);
  const skills = scored.filter((x) => x.pathway.category === "skill" || x.pathway.category === "apprenticeship").slice(0, 2);

  // Match relevant exam routes
  const matchingExams = EXAM_LADDER.filter((e: ExamRoute) => e.levels.includes(level)).slice(0, 4);

  const upcoming = MILESTONES.filter((m) => m.daysLeft >= 0)
    .sort((a, b) => a.daysLeft - b.daysLeft)
    .slice(0, 3);

  // Intent-specific crafted answers (zero login, zero paid API, instant)
  if (/ignou|dusol|nios|valid|distance|open/.test(s)) {
    return {
      id: `${Date.now()}`,
      question: q,
      headline: "Yes, IGNOU, DUSOL, and NIOS are 100% valid for govt exams",
      summary:
        "Degrees from UGC-DEB recognised open universities (IGNOU, DU SOL, state open universities) and NIOS Class 10/12 boards are legally valid for UPSC, SSC, Banking, Railways, and State PSCs.",
      steps: [
        {
          title: "1. IGNOU (Best all-India flexibility)",
          detail:
            "Offers B.A., B.Com., B.Sc., BCA, M.A., M.Com., and B.Ed. with January & July admission cycles and pan-India exam centres.",
        },
        {
          title: "2. DU School of Open Learning (DUSOL)",
          detail:
            "Ideal if you want a Delhi University degree (B.A., B.Com., M.A., M.Com., MBA) while preparing full-time for exams.",
        },
        {
          title: "3. NIOS (If 10th or 12th is pending)",
          detail:
            "Recognised national board under Ministry of Education; study material is free online and accepted by UPSC, SSC, and NDA/CDS.",
        },
      ],
      links: [
        { label: "IGNOU Official", url: "https://www.ignou.ac.in" },
        { label: "DU SOL Official", url: "https://sol.du.ac.in" },
        { label: "NIOS Official", url: "https://www.nios.ac.in" },
        { label: "Open Career Compass", url: "#/career", internal: true },
      ],
      followUps: [
        "Compare IGNOU vs DUSOL fees & cycles",
        "Best govt exam after 12th Arts?",
        "What can I do with B.Com and no money?",
      ],
    };
  }

  if (/no money|₹0|0 budget|free/.test(s)) {
    return {
      id: `${Date.now()}`,
      question: q,
      headline: "Zero-budget roadmap: free skills + fee-waived govt routes",
      summary: `Based on ${profile?.degree ? degreeLabel(profile.degree) : level.toUpperCase()} (age ${age}), you can start learning and building credentials today for ₹0 without paid coaching.`,
      steps: [
        {
          title: "1. Start a ₹0 government certificate today",
          detail:
            skills.map((k) => `${k.pathway.providerShort}: ${k.pathway.title.split(" - ")[0]}`).join(" · ") ||
            "SWAYAM & NPTEL offer free IIT/university courses; NAPS pays a monthly stipend while you learn.",
        },
        {
          title: "2. Target exams with high syllabus overlap",
          detail:
            matchingExams.map((e: ExamRoute) => `${e.title} (${e.org})`).join(", ") ||
            "SSC CGL, CHSL, and RRB NTPC share Quantitative Aptitude, Reasoning, English, and GK.",
        },
        {
          title: "3. Use official PYQs instead of paid test series",
          detail:
            "Download official previous year papers straight from UPSC, NTA, SSC, and GATE portals.",
        },
      ],
      links: [
        { label: "SWAYAM Free Courses", url: "https://swayam.gov.in" },
        { label: "NPTEL (IITs)", url: "https://nptel.ac.in" },
        { label: "NAPS Paid Apprenticeships", url: "https://www.apprenticeshipindia.gov.in" },
        { label: "Check Eligible Exams", url: "#/eligibility", internal: true },
      ],
      followUps: [
        "Build a 2-year backup plan",
        "Is IGNOU valid for UPSC and SSC?",
        "Show upcoming deadlines this week",
      ],
    };
  }

  if (/12th|arts|commerce|science|10th/.test(s)) {
    return {
      id: `${Date.now()}`,
      question: q,
      headline: `Top routes right after ${level.toUpperCase()}`,
      summary:
        "You don't have to wait 3 years for a degree to sit major central & state exams. You can stack 12th-level exams now while completing an open degree alongside.",
      steps: [
        {
          title: "1. Immediate 12th-level govt exams",
          detail:
            "SSC CHSL (LDC/DEO), SSC MTS, RRB NTPC (Undergraduate), UPSC NDA & NA (if age 16.5-19.5), and State Constable / Clerk drives.",
        },
        {
          title: "2. Parallel open degree (unlocks Graduate exams)",
          detail:
            degrees[0]
              ? `${degrees[0].pathway.title} (${degrees[0].pathway.cost}) lets you prep without daily college attendance.`
              : "Enroll in IGNOU or DUSOL B.A./B.Com. so you qualify for UPSC CSE, SSC CGL, and Banking PO in 3 years.",
        },
        {
          title: "3. Track deadlines without missing cut-offs",
          detail: upcoming.map((m) => `${m.displayTitle} (${fmtDate(m.date)})`).join(" · "),
        },
      ],
      links: [
        { label: "See 12th-level Exams", url: "#/eligibility", internal: true },
        { label: "Open Exam Calendar", url: "#/calendar", internal: true },
        { label: "IGNOU Official", url: "https://www.ignou.ac.in" },
      ],
      followUps: [
        "Is IGNOU valid for UPSC and SSC?",
        "What can I do with B.Com and no money?",
        "Build a 2-year backup plan",
      ],
    };
  }

  if (/backup|2 year|two year|plan|syllabus|overlap/.test(s)) {
    return {
      id: `${Date.now()}`,
      question: q,
      headline: "Your 2-year smart backup & exam-stacking plan",
      summary:
        "Instead of betting everything on one exam, pair one primary target with two high-overlap backup exams plus a recognised skill/degree.",
      steps: [
        {
          title: "Months 1-3: Lock your primary + backup pair",
          detail:
            "Pick one anchor exam (e.g. SSC CGL or IBPS PO) and pair it with 2 exams sharing 70%+ syllabus (e.g. SSC CHSL, RRB NTPC, SBI PO).",
        },
        {
          title: "Months 3-12: Add a zero-quit credential",
          detail:
            degrees[0]
              ? `${degrees[0].pathway.title} or a free SWAYAM/NPTEL certificate keeps your resume moving.`
              : "Use SWAYAM/NPTEL free certificates or NAPS apprenticeship for paid experience.",
        },
        {
          title: "Next upcoming deadlines on your board",
          detail: upcoming.map((m) => `${m.displayTitle} — ${fmtDate(m.date)} (${m.daysLeft}d left)`).join(" · "),
        },
      ],
      links: [
        { label: "Syllabus Overlap Radar", url: "#/eligibility?tab=overlap", internal: true },
        { label: "Open Calendar & Clashes", url: "#/calendar", internal: true },
        { label: "Career Compass", url: "#/career", internal: true },
      ],
      followUps: [
        "What can I do with B.Com and no money?",
        "Best govt exam after 12th Arts?",
        "Show upcoming deadlines this week",
      ],
    };
  }

  // Default personalized response using profile + live board data
  return {
    id: `${Date.now()}`,
    question: q,
    headline: `Personalized next steps for ${profile?.degree ? degreeLabel(profile.degree) : level.toUpperCase()}`,
    summary: `Matched against ${matchingExams.length} exam tracks, ${degrees.length} open-degree routes, and ${upcoming.length} upcoming deadlines (₹0, no login required).`,
    steps: [
      {
        title: "1. Best-fit exams right now",
        detail: matchingExams.map((e: ExamRoute) => `${e.title} (${e.org}, age ${e.ageMin}-${e.ageMax})`).join(" · "),
      },
      {
        title: "2. Next deadlines closing soon",
        detail: upcoming.map((m) => `${m.displayTitle} on ${fmtDate(m.date)} (${m.daysLeft}d left)`).join(" · "),
      },
      {
        title: "3. Free skill & degree upgrades",
        detail: [
          ...degrees.slice(0, 1).map((d) => d.pathway.title),
          ...skills.slice(0, 1).map((k) => k.pathway.title),
        ].join(" · "),
      },
    ],
    links: [
      { label: "Check My Eligibility", url: "#/eligibility", internal: true },
      { label: "Open Calendar", url: "#/calendar", internal: true },
      { label: "Career Compass", url: "#/career", internal: true },
      { label: "Exam News Feed", url: "#/sources", internal: true },
    ],
    followUps: [
      "What can I do with B.Com and no money?",
      "Best govt exam after 12th Arts?",
      "Is IGNOU valid for UPSC and SSC?",
      "Build a 2-year backup plan",
    ],
  };
}
