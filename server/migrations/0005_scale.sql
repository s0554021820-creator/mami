-- מונים אטומיים לבקשות AI (מכשיר / IP / סך הכול מפוצל ל-16 רסיסים כדי שלא תהיה שורה "חמה" אחת).
CREATE TABLE IF NOT EXISTS usage_counter (
  k   TEXT PRIMARY KEY,   -- "dev:<day>:<id>" | "ip:<day>:<ip>" | "total:<day>:<shard>"
  n   INTEGER NOT NULL DEFAULT 0,
  day TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_usage_counter_day ON usage_counter(day);
-- ניקוי יומן ישן לפי זמן.
CREATE INDEX IF NOT EXISTS idx_audit_ts ON audit_log(ts);
CREATE INDEX IF NOT EXISTS idx_goals_updated ON goals(updated_at);
