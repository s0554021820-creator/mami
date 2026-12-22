# ExecutionRouter — להחליף את התלות ב-Shizuku כברירת מחדל

מטרה: 99% מהמשתמשים בלי ADB/Wireless-Debugging/"עבודה שחורה", ועדיין מקסימום
"מאחורי המסך" — בלי לשקר על מגבלות אנדרואיד.

עובדות קשיחות שאנחנו מכבדים:
1. אפליקציה רגילה לא יכולה לקבל הרשאות Shell ברמת Shizuku בלי Shizuku/רוט/MDM.
2. `ShizukuManager.kt` נשאר Opt-In מתקדם, כבוי כברירת מחדל, עם fallback שקט.
3. כל מה שאפשר בענן/API עובר ל-`server/`.
4. במכשיר: NotificationListener למענה מהיר, Intents/Deep-Links לפעולות יעד,
   `MamiAccessibilityService` רק כגיבוי אופציונלי.

## 1. טבלת מיפוי: "חשבנו שצריך Shizuku" → החלופה האמיתית

| יכולת | מה חשבנו (Shizuku) | החלופה האמיתית ב-prod | מסלול (Lane) | הערה |
|---|---|---|---|---|
| מענה להודעה (WhatsApp/Telegram) | הדבקה דרך shell/נגישות | `MamiNotificationListener.waReplyTo` (RemoteInput) | NOTIFICATION → INTENT | עובד רק כל עוד ההתראה חיה; אחרת deep-link |
| טיוטת מייל / מסמך | אוטומציה על האפליקציה | `server/` (Drafts) או `ACTION_SENDTO`/Docs API | CLOUD → INTENT | כתיבה חיצונית → PolicyGate ASK_USER |
| תזמונים / וובהוקים / עיבוד | שירות רקע מתמשך | `server/` (cron + goals + audit_log) | CLOUD | שורד Doze; לא תלוי במכשיר |
| זיכרון / סנכרון | DB מקומי בלבד | `serverSyncSave/Load` + זיכרון מקומי | CLOUD → local | |
| פתיחת/ניווט באפליקציה | הזרקת מגעים | Intent/Deep-Link (`launchIntent`) | INTENT → ACCESSIBILITY | נגישות רק כ-opt-in |
| שיחה / SMS / שיתוף | שליחה שקטה | `ACTION_CALL`/`ACTION_SENDTO`/`ACTION_SEND` | INTENT | EXTERNAL_WRITE → אישור |
| סיבוב-אוטומטי / בהירות-אוטומטית | `settings put system` | `WRITE_SETTINGS` (אישור חד-פעמי רגיל) | WRITE_SETTINGS | שקט לגמרי, בלי מחשב |
| Wi-Fi/Bluetooth/טיסה/נתונים | `svc wifi …` בשקט | לחיצה עצמית בלוח המהיר (`AutoSys.tryToggle`) | ACCESSIBILITY → SHIZUKU → INTENT | אנדרואיד חוסם שקט מוחלט לאפליקציה חיצונית |
| הסרה/עצירה/ניקוי אפליקציה | `pm uninstall`/`am force-stop` | Intent (`ACTION_DELETE`/App-Details) + נגישות | SHIZUKU(opt-in) → INTENT → ACCESSIBILITY | הרסני → אישור |
| התקנת APK שקטה | `pm install` | **אין חלופת prod** — רק Shizuku (opt-in) או מתקין המערכת | SHIZUKU → INTENT | עדכון מאמי עצמה דרך מתקין רגיל |
| מצב טיסה / reboot / shutdown | shell | **אין חלופת prod שקטה** — פתיחת מסך/תפריט + נגישות | INTENT → ACCESSIBILITY | הגבלת מערכת, לא של מאמי |

prod ללא הרשאות חריגות: **CLOUD, NOTIFICATION, INTENT, WRITE_SETTINGS**.
רק מצב מפתח/opt-in: **ACCESSIBILITY, SHIZUKU**.

## 2. ExecutionRouter (קוד)

`app/src/main/java/com/mami/app/ExecutionRouter.kt` — שכבה **תוספתית** שעוטפת את
`AutoSys`/`ShizukuManager`/`MamiNotificationListener`/`ServerApi`/Intents. לכל יכולת
`planFor()` נותן תוכנית מסלולים מסודרת; `execute()` מפעיל PolicyGate, מנסה מסלולים
לפי הסדר, מדלג על מה שכבוי, רושם Audit, ומסיים ב-no-op מנומס (בלי קריסה).
`systemToggle()` היא דוגמת חיווט מלאה לרכיבים הקיימים.

החיווט בפועל ל-`handleAction` (Device.kt) נשאר לצעד הבא ובאישורך — הקוד הקיים ממשיך
לעבוד כרגיל בינתיים.

## 3. Failure Modes לבדיקה

**Doze / Standby**
- תזמון קריטי רץ ב-`server/` (cron), לא ב-`AlarmManager` בלבד → שורד Doze.
- `notifListenerEnabled`/`cloudAvailable` מוחזרים false בשקט כשאין רשת.

**מסך נעול**
- `chat_reply` דרך RemoteInput לא דורש UI → עובד נעול.
- מסלול ACCESSIBILITY על מסך נעול: `MamiAccessibilityService.instance` עלול להיות
  null → `tryToggle` מחזיר null → נפילה ל-INTENT. אין קריסה.

**שירות כבוי (העיקר)**
- Shizuku כבוי → `shizukuOn()=false` → המסלול מדולג; `ShizukuManager.*` כבר
  מחזירים `-1/false`.
- נגישות כבויה → `accessibilityOn()=false` → מדולג.
- אין רשת → `cloudAvailable` עדיין true אם server מוגדר, אבל ה-executor יחזיר null
  על timeout → נפילה למסלול הבא.

**קריסות ב-MainActivity/MamiScreen**
- כל executor עטוף ב-try/catch בתוך `execute`; חריגה → `MamiLog.e` + מעבר למסלול הבא.
- `handleSharedImage`/שיתוף תמונות: Uri חסר/לא קריא → return שקט, בלי קריסה.

**Audit ב-PolicyGate**
- `evaluateAction` לפני כל ביצוע; DENY/ASK_USER נרשמים ולא מבוצעים.
- `ExecutionRouter.recent()` — 100 הרשומות האחרונות (capability, lane, ok, note).
- בשרת: `audit_log` נפרד לכל צעד של goal.

בדיקות יחידה: `ExecutionRouterTest.kt` (סדר מסלולים, prod/dev, DENY, FINANCIAL),
`PolicyGateTest.kt` (חוקי הברזל).

## 4. קבצים

כל הקבצים כבר במאגר ונקראו ישירות — אין צורך להדביק:
`ShizukuManager.kt`, `AutoSys.kt`, `PolicyGate.kt`, `ServerApi.kt`, `Device.kt`,
`WhatsAppWatcher.kt` (MamiNotificationListener), `MamiAccessibilityService.kt`,
`AndroidManifest.xml`.
