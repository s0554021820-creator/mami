import { Env } from "./env";

// בדיקת מפתח אפליקציה: האפליקציה שולחת את אותו טוקן שהוגדר כסוד APP_TOKEN,
// בכותרת X-App-Token (או Authorization: Bearer ...). כך השרת לא פתוח לכולם.
// אם לא הוגדר APP_TOKEN בכלל - לא חוסמים (נוח לפיתוח), אבל ב-README ממליצים להגדיר.
export function checkAppToken(req: Request, env: Env): boolean {
  // אבטחה (fail-closed): אם לא הוגדר APP_TOKEN - חוסמים הכל, לא פותחים. בשרת אמיתי
  // באוויר "נכשל-פתוח" פירושו שכל אחד יכול לשרוף את מפתחות ה-AI (כסף אמיתי) ולגעת
  // בנתונים ב-KV. עדיף שהשרת ייפול-סגור. ה-APP_TOKEN מוגדר כ-Secret ב-Cloudflare.
  if (!env.APP_TOKEN) return false;
  const h = req.headers.get("X-App-Token") || "";
  const auth = req.headers.get("Authorization") || "";
  const bearer = auth.toLowerCase().startsWith("bearer ") ? auth.slice(7) : "";
  const given = h || bearer;
  return given.length > 0 && safeEqual(given, env.APP_TOKEN);
}

// השוואה בזמן קבוע (מונע דליפת מידע דרך זמן תגובה).
export function safeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

// טוקן ב-?token= (לנוחות דפדפן): השוואה בזמן קבוע, ונכשל-סגור אם לא הוגדר APP_TOKEN.
export function checkQueryToken(url: URL, env: Env): boolean {
  const q = url.searchParams.get("token") || "";
  return !!env.APP_TOKEN && q.length > 0 && safeEqual(q, env.APP_TOKEN);
}

// מזהה מכשיר לסנכרון/זיכרון. המזהה הוא UUID אקראי שהאפליקציה יוצרת פעם אחת, והוא
// משמש בפועל כ"מפתח" לנתונים של המכשיר - לכן אין יותר דלי משותף "anon" (שכל אחד
// עם הטוקן יכול היה לקרוא ממנו), ומזהה קצר/חשוד נדחה. מחזיר null אם המזהה לא תקין.
const DEVICE_ID_RE = /^[A-Za-z0-9-]{16,64}$/;
export function deviceId(req: Request): string | null {
  const d = (req.headers.get("X-Device-Id") || "").trim();
  return DEVICE_ID_RE.test(d) ? d : null;
}
