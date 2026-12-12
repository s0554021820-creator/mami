package com.mami.app

import kotlin.math.pow
import kotlin.math.roundToInt

// אוסף מחשבונים/ממירים אופליין: הלוואה, אחוזים, טיפ, ספרות רומיות,
// המרת בסיס, מורס, היפוך טקסט. כולם מיידיים ובלי אינטרנט.

private fun numbersIn(s: String): List<Double> =
    Regex("-?\\d+(?:\\.\\d+)?").findAll(s.replace(",", "")).mapNotNull { it.value.toDoubleOrNull() }.toList()

private fun fmt(d: Double): String =
    if (d == d.roundToInt().toDouble()) d.roundToInt().toString()
    else String.format("%.2f", d).trimEnd('0').trimEnd('.')

// החזר תשלום חודשי על הלוואה. query מכיל: סכום, מספר חודשים, ריבית שנתית ב-% (בסדר הזה).
fun loanCalc(query: String): String {
    val n = numbersIn(query)
    if (n.size < 2) return "כדי לחשב הלוואה אני צריכה: סכום, מספר חודשים, וריבית שנתית באחוזים. לדוגמה: \"הלוואה 100000 ל-60 חודשים ב-5 אחוז\"."
    val principal = n[0]
    val months = n[1].toInt().coerceAtLeast(1)
    val annualPct = if (n.size >= 3) n[2] else 0.0
    val r = annualPct / 100.0 / 12.0
    val payment = if (r == 0.0) principal / months
    else principal * r * (1 + r).pow(months) / ((1 + r).pow(months) - 1)
    val total = payment * months
    val interest = total - principal
    return "הלוואה של " + fmt(principal) + " ל-" + months + " חודשים בריבית שנתית " + fmt(annualPct) + "%:\n" +
        "• תשלום חודשי: " + fmt(payment) + "\n" +
        "• סך החזר: " + fmt(total) + "\n" +
        "• סך ריבית: " + fmt(interest)
}

// אחוזים: "15% מ-200" => 30 ; "50 מתוך 200" => 25% .
fun percentCalc(query: String): String {
    val n = numbersIn(query)
    if (n.size < 2) return "נסה לדוגמה: \"כמה זה 15% מ-200\" או \"50 מתוך 200 באחוזים\"."
    return if (query.contains("%") || query.contains("אחוז")) {
        val pct = n[0]; val base = n[1]
        fmt(pct) + "% מ-" + fmt(base) + " = " + fmt(base * pct / 100.0)
    } else {
        val part = n[0]; val whole = n[1]
        if (whole == 0.0) "אי אפשר לחלק באפס."
        else fmt(part) + " מתוך " + fmt(whole) + " = " + fmt(part / whole * 100.0) + "%"
    }
}

// טיפ: query מכיל חשבון, אחוז טיפ (ברירת מחדל 10), ומספר אנשים לחלוקה (אופציונלי).
fun tipCalc(query: String): String {
    val n = numbersIn(query)
    if (n.isEmpty()) return "כמה היה החשבון? לדוגמה: \"טיפ 10% על 240 ל-4 אנשים\"."
    val bill = n[0]
    val pct = if (n.size >= 2) n[1] else 10.0
    val people = if (n.size >= 3) n[2].toInt().coerceAtLeast(1) else 1
    val tip = bill * pct / 100.0
    val total = bill + tip
    val base = "חשבון " + fmt(bill) + " + טיפ " + fmt(pct) + "% (" + fmt(tip) + ") = " + fmt(total)
    return if (people > 1) base + "\n• לכל אחד מ-" + people + " אנשים: " + fmt(total / people) else base
}

// ספרות רומיות: מספר => רומי, או רומי => מספר.
private val romanPairs = listOf(
    1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC",
    50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
)

fun romanConvert(query: String): String {
    val up = query.uppercase()
    val romanLetters = Regex("[IVXLCDM]{2,}|\\b[IVXLCDM]\\b").find(up)?.value
    if (romanLetters != null && numbersIn(query).isEmpty()) {
        val map = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0; var prev = 0
        for (c in romanLetters.reversed()) {
            val v = map[c] ?: return "זה לא מספר רומי תקין."
            if (v < prev) total -= v else total += v
            prev = v
        }
        return romanLetters + " = " + total
    }
    val num = numbersIn(query).firstOrNull()?.toInt()
        ?: return "תני לי מספר (1–3999) להמרה לרומית, או מספר רומי להמרה למספר."
    if (num !in 1..3999) return "אני ממירה מספרים בין 1 ל-3999 לרומית."
    var x = num
    val sb = StringBuilder()
    for ((value, sym) in romanPairs) {
        while (x >= value) { sb.append(sym); x -= value }
    }
    return num.toString() + " = " + sb.toString()
}

// המרת בסיס: בינארי/הקסדצימלי/עשרוני.
fun baseConvert(query: String): String {
    val q = query.lowercase()
    val toHex = q.contains("הקס") || q.contains("hex")
    val toBin = q.contains("בינ") || q.contains("binary")
    val token = Regex("0x[0-9a-fA-F]+|[0-9a-fA-F]+")
        .findAll(query).map { it.value }.firstOrNull { it.any { c -> c.isDigit() || c in 'a'..'f' || c in 'A'..'F' } }
        ?: return "תני לי מספר להמרה. לדוגמה: \"255 להקס\", \"1010 בבינארי לעשרוני\"."
    val value: Long = try {
        when {
            token.startsWith("0x") -> token.substring(2).toLong(16)
            token.matches(Regex("[01]+")) && (q.contains("בינ") || q.contains("binary")) -> token.toLong(2)
            token.matches(Regex("[0-9a-fA-F]+")) && token.any { it in 'a'..'f' || it in 'A'..'F' } -> token.toLong(16)
            else -> token.toLong(10)
        }
    } catch (e: Exception) {
        return "לא הצלחתי לפענח את המספר."
    }
    return when {
        toHex -> token + " = 0x" + value.toString(16).uppercase() + " (hex)"
        toBin -> token + " = " + value.toString(2) + " (בינארי)"
        else -> token + " = " + value.toString(10) + " (עשרוני)"
    }
}

// מורס: טקסט => מורס, או מורס => טקסט.
private val morseMap = mapOf(
    'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
    'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
    'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
    'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
    'Y' to "-.--", 'Z' to "--..",
    '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
    '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----."
)

fun morseConvert(query: String): String {
    val t = query.trim()
    if (t.isEmpty()) return "מה להמיר למורס?"
    return if (t.all { it == '.' || it == '-' || it == '/' || it == ' ' } && t.any { it == '.' || it == '-' }) {
        val rev = morseMap.entries.associate { (k, v) -> v to k }
        val words = t.split("/", "   ")
        val decoded = words.joinToString(" ") { w ->
            w.trim().split(Regex("\\s+")).mapNotNull { rev[it] }.joinToString("")
        }
        "פענוח מורס: " + decoded.trim()
    } else {
        val enc = t.uppercase().map { c ->
            when {
                c == ' ' -> "/"
                else -> morseMap[c] ?: ""
            }
        }.filter { it.isNotEmpty() }.joinToString(" ")
        "מורס: " + enc
    }
}

fun reverseText(text: String): String {
    val t = text.trim()
    if (t.isEmpty()) return "מה להפוך?"
    return "הפוך: " + t.reversed()
}
