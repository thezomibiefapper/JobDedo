CREATE TABLE IF NOT EXISTS snapshots (
  name TEXT PRIMARY KEY CHECK (name IN ('live', 'curated', 'news', 'android-feed')),
  body TEXT NOT NULL,
  etag TEXT NOT NULL,
  content_hash TEXT NOT NULL,
  generated_at TEXT NOT NULL,
  checked_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  size INTEGER NOT NULL CHECK (size >= 0 AND size <= 1800000)
);

CREATE TABLE IF NOT EXISTS ingest_runs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  result TEXT NOT NULL,          -- ok_inserted | ok_updated | ok_unchanged | conflict | rejected
  etag TEXT,
  base_etag TEXT,
  bytes INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL
);
