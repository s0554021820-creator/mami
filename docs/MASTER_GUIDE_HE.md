# מדריך מאמי — מה לעשות בכל דבר (מהטלפון)

מדריך מלא לבעלים. אתה רק פותח חשבונות, מדביק סודות ב‑GitHub, ולוחץ Run — את הקוד
אני כותב. כל הקישורים מותאמים לטלפון.

המאגר שלך: `s0554021820-creator/mami`

---

## 1. הוספת סוד ב‑GitHub (הבסיס לכל השאר)
1. פתח בדפדפן:
   `https://github.com/s0554021820-creator/mami/settings/secrets/actions/new`
2. **Name** = שם הסוד (אותיות גדולות, בדיוק כמו בטבלה למטה).
3. **Secret** = הערך.
4. **Add secret**. חזור לכל סוד.
- אחרי שמירה אי אפשר לראות ערך שוב, רק להחליף (זו הסודיות).
- 404? אתה לא מחובר כ‑`s0554021820-creator` או אין לך הרשאת Owner.

---

## 2. פריסת השרת (אחרי כל שינוי סוד)
1. פתח: `https://github.com/s0554021820-creator/mami/actions/workflows/deploy-server.yml`
2. **Run workflow** → **Run workflow**.
3. חכה שיסתיים בירוק. זה דוחף את כל הסודות ל‑Cloudflare ומעלה את השרת.

**סודות חובה לשרת:** `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `APP_TOKEN`,
ולפחות מפתח AI אחד (`GROQ_API_KEY` / `CLAUDE_API_KEY` / `GEMINI_API_KEY` / `NVIDIA_API_KEY`).

---

## 3. בניית האפליקציה והתקנה
1. פתח: `https://github.com/s0554021820-creator/mami/actions/workflows/build.yml`
   (רץ אוטומטית בכל שינוי; אפשר גם **Run workflow** ידני).
2. כשמסתיים בירוק — הורד את ה‑APK העדכני:
   `https://github.com/s0554021820-creator/mami/releases/latest/download/app-debug.apk`
3. בטלפון: פתח את הקובץ → אשר "התקנה ממקור לא ידוע" → התקן.
- "ההורדה הצליחה אך לא נפתח המתקין"? פתח את קובץ ה‑APK מאפליקציית **Files/קבצים**,
  לא מתוך הדפדפן.

---

## 4. דיווחים ומשוב → אליך (מייל / WhatsApp / טלגרם)
כל הסודות נכנסים לפי חלק 1, ואז פריסה לפי חלק 2.

### מייל (Resend) — הכי אמין, התחל מזה
1. `resend.com` → הרשמה (חינם) → אמת את המייל שלך.
2. **API Keys → Create API Key** → העתק (`re_...`).
3. סודות: `RESEND_API_KEY` = המפתח · `FEEDBACK_EMAIL` = המייל שלך.
- דומיין הבדיקה של Resend שולח רק אליך (הכתובת הרשומה) — מושלם לסודיות.

### WhatsApp (אופציונלי, Meta Cloud API)
1. `developers.facebook.com` → Create App (Business) → הוסף מוצר **WhatsApp**.
2. קח **access token** + **Phone Number ID**, ואמת את המספר שלך כנמען.
3. סודות: `WHATSAPP_TOKEN` · `WHATSAPP_PHONE_ID` · `FEEDBACK_WHATSAPP` (המספר שלך).
- מגבלות אמת: הטוקן הזמני פג אחרי ~24ש' (צריך System User token קבוע), ומחוץ
  לחלון 24ש' מותר רק הודעת‑תבנית מאושרת. לכן מייל/טלגרם אמינים יותר.

### טלגרם כגיבוי (הכי פשוט)
1. צריך `TELEGRAM_BOT_TOKEN` (מ‑@BotFather) שכבר מוגדר.
2. כתוב לבוט, ואז פתח `https://api.telegram.org/bot<TOKEN>/getUpdates` → קח `chat.id`.
3. סוד: `TELEGRAM_OWNER_CHAT` = אותו מספר.

**בדיקה:** באפליקציה → הגדרות → מידע ופרטיות → "דיווח ומשוב" → שלח דיווח‑מבחן.

---

## 5. טבלת כל הסודות
| Secret | למה | חובה? |
|--------|-----|-------|
| CLOUDFLARE_API_TOKEN | פריסת השרת | חובה |
| CLOUDFLARE_ACCOUNT_ID | פריסת השרת | חובה |
| APP_TOKEN | סיסמת אפליקציה↔שרת | חובה |
| GROQ_API_KEY / CLAUDE_API_KEY / GEMINI_API_KEY / NVIDIA_API_KEY | מנוע AI | לפחות אחד |
| TELEGRAM_BOT_TOKEN | בוט טלגרם | לפיצ'רים של טלגרם |
| FEEDBACK_EMAIL + RESEND_API_KEY | דיווחים למייל | לדיווחי מייל |
| FEEDBACK_WHATSAPP + WHATSAPP_TOKEN + WHATSAPP_PHONE_ID | דיווחים ל‑WhatsApp | ל‑WhatsApp |
| TELEGRAM_OWNER_CHAT | גיבוי דיווחים | לא |

כל סוד שלא הוגדר — פשוט מדולג, והשרת עובד בלעדיו.

---

## 6. הגדרות באפליקציה עצמה (פעם ראשונה)
- **הרשאות לפי צורך**: גישה להתראות (לקריאה/תשובה בוואטסאפ), מיקרופון, אנשי קשר,
  מיקום — כל אחת לפי הצורך, רק מה שאתה רוצה.
- **שפה**: הגדרות → שפה — עכשיו ~65 שפות; השם "מאמי" מופיע בשפה שבחרת.
- **מילת הפעלה / "היי מאמי"**: בסעיף מילת ההפעלה.
- **אבטחה**: נעילת אפליקציה, מניעת צילומי מסך, הצפנת גיבוי.

---

## 7. כלל הברזל שלנו
- אני לא כותב סודות/מיילים/מספרים בקוד — הכול דרך Secrets.
- כל שינוי עולה ל‑CI ונבדק לפני שאני אומר "בוצע".
- אימות סופי על מכשיר — תמיד אצלך.
