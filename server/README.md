# שרת מאמי (Mami Server)

שרת צד-שרת למאמי, רץ על **Cloudflare Workers** (חינמי כמעט לגמרי, בלי לנהל מכונה).
הוא מחביא את המפתחות, נותן AI/מחברים מובנים בלי שהמשתמש יביא מפתח, ובהמשך גם
התראות push, webhook לטלגרם, וסנכרון בין מכשירים.

## מה כבר יש
- `GET /health` — בדיקה שהשרת חי.
- `POST /ai/chat` — פרוקסי ל-AI (Groq / Gemini / Claude / NVIDIA) עם המפתחות של השרת ו-fallback אוטומטי.
- `POST /sync/save` + `GET /sync/load` — גיבוי/סנכרון בענן לפי מכשיר.
- `GET /tools/weather?city=...` + `GET /tools/news?topic=...` — כלים מובנים בלי מפתח (Open-Meteo, Google News).
- `POST /telegram/webhook` — מאמי עונה בטלגרם לבד (צריך להגדיר טוקן בוט ולרשום webhook).
- `scheduled()` — תשתית ל"מאמי יוזמת" (תזכורות/בוקר טוב), תתמלא בשלב ה-push.

### הפעלת טלגרם-עונה-לבד (אחרי הפריסה)
1. הגדר את הטוקן של הבוט (מ-@BotFather) ואת סוד ה-webhook:
```
npx wrangler secret put TELEGRAM_BOT_TOKEN
npx wrangler secret put TELEGRAM_WEBHOOK_SECRET   # בחר מחרוזת אקראית
```
2. פרוס מחדש: `npx wrangler deploy`
3. רשום את ה-webhook — פתח בדפדפן פעם אחת: `https://<הכתובת-שלך>/telegram/setup`
מעכשיו כל הודעה לבוט → מאמי עונה לבד.

---

## איך מעלים לאוויר — צעד אחר צעד (מה שרק אתה יכול לעשות)

### 1. חשבון Cloudflare (פעם אחת, חינם)
היכנס ל-https://dash.cloudflare.com/sign-up וצור חשבון.

### 2. התקנת הכלי והתחברות
במחשב, בתוך התיקייה `server`:
```
npm install
npx wrangler login
```
(ייפתח דפדפן לאישור — לחץ Allow.)

### 3. יצירת אחסון (KV) — פעם אחת
```
npx wrangler kv namespace create MAMI_KV
```
העתק את ה-`id` שמתקבל, ופתח את `wrangler.toml` — החלף את
`REPLACE_WITH_KV_ID` ב-id הזה.

### 4. הגדרת הסודות (המפתחות — לא נכתבים בקוד)
הרץ רק את אלה שיש לך (לפחות אחד ממנועי ה-AI):
```
npx wrangler secret put APP_TOKEN        # בחר סיסמה אקראית - האפליקציה תשלח אותה
npx wrangler secret put GROQ_API_KEY
npx wrangler secret put GEMINI_API_KEY
npx wrangler secret put CLAUDE_API_KEY
npx wrangler secret put NVIDIA_API_KEY
```
(כל פקודה תבקש להדביק את הערך.)

### 5. פרסום
```
npx wrangler deploy
```
בסוף תקבל כתובת כמו `https://mami-server.<שם>.workers.dev`.
**שמור את הכתובת ואת ה-APP_TOKEN** — נזין אותם באפליקציית מאמי (בהגדרות > מחברים > שרת מאמי).

### 6. בדיקה
פתח בדפדפן `https://.../health` — אמור להחזיר `{"ok":true,...}`.

---

## מה אני (קלוד) צריך ממך כדי להמשיך לשלבים הבאים
- **אחרי שתפרוס** — תן לי את הכתובת (ה-URL) כדי שאחבר אליה את האפליקציה.
- **לטלגרם webhook** — נשתמש בטוקן הבוט שכבר יצרת (@BotFather).
- **ל-push ("מאמי יוזמת")** — צריך פרויקט Firebase (אסביר צעד-אחר-צעד כשנגיע).
- **לווידאו AI / טלפוניה** — מפתח של שירות מתאים (אסביר ואומר בדיוק מה לפתוח).

כל שאר הקוד — אני כותב. אתה רק פותח חשבונות, מדביק מפתחות, ולוחץ deploy.
