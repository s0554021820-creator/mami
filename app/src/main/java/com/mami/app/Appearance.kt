package com.mami.app

import android.content.Context
import androidx.compose.ui.graphics.Color

/**
 * מנוע מראה בשליטת צ'אט: המשתמש אומר למאמי בשפה חופשית איך הוא רוצה שהיא תיראה
 * ("מצב כהה", "צבע כחול", "רקע שחור", "בועות ירוקות", "טקסט לבן", "תצוגה קטנה",
 * "איפוס מראה"), ומאמי משנה את כל המראה מיד ושומרת אותו.
 *
 * ColorNames הוא טהור (בלי Android מלבד ערכי צבע) כדי שאפשר יהיה לבדוק אותו ב-unit test.
 */
object ColorNames {
    // שמות צבעים בעברית ובאנגלית => ARGB.
    private val MAP: Map<String, Long> = mapOf(
        "אדום" to 0xFFE53935, "red" to 0xFFE53935,
        "בורדו" to 0xFF8E0000, "maroon" to 0xFF8E0000,
        "ורוד" to 0xFFEC407A, "pink" to 0xFFEC407A,
        "כתום" to 0xFFFB8C00, "orange" to 0xFFFB8C00,
        "צהוב" to 0xFFFDD835, "yellow" to 0xFFFDD835,
        "זהב" to 0xFFFFC107, "זהוב" to 0xFFFFC107, "gold" to 0xFFFFC107,
        "ירוק" to 0xFF43A047, "green" to 0xFF43A047,
        "ליים" to 0xFFC0CA33, "lime" to 0xFFC0CA33,
        "טורקיז" to 0xFF26C6DA, "turquoise" to 0xFF26C6DA, "teal" to 0xFF00897B,
        "תכלת" to 0xFF4FC3F7, "ציאן" to 0xFF00ACC1, "cyan" to 0xFF00ACC1,
        "כחול" to 0xFF1E88E5, "blue" to 0xFF1E88E5,
        "אינדיגו" to 0xFF3949AB, "indigo" to 0xFF3949AB,
        "סגול" to 0xFF8E24AA, "purple" to 0xFF8E24AA, "violet" to 0xFF7E57C2,
        "מגנטה" to 0xFFD500F9, "magenta" to 0xFFD500F9,
        "חום" to 0xFF6D4C41, "brown" to 0xFF6D4C41,
        "אפור" to 0xFF757575, "gray" to 0xFF757575, "grey" to 0xFF757575,
        "שחור" to 0xFF111111, "black" to 0xFF111111,
        "לבן" to 0xFFFFFFFF, "white" to 0xFFFFFFFF,
        "כסף" to 0xFFBDBDBD, "כספי" to 0xFFBDBDBD, "silver" to 0xFFBDBDBD
    )

    /** מפענח קוד HEX (עם או בלי #) או שם צבע מתוך טקסט חופשי. מחזיר ARGB Int או null. */
    fun parse(text: String): Int? {
        if (text.isBlank()) return null
        val hex = Regex("#?([0-9a-fA-F]{6})").find(text)?.groupValues?.get(1)
        if (hex != null) return (0xFF000000L or hex.toLong(16)).toInt()
        val t = text.lowercase()
        for ((name, argb) in MAP) {
            if (t.contains(name)) return argb.toInt()
        }
        return null
    }
}

/**
 * מחיל פקודת-מראה חופשית על MamiTheme (מיד וחי) ושומר ל-prefs כדי שיישמר.
 * מחזיר משפט אישור בעברית. פעולה בטוחה והפיכה לחלוטין ("איפוס מראה" מחזיר הכל).
 */
fun applyAppearance(context: Context, command: String): String {
    val c = command.lowercase()
    val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
    val ed = prefs.edit()

    // איפוס מלא
    if (c.contains("איפוס") || c.contains("ברירת מחדל") || c.contains("reset") || c.contains("רגיל לגמרי") || c.contains("נקה מראה")) {
        MamiTheme.accentOverride = null
        MamiTheme.bgOverride = null
        MamiTheme.bubbleOverride = null
        MamiTheme.textOverride = null
        MamiTheme.light = false
        MamiTheme.compact = false
        MamiTheme.preset = 0
        ed.remove("ov_accent").remove("ov_bg").remove("ov_bubble").remove("ov_text")
            .putBoolean("theme_light", false).putBoolean("compact", false).putInt("theme", 0)
        ed.apply()
        return "החזרתי את המראה לברירת המחדל ✅"
    }

    val changes = ArrayList<String>()

    // כהה / בהיר
    if (c.contains("כהה") || c.contains("לילה") || c.contains("dark") || c.contains("חשוך")) {
        MamiTheme.light = false; ed.putBoolean("theme_light", false); changes.add("מצב כהה")
    } else if (c.contains("בהיר") || c.contains("מצב יום") || c.contains("light mode") || c.contains(" יום")) {
        MamiTheme.light = true; ed.putBoolean("theme_light", true); changes.add("מצב בהיר")
    }

    // קומפקטי / גדול
    if (c.contains("קומפקט") || c.contains("קטן") || c.contains("צפוף")) {
        MamiTheme.compact = true; ed.putBoolean("compact", true); changes.add("תצוגה קומפקטית")
    } else if (c.contains("גדול") || c.contains("מרווח")) {
        MamiTheme.compact = false; ed.putBoolean("compact", false); changes.add("תצוגה גדולה")
    }

    // ערכות נושא לפי שם
    // האינדקס נלקח מהרשימה עצמה, כדי ששם הערכה תמיד יתאים לערכה שנבחרת.
    MamiTheme.presets.forEachIndexed { i, p ->
        val n = p.name
        // "ירוק" הוא גם שם של צבע, ולכן נחשב ערכה רק כשאומרים "ערכה".
        if (if (n == "ירוק") c.contains("ערכ") && c.contains(n) else Regex("(^|[\\sהב])$n($|[\\s,.])").containsMatchIn(c)) {
            MamiTheme.preset = i; MamiTheme.accentOverride = null
            ed.putInt("theme", i).remove("ov_accent"); changes.add("ערכת $n")
        }
    }

    // צבע + יעד (רקע / בועות / טקסט / ראשי)
    val color = ColorNames.parse(command)
    if (color != null) {
        when {
            c.contains("רקע") || c.contains("background") -> {
                MamiTheme.bgOverride = Color(color); ed.putInt("ov_bg", color); changes.add("צבע הרקע")
            }
            c.contains("בוע") || c.contains("צ'אט") || c.contains("הודע") -> {
                MamiTheme.bubbleOverride = Color(color); ed.putInt("ov_bubble", color); changes.add("צבע הבועות")
            }
            c.contains("טקסט") || c.contains("כתב") || c.contains("אות") || c.contains("כיתוב") -> {
                MamiTheme.textOverride = Color(color); ed.putInt("ov_text", color); changes.add("צבע הטקסט")
            }
            else -> {
                MamiTheme.accentOverride = Color(color); ed.putInt("ov_accent", color); changes.add("הצבע הראשי")
            }
        }
    }

    ed.apply()
    return if (changes.isEmpty())
        "לא הבנתי איזה שינוי מראה לעשות 🤔. דוגמאות: \"מצב כהה\", \"צבע כחול\", \"רקע שחור\", \"בועות ירוקות\", \"טקסט לבן\", \"תצוגה קטנה\", או \"איפוס מראה\"."
    else
        "עדכנתי את המראה: " + changes.joinToString(", ") + " ✅"
}
