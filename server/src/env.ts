// הטיפוס של כל הסודות וההגדרות שה-Worker מקבל מ-Cloudflare.
// סודות (מפתחות) מוגדרים עם "wrangler secret put <NAME>" - לא נכתבים בקוד.
export interface Env {
  // אחסון (KV) - זיכרון/סנכרון/גיבוי + תור תזכורות מתוזמנות.
  // אופציונלי: הפריסה הראשונה עובדת גם בלי KV (סנכרון/תזכורות פשוט לא יישמרו עד
  // שמוסיפים KV). ראו README.
  MAMI_KV?: KVNamespace;

  // מסד נתונים רלציוני (Cloudflare D1 / SQLite): זיכרון, רשימות, תזכורות.
  // אופציונלי: בלי binding הכול עובד כמקודם (מול הזיכרון המקומי), רק בלי סנכרון ענן.
  MAMI_DB?: D1Database;

  // דפדפן מרוחק (Cloudflare Browser Rendering) - RemoteBrowserWorker.
  // אופציונלי: בלי Workers בתשלום + הפעלת Browser Rendering ה-binding לא קיים,
  // ואז מאמי נופלת בחן ל-handoff. הטיפוס any כדי לא לחייב תלות בזמן טיפוסים.
  BROWSER?: any;

  // משתנים לא-סודיים (מ-wrangler.toml)
  ALLOW_ORIGIN: string;
  AI_DAILY_LIMIT?: string; // תקרת בקשות AI ביום, לכל המשתמשים יחד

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
  TELEGRAM_OWNER_CHAT?: string; // chat של הבעלים - גיבוי לדיווחים (סוד, לא בלקוח)

  // דיווחים/משוב מהמשתמשים → לבעלים בלבד. כתובת + מפתח נשמרים כסודות שרת,
  // לעולם לא בקוד הלקוח ולא ב-APK.
  FEEDBACK_EMAIL?: string;   // כתובת היעד (הבעלים)
  FEEDBACK_FROM?: string;    // כתובת/שם השולח (ברירת מחדל: onboarding@resend.dev)
  RESEND_API_KEY?: string;   // מפתח Resend לשליחת מייל

  // ערוץ WhatsApp לדיווחים (WhatsApp Cloud API של Meta). היעד + הטוקן סודות שרת.
  FEEDBACK_WHATSAPP?: string; // מספר היעד (05X או 9725X)
  WHATSAPP_TOKEN?: string;    // access token מ-Meta
  WHATSAPP_PHONE_ID?: string; // Phone Number ID של העסק

  // התראות push (FCM, שלב "מאמי יוזמת")
  FCM_PROJECT_ID?: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;
}
