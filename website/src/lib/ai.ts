/* Zero-cost AI counselor.
   Puter.js is keyless and user-pays: the developer pays nothing, and the
   learner's own Puter account covers any AI usage. We only load the SDK when
   the learner explicitly asks for an AI answer. Career Compass itself works
   with zero network, zero login and zero AI. */

type PuterResponse =
  | string
  | { text?: string; message?: { content?: string | { type?: string; text?: string }[] } };

type PuterGlobal = {
  ai?: {
    chat?: (prompt: string, options?: Record<string, unknown>) => Promise<PuterResponse>;
  };
  auth?: { isSignedIn?: () => boolean; signIn?: () => Promise<unknown> };
};

declare global {
  interface Window {
    puter?: PuterGlobal;
  }
}

let loader: Promise<PuterGlobal> | null = null;

function withTimeout<T>(promise: Promise<T>, ms: number, message: string): Promise<T> {
  return Promise.race([
    promise,
    new Promise<T>((_, reject) => {
      window.setTimeout(() => reject(new Error(message)), ms);
    }),
  ]);
}

function loadPuterRaw(): Promise<PuterGlobal> {
  if (typeof window === "undefined") return Promise.reject(new Error("No browser"));
  if (window.puter?.ai?.chat) return Promise.resolve(window.puter);
  if (loader) return loader;
  loader = new Promise<PuterGlobal>((resolve, reject) => {
    const existing = document.querySelector<HTMLScriptElement>("script[data-puter]");
    if (existing) {
      existing.addEventListener("load", () => resolve(window.puter as PuterGlobal));
      existing.addEventListener("error", () => reject(new Error("Puter could not load")));
      return;
    }
    const script = document.createElement("script");
    script.src = "https://js.puter.com/v2/";
    script.async = true;
    script.dataset.puter = "true";
    script.onload = () => {
      if (window.puter?.ai?.chat) resolve(window.puter);
      else reject(new Error("Puter loaded without the AI client"));
    };
    script.onerror = () => reject(new Error("Puter could not load"));
    document.head.appendChild(script);
  });
  return loader;
}

function loadPuter(): Promise<PuterGlobal> {
  return withTimeout(loadPuterRaw(), 12000, "The free AI service did not respond in time.");
}

function parseResponse(response: PuterResponse): string {
  if (typeof response === "string") return response.trim();
  if (response?.text) return response.text.trim();
  const content = response?.message?.content;
  if (typeof content === "string") return content.trim();
  if (Array.isArray(content)) {
    return content
      .map((part) => (typeof part === "string" ? part : part?.text || ""))
      .join("\n")
      .trim();
  }
  return "";
}

export type AIContext = {
  profile: {
    name?: string;
    degreeLabel?: string;
    stream?: string;
    age?: number;
    category?: string;
    state?: string;
    level?: string;
    goal?: string;
    budget?: string;
  };
  verifiedPathways: {
    title: string;
    provider: string;
    officialUrl: string;
    eligibilityNote: string;
    cost: string;
  }[];
  eligibleExams: { title: string; org: string; officialUrl: string; why: string }[];
};

export async function askCareerAI(question: string, context: AIContext): Promise<string> {
  const puter = await loadPuter();
  if (!puter.ai?.chat) throw new Error("The free AI client is unavailable.");

  const pathways = context.verifiedPathways
    .slice(0, 10)
    .map(
      (p, i) =>
        `${i + 1}. ${p.title} - ${p.provider}\n   Eligibility: ${p.eligibilityNote}\n   Cost: ${p.cost}\n   Official: ${p.officialUrl}`,
    )
    .join("\n");
  const exams = context.eligibleExams
    .slice(0, 8)
    .map((e) => `- ${e.title} (${e.org}) - ${e.why} - ${e.officialUrl}`)
    .join("\n");

  const prompt = `You are JobDedo Career Compass, a practical Indian education and government-career guide for a Gen-Z learner. Be warm, direct and specific. Do NOT use corporate filler.

LEARNER (self-reported):
- Highest qualification: ${context.profile.degreeLabel || "not set"}
- Stream: ${context.profile.stream || "not set"}
- Age: ${context.profile.age ?? "not set"}
- Category: ${context.profile.category || "not set"}
- Home state: ${context.profile.state || "not set"}
- Goal: ${context.profile.goal || "not set"}
- Budget: ${context.profile.budget || "not set"}
- Question: ${question || "What should I do next?"}

VERIFIED OPTIONS PROVIDED BY JOBDEDO (the only concrete programmes/exams you may recommend):
${pathways}

VERIFIED EXAMS THAT CURRENTLY MATCH THE PROFILE:
${exams || "None from the tracked board - suggest a qualification step first."}

STRICT RULES:
1. Only name concrete exams, universities, programmes, fees or dates that appear above. If something is not above, say "I don't have a verified source for that" instead of inventing it.
2. Never invent deadlines, fees, seat counts, cut-offs or eligibility. Use "check the official notification" for cycle-specific facts.
3. Do not recommend paid coaching, agents, private universities or loan products.
4. Prefer free or low-cost public options. Mention that IGNOU/DUSOL/state open universities are UGC-DEB recognised, but still tell the learner to verify programme eligibility on the official page.
5. Keep the answer under 220 words. Use short sections: "Where you stand", "Your next 3 moves", "Best match", "Verify". Use bullet points.
6. Include at most 3 official links, copied exactly from the options above.
7. Distinguish a stable rule ("a graduate degree is required") from a cycle-specific date (never guess).
8. Do not claim to be a government counselor or guarantee admission/jobs. End with: "Verify on the official portal before paying any fee."`;

  const response = await withTimeout(
    puter.ai.chat(prompt),
    30000,
    "The free AI took too long to answer.",
  );
  const text = parseResponse(response);
  if (!text) throw new Error("The free AI returned an empty answer.");
  return text;
}

export function isPuterReady(): boolean {
  return Boolean(window.puter?.ai?.chat);
}

/** Deterministic, rule-based answer built only from the verified option list.
    Used when the optional AI endpoint is unavailable, so the learner still
    gets a useful next move instead of a dead button. */
export function localCareerAnswer(question: string, context: AIContext): string {
  const p = context.profile;
  const options = context.verifiedPathways.slice(0, 4);
  const exams = context.eligibleExams.slice(0, 3);
  const lower = question.toLowerCase();
  const asksDegree = /ignou|dusol|nios|degree|distance|open university|study/.test(lower);
  const asksMoney = /money|fee|free|cost|afford|poor|₹|budget/.test(lower);

  const lines: string[] = [];
  lines.push("WHERE YOU STAND");
  lines.push(
    `${p.degreeLabel || "Your qualification"}${p.stream ? ` (${p.stream})` : ""}, age ${p.age ?? "-"}, ${p.category || "category not set"}, ${p.state || "All India"}.`,
  );
  if (asksMoney) {
    lines.push(
      "You can start at ₹0 with free learning, but official admission/exam fees are real. Do not pay any agent.",
    );
  }

  if (asksDegree && options.length) {
    lines.push("");
    lines.push("BEST OFFICIAL ROUTES TO CHECK");
    options.forEach((o) => {
      lines.push(`• ${o.title} - ${o.provider}`);
      lines.push(`  ${o.eligibilityNote}`);
      lines.push(`  ${o.officialUrl}`);
    });
  }

  if (exams.length) {
    lines.push("");
    lines.push("EXAMS THAT FIT YOUR PROFILE NOW");
    exams.forEach((e) => {
      lines.push(`• ${e.title} (${e.org}) - ${e.why}`);
      lines.push(`  ${e.officialUrl}`);
    });
  } else {
    lines.push("");
    lines.push("NO DIRECT EXAM YET");
    lines.push(
      "Close the qualification or age gap first. The routes above are the fastest official unlocks.",
    );
  }

  lines.push("");
  lines.push("YOUR NEXT 3 MOVES");
  lines.push("1. Open the first official link above and read the current eligibility page.");
  lines.push("2. Put the next deadline on your calendar; do not rely on memory.");
  lines.push("3. Re-check this compass after you finish the qualification step.");

  lines.push("");
  lines.push(
    "This is a rule-based plan from JobDedo's verified list, not an AI guess. Official dates, fees and eligibility change by cycle - verify on the official portal before paying any fee.",
  );
  return lines.join("\n");
}
