CREATE TABLE IF NOT EXISTS reports (
  id TEXT PRIMARY KEY,
  category TEXT NOT NULL CHECK (category IN ('BUG_CRASH', 'FEATURE_IDEA', 'UI_UX', 'GENERAL')),
  message TEXT NOT NULL,
  contact TEXT,
  app_version TEXT,
  build_number TEXT,
  android_version TEXT,
  android_api INTEGER,
  device_model TEXT,
  diagnostics_json TEXT,
  status TEXT NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW', 'INVESTIGATING', 'FIXED', 'WONT_FIX', 'DUPLICATE')),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
);

CREATE INDEX IF NOT EXISTS idx_reports_created_at ON reports(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_reports_status_created_at ON reports(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_reports_category_created_at ON reports(category, created_at DESC);
