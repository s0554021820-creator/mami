# שרת מאמי (Mami Server)

שרת צד-שרת למאמי, רץ על **Cloudflare Workers** (חינמי כמעט לגמרי, בלי לנהל מכונה).
הוא מחביא את המפתחות, נותן AI/מחברים מובנים בלי שהמשתמש יביא מפתח, ובהמשך גם
התראות push, webhook לטלגרם, וסנכרון בין מכשירים.

## מה כבר יש
- `GET /health` — בדיקה שהשרת חי.
- `POST /ai/chat` — פרוקסי ל-AI (Groq / Gemini / Claude / NVIDIA) עם המפתחות של השרת ו-fallback אוטומטי.
- `POST /sync/save` + `GET /sync/load` — גיבוי/סנכרון בענן לפי מכשיר (דורש KV, ראו למטה).
- `GET /tools/weather?city=...` + `GET /tools/news?topic=...` — כלים מובנים בלי מפתח (Open-Meteo, Google News).
- `POST /telegram/webhook` — מאמי עונה בטלגרם לבד (צריך טוקן בוט ולרשום webhook).
- `scheduled()` — תשתית ל"מאמי יוזמת" (תזכורות/בוקר טוב), תתמלא בשלב ה-push.

---

# ⭐ דרך א' — פריסה מהטלפון (מומלץ, בלי מחשב)

הכול קורה ב-github.com ובדפדפן. GitHub יפרוס את השרת בשבילך.

### 1. חשבון Cloudflare (פעם אחת, חינם)
- היכנס ל-https://dash.cloudflare.com/sign-up וצור חשבון.
- אחרי ההתחברות, ב-URL של לוח הבקרה תראה את ה-**Account ID** (מחרוזת ארוכה).
  אפשר גם: בלוח הבקרה → Workers & Pages → בצד ימין כתוב **Account ID**. העתק אותו.

### 2. צור API Token של Cloudflare
- פתח https://dash.cloudflare.com/profile/api-tokens
- **Create Token** → בחר את התבנית **Edit Cloudflare Workers** → Continue → Create Token.
- העתק את הטוקן (מוצג פעם אחת בלבד).

### 3. הוסף את ה-Secrets ל-GitHub
ב-github.com, בתוך המאגר `mami`:
**Settings → Secrets and variables → Actions → New repository secret**.
הוסף אחד-אחד (השם משמאל, הערך מימין):

חובה:
- `CLOUDFLARE_API_TOKEN` — הטוקן משלב 2.
- `CLOUDFLARE_ACCOUNT_ID` — ה-Account ID משלב 1.
- `APP_TOKEN` — סיסמה אקראית שתמציא (למשל 20 תווים). האפליקציה תשלח אותה כדי להזדהות מול השרת.

מפתחי AI (הוסף לפחות אחד — מומלץ את השלושה שיש לך):
- `GROQ_API_KEY`
- `NVIDIA_API_KEY`
- `CLAUDE_API_KEY`
- `GEMINI_API_KEY` (אופציונלי)

אופציונלי (לטלגרם, בהמשך):
- `TELEGRAM_BOT_TOKEN`, `TELEGRAM_WEBHOOK_SECRET`

### 4. הרץ את הפריסה
ב-github.com → לשונית **Actions** → בצד שמאל בחר **Deploy Server** →
כפתור **Run workflow** → **Run workflow**.
המתן ~דקה שהריבוע יהפוך ירוק (✓).

### 5. מצא את כתובת השרת
- בלוח הבקרה של Cloudflare → **Workers & Pages** → `mami-server` → הכתובת מסוג
  `https://mami-server.<שם-שלך>.workers.dev`.
- בדוק: פתח בדפדפן `https://.../health` — צריך להחזיר `{"ok":true,...}`.

### 6. חבר את האפליקציה
באפליקציית מאמי: **הגדרות → מחברים → שרת מאמי** — הדבק את ה-URL ואת ה-`APP_TOKEN`.
**ושלח לי את ה-URL** כאן בצ'אט כדי שאוודא הכול ואמשיך לשלבים הבאים.

> כל שינוי עתידי בקוד השרת שאני דוחף → GitHub מפרוס מחדש אוטומטית. אתה לא צריך לעשות כלום.

---

# דרך ב' — פריסה ממחשב (אם יש לך מחשב ואתה מעדיף)

בתוך התיקייה `server`:
```
npm install
npx wrangler login          # ייפתח דפדפן, לחץ Allow
npx wrangler secret put APP_TOKEN        # סיסמה אקראית
npx wrangler secret put GROQ_API_KEY     # רק אלה שיש לך
npx wrangler secret put NVIDIA_API_KEY
npx wrangler secret put CLAUDE_API_KEY
npx wrangler deploy
```
בסוף תקבל כתובת `https://mami-server.<שם>.workers.dev`.

---

## סנכרון/גיבוי בין מכשירים (KV) — אופציונלי, בהמשך
הפריסה הראשונה עובדת גם בלי זה. כדי להפעיל:
1. Cloudflare → Workers & Pages → KV → **Create a namespace**, בשם `MAMI_KV`. העתק את ה-`id`.
2. ערוך `server/wrangler.toml` (אפשר דרך github.com מהטלפון: פתח את הקובץ → ✏️),
   בטל את ההערה (מחק `# `) מהשורות של `[[kv_namespaces]]` והחלף `REPLACE_WITH_KV_ID` ב-id.
3. commit → GitHub יפרוס מחדש לבד.

## מסד נתונים (D1) — אוטומטי לגמרי
מאמי משתמשת ב-**Cloudflare D1** (מסד נתונים SQL אמיתי, חינם) לזיכרון, רשימות
ותזכורות - מסונכרנים בין מכשירים וזמינים לשרת גם כשהטלפון כבוי.

אין צורך בשום צעד ידני: ה-Action של הפריסה **יוצר את מסד הנתונים `mami-db` לבד**
בפעם הראשונה, מזריק את ה-id ל-`wrangler.toml`, ומריץ את המיגרציות (`server/migrations/`).
הדרישה היחידה: ל-`CLOUDFLARE_API_TOKEN` שלך צריכות להיות הרשאות **D1 (Edit)**. אם
הטוקן ישן ובלי זה - צור טוקן חדש ב-Cloudflare (My Profile → API Tokens) והרץ שוב.

נקודות קצה (כולן דורשות `X-App-Token` ו-`X-Device-Id`):
`GET/POST /db/memory`, `GET/POST /db/lists`, `GET/POST /db/reminders`.

## טלגרם-עונה-לבד — אופציונלי, בהמשך
1. ב-GitHub הוסף Secrets: `TELEGRAM_BOT_TOKEN` (מ-@BotFather) ו-`TELEGRAM_WEBHOOK_SECRET` (מחרוזת אקראית).
2. הרץ שוב את ה-Deploy Server (Actions).
3. פתח בדפדפן פעם אחת: `https://<הכתובת-שלך>/telegram/setup`.
מעכשיו כל הודעה לבוט → מאמי עונה לבד.

## דיווחים ומשוב מהמשתמשים (נקודת קצה /feedback)
דיווחי משתמשים (באג/הצעה/תגובה + תמונות/סרטונים) מגיעים אליך — **כתובת היעד נשמרת
רק בשרת, לעולם לא באפליקציה ולא ב-APK**. הגדר כ-Secrets (לא בקוד):
- `FEEDBACK_EMAIL` — כתובת המייל שלך לקבלת הדיווחים.
- `RESEND_API_KEY` — מפתח מ-resend.com (חינמי לנפחים קטנים). עם דומיין הבדיקה של
  Resend אפשר לשלוח רק לכתובת הרשומה בחשבון Resend שלך — כלומר בדיוק אליך.
- `FEEDBACK_FROM` — אופציונלי, כתובת/שם השולח (ברירת מחדל: onboarding@resend.dev).
- `TELEGRAM_OWNER_CHAT` — אופציונלי, גיבוי: אם שום ערוץ אחר לא נמסר, הדיווח יישלח
  ל-chat הזה בטלגרם במקום להיאבד.

ערוץ WhatsApp (אופציונלי, בנוסף למייל):
- `FEEDBACK_WHATSAPP` — מספר ה-WhatsApp שלך לקבלת הדיווחים (05X או 9725X).
- `WHATSAPP_TOKEN` + `WHATSAPP_PHONE_ID` — מ-WhatsApp Cloud API של Meta.
- מגבלת Meta: מחוץ לחלון 24 שעות מאז שכתבת למספר העסקי, מותר רק הודעות-תבנית
  מאושרות ולא טקסט חופשי. לכן למהימנות מלאה, מייל או טלגרם עדיפים.

המשתמש לא רואה מייל/מספר/שם ולא שזה מייל — רק כפתור "שלח דיווח". הדיווח נשלח לכל
הערוצים שהגדרת (מייל + WhatsApp), וטלגרם כגיבוי אם אף אחד לא נמסר.

---

## מה אני (קלוד) צריך ממך כדי להמשיך לשלבים הבאים
- **אחרי שתפרוס** — תן לי את הכתובת (ה-URL) כדי שאחבר אליה את האפליקציה ואוודא.
- **לטלגרם webhook** — טוקן בוט מ-@BotFather.
- **ל-push ("מאמי יוזמת")** — פרויקט Firebase (אסביר צעד-אחר-צעד כשנגיע).
- **לווידאו AI / טלפוניה** — מפתח של שירות מתאים (אסביר ואומר בדיוק מה לפתוח).

כל שאר הקוד — אני כותב. אתה רק פותח חשבונות, מדביק מפתחות ב-GitHub, ולוחץ Run.
