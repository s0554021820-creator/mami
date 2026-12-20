package com.mami.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

// ============================================================
// פעולות מתוזמנות ("שגרות אוטומטיות") - כמו "Scheduled Actions" של ג'מיני:
// לא רק תזכורת-התראה, אלא *ביצוע בפועל* של פקודה בזמן שנקבע, גם כשהאפליקציה סגורה.
// למשל: "כל בוקר ב-7 תכבי נא לא להפריע ותנגני מוזיקה", "בעוד שעתיים תשלחי הודעה ל...".
//
// איך זה עובד: בזמן ההפעלה, receiver מעיר את מאמי ברקע, שולח את הפקודה למנוע ה-AI
// (כמו מילת השכמה), ומריץ את הפעולות שחוזרות - אותן פעולות רקע שרצות ממילת השכמה.
// פעולות שדורשות מסך (פתיחת אפליקציה וכו') עדיין יפעלו, אבל ייתכן שיידרש שהמכשיר
// יהיה פתוח. מוצגת התראה שמסכמת מה בוצע.
//
// חששות (כמו בתזכורות): אזעקה לא-מדויקת (עלול לאחר בדקות ב-Doze); נשמר ברמת המכשיר;
// פעולות שמצריכות אישור/מסך לא ירוצו בשקט מלא.
// ============================================================

data class SchedAction(
    val id: Long,
    val command: String,
    val repeating: Boolean,
    val time: String,   // HH:mm לפעולה יומית חוזרת
    val fireAt: Long     // זמן מוחלט (epoch ms) לפעולה חד-פעמית; 0 אם יומית
)

fun loadSchedActions(p: android.content.SharedPreferences): List<SchedAction> {
    return try {
        val arr = JSONArray(p.getString("sched_actions", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            SchedAction(
                o.optLong("id"),
                o.optString("command", ""),
                o.optBoolean("repeating", false),
                o.optString("time", ""),
                o.optLong("fireAt", 0L)
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveSchedActions(p: android.content.SharedPreferences, list: List<SchedAction>) {
    val arr = JSONArray()
    for (s in list.takeLast(50)) {
        arr.put(
            JSONObject().put("id", s.id).put("command", s.command)
                .put("repeating", s.repeating).put("time", s.time).put("fireAt", s.fireAt)
        )
    }
    p.edit().putString("sched_actions", arr.toString()).apply()
}

private fun schedPendingIntent(context: Context, id: Long): PendingIntent {
    val i = Intent(context, ScheduledActionReceiver::class.java).putExtra("id", id)
    return PendingIntent.getBroadcast(
        context, ("sched" + id).hashCode(), i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

fun scheduleSchedAction(context: Context, item: SchedAction) {
    val triggerAt = if (item.repeating) {
        nextDailyTrigger(item.time) ?: return
    } else {
        if (item.fireAt <= System.currentTimeMillis()) return else item.fireAt
    }
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    try {
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, schedPendingIntent(context, item.id))
    } catch (e: Exception) {
    }
}

fun cancelSchedAction(context: Context, id: Long) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    try {
        am.cancel(schedPendingIntent(context, id))
    } catch (e: Exception) {
    }
}

fun rescheduleAllSchedActions(context: Context, prefs: android.content.SharedPreferences) {
    for (s in loadSchedActions(prefs)) scheduleSchedAction(context, s)
    if (isIntradayOn(prefs)) scheduleIntraday(context)
}

// ============================================================
// פרואקטיביות: מאמי יוזמת בעצמה. "סיכום בוקר" יומי שמאמי מכינה ושולחת לבד
// (מזג אוויר, מה ביומן היום, מה פספסת), מותאם למי שאתה. בנוי על אותה תשתית
// פעולות-מתוזמנות, עם מזהה קבוע כדי שאפשר להחליף/לבטל אותו בקלות.
// נשלט מהצ'אט ("מהיום כל בוקר ב-7 תעדכני אותי") או מההגדרות.
// ============================================================
const val PROACTIVE_ID = 770077L

fun proactiveBriefCommand(): String =
    "זה תדריך בוקר יזום שאת מכינה למשתמש מיוזמתך (הוא לא ביקש עכשיו). " +
    "אספי בבת אחת: מזג האוויר להיום בעיר של המשתמש (weather), מה יש לו ביומן היום (calendar_list), " +
    "וסיכום קצר של ההודעות/המייל/ההתראות שפספס (summarize עם query \"all\"). " +
    "החזירי את הפעולות האלה כדי שאביא את הנתונים."

fun isProactiveOn(prefs: android.content.SharedPreferences) = prefs.getBoolean("proactive_on", false)
fun proactiveTime(prefs: android.content.SharedPreferences) = prefs.getString("proactive_time", "07:30") ?: "07:30"

fun setProactiveBrief(context: Context, prefs: android.content.SharedPreferences, on: Boolean, time: String) {
    val t = time.ifBlank { "07:30" }
    prefs.edit().putBoolean("proactive_on", on).putString("proactive_time", t).apply()
    cancelSchedAction(context, PROACTIVE_ID)
    val others = loadSchedActions(prefs).filter { it.id != PROACTIVE_ID }
    if (on) {
        val item = SchedAction(PROACTIVE_ID, proactiveBriefCommand(), true, t, 0L)
        saveSchedActions(prefs, others + item)
        scheduleSchedAction(context, item)
    } else {
        saveSchedActions(prefs, others)
    }
}

// ============================================================
// שעון חכם תוך-יומי: מאמי בודקת מעצמה כל שעה (בשעות הערות) אם יש משהו
// ששווה להתריע עליו - פגישה שמתקרבת, גשם/מזג אוויר בדרך, משהו דחוף - ורק
// אז שולחת התראה קצרה ואישית. אם אין כלום, היא שותקת (לא מציקה). היא קודם
// אוספת נתונים (יומן + מזג אוויר) ואז *מחליטה בעצמה* אם בכלל להתריע.
// נשלט מהצ'אט ("מהיום תשימי לב במשך היום ותזכירי לי דברים") או מההגדרות.
// ============================================================
const val INTRADAY_ID = 770088L
private const val INTRADAY_INTERVAL_MS = 60L * 60L * 1000L  // בדיקה כל שעה
private const val INTRADAY_START_HOUR = 7                    // לא מפריעים בלילה
private const val INTRADAY_END_HOUR = 23

fun isIntradayOn(prefs: android.content.SharedPreferences) = prefs.getBoolean("intraday_on", false)

fun scheduleIntraday(context: Context) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    try {
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + INTRADAY_INTERVAL_MS,
            schedPendingIntent(context, INTRADAY_ID)
        )
    } catch (e: Exception) {
    }
}

fun setIntradayWatch(context: Context, prefs: android.content.SharedPreferences, on: Boolean) {
    prefs.edit().putBoolean("intraday_on", on).apply()
    cancelSchedAction(context, INTRADAY_ID)
    if (on) scheduleIntraday(context)
}

private fun withinActiveHours(): Boolean {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return h in INTRADAY_START_HOUR until INTRADAY_END_HOUR
}

// הרכבת פרמטרי המנוע וקריאה ל-AI, משותף לפעולות הרקע.
private fun askAIBrief(context: Context, prefs: android.content.SharedPreferences, userText: String): Parsed {
    val key = loadApiKey(prefs)
    val facts = loadFacts(prefs)
    val device = deviceInfo(context)
    val engine = prefs.getString("ai_engine", "groq") ?: "groq"
    val claudeKey = loadApiKey(prefs, "claude_api_key")
    val claudeModel = prefs.getString("claude_model", CLAUDE_HAIKU_MODEL) ?: CLAUDE_HAIKU_MODEL
    val nvidiaKey = loadApiKey(prefs, "nvidia_api_key")
    val nvidiaModel = prefs.getString("nvidia_model", NVIDIA_DEFAULT_MODEL) ?: NVIDIA_DEFAULT_MODEL
    val engineOrder = prefs.getString("engine_order", "groq,claude,nvidia") ?: "groq,claude,nvidia"
    val raw = askAI(emptyList(), userText, key, facts, device, "", engine, claudeKey, claudeModel, nvidiaKey, nvidiaModel, engineOrder,
        effectiveServerUrl(prefs), effectiveServerToken(prefs), stableDeviceId(prefs))
    return parseReply(raw)
}

// מריצה כלי איסוף-נתונים ברקע. weather ו-calendar_list מטופלים ישירות
// (הם מטופלים אחרת ב-UI), כל השאר דרך runAction.
private fun runToolForIntraday(context: Context, prefs: android.content.SharedPreferences, a: MamiAction): String {
    return when (a.type) {
        "weather" -> fetchWeather(a.city, a.day)
        "calendar_list", "calendar_day" -> {
            val acc = googleSignedInAccount(context) ?: return "לא מחוברת ליומן גוגל"
            val token = googleAccessToken(context, acc, CALENDAR_SCOPE) ?: return "אין גישה ליומן גוגל"
            val events = calendarUpcomingEvents(token)
            if (events.isEmpty()) "אין אירועים קרובים ביומן" else events.joinToString("\n") { "• " + it.summary + " — " + it.start }
        }
        else -> runAction(context, a)
    }
}

// הבדיקה התוך-יומית: שני שלבים - איסוף נתונים, ואז החלטה אם להתריע.
private fun runIntradayCheck(context: Context, prefs: android.content.SharedPreferences): String {
    val gatherPrompt =
        "זו בדיקה יזומה תוך-יומית שאת מריצה מעצמך כדי לשים לב אם יש משהו שכדאי להזכיר למשתמש. " +
        "בשלב הזה רק אספי נתונים: החזירי actions עם calendar_list (אירועים קרובים ביומן) ו-weather (city לפי העיר של המשתמש מהזיכרון, day=today). בלי טקסט."
    val p1 = try { askAIBrief(context, prefs, gatherPrompt) } catch (e: Exception) { return "[QUIET]" }
    val gathered = StringBuilder()
    for (a in p1.actions.take(4)) {
        try {
            gathered.append(describe(a)).append(": ").append(runToolForIntraday(context, prefs, a)).append("\n")
        } catch (e: Exception) {
        }
    }
    if (gathered.isBlank()) return "[QUIET]"
    val now = java.text.SimpleDateFormat("EEEE HH:mm", java.util.Locale("he")).format(java.util.Date())
    val decidePrompt =
        "זו בדיקה יזומה תוך-יומית. השעה כעת: $now. הנה מה שנאסף:\n" + gathered.toString().trim() + "\n\n" +
        "החליטי: האם יש כאן משהו שבאמת מצדיק להפריע למשתמש עכשיו בהתראה - פגישה/אירוע שמתחיל בשעה-שעתיים הקרובות, גשם או מזג אוויר שמתקרב וכדאי להיערך אליו, או משהו דחוף? " +
        "אם כן - כתבי ב-say התראה קצרה אחת, ידידותית ואישית, בגוף ראשון, משפט או שניים, בלי actions. " +
        "אם אין שום דבר שמצדיק להפריע - החזירי ב-say בדיוק את המילה [QUIET] ותו לא. אל תמציאי מידע שלא נמסר לך."
    return try { askAIBrief(context, prefs, decidePrompt).say.trim() } catch (e: Exception) { "[QUIET]" }
}

private fun notifyIntraday(context: Context, msg: String) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val openIntent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val pi = PendingIntent.getActivity(
        context, "intraday".hashCode(), openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val n = Notification.Builder(context, CH_ALERT)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("💡 מאמי שמה לב")
        .setContentText(msg.take(80))
        .setStyle(Notification.BigTextStyle().bigText(msg.trim()))
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()
    nm.notify("intraday".hashCode(), n)
}

class ScheduledActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        ensureChannels(context)

        // שעון חכם תוך-יומי: מטופל בנפרד (לא נשמר כפעולה מתוזמנת רגילה).
        if (id == INTRADAY_ID) {
            if (!isIntradayOn(prefs)) return
            scheduleIntraday(context)   // חימוש מחדש לשעה הבאה
            val pending = goAsync()
            Thread {
                try {
                    if (withinActiveHours()) {
                        val msg = runIntradayCheck(context, prefs)
                        if (msg.isNotBlank() && !msg.contains("[QUIET]")) notifyIntraday(context, msg)
                    }
                } catch (e: Exception) {
                }
                pending.finish()
            }.start()
            return
        }

        val item = loadSchedActions(prefs).firstOrNull { it.id == id } ?: return

        // חד-פעמית: מסירים מהרשימה. חוזרת: מתזמנים שוב למחר.
        if (item.repeating) {
            scheduleSchedAction(context, item)
        } else {
            saveSchedActions(prefs, loadSchedActions(prefs).filter { it.id != id })
        }

        val pending = goAsync()
        Thread {
            val summary = try {
                runScheduledCommand(context, prefs, item.command)
            } catch (e: Exception) {
                "לא הצלחתי לבצע את הפעולה המתוזמנת."
            }
            notifySched(context, id, item.command, summary)
            pending.finish()
        }.start()
    }
}

// מריץ פקודה בשפה טבעית ברקע (כמו ממילת השכמה) ומחזיר סיכום של מה שבוצע.
private fun runScheduledCommand(context: Context, prefs: android.content.SharedPreferences, command: String): String {
    val key = loadApiKey(prefs)
    val facts = loadFacts(prefs)
    val device = deviceInfo(context)
    val engine = prefs.getString("ai_engine", "groq") ?: "groq"
    val claudeKey = loadApiKey(prefs, "claude_api_key")
    val claudeModel = prefs.getString("claude_model", CLAUDE_HAIKU_MODEL) ?: CLAUDE_HAIKU_MODEL
    val nvidiaKey = loadApiKey(prefs, "nvidia_api_key")
    val nvidiaModel = prefs.getString("nvidia_model", NVIDIA_DEFAULT_MODEL) ?: NVIDIA_DEFAULT_MODEL
    val engineOrder = prefs.getString("engine_order", "groq,claude,nvidia") ?: "groq,claude,nvidia"

    val raw = askAI(emptyList(), command, key, facts, device, "", engine, claudeKey, claudeModel, nvidiaKey, nvidiaModel, engineOrder,
        effectiveServerUrl(prefs), effectiveServerToken(prefs), stableDeviceId(prefs))
    val parsed = parseReply(raw)
    val done = ArrayList<String>()
    for (a in parsed.actions.take(12)) {
        try {
            val r = runAction(context, a)
            done.add(describe(a) + " ← " + r)
        } catch (e: Exception) {
        }
    }
    return if (done.isEmpty()) parsed.say.ifBlank { "בוצע." } else done.joinToString("\n")
}

private fun notifySched(context: Context, id: Long, command: String, summary: String) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val openIntent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val pi = PendingIntent.getActivity(
        context, ("so" + id).hashCode(), openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val proactive = id == PROACTIVE_ID
    val title = if (proactive) "☀️ בוקר טוב! התדריך שלך ממאמי" else "מאמי ביצעה פעולה מתוזמנת"
    val shortText = if (proactive) summary.take(80) else command
    val body = if (proactive) summary.trim() else (command + "\n" + summary).trim()
    val n = Notification.Builder(context, CH_ALERT)
        .setSmallIcon(android.R.drawable.ic_menu_recent_history)
        .setContentTitle(title)
        .setContentText(shortText)
        .setStyle(Notification.BigTextStyle().bigText(body))
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()
    nm.notify(("sched" + id).hashCode(), n)
}
