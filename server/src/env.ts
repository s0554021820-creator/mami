// הטיפוס של כל הסודות וההגדרות שה-Worker מקבל מ-Cloudflare.
// סודות (מפתחות) מוגדרים עם "wrangler secret put <NAME>" - לא נכתבים בקוד.
export interface Env {
  // אחסון (KV) - זיכרון/סנכרון/גיבוי + תור תזכורות מתוזמנות.
  // אופציונלי: הפריסה הראשונה עובדת גם בלי KV (סנכרון/תזכורות פשוט לא יישמרו עד
  // שמוסיפים KV). ראו README.
  MAMI_KV?: KVNamespace;

  // משתנים לא-סודיים (מ-wrangler.toml)
  ALLOW_ORIGIN: string;

  // --- סודות (wrangler secret put) ---
  // מפתח אפליקציה משותף: האפליקציה שולחת אותו בכותרת כדי שהשרת לא יהיה פתוח לכולם
  APP_TOKEN?: string;

  // מפתחות מנועי AI (השרת מחזיק אותם, לא המכשיר)
  GROQ_API_KEY?: string;
  GEMINI_API_KEY?: string;
  CLAUDE_API_KEY?: string;
  NVIDIA_API_KEY?: string;

  // טלגרם (שלב webhook)
  TELEGRAM_BOT_TOKEN?: string;
  TELEGRAM_WEBHOOK_SECRET?: string;

  // התראות push (FCM, שלב "מאמי יוזמת")
  FCM_PROJECT_ID?: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;

  // טלפוניה (סוכן שיחות "ספידי") - Twilio. בלי אלה שיחות אמיתיות לא מתבצעות.
  TWILIO_ACCOUNT_SID?: string;
  TWILIO_AUTH_TOKEN?: string;
  TWILIO_NUMBER?: string; // מספר Twilio שממנו מחייגים (E.164)
}
