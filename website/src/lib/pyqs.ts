export type PyqCategory =
  | "govt"
  | "stem"
  | "school"
  | "college"
  | "tools";

export interface PyqResource {
  id: string;
  title: string;
  category: PyqCategory;
  kind: "official" | "community" | "index";
  coverage: string;
  url: string;
  officialDomain?: string;
  caveat?: string;
  tags: string[];
}

export const PYQ_LEGAL_NOTICE =
  "JobDedo does not host, mirror, or redistribute copyrighted question papers. Official PDFs belong to UPSC, NTA, SSC, CBSE, IITs, ICAI, and state commissions. Open-source community repositories and index sites are linked strictly for personal, non-commercial study.";

export const PYQ_RESOURCES: PyqResource[] = [
  // 1. Official Government & Conducting Body Archives (Primary Legal Sources)
  {
    id: "upsc-official",
    title: "UPSC Official Question Papers Archive",
    category: "govt",
    kind: "official",
    coverage: "CSE (IAS), CDS, NDA, CAPF (AC), ESE, CMS, IFS & more",
    url: "https://upsc.gov.in/examinations/previous-question-papers",
    officialDomain: "upsc.gov.in",
    tags: ["upsc", "cse", "ias", "cds", "nda", "capf", "ese", "central"],
  },
  {
    id: "nta-official",
    title: "NTA Official Downloads (JEE, NEET, CUET, UGC NET)",
    category: "stem",
    kind: "official",
    coverage: "JEE Main, NEET UG, CUET UG/PG, UGC NET & CSIR NET",
    url: "https://www.nta.ac.in/Downloads",
    officialDomain: "nta.ac.in",
    tags: ["nta", "jee", "neet", "cuet", "ugc", "net", "teaching", "medical", "engineering"],
  },
  {
    id: "gate-official",
    title: "GATE Official Question Paper Archives",
    category: "stem",
    kind: "official",
    coverage: "All GATE branches (CS, EC, EE, ME, CE, DA) with official keys",
    url: "https://gate.iitk.ac.in/gate_archives.html",
    officialDomain: "iitk.ac.in",
    tags: ["gate", "psu", "engineering"],
  },
  {
    id: "ssc-official",
    title: "SSC Official Portal (CGL, CHSL, CPO, MTS, GD, JE)",
    category: "govt",
    kind: "official",
    coverage: "Official notices, answer keys & candidate response sheets",
    url: "https://ssc.gov.in",
    officialDomain: "ssc.gov.in",
    tags: ["ssc", "cgl", "chsl", "cpo", "mts", "gd", "je"],
  },
  {
    id: "icai-official",
    title: "ICAI CA Question Papers Archive",
    category: "govt",
    kind: "official",
    coverage: "CA Foundation, Intermediate & Final official papers",
    url: "https://www.icai.org/post/question-papers",
    officialDomain: "icai.org",
    tags: ["ca", "icai", "commerce", "banking"],
  },
  {
    id: "tnpsc-official",
    title: "TNPSC Official Portal (Tamil Nadu PSC)",
    category: "govt",
    kind: "official",
    coverage: "TNPSC Group 1, 2, 4 & VAO official question papers and keys",
    url: "https://www.tnpsc.gov.in",
    officialDomain: "tnpsc.gov.in",
    tags: ["tnpsc", "state", "psc"],
  },
  {
    id: "cbse-official",
    title: "CBSE Academic Official Papers & Marking Schemes",
    category: "school",
    kind: "official",
    coverage: "Class 10 & Class 12 board papers, SQPs & official marking schemes",
    url: "https://cbseacademic.nic.in",
    officialDomain: "cbseacademic.nic.in",
    tags: ["cbse", "class 10", "class 12", "school"],
  },

  // 2. Multi-Exam Open-Source Collections & Official Indexes
  {
    id: "awesome-indian-exams",
    title: "lakhidas168-ship-it/awesome-indian-exams",
    category: "tools",
    kind: "index",
    coverage: "Curated index of official PYQ archives (UPSC, SSC, GATE, NTA, MPSC, TNPSC, UPPSC) + JoSAA/MCC",
    url: "https://github.com/lakhidas168-ship-it/awesome-indian-exams",
    tags: ["upsc", "ssc", "gate", "nta", "mpsc", "tnpsc", "uppsc"],
  },
  {
    id: "futureself-pyqs",
    title: "Bhavishaya789/futureself-pyqs",
    category: "tools",
    kind: "community",
    coverage: "50+ exams (2000-2026) with Python downloader pulling from official sites (JEE, NEET, UPSC, SSC, CBSE, CA, Banking)",
    url: "https://github.com/Bhavishaya789/futureself-pyqs",
    caveat: "Personal, non-commercial study only. Full pull is 10-50 GB.",
    tags: ["upsc", "ssc", "jee", "neet", "cbse", "ca", "banking"],
  },
  {
    id: "pyqverse",
    title: "akarshdpandey-lgtm/PYQVerse",
    category: "govt",
    kind: "community",
    coverage: "14,185 questions across 65 Indian exams (1988-2026): GATE, JEE, NEET, UPSC, SSC, Railway, Banking, Police & Defence, State PSCs",
    url: "https://github.com/akarshdpandey-lgtm/PYQVerse",
    caveat: "Banking/police/defence items are memory-based reconstructions where bodies do not release papers.",
    tags: ["upsc", "ssc", "railway", "banking", "police_defence", "gate", "jee", "neet", "state"],
  },
  {
    id: "free-pyq-resources",
    title: "darthvadersuncle-blip/free-pyq-resources",
    category: "stem",
    kind: "community",
    coverage: "JEE Main/Advanced, GATE (CS/EC/EE/ME/CE), NEET UG, SSC (CGL/CHSL/CPO/MTS), IAT (2006-2026)",
    url: "https://github.com/darthvadersuncle-blip/free-pyq-resources",
    caveat: "Personal study only; question counts include chapter-wise derived items.",
    tags: ["jee", "gate", "neet", "ssc", "iat", "engineering", "medical"],
  },
  {
    id: "pyq-radar",
    title: "PYQ-Radar (UPSC, SSC & State PSCs)",
    category: "govt",
    kind: "community",
    coverage: "UPSC, SSC and State PSC PYQs organized by state, exam, subject and topic",
    url: "https://github.com/PYQ-Radar/pyq-radar.github.io",
    tags: ["upsc", "ssc", "state", "psc"],
  },

  // 3. Exam-Specific Repositories
  {
    id: "gate-cs-pyq",
    title: "SathiyarajS/gate-pyq (GATE CS)",
    category: "stem",
    kind: "community",
    coverage: "3,406 questions from 46 GATE CS papers (1991-2026) with official-key verification",
    url: "https://github.com/SathiyarajS/gate-pyq",
    tags: ["gate", "cs", "engineering"],
  },
  {
    id: "gate-10-years",
    title: "sanny1724/GATE--PYQS-LAST-10-YEARS",
    category: "stem",
    kind: "community",
    coverage: "Subject-wise GATE PDFs, 895 questions (2016-2025)",
    url: "https://github.com/sanny1724/GATE--PYQS-LAST-10-YEARS",
    tags: ["gate", "engineering"],
  },
  {
    id: "pyq-ent",
    title: "ihjas-ahammed/pyq_ent (GATE DA, JAM, CUSAT, Kerala SET)",
    category: "stem",
    kind: "community",
    coverage: "194 PDFs with official keys and syllabi; IIT JAM Physics/Maths (2012-2025)",
    url: "https://github.com/ihjas-ahammed/pyq_ent",
    tags: ["gate", "jam", "set", "teaching", "engineering"],
  },
  {
    id: "mpsc-pyq",
    title: "omwaman1/mpsc-previous-year-question-papers-and-syllabus",
    category: "govt",
    kind: "community",
    coverage: "MPSC Maharashtra (2010-2026) papers with Set A/B/C/D keys",
    url: "https://github.com/omwaman1/mpsc-previous-year-question-papers-and-syllabus",
    tags: ["mpsc", "state", "psc"],
  },
  {
    id: "assam-pyq",
    title: "axomrank/assam-exam-pyq",
    category: "govt",
    kind: "community",
    coverage: "Assam recruitment (ADRE, APSC CCE, TET, Police, DME): 2,398 questions + keys",
    url: "https://github.com/axomrank/assam-exam-pyq",
    tags: ["assam", "apsc", "tet", "police_defence", "state"],
  },

  // 4. School Boards (CBSE / ICSE)
  {
    id: "openboards-cbse10",
    title: "meoponly/OpenBoards (CBSE Class 10)",
    category: "school",
    kind: "community",
    coverage: "783 CBSE Class 10 papers across 7 subjects",
    url: "https://github.com/meoponly/OpenBoards",
    tags: ["cbse", "class 10", "school"],
  },
  {
    id: "cbse-12-archive",
    title: "CodingWorldDivyansh/CBSE-Unofficial-Archive (Class 12)",
    category: "school",
    kind: "community",
    coverage: "1,717 CBSE Class 12 PDFs (papers, marking schemes, sample papers, 2015-2025)",
    url: "https://github.com/CodingWorldDivyansh/CBSE-Unofficial-Archive",
    tags: ["cbse", "class 12", "school"],
  },
  {
    id: "cbse-ms-downloader",
    title: "nazeeha-kb/CBSE-PYQs-MS-Downloader",
    category: "school",
    kind: "community",
    coverage: "Pulls fresh CBSE papers and marking schemes straight from cbseacademic.nic.in",
    url: "https://github.com/nazeeha-kb/CBSE-PYQs-MS-Downloader",
    tags: ["cbse", "school"],
  },
  {
    id: "icse-10-materials",
    title: "icse-cbse-10-12/icse-class-10-materials",
    category: "school",
    kind: "index",
    coverage: "Curated link index for ICSE Class 10 study materials",
    url: "https://github.com/icse-cbse-10-12/icse-class-10-materials",
    tags: ["icse", "school"],
  },

  // 5. College / B.Tech Semester PYQs
  {
    id: "pyqfort",
    title: "Saumy1905/PYQFort (NITs, IIITs, DU, Anna, VIT, KIIT)",
    category: "college",
    kind: "community",
    coverage: "30+ colleges organized by branch, semester, and subject",
    url: "https://github.com/Saumy1905/PYQFort",
    tags: ["btech", "college", "nit", "iiit", "du"],
  },
  {
    id: "pyqhub-nitk",
    title: "vinayakvs27/pyqhub (NITK)",
    category: "college",
    kind: "community",
    coverage: "NITK mid-sem, end-sem, and quiz papers mapped to 2025 curriculum",
    url: "https://github.com/vinayakvs27/pyqhub",
    tags: ["nitk", "college", "btech"],
  },
  {
    id: "pyqvitap",
    title: "sabarishwaran-v/pyqvitap (VIT-AP)",
    category: "college",
    kind: "community",
    coverage: "5,000+ VIT-AP CAT/FAT slot papers",
    url: "https://github.com/sabarishwaran-v/pyqvitap",
    tags: ["vit", "college", "btech"],
  },
  {
    id: "srm-ktr-pyqs",
    title: "pulkitshringi/SRM-KTR-PYQS",
    category: "college",
    kind: "index",
    coverage: "SRM KTR semester paper link index",
    url: "https://github.com/pulkitshringi/SRM-KTR-PYQS",
    tags: ["srm", "college", "btech"],
  },

  // 6. Aggregator Index Sites (No Login)
  {
    id: "previousyearquestions-app",
    title: "previousyearquestions.app",
    category: "tools",
    kind: "index",
    coverage: "400+ exams, 2,400+ official PDF links with no login",
    url: "https://previousyearquestions.app/",
    tags: ["upsc", "ssc", "gate", "nta", "state"],
  },
  {
    id: "pyqsathi",
    title: "pyqsathi.com",
    category: "tools",
    kind: "index",
    coverage: "541 verified papers across major Indian exams",
    url: "https://pyqsathi.com/",
    tags: ["upsc", "ssc", "banking", "railway"],
  },
  {
    id: "parikshafal",
    title: "parikshafal.com",
    category: "tools",
    kind: "index",
    coverage: "4,341 state-board and state-exam papers across 29 states",
    url: "https://www.parikshafal.com/",
    tags: ["state", "psc", "school"],
  },
];

export function pyqRouteForFamily(familyId: string, sector?: string): string {
  const id = familyId.toLowerCase();
  if (id.includes("upsc") || id.includes("cse") || id.includes("cds") || id.includes("nda") || id.includes("capf")) {
    return "#/pyqs?q=upsc";
  }
  if (id.includes("ssc")) return "#/pyqs?q=ssc";
  if (id.includes("gate") || sector === "engineering" || sector === "psu") return "#/pyqs?q=gate";
  if (id.includes("neet") || id.includes("jee") || id.includes("cuet") || id.includes("ugc") || sector === "medical" || sector === "teaching") {
    return "#/pyqs?q=nta";
  }
  if (id.includes("mpsc")) return "#/pyqs?q=mpsc";
  if (id.includes("tnpsc")) return "#/pyqs?q=tnpsc";
  if (sector === "banking" || id.includes("sbi") || id.includes("ibps") || id.includes("rbi")) {
    return "#/pyqs?q=banking";
  }
  if (sector === "railway" || id.includes("rrb")) return "#/pyqs?q=railway";
  if (sector === "police_defence") return "#/pyqs?q=police_defence";
  if (sector === "state") return "#/pyqs?q=state";
  return "#/pyqs";
}
