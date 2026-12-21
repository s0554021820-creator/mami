package com.mami.app

import android.content.SharedPreferences
import org.json.JSONArray

// ============================================================
// הצעות יזומות: מאמי מנתחת את הפרופיל, היומן והשעה ומציעה 2-3 פעולות שימושיות
// שהמשתמש אולי ירצה עכשיו - עוד לפני שביקש (כמו "הוא מציע בעצמו" של מיוז). ההצעות
// מוצגות כצ'יפים ללחיצה אחת על מסך הפתיחה, רק כשהמשתמש הפעיל את התכונה. נוצרות ברקע
// עם קירור (לא בכל כניסה) כדי לא לבזבז בקשות.
// ============================================================
object Proactive {
    const val PREF_ON = "proactive_suggestions_on"
    private const val PREF_AT = "proactive_sugg_at"
    private const val PREF_CACHE = "proactive_sugg_cache"
    private const val COOLDOWN_MS = 3L * 60 * 60 * 1000 // 3 שעות

    fun isOn(p: SharedPreferences): Boolean = p.getBoolean(PREF_ON, false)
    fun setOn(p: SharedPreferences, v: Boolean) { p.edit().putBoolean(PREF_ON, v).apply() }

    fun cached(p: SharedPreferences): List<String> = try {
        val arr = JSONArray(p.getString(PREF_CACHE, "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { arr.optString(it, "").trim().ifBlank { null } }
    } catch (e: Exception) { emptyList() }

    fun shouldRefresh(p: SharedPreferences): Boolean =
        System.currentTimeMillis() - p.getLong(PREF_AT, 0) > COOLDOWN_MS

    fun saveCache(p: SharedPreferences, list: List<String>) {
        val arr = JSONArray()
        for (s in list) arr.put(s)
        p.edit().putString(PREF_CACHE, arr.toString()).putLong(PREF_AT, System.currentTimeMillis()).apply()
    }

    fun instruction(profile: String, calendar: String, timeStr: String): String {
        val sb = StringBuilder()
        sb.append("זהו תהליך פנימי ליצירת הצעות יזומות - לא שיחה עם המשתמש.\n")
        sb.append("על סמך מה שידוע על המשתמש, ההקשר והשעה, הצע 2-3 פעולות יזומות קצרות ושימושיות שאולי ירצה עכשיו - עוד לפני שביקש.\n\n")
        if (profile.isNotBlank()) sb.append("פרופיל המשתמש:\n").append(profile).append("\n\n")
        if (calendar.isNotBlank()) sb.append("אירועים קרובים ביומן:\n").append(calendar).append("\n\n")
        sb.append("השעה והתאריך עכשיו: ").append(timeStr).append("\n\n")
        sb.append("כללים:\n")
        sb.append("- כל הצעה מנוסחת כבקשה קצרה שהמשתמש יכול ללחוץ עליה ולשלוח (בגוף ראשון אל מאמי, למשל \"תזכירי לי להתקשר לאמא\", \"תסכמי לי את המיילים החדשים\").\n")
        sb.append("- רלוונטיות לפרופיל / ליומן / לשעה ביום. לא כלליות, ולא להמציא עובדות שלא נאמרו.\n")
        sb.append("- קצר: עד 7 מילים כל אחת, בעברית.\n")
        sb.append("- החזר אך ורק מערך JSON של 2-3 מחרוזות, בלי טקסט נוסף.\n")
        sb.append("[\"תסכמי לי את המיילים החדשים\", \"תזכירי לי לקחת תרופה ב-20:00\"]")
        return sb.toString()
    }

    fun parse(raw: String): List<String> {
        val s = raw.trim()
        val a = s.indexOf('[')
        val b = s.lastIndexOf(']')
        if (a in 0 until b) {
            try {
                val arr = JSONArray(s.substring(a, b + 1))
                return (0 until arr.length())
                    .mapNotNull { arr.optString(it, "").trim().ifBlank { null } }
                    .filter { it.length in 2..60 }
                    .take(3)
            } catch (e: Exception) {}
        }
        return emptyList()
    }
}
