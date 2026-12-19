import { describe, expect, it } from "vitest";
import { checkEligibility, type CandidateProfile, type Family } from "./data";

function fam(id: string, sector = "central"): Family {
  return {
    id,
    slug: id,
    name: id,
    org_id: id,
    org_abbr: id.toUpperCase(),
    org_kind: "central",
    sector,
    category: "exam",
    description: "",
    state_code: null,
    qualification_level: null,
    papers_json: null,
    next_date: null,
    next_stage: null,
    notice_count: 0,
  };
}

function prof(over: Partial<CandidateProfile> = {}): CandidateProfile {
  return {
    name: "",
    qualification: "graduate",
    degree: "ba",
    stream: "arts",
    dob: "2002-07-15",
    ageCutoff: "2027-08-01",
    finalYear: false,
    age: 25,
    category: "general",
    state: "",
    targetExam: "upsc-cse",
    ...over,
  };
}

describe("checkEligibility real official rules", () => {
  it("enforces age limits on 10th/12th exams (NDA, SSC GD) and forbids category relaxation on NDA/CDS/AFCAT", () => {
    const oldGeneral = prof({ dob: "1982-01-01", qualification: "12th", degree: "12th-science", stream: "science" });
    expect(checkEligibility(fam("upsc-nda", "police_defence"), oldGeneral, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("ssc-gd", "police_defence"), oldGeneral, "2027-01-01").eligible).toBe(false);

    // 21-year-old SC candidate is still ineligible for NDA (strict 16.5-19.5, no relaxation)
    const twentyOneSc = prof({ dob: "2005-09-01", category: "sc", qualification: "12th", degree: "12th-science", stream: "science" });
    expect(checkEligibility(fam("upsc-nda", "police_defence"), twentyOneSc, "2027-01-01").eligible).toBe(false);

    // 26-year-old OBC candidate is ineligible for CDS (max 25, no category relaxation)
    const twentySixObc = prof({ dob: "2000-09-01", category: "obc" });
    expect(checkEligibility(fam("upsc-cds", "police_defence"), twentySixObc, "2027-01-01").eligible).toBe(false);
  });

  it("respects no upper age limit on GATE, NEET UG, CTET, CUET, and UGC NET", () => {
    const olderPg = prof({ dob: "1987-01-01", qualification: "postgrad", degree: "msc", stream: "science" });
    expect(checkEligibility(fam("gate", "engineering"), olderPg, "2027-01-01").eligible).toBe(true);
    expect(checkEligibility(fam("ugc-net", "teaching"), olderPg, "2027-01-01").eligible).toBe(true);
    expect(checkEligibility(fam("neet-ug", "medical"), olderPg, "2027-01-01").eligible).toBe(true);
    expect(checkEligibility(fam("cuet-pg", "teaching"), olderPg, "2027-01-01").eligible).toBe(true);
  });

  it("enforces exact degree/stream gates (B.A. and M.A. rejected for Engineering/Medical/Law/Teaching)", () => {
    const ba = prof({ dob: "2002-07-15", qualification: "graduate", degree: "ba", stream: "arts" });
    const ma = prof({ dob: "2000-07-15", qualification: "postgrad", degree: "ma", stream: "arts" });
    const btech = prof({ dob: "2002-07-15", qualification: "graduate", degree: "btech", stream: "engineering" });
    const mbbs = prof({ dob: "2000-07-15", qualification: "graduate", degree: "mbbs", stream: "medical" });
    const llb = prof({ dob: "2000-07-15", qualification: "graduate", degree: "llb", stream: "law" });
    const bed = prof({ dob: "2000-07-15", qualification: "graduate", degree: "bed", stream: "teaching" });

    expect(checkEligibility(fam("isro", "engineering"), ba, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("isro", "engineering"), ma, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("isro", "engineering"), btech, "2027-01-01").eligible).toBe(true);

    expect(checkEligibility(fam("upsc-ese", "engineering"), ba, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("upsc-ese", "engineering"), btech, "2027-01-01").eligible).toBe(true);

    expect(checkEligibility(fam("neet-pg", "medical"), ba, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("neet-pg", "medical"), mbbs, "2027-01-01").eligible).toBe(true);

    expect(checkEligibility(fam("high-court-jobs", "law_judiciary"), ba, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("high-court-jobs", "law_judiciary"), llb, "2027-01-01").eligible).toBe(true);

    expect(checkEligibility(fam("ctet", "teaching"), ba, "2027-01-01").eligible).toBe(false);
    expect(checkEligibility(fam("ctet", "teaching"), bed, "2027-01-01").eligible).toBe(true);
  });

  it("applies PwBD +10y relaxation on civil exams and rejects future DOBs", () => {
    const pwbd = prof({ dob: "1986-01-01", category: "pwbd" });
    expect(checkEligibility(fam("upsc-cse", "central"), pwbd, "2027-01-01").eligible).toBe(true);

    const future = prof({ dob: "2030-01-01" });
    expect(checkEligibility(fam("upsc-cse", "central"), future, "2027-01-01").eligible).toBe(false);
  });
});
