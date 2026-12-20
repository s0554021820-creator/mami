package com.mami.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

// תזכורות חוזרות (יומיות) למאמי - ללא שרת, מבוסס על AlarmManager ו-BroadcastReceiver של אנדרואיד.
//
// חששות שחשוב לדעת לגבי היכולת הזו (לפי בקשה מפורשת לתעד אותם):
// 1. שימוש בכוונה ב"אזעקה לא מדויקת" (inexact alarm) כדי לא לדרוש הרשאה רגישה נוספת
//    (SCHEDULE_EXACT_ALARM) - המשמעות היא שהתזכורת עלולה לאחר בכמה דקות, בעיקר אם המכשיר
//    במצב חיסכון בסוללה (Doze).
// 2. טלפונים מסוימים (שיאומי, הואוואי, חלק מסמסונג) מגבילים אפליקציות ברקע באגרסיביות -
//    אם התזכורות לא עובדות אמינות, כדאי לבדוק בהגדרות הסוללה של המכשיר ולהוציא את מאמי
//    מ"חיסכון בסוללה"/"אופטימיזציה".
// 3. אם הטלפון כבוי/באיפוס בדיוק בזמן התזכורת - היא פשוט לא תישלח (אין מנגנון "השלמה"
//    לתזכורות שהוחמצו, התזכורת הבאה תגיע כרגיל למחרת).
// 4. זו הפעם הראשונה שנעשה שימוש ב-AlarmManager + receiver שמתעורר אחרי הפעלה מחדש של
//    המכשיר (BOOT_COMPLETED) בקוד של מאמי - לכן יש כאן סיכון מוגבר לבאג שרק בנייה אמיתית
//    תחשוף, יותר מאשר ביכולות האחרות שנוספו היום.
// 5. התזכורות נשמרות ברמת המכשיר כולו, לא לפי חשבון משתמש ספציפי שמחובר - כי ה-receiver
//    מתעורר ברקע בלי שום מסך פתוח, ואין לו דרך לדעת איזה חשבון היה פעיל כשנוצרה התזכורת.
//
// חששות נוספים ל"תדרוך בוקר" (תזכורת מיוחדת שמרכיבה מזג אוויר + תזכורות + יומן גוגל):
// 6. זו הפעם הראשונה שה-receiver הזה עושה קריאות רשת (מזג אוויר, גוגל) ולא רק מציג
//    התראה - משתמשת ב-goAsync() כדי לא "להיחתך" לפני שהתוכן מוכן, אבל יש למנגנון הזה
//    הגבלת זמן של המערכת (בדרך כלל כמה שניות) - אם הרשת איטית, ההתראה עלולה פשוט לא
//    להופיע באותו יום בלי שגיאה גלויה, והיא תנסה שוב למחרת כרגיל.
// 7. אם לא מחוברים לגוגל, החלק של היומן פשוט לא ייכלל (בלי הודעת שגיאה) - זה בכוונה.

// briefing=true + city הופכים תזכורת רגילה ל"תדרוך בוקר" מורכב (ראו buildBriefingText
// למטה) - אותה תשתית AlarmManager בדיוק, רק תוכן ההודעה שונה בזמן ההפעלה בפועל.
data class ReminderItem(val id: Long, val time: String, val text: String, val briefing: Boolean = false, val city: String = "")

fun loadReminders(p: android.content.SharedPreferences): List<ReminderItem> {
    return try {
        val arr = JSONArray(p.getString("reminders_list", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ReminderItem(
                o.optLong("id"),
                o.optString("time", ""),
                o.optString("text", ""),
                o.optBoolean("briefing", false),
                o.optString("city", "")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveReminders(p: android.content.SharedPreferences, list: List<ReminderItem>) {
    val arr = JSONArray()
    for (r in list.takeLast(50)) {
        arr.put(
            JSONObject().put("id", r.id).put("time", r.time).put("text", r.text)
                .put("briefing", r.briefing).put("city", r.city)
        )
    }
    p.edit().putString("reminders_list", arr.toString()).apply()
}

private fun reminderPendingIntent(context: Context, id: Long, text: String): PendingIntent {
    val i = Intent(context, ReminderReceiver::class.java)
        .putExtra("id", id)
        .putExtra("text", text)
    return PendingIntent.getBroadcast(
        context, id.toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

// מחשבת את הזמן הבא (millis מאז ה-epoch) שבו צריך להפעיל תזכורת יומית בשעה הנתונה (HH:mm).
fun nextDailyTrigger(time: String): Long? {
    return try {
        val parts = time.trim().split(":")
        if (parts.size != 2) return null
        val hh = parts[0].toInt()
        val mm = parts[1].toInt()
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, hh)
        cal.set(java.util.Calendar.MINUTE, mm)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        cal.timeInMillis
    } catch (e: Exception) {
        null
    }
}

// קובע אזעקה מדויקת ככל שהמערכת מתירה, כך שתזכורות/פעולות מתוזמנות לא יתעכבו
// בדקות במצב חיסכון סוללה (Doze). אם אין הרשאת אזעקה-מדויקת - נופל חזרה לאזעקה
// לא-מדויקת במקום לקרוס, כדי שהתזכורת עדיין תגיע (אולי באיחור קל).
fun fireAlarmExact(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
    try {
        val canExact = if (android.os.Build.VERSION.SDK_INT >= 31) am.canScheduleExactAlarms() else true
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    } catch (e: SecurityException) {
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) } catch (e2: Exception) {}
    } catch (e: Exception) {
    }
}

// האם המערכת מתירה כרגע אזעקות מדויקות (אנדרואיד 12+). לפני כן - תמיד כן.
fun canScheduleExact(context: Context): Boolean {
    return try {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else true
    } catch (e: Exception) { true }
}

// פותח את מסך ההרשאה של "אזעקות ותזכורות מדויקות" כדי שהמשתמש יאשר ידנית (12+).
fun openExactAlarmSettings(context: Context): Boolean {
    return try {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    android.net.Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } else false
    } catch (e: Exception) { false }
}

fun scheduleReminder(context: Context, reminder: ReminderItem) {
    val triggerAt = nextDailyTrigger(reminder.time) ?: return
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pi = reminderPendingIntent(context, reminder.id, reminder.text)
    fireAlarmExact(am, triggerAt, pi)
}

fun cancelReminder(context: Context, id: Long) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pi = reminderPendingIntent(context, id, "")
    try {
        am.cancel(pi)
    } catch (e: Exception) {
    }
}

fun rescheduleAllReminders(context: Context, prefs: android.content.SharedPreferences) {
    for (r in loadReminders(prefs)) {
        scheduleReminder(context, r)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        val fallbackText = intent.getStringExtra("text") ?: ""
        ensureChannels(context)

        // מתזמנת מחדש מיד את אותה תזכורת למחר (חוזרת כל יום עד שמוסרים אותה).
        // הערה: התזכורות נשמרות ברמת המכשיר (לא לפי חשבון משתמש מחובר), כי ה-receiver
        // מתעורר ברקע בלי קשר למסך האפליקציה הפתוח, ואין לו דרך פשוטה לדעת איזה חשבון פעיל.
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val match = loadReminders(prefs).firstOrNull { it.id == id }
        if (match != null) {
            scheduleReminder(context, match)
        }

        if (match != null && match.briefing) {
            // תדרוך בוקר - דורש קריאות רשת, אז חובה goAsync() כדי שה-receiver לא ייחתך
            // ע"י המערכת לפני שהתוכן מוכן (ראו חשש 6 למעלה).
            val pending = goAsync()
            Thread {
                val body = try {
                    buildBriefingText(context, match.city)
                } catch (e: Exception) {
                    "בוקר טוב!"
                }
                showReminderNotification(context, id, body, "תדרוך הבוקר ממאמי")
                pending.finish()
            }.start()
        } else {
            showReminderNotification(context, id, match?.text ?: fallbackText, "תזכורת ממאמי")
        }
    }
}

private fun showReminderNotification(context: Context, id: Long, text: String, title: String) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val openIntent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val pi = PendingIntent.getActivity(
        context, id.toInt(), openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val n = Notification.Builder(context, CH_ALERT)
        .setSmallIcon(android.R.drawable.ic_popup_reminder)
        .setContentTitle(title)
        .setContentText(text.ifBlank { "תזכורת" })
        .setStyle(Notification.BigTextStyle().bigText(text.ifBlank { "תזכורת" }))
        .setContentIntent(pi)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .build()
    nm.notify(id.toInt(), n)
}

// מרכיבה את תוכן "תדרוך הבוקר": מזג אוויר (אם סופקה עיר) + שאר התזכורות הפעילות +
// (אם מחוברים לגוגל) האירועים הקרובים ביומן גוגל. כל חלק הוא "best effort" - אם חלק
// נכשל (למשל אין רשת, או לא מחוברים לגוגל), הוא פשוט מושמט בלי שגיאה.
private fun buildBriefingText(context: Context, city: String): String {
    val parts = ArrayList<String>()
    if (city.isNotBlank()) {
        try {
            val w = fetchWeather(city, "")
            if (w.isNotBlank()) parts.add(w)
        } catch (e: Exception) {
        }
    }
    val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
    val others = loadReminders(prefs).filter { !it.briefing }
    if (others.isNotEmpty()) {
        parts.add("תזכורות: " + others.joinToString(", ") { it.text })
    }
    try {
        val acc = googleSignedInAccount(context)
        if (acc != null) {
            val token = googleAccessToken(context, acc, CALENDAR_SCOPE)
            if (token != null) {
                val events = calendarUpcomingEvents(token, 3)
                if (events.isNotEmpty()) {
                    parts.add("ביומן: " + events.joinToString(", ") { it.summary })
                }
            }
        }
    } catch (e: Exception) {
    }
    return if (parts.isEmpty()) "בוקר טוב! אין לי עדיין מידע להציג בתדרוך הבוקר."
    else "בוקר טוב! " + parts.joinToString(". ")
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
            rescheduleAllReminders(context, prefs)
            registerAllGeoReminders(context, prefs)
            rescheduleAllSchedActions(context, prefs)
        }
    }
}
