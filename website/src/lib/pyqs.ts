export function officialPyqUrlForFamily(
  familyId: string,
  sector?: string,
  fallbackUrl?: string,
): string {
  const id = familyId.toLowerCase();
  if (
    id.includes("upsc") ||
    id.includes("cse") ||
    id.includes("cds") ||
    id.includes("nda") ||
    id.includes("capf") ||
    id.includes("ese")
  ) {
    return "https://upsc.gov.in/examinations/previous-question-papers";
  }
  if (
    id.includes("neet") ||
    id.includes("jee") ||
    id.includes("cuet") ||
    id.includes("ugc") ||
    id.includes("net")
  ) {
    return "https://www.nta.ac.in/Downloads";
  }
  if (id.includes("gate")) {
    return "https://gate.iitk.ac.in/gate_archives.html";
  }
  if (id.includes("ssc")) {
    return "https://ssc.gov.in";
  }
  if (id.includes("tnpsc")) {
    return "https://www.tnpsc.gov.in";
  }
  if (id.includes("icai") || id === "ca") {
    return "https://www.icai.org/post/question-papers";
  }
  if (id.includes("cbse")) {
    return "https://cbseacademic.nic.in";
  }
  if (fallbackUrl) return fallbackUrl;
  if (sector === "engineering" || sector === "psu") {
    return "https://gate.iitk.ac.in/gate_archives.html";
  }
  if (sector === "medical" || sector === "teaching") {
    return "https://www.nta.ac.in/Downloads";
  }
  return "https://upsc.gov.in/examinations/previous-question-papers";
}
