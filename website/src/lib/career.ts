/* Career Compass data.
   Every provider link points at the institution's own domain. Fees are only
   stated where the official source states them; otherwise we say so and link
   the official programme page. Last verified: 14 Dec 2026. */

import type { QualLevel } from "./degrees";

export const CAREER_VERIFIED_ON = "14 Dec 2026";

export type CareerMode = "Distance" | "Online" | "Regular" | "Free";

export type Pathway = {
  id: string;
  title: string;
  provider: string;
  providerShort: string;
  category: "exam" | "degree" | "open-school" | "skill" | "apprenticeship";
  modes: CareerMode[];
  entryLevels: QualLevel[];
  targetLevel: QualLevel;
  streams: ("arts" | "commerce" | "science" | "computer" | "engineering" | "medical" | "law" | "teaching" | "management" | "any")[];
  minAge?: number;
  maxAge?: number;
  duration: string;
  cost: string;
  costClass: "free" | "low" | "varies";
  why: string;
  officialUrl: string;
  admissionsUrl?: string;
  sourceLabel: string;
  verifiedOn: string;
  tags: string[];
  steps: string[];
  eligibilityNote: string;
};

export const PATHWAYS: Pathway[] = [
  /* --------------------------- Open schooling --------------------------- */
  {
    id: "nios-secondary",
    title: "NIOS Secondary - finish Class 10",
    provider: "National Institute of Open Schooling",
    providerShort: "NIOS",
    category: "open-school",
    modes: ["Distance", "Online"],
    entryLevels: ["10th"],
    targetLevel: "10th",
    streams: ["any"],
    minAge: 14,
    duration: "Up to 5 years (flexible)",
    cost: "₹1,560–₹2,340 for 5 subjects (category-dependent, official fee table)",
    costClass: "low",
    why: "A recognised Class 10 certificate without attending a regular school. It unlocks SSC GD, RRB Group D, ITI and further open schooling.",
    officialUrl: "https://www.nios.ac.in/",
    admissionsUrl: "https://www.nios.ac.in/student-information-section/admission-procedure.aspx",
    sourceLabel: "NIOS admission procedure & fee table",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["No 10th yet", "Work while studying", "Low cost"],
    steps: [
      "Check the current NIOS admission notification and your nearest study centre.",
      "Register online with a valid Class 8 / self-certificate and age proof.",
      "Pick 5 subjects; keep the fee receipt and enrolment number safe.",
    ],
    eligibilityNote: "Class 8 pass or a self-certificate; 14 years by the cut-off. Confirm on NIOS.",
  },
  {
    id: "nios-senior",
    title: "NIOS Senior Secondary - finish Class 12",
    provider: "National Institute of Open Schooling",
    providerShort: "NIOS",
    category: "open-school",
    modes: ["Distance", "Online"],
    entryLevels: ["12th", "10th"],
    targetLevel: "12th",
    streams: ["any"],
    minAge: 15,
    duration: "Up to 5 years (flexible)",
    cost: "₹1,690–₹2,600 for 5 subjects (category-dependent, official fee table)",
    costClass: "low",
    why: "The fastest official route to a 12th certificate if you left school early. It opens SSC CHSL, NDA (within the age window), CUET and UG degrees.",
    officialUrl: "https://www.nios.ac.in/",
    admissionsUrl: "https://www.nios.ac.in/student-information-section/admission-procedure.aspx",
    sourceLabel: "NIOS admission procedure & fee table",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["After 10th", "Low cost", "Flexible"],
    steps: [
      "Keep your Class 10 marksheet and age proof ready.",
      "Choose a stream that matches your target degree or exam.",
      "Register on NIOS, then track exam dates on the student portal.",
    ],
    eligibilityNote: "A recognised Class 10 certificate is required; minimum age 15. Confirm the current cut-off.",
  },

  /* ------------------------------- IGNOU -------------------------------- */
  {
    id: "ignou-ug",
    title: "IGNOU Bachelor's - B.A. / B.Com. / B.Sc. / BCA / BBA",
    provider: "Indira Gandhi National Open University",
    providerShort: "IGNOU",
    category: "degree",
    modes: ["Distance", "Online"],
    entryLevels: ["12th", "10th"],
    targetLevel: "graduate",
    streams: ["any"],
    minAge: 18,
    duration: "3–4 years (programme-dependent)",
    cost: "Programme-wise official fee; generous ODL pricing",
    costClass: "low",
    why: "A UGC-recognised open degree you can complete while working or preparing. Degrees are treated as equivalent to conventional-mode degrees under UGC's ODL rules.",
    officialUrl: "https://www.ignou.ac.in/",
    admissionsUrl: "https://ignouadmission.samarth.edu.in/",
    sourceLabel: "IGNOU Common Prospectus Jan/July 2026",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["UGC-DEB", "Work while studying", "Any stream"],
    steps: [
      "Choose the programme and read its eligibility page in the current prospectus.",
      "Apply through the IGNOU Samarth admission portal for the active cycle.",
      "Register on the student portal and create your ABC account after confirmation.",
    ],
    eligibilityNote: "Usually 12th pass for UG; some programmes have specific subject requirements. Always check the programme page.",
  },
  {
    id: "ignou-pg",
    title: "IGNOU Master's - M.A. / M.Com. / M.Sc. / MCA",
    provider: "Indira Gandhi National Open University",
    providerShort: "IGNOU",
    category: "degree",
    modes: ["Distance", "Online"],
    entryLevels: ["graduate", "postgrad"],
    targetLevel: "postgrad",
    streams: ["any"],
    duration: "2 years (programme-dependent)",
    cost: "Programme-wise official fee; check prospectus",
    costClass: "low",
    why: "A recognised postgraduate degree for UGC NET, teaching, state PSC and promotion routes - without quitting your job.",
    officialUrl: "https://www.ignou.ac.in/",
    admissionsUrl: "https://ignouadmission.samarth.edu.in/",
    sourceLabel: "IGNOU Common Prospectus Jan/July 2026",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["UGC NET route", "Working professionals", "UGC-DEB"],
    steps: [
      "Check whether your target exam needs a PG degree or just a bachelor's.",
      "Pick a subject that matches your NET/PSC subject code.",
      "Apply in the active January or July cycle.",
    ],
    eligibilityNote: "Bachelor's degree; some programmes require a relevant subject or minimum marks. Verify the prospectus.",
  },
  {
    id: "ignou-bed",
    title: "IGNOU B.Ed. - teaching qualification",
    provider: "Indira Gandhi National Open University",
    providerShort: "IGNOU",
    category: "degree",
    modes: ["Distance"],
    entryLevels: ["graduate"],
    targetLevel: "postgrad",
    streams: ["any"],
    duration: "2 years",
    cost: "Check the official B.Ed. notification",
    costClass: "low",
    why: "B.Ed. is the professional qualification for teaching at secondary level and a prerequisite for many TET/CTET teaching posts.",
    officialUrl: "https://www.ignou.ac.in/",
    admissionsUrl: "https://ignouadmission.samarth.edu.in/",
    sourceLabel: "IGNOU RC admission guidance, July 2026",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Teaching", "Entrance test", "January cycle"],
    steps: [
      "Check the B.Ed. entrance notification before applying.",
      "Confirm your UG marks and teaching-subject combination.",
      "Watch the January cycle specifically - IGNOU B.Ed. is not offered in every session.",
    ],
    eligibilityNote: "IGNOU B.Ed. admission is through an entrance test and is offered in the January session only (per IGNOU regional admission guidance). Verify the current notification.",
  },
  {
    id: "ignou-phd",
    title: "IGNOU Ph.D. - research route",
    provider: "Indira Gandhi National Open University",
    providerShort: "IGNOU",
    category: "degree",
    modes: ["Distance", "Regular"],
    entryLevels: ["postgrad"],
    targetLevel: "postgrad",
    streams: ["any"],
    duration: "As per UGC Ph.D. regulations",
    cost: "Application fee and programme fee vary; see official brochure",
    costClass: "varies",
    why: "For a research or academic career. UGC NET-JRF holders may be exempt from the entrance test; others take the university test and interview.",
    officialUrl: "https://www.ignou.ac.in/",
    admissionsUrl: "https://ignou-phd.samarth.edu.in/",
    sourceLabel: "IGNOU Ph.D. admission brochure 2026",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Research", "UGC NET-JRF", "Academic"],
    steps: [
      "Read the discipline-wise seat and eligibility annexure.",
      "Check whether your NET category exempts you from the entrance test.",
      "Prepare a short research idea before the interview.",
    ],
    eligibilityNote: "A master's degree with at least 55% (relaxation rules apply); selection includes an interview. Verify the current brochure.",
  },

  /* ------------------------------- DUSOL -------------------------------- */
  {
    id: "dusol-ug",
    title: "DUSOL B.A. / B.Com. / BBA / BMS",
    provider: "School of Open Learning, University of Delhi",
    providerShort: "DUSOL",
    category: "degree",
    modes: ["Distance"],
    entryLevels: ["12th"],
    targetLevel: "graduate",
    streams: ["arts", "commerce", "management"],
    duration: "3–4 years (NEP/CBCS)",
    cost: "₹7,820–₹18,370 annual programme fee (2026 official FAQ)",
    costClass: "low",
    why: "A University of Delhi degree through distance learning, with the same Delhi University syllabus. Popular for UPSC/SSC preparation and a recognised bachelor's degree.",
    officialUrl: "https://sol.du.ac.in/",
    admissionsUrl: "https://sol.du.ac.in/",
    sourceLabel: "DUSOL official admissions FAQ & UG prospectus",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Delhi University", "Distance", "UPSC prep"],
    steps: [
      "Check the current UG prospectus and programme-specific cutoff.",
      "Apply online on the SOL admission portal and upload documents.",
      "Download the fee receipt and identity card after approval.",
    ],
    eligibilityNote: "Class 12 pass; B.Com (Hons) / BBA / BMS usually need 45% aggregate (OBC 40.5%, SC/ST/PwBD pass). Verify the current prospectus.",
  },
  {
    id: "dusol-pg",
    title: "DUSOL M.A. / M.Com. / MBA / BLISc",
    provider: "School of Open Learning, University of Delhi",
    providerShort: "DUSOL",
    category: "degree",
    modes: ["Distance"],
    entryLevels: ["graduate", "postgrad"],
    targetLevel: "postgrad",
    streams: ["arts", "commerce", "management"],
    duration: "2 years (programme-dependent)",
    cost: "Official PG fee varies by programme; see SOL prospectus",
    costClass: "low",
    why: "A Delhi University master's from home - useful for UGC NET, teaching, PSC and career progression.",
    officialUrl: "https://sol.du.ac.in/",
    admissionsUrl: "https://sol.du.ac.in/",
    sourceLabel: "DUSOL official PG admissions page",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Delhi University", "Working professionals", "UGC NET"],
    steps: [
      "Read the PG programme-specific eligibility and marks requirement.",
      "Register on the SOL PG portal in the active admission cycle.",
      "Confirm the programme is currently open; admissions close on announced dates.",
    ],
    eligibilityNote: "Bachelor's degree with programme-specific marks (often 50%; 45% for reserved categories). Verify the current PG prospectus.",
  },
  {
    id: "dusol-bsc-cs",
    title: "DUSOL B.Sc. (Hons) Computer Science",
    provider: "School of Open Learning, University of Delhi",
    providerShort: "DUSOL",
    category: "degree",
    modes: ["Distance"],
    entryLevels: ["12th"],
    targetLevel: "graduate",
    streams: ["science", "computer"],
    duration: "3–4 years (NEP/CBCS)",
    cost: "See the official UG prospectus for the current programme fee",
    costClass: "low",
    why: "A computer-science bachelor's for tech jobs, BCA-equivalent pathways and government IT posts, studied at a distance.",
    officialUrl: "https://sol.du.ac.in/",
    admissionsUrl: "https://sol.du.ac.in/",
    sourceLabel: "DUSOL programmes offered 2026–27",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Computer Science", "Distance", "Delhi University"],
    steps: [
      "Check the Class 12 subject and marks requirements.",
      "Apply only through the official SOL admission portal.",
      "Keep the practical/lab instructions for your study centre.",
    ],
    eligibilityNote: "Class 12 with the subjects required for the CS programme; confirm the current programme page.",
  },

  /* --------------------- State open universities ------------------------ */
  {
    id: "nsou",
    title: "NSOU UG & PG - West Bengal open degree",
    provider: "Netaji Subhas Open University",
    providerShort: "NSOU",
    category: "degree",
    modes: ["Distance", "Online"],
    entryLevels: ["12th", "graduate"],
    targetLevel: "graduate",
    streams: ["any"],
    duration: "3–4 years UG; 2 years PG",
    cost: "Programme fee is listed in each admission notification",
    costClass: "low",
    why: "A UGC-DEB recognised state open university for learners in West Bengal, with UG and PG programmes and a July admission cycle.",
    officialUrl: "https://www.wbnsou.ac.in/",
    admissionsUrl: "https://www.wbnsou.ac.in/student_zone/admissions/",
    sourceLabel: "NSOU admission notifications 2026–27",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["West Bengal", "UGC-DEB", "State open university"],
    steps: [
      "Create your DEB ID on the UGC-DEB portal before applying.",
      "Read the current UG/PG admission notification on NSOU.",
      "Complete all online steps and verify your DEB ID before the last date.",
    ],
    eligibilityNote: "Programme-specific; a UGC-DEB ID is mandatory. Verify the current NSOU notification.",
  },
  {
    id: "baou",
    title: "BAOU UG & PG - Gujarat open degree",
    provider: "Dr. Babasaheb Ambedkar Open University",
    providerShort: "BAOU",
    category: "degree",
    modes: ["Distance", "Online"],
    entryLevels: ["12th", "graduate"],
    targetLevel: "graduate",
    streams: ["any"],
    duration: "3–4 years UG; 2 years PG",
    cost: "Programme-wise fee on the official admission portal",
    costClass: "low",
    why: "A Gujarat state open university recognised by UGC-DEB with ODL and online programmes, useful for learners who need a flexible degree.",
    officialUrl: "https://baou.edu.in/",
    admissionsUrl: "https://admission.baou.edu.in/",
    sourceLabel: "BAOU official admission portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Gujarat", "UGC-DEB", "State open university"],
    steps: [
      "Check whether your programme is ODL or online.",
      "Keep your ABC ID and DEB ID ready - the portal asks for both.",
      "Apply on the official BAOU admission portal only.",
    ],
    eligibilityNote: "Programme-specific; the university asks for ABC and DEB IDs. Verify the current programme page.",
  },
  {
    id: "braou",
    title: "BRAOU UG & PG - Telangana open degree",
    provider: "Dr. B.R. Ambedkar Open University",
    providerShort: "BRAOU",
    category: "degree",
    modes: ["Distance"],
    entryLevels: ["12th", "graduate"],
    targetLevel: "graduate",
    streams: ["any"],
    duration: "3 years UG; 2 years PG",
    cost: "Programme-wise fee on the official admission portal",
    costClass: "low",
    why: "Telangana's state open university, with ODL UG/PG programmes and study centres across the state.",
    officialUrl: "https://braou.ac.in/",
    admissionsUrl: "https://online.braou.ac.in/",
    sourceLabel: "BRAOU official online admissions portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Telangana", "UGC-DEB", "State open university"],
    steps: [
      "Read the current ODL/Online admission notification.",
      "Register online and keep your application number.",
      "Confirm the study-centre and exam schedule on the student portal.",
    ],
    eligibilityNote: "Programme-specific. Verify the current admission notification on the official BRAOU portal.",
  },
  {
    id: "tnou",
    title: "TNOU UG & PG - Tamil Nadu open degree",
    provider: "Tamil Nadu Open University",
    providerShort: "TNOU",
    category: "degree",
    modes: ["Distance", "Online"],
    entryLevels: ["12th", "graduate"],
    targetLevel: "graduate",
    streams: ["any"],
    duration: "3–4 years UG; 2 years PG",
    cost: "Programme-wise fee on the official e-portal",
    costClass: "low",
    why: "A NAAC A+ state open university in Tamil Nadu with UGC-DEB recognised UG and PG programmes.",
    officialUrl: "https://tnou.ac.in/",
    admissionsUrl: "https://tnouportal.in/",
    sourceLabel: "TNOU official website & e-portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Tamil Nadu", "UGC-DEB", "State open university"],
    steps: [
      "Use only the official TNOU website and e-portal for admissions.",
      "Check the programme-specific eligibility and fee.",
      "Keep your assignment and exam dates from the academic planner.",
    ],
    eligibilityNote: "Programme-specific. TNOU advises learners to use only its official website and e-portal.",
  },

  /* ----------------------------- Free skills --------------------------- */
  {
    id: "nptel",
    title: "NPTEL free courses - engineering, science, management",
    provider: "IITs & IISc via NPTEL",
    providerShort: "NPTEL",
    category: "skill",
    modes: ["Free", "Online"],
    entryLevels: ["12th", "iti_diploma", "graduate", "postgrad"],
    targetLevel: "postgrad",
    streams: ["engineering", "science", "computer", "management", "any"],
    duration: "4–12 weeks",
    cost: "Free to learn; optional proctored exam has a fee",
    costClass: "free",
    why: "IIT/IISc-designed courses that build a real skill and can strengthen a PSU/engineering or campus application. Learning itself is free.",
    officialUrl: "https://nptel.ac.in/",
    sourceLabel: "NPTEL official course portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Free", "IIT courses", "Engineering"],
    steps: [
      "Pick a course that matches your target exam's technical syllabus.",
      "Watch the lectures and complete assignments free of cost.",
      "Only pay if you want the optional proctored certification exam.",
    ],
    eligibilityNote: "Open to learners; some advanced courses expect prior subject knowledge.",
  },
  {
    id: "swayam",
    title: "SWAYAM - free courses from Indian universities",
    provider: "Ministry of Education, Government of India",
    providerShort: "SWAYAM",
    category: "skill",
    modes: ["Free", "Online"],
    entryLevels: ["12th", "iti_diploma", "graduate", "postgrad"],
    targetLevel: "postgrad",
    streams: ["any"],
    duration: "4–12 weeks",
    cost: "Free course access; optional certification fee",
    costClass: "free",
    why: "Government-run MOOC platform with school, UG and PG courses. A zero-cost way to test a subject before committing to a degree.",
    officialUrl: "https://swayam.gov.in/",
    sourceLabel: "SWAYAM official portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Free", "Government", "Any stream"],
    steps: [
      "Create a SWAYAM account with your email.",
      "Choose a course and check the assessment dates.",
      "Use the course to build a portfolio or prepare for a degree.",
    ],
    eligibilityNote: "Varies by course; most are open to all learners.",
  },
  {
    id: "skill-india",
    title: "Skill India Digital Hub - short vocational courses",
    provider: "Ministry of Skill Development & Entrepreneurship",
    providerShort: "Skill India",
    category: "skill",
    modes: ["Free", "Online"],
    entryLevels: ["10th", "12th", "iti_diploma", "graduate", "postgrad"],
    targetLevel: "graduate",
    streams: ["any"],
    duration: "Hours to a few months",
    cost: "Free courses and resources",
    costClass: "free",
    why: "Government-backed short courses, digital skills and job-readiness modules. Useful while you prepare for a bigger exam.",
    officialUrl: "https://www.skillindiadigital.gov.in/",
    sourceLabel: "Skill India Digital Hub official portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Free", "Government", "Short course"],
    steps: [
      "Register on the Skill India Digital Hub.",
      "Search courses linked to the job role you want.",
      "Download completion certificates you earn; never pay an agent.",
    ],
    eligibilityNote: "Open to Indian learners; course-specific requirements may apply.",
  },
  {
    id: "naps",
    title: "NAPS apprenticeship - earn while you learn",
    provider: "Ministry of Skill Development & Entrepreneurship",
    providerShort: "NAPS",
    category: "apprenticeship",
    modes: ["Regular", "Free"],
    entryLevels: ["10th", "12th", "iti_diploma", "graduate"],
    targetLevel: "graduate",
    streams: ["any"],
    minAge: 18,
    duration: "6 months – 3 years",
    cost: "No tuition fee; apprentices receive a stipend",
    costClass: "free",
    why: "A government-backed apprenticeship gives real work experience and a stipend. It is a strong backup while you prepare for exams.",
    officialUrl: "https://www.apprenticeshipindia.gov.in/",
    sourceLabel: "National Apprenticeship Promotion Scheme portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Stipend", "Work experience", "Backup plan"],
    steps: [
      "Create a candidate account on the official NAPS portal.",
      "Shortlist establishments near you and check the stipend.",
      "Never pay a registration or training fee to an intermediary.",
    ],
    eligibilityNote: "Usually 18+ and a minimum education level; establishment-specific requirements apply.",
  },
  {
    id: "pmkvy",
    title: "PMKVY short-term skill certification",
    provider: "Skill India / NSDC",
    providerShort: "PMKVY",
    category: "skill",
    modes: ["Regular", "Free"],
    entryLevels: ["10th", "12th", "iti_diploma", "graduate"],
    targetLevel: "graduate",
    streams: ["any"],
    minAge: 15,
    duration: "Short-term training + assessment",
    cost: "Free under the scheme for eligible candidates",
    costClass: "free",
    why: "Short, job-focused training with a recognised skill certificate. Useful if you need a quick employable skill alongside studies.",
    officialUrl: "https://www.pmkvyofficial.org/",
    sourceLabel: "PMKVY official portal",
    verifiedOn: CAREER_VERIFIED_ON,
    tags: ["Free", "Skill certificate", "Quick start"],
    steps: [
      "Find an empanelled training centre through the official portal.",
      "Check the course, batch dates and assessment fee coverage.",
      "Do not pay any agent for a government scheme enrolment.",
    ],
    eligibilityNote: "Scheme eligibility and age vary by job role; confirm at the official centre/portal.",
  },
];

export const PROVIDER_BY_ID = new Map(PATHWAYS.map((p) => [p.id, p]));

export const PATHWAY_CATEGORY_LABEL: Record<Pathway["category"], string> = {
  "open-school": "Open schooling",
  degree: "Open degrees",
  skill: "Free skills",
  apprenticeship: "Apprenticeships",
  exam: "Exams",
};

export type CareerGoal = "govt" | "degree" | "skill" | "private";
export type Budget = "zero" | "low" | "any";

export type CareerInput = {
  level: QualLevel;
  stream: string;
  age: number;
  category: string;
  state: string;
  goal: CareerGoal;
  budget: Budget;
  mode: "any" | "distance" | "online" | "regular";
};

export type ScoredPathway = {
  pathway: Pathway;
  fit: number;
  reasons: string[];
};

function modeAllowed(p: Pathway, mode: CareerInput["mode"]): boolean {
  if (mode === "any") return true;
  if (mode === "distance") return p.modes.includes("Distance");
  if (mode === "online") return p.modes.includes("Online");
  return p.modes.includes("Regular");
}

export function scorePathways(input: CareerInput): ScoredPathway[] {
  return PATHWAYS.filter((p) => {
    if (!p.entryLevels.includes(input.level)) return false;
    if (!p.streams.includes("any") && !p.streams.includes(input.stream as Pathway["streams"][number])) return false;
    if (p.minAge !== undefined && input.age < p.minAge) return false;
    if (p.maxAge !== undefined && input.age > p.maxAge) return false;
    if (input.budget === "zero" && p.costClass !== "free") return false;
    if (input.budget === "low" && p.costClass === "varies") return false;
    if (input.goal === "skill" && !["skill", "apprenticeship"].includes(p.category)) return false;
    if (!modeAllowed(p, input.mode)) return false;
    return true;
  })
    .map((p) => {
      const reasons: string[] = [];
      let fit = 54;
      if (p.costClass === "free") {
        fit += 16;
        reasons.push("Zero-cost to start");
      } else if (p.costClass === "low") {
        fit += 10;
        reasons.push("Low-cost official route");
      }
      if (p.entryLevels.includes(input.level)) fit += 8;
      if (p.streams.includes(input.stream as Pathway["streams"][number])) {
        fit += 12;
        reasons.push("Matches your stream");
      }
      if (input.goal === "govt" && p.category !== "skill") {
        fit += 4;
        reasons.push("Strengthens a govt-exam plan");
      }
      if (input.goal === "degree" && p.category === "degree") fit += 8;
      if (input.goal === "skill" && p.category === "skill") fit += 10;
      if (input.mode === "distance" && p.modes.includes("Distance")) fit += 4;
      return { pathway: p, fit: Math.min(96, fit), reasons };
    })
    .sort((a, b) => b.fit - a.fit);
}

/* Exam ladders are generated from the verified board data plus stable
   eligibility windows. Cycle dates always come from the live milestone data. */

export type ExamRoute = {
  familyId: string;
  title: string;
  org: string;
  officialUrl: string;
  levels: QualLevel[];
  ageMin: number;
  ageMax: number | null;
  noCategoryRelaxation?: boolean;
  why: string;
  streams: string[];
};

export const EXAM_LADDER: ExamRoute[] = [
  {
    familyId: "ssc-gd",
    title: "SSC GD Constable",
    org: "SSC",
    officialUrl: "https://ssc.gov.in/",
    levels: ["10th", "12th", "iti_diploma"],
    ageMin: 18,
    ageMax: 23,
    why: "A 10th-pass entry into CAPF constable roles. Physical standards apply.",
    streams: ["any"],
  },
  {
    familyId: "rrb-ntpc",
    title: "RRB NTPC",
    org: "Indian Railways",
    officialUrl: "https://rrbapply.gov.in/",
    levels: ["12th", "graduate"],
    ageMin: 18,
    ageMax: 33,
    why: "Railway clerical and graduate posts with a broad qualification window.",
    streams: ["any"],
  },
  {
    familyId: "ssc-chsl",
    title: "SSC CHSL",
    org: "SSC",
    officialUrl: "https://ssc.gov.in/",
    levels: ["12th"],
    ageMin: 18,
    ageMax: 27,
    why: "A 12th-pass route into central government clerical and data-entry posts.",
    streams: ["any"],
  },
  {
    familyId: "ssc-cgl",
    title: "SSC CGL",
    org: "SSC",
    officialUrl: "https://ssc.gov.in/",
    levels: ["graduate", "postgrad"],
    ageMin: 18,
    ageMax: 32,
    why: "The broadest graduate-level central government recruitment ladder.",
    streams: ["any"],
  },
  {
    familyId: "ibps-po",
    title: "IBPS PO / Bank Officer",
    org: "IBPS",
    officialUrl: "https://www.ibps.in/",
    levels: ["graduate", "postgrad"],
    ageMin: 20,
    ageMax: 30,
    why: "Public-sector bank officer roles; a graduate degree is the main gate.",
    streams: ["any"],
  },
  {
    familyId: "upsc-cse",
    title: "UPSC Civil Services",
    org: "UPSC",
    officialUrl: "https://upsc.gov.in/",
    levels: ["graduate", "postgrad"],
    ageMin: 21,
    ageMax: 32,
    why: "The highest-ceiling graduate exam in India; age relaxations apply.",
    streams: ["any"],
  },
  {
    familyId: "upsc-capf",
    title: "UPSC CAPF Assistant Commandant",
    org: "UPSC",
    officialUrl: "https://upsc.gov.in/",
    levels: ["graduate"],
    ageMin: 20,
    ageMax: 25,
    why: "A graduate route to a gazetted paramilitary officer role.",
    streams: ["any"],
  },
  {
    familyId: "gate",
    title: "GATE",
    org: "IIT Madras",
    officialUrl: "https://gate2027.iitm.ac.in/",
    levels: ["graduate", "postgrad"],
    ageMin: 18,
    ageMax: null,
    why: "M.Tech admissions plus PSU recruitment; a strong option for engineering and science graduates.",
    streams: ["engineering", "science", "computer"],
  },
  {
    familyId: "ugc-net",
    title: "UGC NET",
    org: "NTA",
    officialUrl: "https://ugcnet.nta.ac.in/",
    levels: ["postgrad"],
    ageMin: 21,
    ageMax: null,
    why: "Assistant Professor eligibility and JRF funding; requires a master's degree.",
    streams: ["any"],
  },
  {
    familyId: "jee-main",
    title: "JEE (Main)",
    org: "NTA",
    officialUrl: "https://jeemain.nta.nic.in/",
    levels: ["12th"],
    ageMin: 16,
    ageMax: null,
    why: "The national engineering entrance for NITs, IIITs and GFTIs.",
    streams: ["science"],
  },
  {
    familyId: "neet-ug",
    title: "NEET (UG)",
    org: "NTA",
    officialUrl: "https://neet.nta.nic.in/",
    levels: ["12th"],
    ageMin: 17,
    ageMax: null,
    why: "The medical entrance for MBBS/BDS and allied health courses.",
    streams: ["science"],
  },
];

export function examAgeWindow(route: ExamRoute, relaxation: number): [number, number | null] {
  if (route.ageMax === null) return [route.ageMin, null];
  const relax = route.noCategoryRelaxation ? 0 : relaxation;
  return [route.ageMin, route.ageMax + relax];
}
