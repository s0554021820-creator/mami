-- עבודות מדיה (תמונה/וידאו): מכסה קשיחה, תור וידאו, ומזהי תוצרים להמשך עריכה.
CREATE TABLE IF NOT EXISTS media_jobs (
  id          TEXT PRIMARY KEY,
  device      TEXT NOT NULL,
  kind        TEXT NOT NULL,              -- image | video
  status      TEXT NOT NULL,              -- awaiting_approval | running | done | failed | expired
  prompt      TEXT NOT NULL DEFAULT '',
  source      TEXT NOT NULL DEFAULT '',   -- asset_id של קלט (תמונה קודמת/מצורפת)
  provider_id TEXT,
  file_id     TEXT,
  url         TEXT,
  seed        TEXT,
  error       TEXT,
  created_at  INTEGER NOT NULL,
  updated_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_media_device_day ON media_jobs(device, kind, created_at);
CREATE INDEX IF NOT EXISTS idx_media_kind_day ON media_jobs(kind, created_at);
