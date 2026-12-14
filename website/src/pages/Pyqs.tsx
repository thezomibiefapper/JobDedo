import { useMemo, useState } from "react";
import { Icon } from "../components/Icon";
import { Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import { PYQ_LEGAL_NOTICE, PYQ_RESOURCES, type PyqCategory } from "../lib/pyqs";

const CATS: { id: "all" | PyqCategory; label: string }[] = [
  { id: "all", label: "All exams & boards" },
  { id: "govt", label: "Govt & State PSC" },
  { id: "stem", label: "GATE / JEE / NEET" },
  { id: "school", label: "School (CBSE / ICSE)" },
  { id: "college", label: "College / B.Tech" },
  { id: "tools", label: "Indexes & Tools" },
];

export function PyqsPage() {
  const app = useApp();
  const initialQ = app.route.query.get("q") || "";
  const [q, setQ] = useState(initialQ);
  const [cat, setCat] = useState<"all" | PyqCategory>("all");

  const filtered = useMemo(() => {
    const needle = q.trim().toLowerCase();
    return PYQ_RESOURCES.filter((r) => {
      if (cat !== "all" && r.category !== cat) return false;
      if (!needle) return true;
      return (
        r.title.toLowerCase().includes(needle) ||
        r.coverage.toLowerCase().includes(needle) ||
        r.tags.some((t) => t.toLowerCase().includes(needle))
      );
    });
  }, [q, cat]);

  const officialCount = filtered.filter((r) => r.kind === "official").length;

  return (
    <div className="pyqs-page">
      <section className="page-head">
        <div>
          <div className="roll-no">PYQ Archive Directory · Personal Study Links Only</div>
          <h1>
            Previous Year <span className="hero-serif">Question Papers</span>.
          </h1>
          <p className="lede" style={{ marginBottom: 0 }}>
            Direct links to official government archives (UPSC, NTA, GATE, SSC, CBSE, ICAI, State
            PSCs) and vetted open-source study indexes.
          </p>
        </div>
        <div className="page-head-stats">
          <div>
            <strong>{filtered.length}</strong>
            <span>archives listed</span>
          </div>
          <div>
            <strong>{officialCount}</strong>
            <span>official portals</span>
          </div>
        </div>
      </section>

      <div className="news-disclaimer" role="note" aria-label="Copyright and legal notice">
        <Icon name="shield" size={15} /> <strong>Legal &amp; Copyright Notice:</strong>{" "}
        {PYQ_LEGAL_NOTICE}
      </div>

      <section className="pyq-controls">
        <label className="pyq-search-wrap">
          <Icon name="search" size={16} />
          <input
            type="search"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Filter PYQs by exam (UPSC, SSC, GATE, NEET, Banking, CBSE, MPSC)…"
            aria-label="Filter PYQ archives"
          />
          {q && (
            <button type="button" className="mini-link" onClick={() => setQ("")}>
              Clear
            </button>
          )}
        </label>

        <div className="news-feed-filters" role="tablist" aria-label="PYQ categories">
          {CATS.map((c) => (
            <button
              key={c.id}
              type="button"
              className={`pf-chip ${cat === c.id ? "on" : ""}`}
              onClick={() => setCat(c.id)}
            >
              {c.label}
            </button>
          ))}
        </div>
      </section>

      <div className="news-feed-grid">
        {filtered.map((item) => (
          <article className="news-feed-card" key={item.id}>
            <div className="news-feed-top">
              <span className="news-cat-pill">
                {item.kind === "official"
                  ? "Official Archive"
                  : item.kind === "index"
                    ? "Curated Index"
                    : "Open-Source Study Repo"}
              </span>
              {item.officialDomain ? (
                <Stamp tone="verified">{item.officialDomain}</Stamp>
              ) : (
                <span className="news-verify-pill">Personal study only</span>
              )}
            </div>

            <h3>{item.title}</h3>
            <p className="news-feed-meta" style={{ margin: 0 }}>
              {item.coverage}
            </p>
            {item.caveat && (
              <p className="news-feed-meta" style={{ margin: 0, color: "var(--amber)" }}>
                Note: {item.caveat}
              </p>
            )}

            <div className="news-feed-foot">
              <a
                className={item.kind === "official" ? "btn-cta btn-sm" : "btn-secondary btn-sm"}
                href={item.url}
                target="_blank"
                rel="noopener noreferrer"
              >
                Open archive <Icon name="external" size={13} />
              </a>
            </div>
          </article>
        ))}
      </div>

      {filtered.length === 0 && (
        <div className="career-empty" style={{ marginTop: "1.5rem" }}>
          <Icon name="compass" size={22} />
          <p>
            No specific repo matched &ldquo;{q}&rdquo;. Check the official UPSC, NTA, SSC or
            previousyearquestions.app archives above.
          </p>
          <button
            type="button"
            className="btn-secondary btn-sm"
            onClick={() => {
              setQ("");
              setCat("all");
            }}
          >
            Reset filters
          </button>
        </div>
      )}

      <section className="news-disclaimer" style={{ marginTop: "1.75rem" }}>
        <strong>Important caveats for Indian exams:</strong>
        <ul style={{ margin: "0.45rem 0 0 1.1rem", padding: 0, lineHeight: 1.6 }}>
          <li>
            Some banking, police, and defence exams do not officially release question papers;
            community repos label those as memory-based reconstructions.
          </li>
          <li>
            Always use official portals (<code>upsc.gov.in</code>, <code>nta.ac.in</code>,{" "}
            <code>ssc.gov.in</code>, <code>cbseacademic.nic.in</code>) as the final authority for
            official answer keys.
          </li>
        </ul>
      </section>
    </div>
  );
}
