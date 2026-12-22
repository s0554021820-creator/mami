# WhatsAppApprovalFlow — עוזר וואטסאפ באישור מלא

מטרה: פיצ'ר שימושי למיליונים, שעובד **באישור מלא** בלי עבודה שחורה והרשאות קצה:
מספרים חדשים, חיפוש הודעות ישנות, וחיפוש ויזואלי (תמונות שנשלחו / תמונות פרופיל
מאונדקסות). קובץ: `app/src/main/java/com/mami/app/WhatsAppApprovalFlow.kt` (+ טסטים).

## עיקרון-על: הפרדה בשכבת הנתונים
- **קריאה / אינדוקס / חיפוש / טיוטה** — בטוח, בלי תופעות לוואי: `WaSearch`, `WaIndex`, `prepareDraft`.
- **שליחה** — רק דרך `buildApprovalCard` → אישור → מסלול מאושר. אין שליחה אוטומטית בקובץ.

## 1. קלט חופשי בעברית → מסלול

| בקשה | פונקציה | מקור |
|---|---|---|
| "מי כתב לי סורי?" | `WaSearch.byText` | אינדקס הודעות מקומי (נגזר מ-`loadWaMessages`) |
| "מי שלח תמונה של קוף?" | `WaSearch.bySentImage` | `WaIndex` (source=SENT_MEDIA) |
| "מי בתמונת הפרופיל עם אקדח?" | `WaSearch.byProfileAvatar` | `WaIndex` (source=PROFILE_AVATAR_CACHE) |
| "שלח ל-054-1234567 שאני מאחר" | `prepareDraft` → `buildApprovalCard` | נרמול + כרטיס אישור |
| תזכורת מעקב | `scheduleFollowup` | `SchedAction` חד-פעמי (fireAt) |

## 2. זיכרון, אינדוקס וחיפוש ויזואלי
- **אינדקס הודעות**: נגזר מ-`WaMessage(sender,text,timestamp,app)` הקיים (NotificationListener כבר אוסף).
  מספר מנורמל נגזר ב-`WaPhone` כשה-sender הוא מספר (שולח לא שמור).
- **אינדקס תמונות מועשר** (חדש, נפרד מ-`photo_index.json` של הגלריה): `WaImageEntry`
  עם `labels` (דרך `describeImage` הקיים), `senderName`+`normalizedPhone`, `confidence`,
  ו-`source ∈ {SENT_MEDIA, PROFILE_AVATAR_CACHE}`. נשמר ב-`wa_image_index.json`.
- **כנות**: `confidence` אף פעם לא מומצא; תמונת פרופיל מוגבלת ל-≤70; תמונה ישנה (>30 יום)
  מקבלת הערה "ייתכן שלא מעודכנת"; אינדקס ריק → `guidance` עם כפתור חיפוש ממוקד,
  בלי להשאיר את המשתמש במסך חיפוש ריק.

## 3. מנוע תוצאות + שלב ביניים
`WaSearchResult(candidates, guidance)`. כל `WaCandidate`: שולח, מספר מנורמל, תאריך,
קטע טקסט/תגית תמונה, confidence, הערה. ה-UI מציג רשימה ואז:
`[הכן טיוטה] [העתק מספר] [פתח שיחה] [שלח דרך מסלול מאושר]` — במקום "לפתוח וואטסאפ ולהיעצר".

## 4. ביצוע ללא חסימות (מאחורי המסך כשאפשר)
- **קריאה/אינדוקס**: NotificationListener + זיכרון מקומי + `WaIndex` — לא תלוי בפתיחת UI של וואטסאפ.
- **מענה מהיר**: `quickReplyIfLive` → `MamiNotificationListener.waReplyTo` (RemoteInput, בלי UI) כשיש התראה חיה.
- **שליחה**:
  - מיליוני משתמשים: `deepLinkIntent` (wa.me עם `waNumber` מנורמל) — משוגר **רק אחרי אישור**.
  - Opt-In/עסקי: `sendViaApprovedRoute` — נקודת חיבור ל-WhatsApp Business API דרך `server/`.
    כרגע לא מוגדר ומחזיר כישלון כן (בלי להעמיד פנים).

## 5. שער אישור (PolicyGate) וסגירת לולאה
- `buildApprovalCard`: שליחה = `whatsapp` → `EXTERNAL_WRITE` → **ASK_USER** (אלא אם אישור מראש מפורש).
- הכרטיס מציג: יעד, סימון ⚠️ מספר חדש, תקציר ההודעה/התמונה, כפתורי שלח/ערוך/פתח/העתק/בטל, והחלטת המדיניות.
- לוג: `MamiLog` + אפשר להצליב עם `ExecutionRouter.recent()`.
- מעקב: `scheduleFollowup(afterMinutes, text)` — תזכורת חד-פעמית אחרי השליחה.

## קבצים לחיבור
**אף אחד — הכול כבר ב-`mami-main` ונקרא ישירות**: `WhatsAppAgent.kt` (WaAgent),
`WhatsAppWatcher.kt` (WaMessage/loaders/MamiNotificationListener), `ImageIndex.kt`
(describeImage/PhotoEntry), `PolicyGate.kt`, `Reminders.kt`, `ScheduledActions.kt`,
`MainActivity.kt` (waNumber), `MamiScreen.kt` (decodeBitmapSafe).

## מה שנשאר (באישורך)
1. חיווט UI: כרטיס תוצאות + כרטיס אישור ב-`MamiScreen`.
2. אינדוקס תמונות בפועל ב-`MamiNotificationListener.onNotificationPosted`
   (קריאת `EXTRA_PICTURE`/`bigLargeIcon` → `WaIndex.indexImage(... SENT_MEDIA ...)`).
3. חיבור `parseIntent` של ה-AI לפעולות החדשות (wa_search_text / wa_search_image / wa_send).
