import { Emblem, Stamp } from "./Bits";

export function Barcode() {
  const bars = [3, 1, 4, 2, 1, 5, 2, 3, 1, 4, 2, 3, 1, 4, 2, 3, 2];
  let x = 2;
  return (
    <svg className="barcode-svg" width="112" height="38" viewBox="0 0 112 38" aria-hidden="true">
      {bars.map((w, i) => {
        const rect = <rect key={i} x={x} y={2} width={w} height={32} fill="currentColor" />;
        x += w + 2;
        return rect;
      })}
    </svg>
  );
}

export function AdmitHeader({
  emblem,
  roll,
  title,
  description,
  tags = [],
  stamp = "Official schedule",
  stampTone = "verified",
  actions,
  children,
}: {
  emblem: string;
  roll: React.ReactNode;
  title: React.ReactNode;
  description?: React.ReactNode;
  tags?: React.ReactNode[];
  stamp?: string;
  stampTone?: "verified" | "reported" | "saved";
  actions?: React.ReactNode;
  children?: React.ReactNode;
}) {
  return (
    <section className="admit-card">
      <div className="admit-top">
        <div className="admit-identity">
          <Emblem src={emblem} size={64} />
          <div>
            <div className="roll-no">{roll}</div>
            <h1 className="admit-title">{title}</h1>
            {description && <p className="hint">{description}</p>}
            {tags.length > 0 && (
              <div className="row-tags">
                {tags.map((tag, i) => (
                  <span key={i} className="source-chip">
                    {tag}
                  </span>
                ))}
              </div>
            )}
          </div>
        </div>
        <div className="barcode">
          <Stamp tone={stampTone}>{stamp}</Stamp>
          <Barcode />
          <span className="counter-mono barcode-code">JD · 2026 · IND</span>
        </div>
      </div>
      {actions && <div className="admit-actions">{actions}</div>}
      {children}
    </section>
  );
}
