package com.mami.app

import java.math.BigInteger

// עוד כלים אופליין: פיבונאצ'י, אימות Luhn, פורמט טלפון, ראשי תיבות,
// ערבוב אותיות, וכדור ניחוש (magic 8).

fun fibonacci(query: String): String {
    val n = Regex("\\d+").find(query)?.value?.toIntOrNull()?.coerceIn(1, 50) ?: 10
    var a = BigInteger.ZERO; var b = BigInteger.ONE
    val list = ArrayList<String>()
    repeat(n) { list.add(a.toString()); val t = a.add(b); a = b; b = t }
    return n.toString() + " המספרים הראשונים בסדרת פיבונאצ'י:\n" + list.joinToString(", ")
}

fun luhnCheck(query: String): String {
    val digits = query.filter { it.isDigit() }
    if (digits.length < 2) return "תני לי מספר לבדיקה (למשל מספר כרטיס אשראי)."
    var sum = 0; var alt = false
    for (i in digits.length - 1 downTo 0) {
        var d = digits[i] - '0'
        if (alt) { d *= 2; if (d > 9) d -= 9 }
        sum += d; alt = !alt
    }
    return if (sum % 10 == 0) "המספר " + digits + " עובר את בדיקת Luhn ✓ (תקין)"
    else "המספר " + digits + " לא עובר את בדיקת Luhn ✗"
}

fun phoneFormat(query: String): String {
    var d = query.filter { it.isDigit() }
    if (d.length < 9) return "תני לי מספר טלפון לעיצוב."
    if (d.startsWith("972")) d = "0" + d.substring(3)
    val local = when {
        d.length == 10 && d.startsWith("0") -> d.substring(0, 3) + "-" + d.substring(3)
        d.length == 9 && d.startsWith("0") -> d.substring(0, 2) + "-" + d.substring(2)
        else -> d
    }
    val intl = "+972-" + local.removePrefix("0")
    return "מקומי: " + local + "\nבינלאומי: " + intl
}

fun acronym(text: String): String {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return "תני לי ביטוי ליצירת ראשי תיבות."
    return "ראשי תיבות: " + words.joinToString("") { it.first().uppercase() } +
        " (" + words.joinToString(".") { it.first().uppercase() } + ")"
}

fun scramble(text: String): String {
    val t = text.trim()
    if (t.isBlank()) return "תני לי מילה/טקסט לערבוב אותיות."
    val out = t.split(" ").joinToString(" ") { w -> w.toList().shuffled().joinToString("") }
    return "אותיות מעורבבות: " + out
}

private val magic8Answers = listOf(
    "בהחלט כן", "כן", "סביר להניח שכן", "הסימנים מצביעים על כן", "אפשר לסמוך על זה",
    "אולי", "קשה לדעת כרגע", "נסה שוב מאוחר יותר", "אל תסמוך על זה",
    "התשובה שלילית", "עדיף שלא", "בטוח שלא"
)
fun magic8(): String = "🎱 " + magic8Answers.random()
