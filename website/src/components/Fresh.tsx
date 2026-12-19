import { useLiveData } from "../lib/live";

/** Honest freshness indicator: derived only from the publisher's own timestamp. */
export function FreshnessChip() {
  const { freshness, origin, endpoint, status } = useLiveData();
  const offline = status === "error" && origin !== "network";
  const usingFallback = endpoint === "fallback";
  let text: string;
  switch (freshness.state) {
    case "fresh": text = `Live data · checked ${freshness.label}`; break;
    case "delayed": text = `Updates delayed · last checked ${freshness.label}`; break;
    case "stale": text = `Updates paused · last checked ${freshness.label}`; break;
    default: text = "Automatic updates starting soon";
  }
  if (usingFallback && freshness.state !== "unknown") text += " · backup source";
  if (offline && freshness.state !== "unknown") text += " · showing saved data";
  const endpointLabel = endpoint ? `${origin} (${endpoint})` : origin;
  return (
    <span className={`fresh-chip is-${freshness.state}`} role="status" title={`Data source: ${endpointLabel}`}>
      <i aria-hidden="true" /> {text}
    </span>
  );
}
