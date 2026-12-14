import { useEffect, useRef, useState } from "react";
import { Icon } from "./Icon";
import {
  STATES,
  checkEligibility,
  type CandidateProfile,
  type Family,
} from "../lib/data";

export function Emblem({
  src,
  size = 54,
  className = "",
}: {
  src: string;
  size?: number;
  className?: string;
}) {
  return (
    <span
      className={`emblem-box ${className}`}
      style={{ width: size, height: size }}
    >
      <img src={src} alt="" width={size} height={size} loading="lazy" />
    </span>
  );
}

export function Stamp({
  children,
  tone = "verified",
  title,
}: {
  children: React.ReactNode;
  tone?: "verified" | "reported" | "saved" | "muted" | "cancelled";
  title?: string;
}) {
  return (
    <span className={`stamp ${tone}`} title={title}>
      {children}
    </span>
  );
}

export function SectionHead({
  id,
  title,
  right,
  hint,
}: {
  id?: string;
  title: React.ReactNode;
  right?: React.ReactNode;
  hint?: React.ReactNode;
}) {
  return (
    <div className="section-head">
      <div>
        <h2 id={id}>{title}</h2>
        {hint && <p className="hint">{hint}</p>}
      </div>
      {right}
    </div>
  );
}

export function EmptyState({
  children,
  action,
}: {
  children: React.ReactNode;
  action?: React.ReactNode;
}) {
  return (
    <div className="empty-state-block">
      <p className="empty-state">{children}</p>
      {action}
    </div>
  );
}

export function StatePicker({
  value,
  onChange,
  allLabel = "All 36 States & UTs",
  placeholder = "Filter by State / UT (e.g. UP, Odisha, Ladakh)…",
}: {
  value: string;
  onChange: (code: string) => void;
  allLabel?: string;
  placeholder?: string;
}) {
  const [query, setQuery] = useState("");
  const ref = useRef<HTMLDetailsElement>(null);
  const filtered = STATES.filter(
    (s) =>
      !query ||
      s.code.toLowerCase().includes(query.toLowerCase()) ||
      s.label.toLowerCase().includes(query.toLowerCase()),
  );
  const current = STATES.find((s) => s.code === value);
  useEffect(() => {
    const onDoc = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) ref.current.open = false;
    };
    document.addEventListener("mousedown", onDoc);
    return () => document.removeEventListener("mousedown", onDoc);
  }, []);
  return (
    <details className="state-dd custom" ref={ref}>
      <summary className="state-select state-dd-btn">
        {current ? current.label.split(" (")[0] : allLabel}
        <Icon name="chevron" size={13} className="dd-caret" />
      </summary>
      <div className="state-dd-panel">
        <input
          type="search"
          className="state-dd-search"
          placeholder={placeholder}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          autoComplete="off"
        />
        <ul className="state-dd-list">
          <li>
            <button
              type="button"
              className={!value ? "on" : ""}
              onClick={() => {
                onChange("");
                if (ref.current) ref.current.open = false;
              }}
            >
              {allLabel}
            </button>
          </li>
          {filtered.map((s) => (
            <li key={s.code}>
              <button
                type="button"
                className={value === s.code ? "on" : ""}
                onClick={() => {
                  onChange(s.code);
                  if (ref.current) ref.current.open = false;
                }}
              >
                <span>{s.label}</span>
                <span className="mono">{s.code}</span>
              </button>
            </li>
          ))}
          {!filtered.length && (
            <li className="dd-none">No State / UT matches “{query}”.</li>
          )}
        </ul>
      </div>
    </details>
  );
}

export function QualSelect({
  value,
  onChange,
  allLabel,
}: {
  value: string;
  onChange: (v: string) => void;
  allLabel?: string;
}) {
  return (
    <select
      className="state-select"
      value={value}
      onChange={(e) => onChange(e.target.value)}
      style={{ width: "100%" }}
      aria-label="Qualification"
    >
      <option value="">{allLabel || "Any Qualification"}</option>
      <option value="10th">10th Pass</option>
      <option value="12th">12th Pass / Inter</option>
      <option value="iti_diploma">ITI / Diploma</option>
      <option value="graduate">Any Graduate</option>
      <option value="engineering">B.E. / B.Tech</option>
      <option value="postgrad">Post Graduate / MBA / MCA / PhD</option>
      <option value="medical">MBBS / Nursing / Medical</option>
      <option value="teaching">B.Ed / D.El.Ed / TET</option>
      <option value="law">LLB / Law</option>
    </select>
  );
}

export function FitBadge({
  family,
  profile,
}: {
  family: Family;
  profile: CandidateProfile | null;
}) {
  if (!profile) return null;
  const result = checkEligibility(family, profile);
  return (
    <span className={`fit-line ${result.eligible ? "is-eligible" : "is-locked"}`}>
      <span className="fit-dot" />
      {result.eligible ? (
        <>
          Eligible
          {result.fit >= 60 && (
            <span className="fit-pct"> · {result.fit}% fit</span>
          )}
        </>
      ) : (
        <span>{result.reason}</span>
      )}
    </span>
  );
}

export function Modal({
  open,
  onClose,
  title,
  kicker,
  children,
  wide = false,
  labelledBy = "modal-title",
}: {
  open: boolean;
  onClose: () => void;
  title: React.ReactNode;
  kicker?: React.ReactNode;
  children: React.ReactNode;
  wide?: boolean;
  labelledBy?: string;
}) {
  const cardRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const prev = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const focusables = cardRef.current?.querySelectorAll<HTMLElement>(
      "input,select,textarea,button,a[href]",
    );
    focusables?.[0]?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.body.style.overflow = prev;
      document.removeEventListener("keydown", onKey);
    };
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div
      className="modal-overlay"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        className={`modal-card ${wide ? "modal-wide" : ""}`}
        role="dialog"
        aria-modal="true"
        aria-labelledby={labelledBy}
        ref={cardRef}
      >
        <div className="modal-head">
          <div>
            {kicker && <div className="roll-no">{kicker}</div>}
            <h3 id={labelledBy}>{title}</h3>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close">
            <Icon name="close" size={18} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function NoLoginNote({ children }: { children?: React.ReactNode }) {
  return (
    <p className="form-privacy-note">
      <Icon name="lock" size={13} />
      {children || "Stored only in this browser. No account, phone number or OTP."}
    </p>
  );
}
