package com.mami.app

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import java.util.Calendar

// יצירת אירוע ביומן: פותח את מסך "אירוע חדש" ביומן המכשיר, מלא מראש
// בכותרת, בזמן ובמיקום. לא דורש הרשאות - המשתמש מאשר שמירה ביומן עצמו.

// מנתח מחרוזת זמן בפורמט "YYYY-MM-DD HH:mm" (או "YYYY-MM-DD") ל-millis.
private fun parseEventTime(s: String): Long? {
    val t = s.trim()
    val m = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:[ T](\\d{1,2}):(\\d{2}))?").find(t) ?: return null
    return try {
        val g = m.groupValues
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, g[1].toInt())
        cal.set(Calendar.MONTH, g[2].toInt() - 1)
        cal.set(Calendar.DAY_OF_MONTH, g[3].toInt())
        cal.set(Calendar.HOUR_OF_DAY, g[4].toIntOrNull() ?: 9)
        cal.set(Calendar.MINUTE, g[5].toIntOrNull() ?: 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
    } catch (e: Exception) {
        null
    }
}

fun openCalendarEvent(
    context: Context,
    title: String,
    whenStr: String,
    location: String,
    durationMinutes: Int
): String {
    return try {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            if (title.isNotBlank()) putExtra(CalendarContract.Events.TITLE, title)
            if (location.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, location)
        }
        val begin = parseEventTime(whenStr)
        var timeNote = ""
        if (begin != null) {
            val dur = (if (durationMinutes > 0) durationMinutes else 60) * 60_000L
            intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + dur)
        } else {
            timeNote = " (לא הצלחתי לקבוע את הזמן אוטומטית - בחר אותו ביומן)"
        }
        launchIntent(context, intent)
        "פתחתי ביומן אירוע חדש: \"" + title.ifBlank { "אירוע" } + "\"" +
            (if (location.isNotBlank()) " ב" + location else "") +
            timeNote + ". אשר שמירה ביומן ✅"
    } catch (e: Exception) {
        "לא הצלחתי לפתוח את היומן ליצירת אירוע."
    }
}
