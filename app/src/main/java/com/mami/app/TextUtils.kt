package com.mami.app

import org.json.JSONArray
import org.json.JSONObject

// כלי טקסט/מספרים אופליין: רישיות, מיון שורות, יפוי JSON,
// מספר למילים בעברית, Lorem Ipsum, slug.

fun caseConvert(text: String, query: String): String {
    val t = text
    if (t.isBlank()) return "מה להמיר?"
    val q = query.lowercase()
    val out = when {
        q.contains("גדול") || q.contains("upper") -> t.uppercase()
        q.contains("קטן") || q.contains("lower") -> t.lowercase()
        q.contains("כותרת") || q.contains("title") ->
            t.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        else -> t.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }
    return out
}

fun sortLines(text: String, query: String): String {
    val t = text
    if (t.isBlank()) return "תני לי רשימה (שורה בכל פריט) למיון."
    var lines = t.split("\n").map { it.trim() }.filter { it.isNotBlank() }
    val q = query.lowercase()
    if (q.contains("ייחוד") || q.contains("כפול") || q.contains("unique")) lines = lines.distinct()
    lines = lines.sortedWith(String.CASE_INSENSITIVE_ORDER)
    if (q.contains("הפוך") || q.contains("יורד") || q.contains("reverse") || q.contains("desc")) lines = lines.reversed()
    return lines.joinToString("\n")
}

fun jsonPretty(text: String): String {
    val t = text.trim()
    if (t.isEmpty()) return "תני לי JSON ליפוי/בדיקה."
    return try {
        val pretty = when {
            t.startsWith("[") -> JSONArray(t).toString(2)
            else -> JSONObject(t).toString(2)
        }
        "JSON תקין:\n" + pretty
    } catch (e: Exception) {
        "ה-JSON לא תקין: " + (e.message ?: "שגיאת פענוח")
    }
}

// Lorem Ipsum: query מכיל מספר מילים (ברירת מחדל 30).
private val loremWords = ("lorem ipsum dolor sit amet consectetur adipiscing elit sed do eiusmod tempor " +
    "incididunt ut labore et dolore magna aliqua enim ad minim veniam quis nostrud exercitation " +
    "ullamco laboris nisi aliquip ex ea commodo consequat duis aute irure in reprehenderit voluptate").split(" ")

fun loremIpsum(query: String): String {
    val count = Regex("\\d+").find(query)?.value?.toIntOrNull()?.coerceIn(1, 300) ?: 30
    val sb = StringBuilder()
    for (i in 0 until count) {
        sb.append(loremWords[i % loremWords.size])
        sb.append(if ((i + 1) % 12 == 0) ". " else " ")
    }
    return sb.toString().trim().replaceFirstChar { it.uppercase() }
}

fun slugify(text: String): String {
    val t = text.trim()
    if (t.isEmpty()) return "מה להפוך ל-slug?"
    val slug = t.lowercase()
        .replace(Regex("[^\\p{L}\\p{N}\\s-]"), "")
        .replace(Regex("\\s+"), "-")
        .replace(Regex("-+"), "-")
        .trim('-')
    return "slug: " + slug
}

// ----- מספר למילים בעברית (0–999,999), צורת ספירה סטנדרטית -----

private val heOnes = arrayOf("אפס", "אחת", "שתיים", "שלוש", "ארבע", "חמש", "שש", "שבע", "שמונה", "תשע")
private val heTeens = arrayOf("עשר", "אחת עשרה", "שתים עשרה", "שלוש עשרה", "ארבע עשרה",
    "חמש עשרה", "שש עשרה", "שבע עשרה", "שמונה עשרה", "תשע עשרה")
private val heTens = arrayOf("", "עשר", "עשרים", "שלושים", "ארבעים", "חמישים", "שישים", "שבעים", "שמונים", "תשעים")
private val heHundreds = arrayOf("", "מאה", "מאתיים", "שלוש מאות", "ארבע מאות", "חמש מאות",
    "שש מאות", "שבע מאות", "שמונה מאות", "תשע מאות")

private fun heUnder1000(nIn: Int): String {
    var n = nIn
    val parts = ArrayList<String>()
    if (n >= 100) { parts.add(heHundreds[n / 100]); n %= 100 }
    if (n in 10..19) { parts.add(heTeens[n - 10]); n = 0 }
    else if (n >= 20) { parts.add(heTens[n / 10]); n %= 10 }
    if (n in 1..9) parts.add(heOnes[n])
    // חיבור "ו" לפני האיבר האחרון אם יש יותר מאחד
    return when (parts.size) {
        0 -> ""
        1 -> parts[0]
        else -> parts.dropLast(1).joinToString(" ") + " ו" + parts.last()
    }
}

fun numberToWordsHe(query: String): String {
    val num = Regex("\\d+").find(query.replace(",", ""))?.value?.toLongOrNull()
        ?: return "תני לי מספר שלם להמרה למילים."
    if (num == 0L) return "אפס"
    if (num > 999999L) return "אני ממירה מספרים עד 999,999."
    val n = num.toInt()
    val thousands = n / 1000
    val rest = n % 1000
    val sb = StringBuilder()
    if (thousands > 0) {
        val thousandsWords = arrayOf(
            "", "אלף", "אלפיים", "שלושת אלפים", "ארבעת אלפים", "חמשת אלפים",
            "ששת אלפים", "שבעת אלפים", "שמונת אלפים", "תשעת אלפים", "עשרת אלפים"
        )
        sb.append(
            when {
                thousands <= 10 -> thousandsWords[thousands]
                else -> heUnder1000(thousands) + " אלף"
            }
        )
        if (rest > 0) sb.append(" ")
    }
    if (rest > 0) sb.append(heUnder1000(rest))
    return num.toString() + " = " + sb.toString().trim()
}
