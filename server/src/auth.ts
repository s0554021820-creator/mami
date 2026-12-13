import { Env } from "./env";

// בדיקת מפתח אפליקציה: האפליקציה שולחת את אותו טוקן שהוגדר כסוד APP_TOKEN,
// בכותרת X-App-Token (או Authorization: Bearer ...). כך השרת לא פתוח לכולם.
// אם לא הוגדר APP_TOKEN בכלל - לא חוסמים (נוח לפיתוח), אבל ב-README ממליצים להגדיר.
export function checkAppToken(req: Request, env: Env): boolean {
  if (!env.APP_TOKEN) return true; // לא הוגדר סוד - לא חוסמים
  const h = req.headers.get("X-App-Token") || "";
  const auth = req.headers.get("Authorization") || "";
  const bearer = auth.toLowerCase().startsWith("bearer ") ? auth.slice(7) : "";
  const given = h || bearer;
  return given.length > 0 && safeEqual(given, env.APP_TOKEN);
}

// השוואה בזמן קבוע (מונע דליפת מידע דרך זמן תגובה).
function safeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

// מזהה מכשיר (לא מזהה אישית) לסנכרון/זיכרון. אם אין - "anon".
export function deviceId(req: Request): string {
  const d = req.headers.get("X-Device-Id") || "";
  return d.trim() || "anon";
}
