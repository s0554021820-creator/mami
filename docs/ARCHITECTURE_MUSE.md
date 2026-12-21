# ארכיטקטורת מאמי בהשראת Meta Muse — בלי AccessibilityService

מסמך תכנון. מגדיר איך מאמי מבצעת משימות רב-שלביות "מאחורי המסך" **בלי** שירות
נגישות ו**בלי** השתלטות על אפליקציות צד-שלישי בטלפון (וואטסאפ/אינסטגרם וכו').

עיקרון-על (כמו אצל Muse, בכנות): **ההמתנה, המעקב והחשיבה — מאחורי המסך בענן.
כל פעולה חיצונית/ציבורית/כספית — באישור המשתמש.** מאמי לא מוציאה כסף, לא שולחת
בשם המשתמש ולא נכנסת לחשבונות צד-שלישי בלי לחיצת אישור. גם Muse עובדת כך
(קונה *באישור*, לא בשקט).

> המסמך הזה לא משכתב רכיבים שכבר עובדים. הוא ממפה כל שכבה אל הקוד הקיים, ומסמן
> במפורש מה חדש. אין בו שום API סגור או לא-מתועד.

---

## מיפוי ל-5 השכבות אל הקוד הקיים

| שכבה | קיים כבר (לא לשכתב) | חדש להוסיף |
|---|---|---|
| 1. TaskEngine + GoalsQueue | לולאת הפעולות ב-`MamiScreen.kt`, מצב סוכן, `watches` (D1+cron), `scheduled()` ב-`server/src/index.ts` | טבלת `goals`+`tasks`, `TaskEngine.kt`, `GoalWorker` (WorkManager), ריצת ענן ב-cron |
| 2. MemoryManager + AuditTrail | `Memory.kt`, מנגנון `facts`+סנכרון ענן, `/db/*` ב-D1 | טבלת `audit_log`, `AuditTrail.kt` + endpoint |
| 3. PolicyGate | מתגי `approvalItems`, `autoKeyOf`, `isSilent/isAuto` ב-`MamiScreen.kt` | `PolicyGate.kt` — נקודת החלטה אחת מרוכזת |
| 4. Connectors | `Connectors.kt` (Gmail/Calendar/Contacts/Drive רשמי), `watch.ts`, כלי קבצים/תזכורות מקומיים | `RemoteBrowserWorker` (Playwright בשרת), ממשק `Connector` אחיד |
| 5. VoiceBridge | מילת הפעלה, קלט קול, TTS, כרטיסי אישור קיימים | `VoiceBridge.kt` — ממיר קול→Goal, מחזיר תשובה קצרה + כרטיס |

---

## 1. TaskEngine + GoalsQueue

**Goal** = מה שהמשתמש רוצה ("כשהמחיר יורד ל-200, תכיני לי קנייה"). **Task/Step**
= צעד אטומי בתוך Goal. מנוע מתחזק תור, מריץ צעד-אחר-צעד, עוצר ל-`needs_approval`,
עושה retry עם cooldown, וממשיך ברקע (WorkManager במכשיר / cron בשרת).

### סכמה (Kotlin)

```kotlin
enum class GoalStatus { QUEUED, RUNNING, NEEDS_APPROVAL, WAITING, COMPLETED, FAILED, CANCELLED }
enum class RiskLevel { LOCAL, PUBLIC_READ, EXTERNAL_WRITE, FINANCIAL }

// צעד בודד. connector + op מזהים מה להריץ; args הם פרמטרים; result ממלא אחרי ריצה.
data class TaskStep(
    val id: String,
    val connector: String,      // "official_api" | "remote_browser" | "local_safe"
    val op: String,             // "calendar.freeBusy", "browser.open", "files.move" ...
    val args: Map<String, String>,
    val risk: RiskLevel,
    var status: GoalStatus = GoalStatus.QUEUED,
    var result: String = "",
    var attempts: Int = 0,
    var lastError: String = "",
    var nextEarliestAt: Long = 0L   // cooldown: לא להריץ לפני הזמן הזה
)

data class Goal(
    val id: String,
    val device: String,
    val title: String,          // תיאור קריא ("לקנות כיסא כשהמחיר יורד")
    val source: String,         // "voice" | "chat" | "watch_hit" | "schedule"
    var status: GoalStatus = GoalStatus.QUEUED,
    val steps: MutableList<TaskStep> = mutableListOf(),
    var cursor: Int = 0,        // אינדקס הצעד הנוכחי
    val maxAttempts: Int = 3,
    val cooldownMs: Long = 5 * 60_000,
    val createdAt: Long = System.currentTimeMillis(),
    var updatedAt: Long = System.currentTimeMillis(),
    var approvalPrompt: String = "" // מה להציג בכרטיס האישור כשעוצרים
)
```

### סכמה (TypeScript — צד השרת, D1)

```ts
export type GoalStatus =
  | "queued" | "running" | "needs_approval" | "waiting"
  | "completed" | "failed" | "cancelled";
export type RiskLevel = "local" | "public_read" | "external_write" | "financial";

export interface TaskStep {
  id: string;
  connector: "official_api" | "remote_browser" | "local_safe";
  op: string;
  args: Record<string, string>;
  risk: RiskLevel;
  status: GoalStatus;
  result: string;
  attempts: number;
  lastError: string;
  nextEarliestAt: number;
}

export interface Goal {
  id: string;
  device: string;
  title: string;
  source: "voice" | "chat" | "watch_hit" | "schedule";
  status: GoalStatus;
  steps: TaskStep[];
  cursor: number;
  maxAttempts: number;
  cooldownMs: number;
  createdAt: number;
  updatedAt: number;
  approvalPrompt: string;
}
```

### D1 (מיגרציה חדשה, לצד `watches`/`reminders` הקיימים)

```sql
CREATE TABLE IF NOT EXISTS goals (
  id          TEXT PRIMARY KEY,
  device      TEXT NOT NULL,
  title       TEXT NOT NULL,
  source      TEXT NOT NULL,
  status      TEXT NOT NULL DEFAULT 'queued',
  cursor      INTEGER NOT NULL DEFAULT 0,
  steps_json  TEXT NOT NULL DEFAULT '[]',   -- מערך TaskStep מסודר
  approval    TEXT NOT NULL DEFAULT '',
  created_at  INTEGER NOT NULL,
  updated_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_goals_device ON goals(device);
CREATE INDEX IF NOT EXISTS idx_goals_status ON goals(status);
```

### מכונת המצבים של המשימה

```
                 ┌───────────────────────────────────────────┐
                 │                                           │
  (new Goal) → QUEUED ──pick──► RUNNING ──step ALLOW──► (advance cursor)
                 ▲                 │                         │
                 │                 │ step ASK_USER           │ more steps? ──yes──┘
       approve   │                 ▼                         │
     (user taps) │           NEEDS_APPROVAL                  no
                 └──────────────── │                         ▼
                                   │ deny / timeout      COMPLETED
                                   ▼
                                CANCELLED

  RUNNING ──error, attempts<max──► (set cooldown) ──► WAITING ──cooldown over──► RUNNING
  RUNNING ──error, attempts==max──► FAILED
  any state ──user cancels──► CANCELLED
```

טבלת מעברים:

| ממצב | אירוע | למצב | פעולה |
|---|---|---|---|
| QUEUED | המנוע בחר אותו | RUNNING | מריץ את `steps[cursor]` |
| RUNNING | PolicyGate=ALLOW והצעד הצליח | RUNNING/COMPLETED | cursor++, אם נגמרו הצעדים → COMPLETED |
| RUNNING | PolicyGate=ASK_USER | NEEDS_APPROVAL | שומר `approvalPrompt`, שולח כרטיס/push |
| RUNNING | PolicyGate=DENY | FAILED | רושם סיבה ל-AuditTrail |
| RUNNING | שגיאה, attempts<max | WAITING | attempts++, `nextEarliestAt=now+cooldown` |
| WAITING | עבר ה-cooldown | RUNNING | retry של אותו צעד |
| RUNNING | שגיאה, attempts==max | FAILED | — |
| NEEDS_APPROVAL | המשתמש אישר | RUNNING | מריץ את הצעד שעוצר (עכשיו עם דגל approved) |
| NEEDS_APPROVAL | המשתמש דחה / timeout | CANCELLED | — |
| כל מצב | המשתמש ביטל | CANCELLED | — |

### ריצה ברקע

- **במכשיר:** `GoalWorker: CoroutineWorker` תחת WorkManager, `PeriodicWorkRequest`
  כל ~15 דק' + `OneTimeWorkRequest` כשנוצר Goal חדש. יתרון: גישה למחברי גוגל
  שכבר מחוברים במכשיר ולכלים המקומיים.
- **בענן:** אותו מנוע ב-`scheduled()` הקיים (`server/src/index.ts`, cron כל 15 דק').
  יתרון: רץ גם כשהטלפון כבוי; שם רצים גם ה-`watches` וה-`remote_browser`.
- חלוקת עבודה: צעדי `local_safe` רצים במכשיר; `official_api` רצים היכן שהטוקן זמין;
  `remote_browser` רצים תמיד בענן. כל צעד מסומן `ran_on` ב-AuditTrail.

---

## 2. MemoryManager + AuditTrail

**MemoryManager** כבר קיים: `Memory.kt` (קטגוריות, חשיבות, קונסולידציה, שליפה חכמה),
`facts` עם מחיקה, וסנכרון ענן (`/db/*`, `/sync/*`). לא משכתבים — רק עוטפים בממשק:

```kotlin
interface MemoryManager {
    fun profile(): String                       // Memory.groupedProfile(facts)
    fun relevant(query: String, max: Int): List<String>  // Memory.selectRelevant
    fun add(facts: List<String>)                 // addFacts (כבר קיים)
    fun remove(predicateText: String): Int       // מחיקה לפי התאמה
    fun exportAll(): String                      // לייצוא/גיבוי
}
```

**AuditTrail** (חדש) — לוג מלא של *כל* פעולה שמאמי ביצעה או ניסתה, לשקיפות ובקרה:

```kotlin
data class AuditEntry(
    val id: String,
    val goalId: String,
    val ts: Long,
    val connector: String,       // official_api / remote_browser / local_safe
    val op: String,
    val risk: RiskLevel,
    val decision: String,        // ALLOW / ASK_USER / DENY
    val status: String,          // success / failed / awaiting_approval / denied
    val ranOn: String,           // "device" / "cloud"
    val detail: String           // ללא סודות: לא טוקנים, לא מספרי כרטיס
)
```

```sql
CREATE TABLE IF NOT EXISTS audit_log (
  id         TEXT PRIMARY KEY,
  device     TEXT NOT NULL,
  goal_id    TEXT NOT NULL DEFAULT '',
  ts         INTEGER NOT NULL,
  connector  TEXT NOT NULL,
  op         TEXT NOT NULL,
  risk       TEXT NOT NULL,
  decision   TEXT NOT NULL,
  status     TEXT NOT NULL,
  ran_on     TEXT NOT NULL DEFAULT '',
  detail     TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_audit_device_ts ON audit_log(device, ts DESC);
```

כללי זהב ל-AuditTrail: **לעולם לא לכתוב סודות** (טוקנים, סיסמאות, מספרי כרטיס) —
רק סוג הפעולה והתוצאה. המשתמש יכול לראות הכל ("מה עשית בשבילי?") ולמחוק.

---

## 3. PolicyGate

נקודת החלטה **אחת ויחידה** שכל צעד עובר דרכה לפני ביצוע. מרכז את ההיגיון שמפוזר
היום ב-`approvalItems`/`autoKeyOf`/`isSilent`.

```kotlin
enum class Decision { ALLOW, ASK_USER, DENY }

data class PolicyContext(
    val userPreApproved: Boolean,   // המשתמש אמר מראש "אם צריך, תעשי"
    val autoToggleOn: Boolean,      // מתג "בלי לשאול" לקטגוריה הזו
    val online: Boolean
)

object PolicyGate {
    fun evaluate(step: TaskStep, ctx: PolicyContext): Decision = when {
        // חסום תמיד — לא חוקי / עוקף הגנות / מסכן את המשתמש:
        isForbidden(step)                              -> Decision.DENY
        // כל דבר כספי — תמיד אישור, גם אם יש מתג "בלי לשאול":
        step.risk == RiskLevel.FINANCIAL               -> Decision.ASK_USER
        // כתיבה חיצונית (שליחת מייל/טופס/פוסט) — אישור, אלא אם אושר מראש מפורשות:
        step.risk == RiskLevel.EXTERNAL_WRITE &&
            !(ctx.userPreApproved || ctx.autoToggleOn) -> Decision.ASK_USER
        // קריאה ציבורית (מעקב, חיפוש, קריאת דף) — מותר:
        step.risk == RiskLevel.PUBLIC_READ             -> Decision.ALLOW
        // כלים מקומיים בטוחים (קבצים/תזכורות/נגן) — מותר:
        step.risk == RiskLevel.LOCAL                   -> Decision.ALLOW
        else                                           -> Decision.ASK_USER
    }

    // DENY קשיח — לא ניתן לעקוף, גם אם המשתמש מבקש:
    private fun isForbidden(step: TaskStep): Boolean {
        val op = step.op.lowercase()
        return op.contains("ticket") && op.contains("autobuy")   // רכישת כרטיסים ע"י בוט
            || op.contains("captcha.solve")                       // עקיפת CAPTCHA
            || op.contains("credential.read")                     // שליפת סיסמאות/טוקנים
            || op.contains("accessibility")                       // אין נגישות בארכיטקטורה זו
    }
}
```

חוק הברזל: **כל פעולה חיצונית/ציבורית-כותבת/כספית → `ASK_USER`.** `DENY` שמור
לדברים לא חוקיים או מסוכנים. `ALLOW` רק לקריאה ציבורית ולכלים מקומיים בטוחים.

---

## 4. Connectors (בלי נגישות)

ממשק אחיד; כל מחבר מצהיר על רמת הסיכון של כל פעולה, כדי ש-PolicyGate יחליט.

```kotlin
interface Connector {
    val name: String
    fun supports(op: String): Boolean
    fun riskOf(op: String): RiskLevel
    // מריץ צעד. אם נדרש אישור וטרם ניתן — זורק NeedsApproval (המנוע יתפוס).
    fun run(step: TaskStep, approved: Boolean): StepResult
}
data class StepResult(val ok: Boolean, val output: String, val handoff: String? = null)
```

### 4a. official_api_connector
עוטף את `Connectors.kt` הקיים (Google OAuth רשמי): `gmail.read`, `gmail.send`
(EXTERNAL_WRITE), `calendar.freeBusy` (PUBLIC_READ), `calendar.create`
(EXTERNAL_WRITE), `contacts.search`, `drive.read`. אפשר להרחיב לכל שירות עם API
רשמי ו-OAuth. **אין פה אוטומציית UI.**

### 4b. remote_browser_worker  ← הרכיב החדש המרכזי
דפדפן headless (Playwright) שרץ **בשרת/VM**, לא במכשיר, ולא נוגע באפליקציות הטלפון.
משמש למשימות ווב ציבוריות: מעקב, השוואת מחירים, מילוי טופס ציבורי **עד** נקודת
התחברות/CAPTCHA/תשלום — ואז **מעביר שליטה למשתמש**.

```ts
interface BrowserTask {
  goalId: string;
  url: string;
  steps: Array<                       // פעולות ציבוריות בלבד
    | { kind: "goto"; url: string }
    | { kind: "readText"; selector?: string }
    | { kind: "fillPublicForm"; fields: Record<string, string> } // לא סיסמאות
    | { kind: "waitFor"; selector: string }
  >;
}
interface BrowserOutcome {
  ok: boolean;
  text: string;
  // כשצריך אדם (login/CAPTCHA/תשלום): קישור חי שהמשתמש ממשיך בו בעצמו.
  handoffUrl?: string;
  handoffReason?: "login" | "captcha" | "payment" | "2fa";
}
```

כללי ברזל ל-remote_browser:
- **לא** מזין סיסמאות, לא פותר CAPTCHA, לא לוחץ "שלם". ברגע שמגיעים לשם →
  `handoff` + `NEEDS_APPROVAL`, והמשתמש מסיים בעצמו בסשן החי.
- מכבד robots/ToS; לא עוקף אנטי-בוט; לא קונה כרטיסים אוטומטית (גם PolicyGate חוסם).
- מתבסס על Playwright המותקן ממילא בסביבה — בלי API סגור.

### 4c. local_safe_tools
כלים מקומיים ללא תופעות לוואי חיצוניות: קבצים (`FileOps.kt`), תזכורות, נגן,
חיפוש מקומי. רובם כבר קיימים בלולאת הפעולות. רמת סיכון `LOCAL` → `ALLOW`.

### 4d. וואטסאפ/אינסטגרם — ההבהרה הכנה
בארכיטקטורה הזו (בלי נגישות) **אי אפשר לשלוט בוואטסאפ/אינסטגרם של המשתמש דרך
אוטומציית UI**, ואין להם API פתוח לחשבון אישי. לכן:
1. **תור-טיוטה (מומלץ):** מאמי מכינה את ההודעה/הפוסט, שומרת ב-GoalsQueue במצב
   `NEEDS_APPROVAL`, והמשתמש שולח בלחיצה אחת דרך Share-Intent / deep link
   (`https://wa.me/<phone>?text=...`). זה לא השתלטות — המשתמש לוחץ שלח.
2. **חיבור רשמי:** רק ערוצים עם API רשמי (למשל WhatsApp Business/Cloud API לעסק
   משלך), בכפוף לתנאיהם. לחשבון וואטסאפ אישי — אין, ולכן נשארים עם תור-הטיוטה.
> שים לב: הנתיב הקיים מבוסס-הנגישות אצלך (`MamiAccessibilityService`) נשאר כאופציה
> נפרדת שהמשתמש מדליק מרצונו; הוא פשוט **אינו חלק** מהארכיטקטורה הזו.

---

## 5. VoiceBridge

ממיר פקודה קולית ל-Goal, מחזיר תשובה קצרה מדוברת, ומציג כרטיס אישור כשצריך.
נשען על מילת ההפעלה, קלט הקול וה-TTS שכבר קיימים.

```kotlin
data class VoiceResult(val spoken: String, val goal: Goal?, val approvalCard: ApprovalCard?)
data class ApprovalCard(val goalId: String, val title: String, val detail: String,
                        val risk: RiskLevel, val approveLabel: String, val denyLabel: String)

object VoiceBridge {
    fun handle(utterance: String, ctx: AppContext): VoiceResult {
        val goal = Planner.toGoal(utterance, ctx)     // ה-AI הקיים מפרק ל-Goal+steps
        TaskEngine.enqueue(goal)
        val first = TaskEngine.tick(goal.id)          // מריץ עד ALLOW/ASK_USER
        return if (first.status == GoalStatus.NEEDS_APPROVAL)
            VoiceResult("מצאתי — רוצה שאמשיך?", goal, cardFor(goal))
        else
            VoiceResult(shortSummary(goal), goal, null)
    }
}
```

התשובה הקולית תמיד קצרה ("תפסתי את זה, אני על זה" / "מוכן — לאשר?"); הפרטים
המלאים בכרטיס/בצ'אט.

---

## דוגמת זרימה: משימת רקע שעוצרת לאישור

**המשימה:** "תעקבי אחרי הכיסא הזה, וכשהמחיר יורד ל-200 ₪ תכיני לי קנייה."

```
1. VoiceBridge.handle(...) → Planner בונה Goal "קניית כיסא במחיר יעד", source=voice:
     step0 watch.register   {url, kind:price, op:lte, threshold:200}   risk=PUBLIC_READ
     step1 browser.open     {url}                                      risk=PUBLIC_READ
     step2 browser.addToCart{url}                                      risk=EXTERNAL_WRITE
     step3 checkout.pay     {url}                                      risk=FINANCIAL
   TaskEngine.enqueue(goal) → QUEUED. תשובה קולית: "אני עוקבת, אעדכן כשיירד ל-200."

2. cron/Worker מריץ tick():
     step0: PolicyGate=ALLOW (קריאה ציבורית) → רושם watch ב-D1 → AuditTrail(success).
     אין עוד מה לעשות עכשיו → Goal.status=WAITING (תלוי באירוע חיצוני).

3. ימים עוברים. הטלפון כבוי חלק מהזמן. ה-watch רץ בענן כל 15 דק' (watch.ts הקיים).
   המחיר יורד ל-199 → watch hit → notifyDevice(טלגרם) + Goal חוזר ל-QUEUED/RUNNING.

4. tick() ממשיך:
     step1 browser.open  → remote_browser בענן פותח את הדף → ALLOW → קורא מחיר → success.
     step2 browser.addToCart → EXTERNAL_WRITE, לא אושר מראש → PolicyGate=ASK_USER.
     Goal.status=NEEDS_APPROVAL. approvalPrompt="להוסיף לעגלה ולהתקדם לקנייה?"
     נשלח push/טלגרם + כרטיס אישור ב-VoiceBridge.

5. המשתמש פותח את מאמי, רואה כרטיס: "הכיסא ירד ל-199 ₪. להוסיף לעגלה?" → מאשר.
     TaskEngine.resume(goalId, approved=true):
       step2 רץ עם approved=true → remote_browser מוסיף לעגלה → success.
       step3 checkout.pay → FINANCIAL → PolicyGate=ASK_USER (תמיד, גם אחרי אישור קודם).
     Goal.status=NEEDS_APPROVAL שוב, הפעם על התשלום.

6. remote_browser מגיע לעמוד התשלום → מחזיר handoffUrl + handoffReason="payment".
     מאמי: "הכל מוכן בעגלה. הנה הקישור להשלמת התשלום — הכרטיס נשאר אצלך בלבד."
     המשתמש משלים את התשלום בעצמו בסשן החי. מאמי לא רואה ולא שומרת פרטי תשלום.
     כשהמשתמש מסמן "שילמתי" (או זיהוי עמוד-אישור ציבורי) → Goal.status=COMPLETED.
     AuditTrail: כל צעד תועד (ts, connector, risk, decision, status) בלי שום סוד.
```

נקודות המפתח: הרקע עושה את כל ההמתנה והמעקב; **כל צעד כספי ו-כל כתיבה חיצונית
עוצרים ל-ASK_USER**; התשלום עצמו תמיד ביד המשתמש (handoff), ואין אחסון של כרטיס
או סיסמה בשום מקום.

---

## JSON לשמירת Goal (D1 `steps_json` / גיבוי)

```json
{
  "id": "g_8f3a1c",
  "device": "dev-uuid",
  "title": "קניית כיסא במחיר יעד",
  "source": "voice",
  "status": "needs_approval",
  "cursor": 2,
  "approval": "הכיסא ירד ל-199 ₪. להוסיף לעגלה ולהתקדם לקנייה?",
  "steps": [
    {"id":"s0","connector":"remote_browser","op":"watch.register","args":{"url":"https://shop.example/chair","kind":"price","op":"lte","threshold":"200"},"risk":"public_read","status":"completed","result":"watch w_12ab","attempts":1,"lastError":"","nextEarliestAt":0},
    {"id":"s1","connector":"remote_browser","op":"browser.open","args":{"url":"https://shop.example/chair"},"risk":"public_read","status":"completed","result":"price=199","attempts":1,"lastError":"","nextEarliestAt":0},
    {"id":"s2","connector":"remote_browser","op":"browser.addToCart","args":{"url":"https://shop.example/chair"},"risk":"external_write","status":"needs_approval","result":"","attempts":0,"lastError":"","nextEarliestAt":0},
    {"id":"s3","connector":"remote_browser","op":"checkout.pay","args":{"url":"https://shop.example/checkout"},"risk":"financial","status":"queued","result":"","attempts":0,"lastError":"","nextEarliestAt":0}
  ],
  "createdAt": 1766300000000,
  "updatedAt": 1766300600000
}
```

---

## סדר יישום מוצע (מצטבר, בלי לשבור קיים)

1. מיגרציה `goals` + `audit_log` ב-D1 (על-יד `watches`).
2. `PolicyGate.kt` — להעביר אליו את ההחלטות הקיימות של `approvalItems` (עטיפה, לא מחיקה).
3. `TaskEngine` + מכונת המצבים (קודם בענן, על ה-cron הקיים; אחר כך `GoalWorker` במכשיר).
4. `AuditTrail` + endpoint `/audit/list` + מסך "מה עשית בשבילי?" בהגדרות.
5. `RemoteBrowserWorker` (Playwright בשרת) עם handoff ל-login/CAPTCHA/תשלום.
6. `VoiceBridge` — חיבור הקול הקיים אל `Planner.toGoal` ואל כרטיסי האישור.

כל שלב נשען על מה שכבר עובד (serverChat, Connectors, watches, Memory, cron) ולא
משכתב אותו.
