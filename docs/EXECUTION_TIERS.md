# Execution Tiers — מנוע היברידי "מאחורי המסך" בלי APIs שקריים

מטרה: תחושה כמעט-אוטונומית למשתמש, בכבוד מלא למגבלות אנדרואיד. **בלי** לחיצות שקטות
בתוך WhatsApp/TikTok/Instagram/Facebook בלי נגישות, ובלי להבטיח שליטה שקטה באפליקציות
סגורות. במקום זה — מדרגות ביצוע.

## המדרגות
- **Tier 0 — Cloud Agent (`server/`)**: תזמונים, וובהוקים, אינטגרציות רשמיות, סיכומים,
  הכנת טיוטות, תורים, הצלבת הקשר. שורד Doze/מסך נעול כי לא תלוי במכשיר.
- **Tier 1 — Passive Capture & Index**: `MamiNotificationListener` + `WaIndex`/`ImageIndex`
  + `DiscoveryIndex` — טקסט, תמונות שנשלחו (SENT_MEDIA), מטמון פרופילים (PROFILE_AVATAR_CACHE)
  עם Confidence, טון/רגש, הבטחות פתוחות, appSource.
- **Tier 2 — Direct Action / Reply**: `MamiNotificationListener.waReplyTo` (RemoteInput)
  כשיש התראה חיה, או שליחה דרך API/Webhook מאושר.
- **Tier 3 — Approval & Handoff**: `ApprovalCardModel` + `PolicyGate` — יעד מנורמל
  (05x↔9725x, ⚠️ מספר חדש), ראיה מהאינדקס, כפתורי [אשר ושלח]/[ערוך]/[העתק]/[פתח שיחה].
- **Tier 4 — Opt-In Power Mode**: `ShizukuManager`/`MamiAccessibilityService` — מבודד, כבוי
  כברירת מחדל, fallback שקט, לוג מלא (ראה `ExecutionRouter`).

## דיאגרמת זרימה — Action Inbox + ExecutionRouter + DiscoveryIndex

```
         בקשת משתמש (קול/טקסט)
                 │
                 ▼
        ┌──────────────────┐     חיפוש/איתור
        │   Action Inbox   │────────────────────────────┐
        │ (parse → actions)│                             ▼
        └──────────────────┘                   ┌───────────────────┐
                 │ שליחה/פעולה                   │  DiscoveryIndex   │
                 ▼                               │  (Tier 1, קריאה)  │
        ┌──────────────────┐                     │  טקסט/תמונה/פרופיל │
        │  ExecutionRouter │                     │  +טון +appSource  │
        │ בחירת Tier + GATE│                     └─────────┬─────────┘
        └───────┬──────────┘                               │ מועמדים+ביטחון
     PolicyGate │ ALLOW/ASK/DENY                            ▼
                ▼                                 ┌───────────────────┐
   ┌────────────────────────────┐                │  כרטיס מועמדים     │
   │ Tier0 Cloud → Tier1 Index  │                │ (לא מסך ריק לעולם) │
   │ → Tier2 Reply/API          │                └─────────┬─────────┘
   │ → Tier3 Approval Card      │◄─────────────────────────┘ בחר יעד
   │ → Tier4 Opt-In (fallback)  │
   └───────────┬────────────────┘
               ▼
        ביצוע + Audit (ExecutionRouter.recent / server audit_log)
               │
               ▼
        תזכורת מעקב אופציונלית (ScheduledActions, fireAt חד-פעמי)
```

**הפרדה קשיחה**: DiscoveryIndex (איתור) ↔ ExecutionRouter+ApprovalCard (שליחה). חיפוש כושל
מחזיר תמיד כרטיס מועמדים או הסבר+הכוונה — אף פעם לא פתיחת אפליקציה עיוורת.

## קוד (קיים במאגר, קומפל + נבדק ב-CI)
- `ExecutionRouter.kt` — בחירת Tier אוטומטית + זמינות + fallback + no-op בטוח + Audit.
- `DiscoveryIndex.kt` — חיפוש רב-שכבתי (טקסט/תמונה/פרופיל) + appSource + טון + הבטחות פתוחות.
- `ApprovalCardModel.kt` — כרטיס אישור + PolicyGate + אזהרת מספר חדש + תזכורת מעקב.
- `WhatsAppApprovalFlow.kt` + `WaIndex`/`WaSearch` — נרמול, אינדקס תמונות, חיפוש, deep-link מאושר.
- Tier 1 בפועל: `WhatsAppWatcher.kt` מאנדקס `EXTRA_PICTURE` כ-SENT_MEDIA ברקע (best-effort).
- פעולת צ'אט `wa_find` ב-`MamiScreen` + תיאור ב-system prompt.

## כשלי שטח (Failure Modes) ואיך לא מתרסקים
- **Doze/Standby**: עבודה רציפה ב-Tier 0 (cron), לא AlarmManager בלבד. אינדוקס Tier 1 רץ רק
  כשמגיעה התראה (לא מחזורי), אז לא נחסם ב-Doze.
- **מסך נעול**: `waReplyTo` (RemoteInput) בלי UI → עובד. נגישות עלולה להיות null → נפילה ל-Intent.
- **התראות מקובצות** ("3 הודעות חדשות"): כבר מסוננות ב-`onNotificationPosted` (regex); אינדוקס
  תמונה רק כשיש `EXTRA_PICTURE` ממשי, עם dedupe לפי שולח+דקה.
- **Rate Limit (ראייה)**: `describeImage` נכשל → `WaIndex.indexImage` מחזיר null ומדלג בשקט; אין קריסה,
  והחיפוש פשוט יחזיר "אין אינדקס" + הכוונה. אינדוקס ברקע, לא חוסם את ה-listener.
- **איפוס שירותים (Shizuku/נגישות/שרת כבויים)**: `ExecutionRouter.available()` מחזיר false בשקט →
  דילוג למדרגה הבאה; `serverHealth`/timeout → null → fallback.
- **MainActivity/MamiScreen**: כל executor ב-try/catch; אינדוקס תמונה ב-Thread נפרד עם try/catch;
  `tryIndexSentImage` לא נוגע בזרימת ה-listener אם ה-extras פגומים.

## קבצים לחיבור
**אף אחד — הכול כבר ב-`mami-main` ונקרא ישירות**: `WhatsAppAgent.kt`, `WhatsAppWatcher.kt`,
`ImageIndex.kt`, `PolicyGate.kt`, `Memory.kt`, `ShizukuManager.kt`, `ServerApi.kt`,
`AutoSys.kt`, `Reminders.kt`, `ScheduledActions.kt`, `MainActivity.kt`, `MamiScreen.kt`.
