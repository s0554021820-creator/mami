# הקמת דיווחים (מייל + WhatsApp) — מדריך צעד‑צעד

המטרה: דיווחי משתמשים יגיעו אליך, והמייל/המספר שלך יישארו **סודיים** (רק בשרת, לא
באפליקציה). כל הסודות נכנסים ל‑**GitHub → Secrets**, וה‑workflow "Deploy Server"
דוחף אותם ל‑Cloudflare אוטומטית. אתה אף פעם לא כותב אותם בקוד.

---

## חלק א' — איפה שמים כל מפתח/סוד ב‑GitHub (זה "מה לעשות עם המפתח")
1. היכנס ל‑`github.com` → המאגר `mami`.
2. **Settings** (בתפריט העליון של המאגר) → בצד שמאל: **Secrets and variables** → **Actions**.
3. לחצן **New repository secret**.
4. **Name** = שם הסוד בדיוק כמו ברשימה למטה (אותיות גדולות). **Secret** = הערך.
5. **Add secret**. חזור על זה לכל סוד.
6. חשוב — כדי שהסודות יגיעו בפועל לשרת: לך ל‑**Actions** → בחר **Deploy Server** →
   **Run workflow**. (כל עוד לא הרצת שוב, סוד חדש לא נדחף ל‑Cloudflare.)

> הערה: `Secrets` מוסתרים לגמרי — אחרי שמירה אי אפשר לראות את הערך שוב, רק להחליף.
> זה בדיוק מה שרצוי: גם למי שרואה את המאגר הציבורי, הערכים לא נחשפים.

---

## חלק ב' — מייל (Resend) — הכי אמין, מומלץ להתחיל מזה
1. היכנס ל‑`resend.com` → הירשם (חינם לנפחים קטנים).
2. אמת את כתובת המייל שלך (זו שאליה יגיעו הדיווחים).
3. **API Keys** → **Create API Key** → העתק את המפתח (מתחיל ב‑`re_...`).
4. ב‑GitHub Secrets הוסף:
   - `RESEND_API_KEY` = המפתח מ‑Resend.
   - `FEEDBACK_EMAIL` = כתובת המייל שלך לקבלת הדיווחים.
   - (לא חובה) `FEEDBACK_FROM` = `Mami <onboarding@resend.dev>` (ברירת מחדל ממילא).
5. הרץ שוב **Deploy Server**.

> מגבלה חשובה של דומיין הבדיקה של Resend (`onboarding@resend.dev`): מותר לשלוח
> **רק לכתובת הרשומה בחשבון Resend שלך** — כלומר בדיוק אליך. מושלם לסודיות. אם
> תרצה לשלוח לכתובות אחרות בעתיד — צריך לאמת דומיין משלך ב‑Resend.

---

## חלק ג' — WhatsApp (אופציונלי, דרך Meta Cloud API)
WhatsApp רגיל **לא** יכול לקבל הודעות אוטומטיות — זו מגבלה של וואטסאפ. צריך
WhatsApp Cloud API (חינמי בהיקף בסיסי) דרך Meta:
1. `developers.facebook.com` → **My Apps** → **Create App** → סוג **Business**.
2. הוסף את מוצר **WhatsApp**. תקבל מספר בדיקה, **Phone Number ID**, ו‑**access token** זמני.
3. ב‑GitHub Secrets הוסף:
   - `WHATSAPP_TOKEN` = ה‑access token.
   - `WHATSAPP_PHONE_ID` = ה‑Phone Number ID.
   - `FEEDBACK_WHATSAPP` = מספר ה‑WhatsApp שלך (05x או 9725x).
4. ב‑Meta, תחת WhatsApp, הוסף את המספר שלך כ‑**recipient** מאומת (לחשבון בדיקה).
5. הרץ שוב **Deploy Server**.

> שתי מגבלות אמת של Meta:
> 1. ה‑access token הזמני פג אחרי ~24 שעות — לשימוש קבוע צריך **System User token**
>    קבוע (ב‑Business Settings). עד אז הערוץ יפסיק לעבוד כל יום.
> 2. מחוץ לחלון 24 שעות מאז שאתה כתבת למספר העסקי, Meta מתירה רק **הודעת‑תבנית
>    מאושרת**, לא טקסט חופשי. לכן ה‑WhatsApp אמין בעיקר אם כתבת לאחרונה למספר.
>
> **המלצה כנה:** מייל (Resend) או טלגרם אמינים הרבה יותר מ‑WhatsApp Cloud API
> לצורך הזה. התחל במייל; WhatsApp כבונוס.

---

## חלק ד' — טלגרם כגיבוי (הכי פשוט, בלי מגבלות)
אם כבר הגדרת בוט טלגרם (`TELEGRAM_BOT_TOKEN`):
1. כתוב משהו לבוט שלך, ואז פתח `https://api.telegram.org/bot<TOKEN>/getUpdates`
   כדי לראות את ה‑`chat.id` שלך.
2. ב‑GitHub Secrets הוסף `TELEGRAM_OWNER_CHAT` = אותו מספר chat.
3. הרץ שוב **Deploy Server**.
הדיווח יישלח לטלגרם רק אם מייל/WhatsApp לא נמסרו — גיבוי שלא נותן דיווח ליפול.

---

## סיכום הסודות
| Secret | למה | חובה? |
|--------|-----|-------|
| `FEEDBACK_EMAIL` | היעד למייל | למייל |
| `RESEND_API_KEY` | שליחת מייל | למייל |
| `FEEDBACK_FROM` | שם/כתובת שולח | לא |
| `FEEDBACK_WHATSAPP` | מספר ה‑WhatsApp שלך | ל‑WhatsApp |
| `WHATSAPP_TOKEN` | טוקן Meta | ל‑WhatsApp |
| `WHATSAPP_PHONE_ID` | מזהה מספר עסקי | ל‑WhatsApp |
| `TELEGRAM_OWNER_CHAT` | גיבוי טלגרם | לא |

אחרי כל שינוי סוד — **Actions → Deploy Server → Run workflow**. בדוק בסוף בשליחת
דיווח‑מבחן מתוך האפליקציה (הגדרות → מידע ופרטיות → דיווח ומשוב).
