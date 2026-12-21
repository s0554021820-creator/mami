-- שכבת המשימות (Goals/Tasks) ושובל הביקורת (AuditTrail) לארכיטקטורת מאמי בהשראת
-- Muse (ראו docs/ARCHITECTURE_MUSE.md). טבלאות אלו נוספות לצד watches/reminders.

-- משימות רב-שלביות. steps_json = מערך TaskStep מסודר. המנוע מריץ צעד-אחר-צעד
-- ועוצר ל-needs_approval לפני פעולה כספית/חיצונית.
CREATE TABLE IF NOT EXISTS goals (
  id          TEXT PRIMARY KEY,
  device      TEXT NOT NULL,
  title       TEXT NOT NULL,
  source      TEXT NOT NULL DEFAULT 'chat',      -- voice | chat | watch_hit | schedule
  status      TEXT NOT NULL DEFAULT 'queued',    -- queued|running|needs_approval|waiting|completed|failed|cancelled
  cursor      INTEGER NOT NULL DEFAULT 0,
  steps_json  TEXT NOT NULL DEFAULT '[]',
  approval    TEXT NOT NULL DEFAULT '',
  created_at  INTEGER NOT NULL,
  updated_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_goals_device ON goals(device);
CREATE INDEX IF NOT EXISTS idx_goals_status ON goals(status);

-- שובל ביקורת: כל פעולה שמאמי ביצעה/ניסתה, לשקיפות מלאה. לעולם בלי סודות
-- (אין טוקנים, סיסמאות או מספרי כרטיס ב-detail).
CREATE TABLE IF NOT EXISTS audit_log (
  id         TEXT PRIMARY KEY,
  device     TEXT NOT NULL,
  goal_id    TEXT NOT NULL DEFAULT '',
  ts         INTEGER NOT NULL,
  connector  TEXT NOT NULL,                      -- official_api | remote_browser | local_safe | watch
  op         TEXT NOT NULL,
  risk       TEXT NOT NULL,                      -- local | public_read | external_write | financial
  decision   TEXT NOT NULL DEFAULT '',           -- allow | ask_user | deny
  status     TEXT NOT NULL,                      -- success | failed | awaiting_approval | denied
  ran_on     TEXT NOT NULL DEFAULT '',           -- device | cloud
  detail     TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_audit_device_ts ON audit_log(device, ts DESC);
