import { useState } from "react";
import { Icon } from "../components/Icon";
import { useApp } from "../lib/store";
import { askJobDedoAI, type AiReply } from "../lib/ai";
import { degreeLabel } from "../lib/degrees";

const STARTER_PROMPTS = [
  {
    title: "12th Arts govt exams",
    prompt: "Best govt exam after 12th Arts?",
    tag: "School / 12th",
  },
  {
    title: "₹0 budget after B.Com",
    prompt: "What can I do with B.Com and no money?",
    tag: "Zero budget",
  },
  {
    title: "IGNOU & DUSOL validity",
    prompt: "Is IGNOU valid for UPSC and SSC?",
    tag: "Open degrees",
  },
  {
    title: "2-year backup plan",
    prompt: "Build a 2-year backup plan with syllabus overlap.",
    tag: "Strategy",
  },
];

export function AskAiPage() {
  const app = useApp();
  const [input, setInput] = useState("");
  const [thread, setThread] = useState<AiReply[]>([]);

  const submit = (text?: string) => {
    const q = (text ?? input).trim();
    if (!q) return;
    const reply = askJobDedoAI(q, app.profile);
    setThread((prev) => [...prev, reply]);
    if (!text) setInput("");
  };

  const firstName = app.account?.name?.split(" ")[0] || app.profile?.name?.split(" ")[0] || "";

  return (
    <div className="askai-shell">
      <div className="askai-header">
        <div className="askai-greeting">
          <span className="askai-spark">
            <Icon name="sparkles" size={22} />
          </span>
          <div>
            <h1>
              {firstName ? `Hey ${firstName}, what's` : "What's"} your{" "}
              <span className="hero-serif">next move</span>?
            </h1>
            <p className="askai-sub">
              Instant Indian exam, eligibility, open-degree, and ₹0 career guidance. No sign-up, no
              popups.
            </p>
          </div>
        </div>

        <div className="askai-context-bar">
          {app.profile ? (
            <button type="button" className="mini-link" onClick={() => app.openDialog("slip")}>
              <Icon name="target" size={14} />
              {degreeLabel(app.profile.degree)} · Age {app.profile.age || "-"} · Edit slip
            </button>
          ) : (
            <button type="button" className="mini-link" onClick={() => app.openDialog("slip")}>
              <Icon name="target" size={14} /> Add your degree &amp; DOB for personalized answers
            </button>
          )}
          {thread.length > 0 && (
            <button type="button" className="mini-link" onClick={() => setThread([])}>
              New chat
            </button>
          )}
        </div>
      </div>

      {thread.length === 0 ? (
        <section className="askai-starters" aria-label="Ready-made suggestions">
          <div className="askai-starters-grid">
            {STARTER_PROMPTS.map((item) => (
              <button
                key={item.prompt}
                type="button"
                className="askai-starter-card"
                onClick={() => submit(item.prompt)}
              >
                <span className="askai-starter-tag">{item.tag}</span>
                <strong>{item.prompt}</strong>
                <span className="askai-starter-go">
                  Ask <Icon name="arrow" size={14} />
                </span>
              </button>
            ))}
          </div>
        </section>
      ) : (
        <div className="askai-thread" aria-live="polite">
          {thread.map((turn) => (
            <div key={turn.id} className="askai-turn">
              <div className="askai-user-bubble">{turn.question}</div>

              <article className="askai-ai-card">
                <div className="askai-ai-top">
                  <span className="askai-ai-badge">
                    <Icon name="sparkles" size={14} /> JobDedo AI
                  </span>
                </div>
                <h2>{turn.headline}</h2>
                <p className="askai-summary">{turn.summary}</p>

                <div className="askai-steps">
                  {turn.steps.map((st) => (
                    <div key={st.title} className="askai-step-item">
                      <strong>{st.title}</strong>
                      <p>{st.detail}</p>
                    </div>
                  ))}
                </div>

                <div className="askai-links">
                  {turn.links.map((lk) =>
                    lk.internal ? (
                      <a key={lk.label} className="btn-secondary btn-sm" href={lk.url}>
                        {lk.label} <Icon name="arrow" size={13} />
                      </a>
                    ) : (
                      <a
                        key={lk.label}
                        className="btn-cta btn-sm"
                        href={lk.url}
                        target="_blank"
                        rel="noopener noreferrer"
                      >
                        {lk.label} <Icon name="external" size={13} />
                      </a>
                    ),
                  )}
                </div>

                <div className="askai-followups">
                  {turn.followUps.map((f) => (
                    <button
                      key={f}
                      type="button"
                      className="pf-chip"
                      onClick={() => submit(f)}
                    >
                      {f}
                    </button>
                  ))}
                </div>
              </article>
            </div>
          ))}
        </div>
      )}

      <form
        className="askai-composer"
        onSubmit={(e) => {
          e.preventDefault();
          submit();
        }}
      >
        <Icon name="sparkles" size={19} />
        <input
          type="text"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          placeholder="Ask about any exam, degree, eligibility, or ₹0 career plan…"
          aria-label="Ask JobDedo AI"
        />
        <button type="submit" className="btn-cta" disabled={!input.trim()}>
          Ask <Icon name="arrow" size={15} />
        </button>
      </form>
    </div>
  );
}
