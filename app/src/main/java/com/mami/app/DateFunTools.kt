package com.mami.app

import java.util.Calendar
import kotlin.math.abs

// כלי תאריך/זמן וכיף אופליין: הפרש תאריכים, גיל, יום בשבוע,
// חותמת זמן, פלינדרום, ספירת מופעים.

// מנתח תאריך בפורמטים נפוצים (DD/MM/YYYY, DD.MM.YYYY, YYYY-MM-DD) ל-Calendar.
private fun parseDate(s: String): Calendar? {
    val t = s.trim()
    val iso = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(t)
    val dmy = Regex("(\\d{1,2})[./](\\d{1,2})[./](\\d{2,4})").find(t)
    return try {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        when {
            iso != null -> {
                cal.set(iso.groupValues[1].toInt(), iso.groupValues[2].toInt() - 1, iso.groupValues[3].toInt())
            }
            dmy != null -> {
                var y = dmy.groupValues[3].toInt()
                if (y < 100) y += 2000
                cal.set(y, dmy.groupValues[2].toInt() - 1, dmy.groupValues[1].toInt())
            }
            else -> return null
        }
        cal
    } catch (e: Exception) {
        null
    }
}

private val heWeekdays = arrayOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")

private fun dayOfWeekHe(cal: Calendar): String =
    heWeekdays[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]

fun dateDiff(query: String): String {
    val dates = Regex("\\d{1,4}[./-]\\d{1,2}[./-]\\d{2,4}|\\d{4}-\\d{1,2}-\\d{1,2}")
        .findAll(query).mapNotNull { parseDate(it.value) }.toList()
    return when {
        dates.size >= 2 -> {
            val days = ((dates[1].timeInMillis - dates[0].timeInMillis) / 86_400_000L)
            "בין שני התאריכים: " + abs(days) + " ימים (" + "%.1f".format(abs(days) / 7.0) + " שבועות)"
        }
        dates.size == 1 -> {
            val today = Calendar.getInstance()
            val days = ((dates[0].timeInMillis - today.timeInMillis) / 86_400_000L)
            when {
                days > 0 -> "נותרו " + days + " ימים (עד " + dayOfWeekHe(dates[0]) + ")"
                days < 0 -> "עברו " + abs(days) + " ימים מאז"
                else -> "זה היום!"
            }
        }
        else -> "תני לי תאריך או שניים (למשל 01/01/2025)."
    }
}

fun ageCalc(query: String): String {
    val cal = parseDate(query) ?: return "תני לי תאריך לידה (למשל 15/03/1990)."
    val now = Calendar.getInstance()
    if (cal.after(now)) return "תאריך הלידה בעתיד 🙂"
    var years = now.get(Calendar.YEAR) - cal.get(Calendar.YEAR)
    var months = now.get(Calendar.MONTH) - cal.get(Calendar.MONTH)
    var days = now.get(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH)
    if (days < 0) { months--; days += cal.getActualMaximum(Calendar.DAY_OF_MONTH) }
    if (months < 0) { years--; months += 12 }
    val totalDays = (now.timeInMillis - cal.timeInMillis) / 86_400_000L
    return "גיל: " + years + " שנים, " + months + " חודשים ו-" + days + " ימים (סך הכול " + totalDays + " ימים)"
}

fun dayOfWeekTool(query: String): String {
    val cal = parseDate(query) ?: return "תני לי תאריך (למשל 01/01/2025)."
    return "התאריך הזה חל ביום " + dayOfWeekHe(cal)
}

fun timestampTool(query: String): String {
    val big = Regex("\\d{10,13}").find(query)?.value
    return if (big != null) {
        val ms = if (big.length <= 10) big.toLong() * 1000 else big.toLong()
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val fmt = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale("he"))
        "חותמת זמן " + big + " = " + fmt.format(cal.time)
    } else {
        val now = System.currentTimeMillis()
        "חותמת הזמן עכשיו: " + (now / 1000) + " שניות (" + now + " מילישניות)"
    }
}

fun palindromeTool(text: String): String {
    val t = text.ifBlank { return "מה לבדוק?" }
    val clean = t.lowercase().filter { it.isLetterOrDigit() }
    if (clean.isEmpty()) return "אין תווים לבדיקה."
    return if (clean == clean.reversed()) "\"" + t.trim() + "\" הוא פלינדרום ✓ (נקרא אותו דבר משני הכיוונים)"
    else "\"" + t.trim() + "\" אינו פלינדרום."
}

fun countOccurrences(needle: String, haystack: String): String {
    if (needle.isBlank() || haystack.isBlank()) return "תני לי מה לחפש ובאיזה טקסט."
    var count = 0; var idx = 0
    while (true) {
        val found = haystack.indexOf(needle, idx, ignoreCase = true)
        if (found < 0) break
        count++; idx = found + needle.length
    }
    return "\"" + needle + "\" מופיע " + count + " פעמים בטקסט."
}
