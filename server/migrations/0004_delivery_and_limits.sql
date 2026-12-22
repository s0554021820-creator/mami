-- האם ההודעה על הפעלת המעקב באמת נמסרה (טלגרם או האפליקציה). 0 = עדיין לא, ננסה שוב.
-- ברירת המחדל 1 כדי שמעקבים ישנים שכבר הופעלו לא ישלחו הודעה מחדש.
ALTER TABLE watches ADD COLUMN notified INTEGER NOT NULL DEFAULT 1;

-- מונה יומי כולל לבקשות AI (הגנה על התקציב): הגדלה אטומית, בלי מגבלת הכתיבות של KV.
CREATE TABLE IF NOT EXISTS usage_daily (
  day TEXT PRIMARY KEY,
  n   INTEGER NOT NULL DEFAULT 0
);
