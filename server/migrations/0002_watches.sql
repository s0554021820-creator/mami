-- מעקבים בענן ("המחשב של מאמי שעובד בלעדיך"): השרת בודק כתובות אתרים לפי cron,
-- גם כשהטלפון כבוי, ומודיע בטלגרם כשתנאי מתקיים (מחיר ירד, טקסט הופיע, מלאי חזר).
-- הקנייה/הפעולה עצמה נשארת באישור המשתמש - מאמי תופסת את הרגע ומכינה, לא מוציאה כסף לבד.
CREATE TABLE IF NOT EXISTS watches (
  id          TEXT PRIMARY KEY,
  device      TEXT NOT NULL,
  kind        TEXT NOT NULL,              -- price | text | gone
  url         TEXT NOT NULL,
  keyword     TEXT NOT NULL DEFAULT '',   -- טקסט לחיפוש, או עוגן לאיתור המחיר
  op          TEXT NOT NULL DEFAULT '',   -- lte | gte (ל-price)
  threshold   REAL NOT NULL DEFAULT 0,    -- סף מחיר
  note        TEXT NOT NULL DEFAULT '',   -- תיאור ידידותי למשתמש
  status      TEXT NOT NULL DEFAULT 'active', -- active | hit | error
  last_value  TEXT NOT NULL DEFAULT '',   -- מה נראה בבדיקה האחרונה
  checks      INTEGER NOT NULL DEFAULT 0,
  checked_at  INTEGER NOT NULL DEFAULT 0,
  hit_at      INTEGER NOT NULL DEFAULT 0,
  created_at  INTEGER NOT NULL DEFAULT (strftime('%s','now'))
);
CREATE INDEX IF NOT EXISTS idx_watches_device ON watches(device);
CREATE INDEX IF NOT EXISTS idx_watches_status ON watches(status);
