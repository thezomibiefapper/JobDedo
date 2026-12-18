import { useLiveData } from "../lib/live";

/** Honest freshness indicator: derived only from the publisher's own timestamp. */
export function FreshnessChip() {
  const { freshness, origin, status } = useLiveData();
  const offline = status === "error" && origin !== "network";
  let text: string;
  switch (freshness.state) {
    case "fresh": text = `Live data · checked ${freshness.label}`; break;
    case "delayed": text = `Updates delayed · last checked ${freshness.label}`; break;
    case "stale": text = `Updates paused · last checked ${freshness.label}`; break;
    default: text = "Automatic updates starting soon";
  }
  if (offline && freshness.state !== "unknown") text += " · showing saved data";
  return (
    <span className={`fresh-chip is-${freshness.state}`} role="status" title={`Data source: ${origin}`}>
      <i aria-hidden="true" /> {text}
    </span>
  );
}
