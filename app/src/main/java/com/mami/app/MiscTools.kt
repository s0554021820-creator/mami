package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow
import kotlin.math.roundToInt

// כלים שונים ומשעשעים

private fun mNum(s: String): Double? =
    Regex("-?\\d+(?:[.,]\\d+)?").find(s)?.value?.replace(",", ".")?.toDoubleOrNull()

private fun mFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// איות באלפבית הפונטי של נאט"ו (אנגלית)
fun natoSpell(q: String): String {
    val nato = mapOf(
        'a' to "Alpha", 'b' to "Bravo", 'c' to "Charlie", 'd' to "Delta", 'e' to "Echo",
        'f' to "Foxtrot", 'g' to "Golf", 'h' to "Hotel", 'i' to "India", 'j' to "Juliett",
        'k' to "Kilo", 'l' to "Lima", 'm' to "Mike", 'n' to "November", 'o' to "Oscar",
        'p' to "Papa", 'q' to "Quebec", 'r' to "Romeo", 's' to "Sierra", 't' to "Tango",
        'u' to "Uniform", 'v' to "Victor", 'w' to "Whiskey", 'x' to "X-ray", 'y' to "Yankee", 'z' to "Zulu"
    )
    val text = q.trim()
    if (text.isBlank()) return "תן לי מילה/שם באנגלית לאיית."
    val parts = text.mapNotNull { c ->
        when {
            c.lowercaseChar() in 'a'..'z' -> nato[c.lowercaseChar()]
            c.isDigit() -> c.toString()
            c == ' ' -> "(רווח)"
            else -> null
        }
    }
    if (parts.isEmpty()) return "האיות הפונטי עובד על אותיות באנגלית. כתוב את המילה באנגלית."
    return "📻 איות פונטי: ${parts.joinToString(" - ")}"
}

// האם שנה מעוברת (לועזית)
fun leapYear(q: String): String {
    val year = mNum(q)?.toInt() ?: return "תן לי שנה. לדוגמה: 'האם 2024 שנה מעוברת'."
    val leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    return if (leap) "כן, $year היא שנה מעוברת (366 ימים, פברואר עם 29 יום)."
    else "לא, $year אינה שנה מעוברת (365 ימים)."
}

// יחס ניגודיות צבעים (WCAG) בין שני צבעי HEX
fun contrastCheck(q: String): String {
    val hexes = Regex("#?[0-9a-fA-F]{6}").findAll(q).map { it.value.removePrefix("#") }.toList()
    if (hexes.size < 2) return "צריך שני צבעי HEX. לדוגמה: '#FFFFFF ו-#000000'."
    fun lum(hex: String): Double {
        val rgb = listOf(0, 2, 4).map { hex.substring(it, it + 2).toInt(16) / 255.0 }
        val lin = rgb.map { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2]
    }
    val l1 = lum(hexes[0]); val l2 = lum(hexes[1])
    val ratio = (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    val r = (ratio * 100).roundToInt() / 100.0
    val grade = when {
        r >= 7 -> "מעולה (AAA) ✅"
        r >= 4.5 -> "טוב (AA) ✅"
        r >= 3 -> "בסדר לטקסט גדול בלבד (AA Large) ⚠️"
        else -> "נמוך מדי - קשה לקריאה ❌"
    }
    return "יחס ניגודיות: $r:1 — $grade"
}

// שם צבע קרוב ל-HEX
fun colorName(q: String): String {
    val hex = Regex("#?[0-9a-fA-F]{6}").find(q)?.value?.removePrefix("#")
        ?: return "תן לי צבע HEX. לדוגמה: '#3498db'."
    val r = hex.substring(0, 2).toInt(16)
    val g = hex.substring(2, 4).toInt(16)
    val b = hex.substring(4, 6).toInt(16)
    val named = mapOf(
        "שחור" to Triple(0, 0, 0), "לבן" to Triple(255, 255, 255), "אדום" to Triple(255, 0, 0),
        "ירוק" to Triple(0, 128, 0), "כחול" to Triple(0, 0, 255), "צהוב" to Triple(255, 255, 0),
        "כתום" to Triple(255, 165, 0), "סגול" to Triple(128, 0, 128), "ורוד" to Triple(255, 192, 203),
        "חום" to Triple(139, 69, 19), "אפור" to Triple(128, 128, 128), "תכלת" to Triple(135, 206, 235),
        "טורקיז" to Triple(64, 224, 208), "בז'" to Triple(245, 245, 220), "נייבי" to Triple(0, 0, 128),
        "זהב" to Triple(255, 215, 0), "כסף" to Triple(192, 192, 192), "לימון" to Triple(227, 255, 0)
    )
    var best = ""; var bestD = Double.MAX_VALUE
    for ((name, c) in named) {
        val d = ((r - c.first).toDouble().pow(2) + (g - c.second).toDouble().pow(2) + (b - c.third).toDouble().pow(2))
        if (d < bestD) { bestD = d; best = name }
    }
    return "הצבע #$hex הכי קרוב ל: $best (RGB $r,$g,$b)"
}

// כמה תשקול בכוכבי לכת אחרים
fun planetWeight(q: String): String {
    val w = mNum(q) ?: return "תגיד לי כמה אתה שוקל. לדוגמה: 'כמה אשקול על מאדים אם אני 70 קילו'."
    val gravity = mapOf(
        "מרקורי" to 0.38, "נוגה" to 0.91, "מאדים" to 0.38, "צדק" to 2.34,
        "שבתאי" to 1.06, "אורנוס" to 0.92, "נפטון" to 1.19, "הירח" to 0.165
    )
    val l = q.lowercase()
    val specific = gravity.entries.firstOrNull { l.contains(it.key) }
    return if (specific != null) {
        "על ${specific.key} תשקול בערך ${mFmt((w * specific.value * 10).roundToInt() / 10.0)} ק\"ג (מבחינת כוח המשיכה)."
    } else {
        val sb = StringBuilder("אם על כדור הארץ אתה ${mFmt(w)} ק\"ג, אז (מבחינת כוח משיכה):\n")
        for ((name, f) in gravity) sb.append("$name: ${mFmt((w * f * 10).roundToInt() / 10.0)} ק\"ג\n")
        sb.toString().trim()
    }
}
