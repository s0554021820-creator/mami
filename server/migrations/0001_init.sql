-- מסד הנתונים של מאמי (Cloudflare D1 / SQLite).
-- כל טבלה משויכת ל-device (מזהה המכשיר האקראי של האפליקציה) כך שכל משתמש רואה
-- רק את הנתונים שלו. המיגרציה הזו רצה אוטומטית בפריסה (deploy-server.yml).

-- זיכרון מאמי בענן: עובדות/הגדרות לפי מפתח, לכל מכשיר.
CREATE TABLE IF NOT EXISTS memory (
  device     TEXT NOT NULL,
  key        TEXT NOT NULL,
  value      TEXT NOT NULL,
  updated_at INTEGER NOT NULL DEFAULT (strftime('%s','now')),
  PRIMARY KEY (device, key)
);
CREATE INDEX IF NOT EXISTS idx_memory_device ON memory(device);

-- רשימות (קניות, מטלות וכו') וסעיפיהן.
CREATE TABLE IF NOT EXISTS lists (
  id         TEXT PRIMARY KEY,
  device     TEXT NOT NULL,
  title      TEXT NOT NULL,
  created_at INTEGER NOT NULL DEFAULT (strftime('%s','now'))
);
CREATE INDEX IF NOT EXISTS idx_lists_device ON lists(device);

CREATE TABLE IF NOT EXISTS list_items (
  id         TEXT PRIMARY KEY,
  list_id    TEXT NOT NULL,
  text       TEXT NOT NULL,
  done       INTEGER NOT NULL DEFAULT 0,
  position   INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL DEFAULT (strftime('%s','now'))
);
CREATE INDEX IF NOT EXISTS idx_items_list ON list_items(list_id);

-- תזכורות (גם בסיס לשלב ה-push: השרת יודע מה ומתי, גם כשהטלפון כבוי).
CREATE TABLE IF NOT EXISTS reminders (
  id           TEXT PRIMARY KEY,
  device       TEXT NOT NULL,
  text         TEXT NOT NULL,
  due_at       INTEGER NOT NULL,          -- יוניקס במילישניות
  repeat_daily INTEGER NOT NULL DEFAULT 0,
  done         INTEGER NOT NULL DEFAULT 0,
  created_at   INTEGER NOT NULL DEFAULT (strftime('%s','now'))
);
CREATE INDEX IF NOT EXISTS idx_reminders_device ON reminders(device);
CREATE INDEX IF NOT EXISTS idx_reminders_due ON reminders(due_at);
