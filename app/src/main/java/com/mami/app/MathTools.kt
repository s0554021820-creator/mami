package com.mami.app

import java.math.BigInteger
import kotlin.math.abs

// כלי מתמטיקה/סטטיסטיקה אופליין: סטטיסטיקה על רשימה, שינוי באחוזים,
// מחלק/כפולה משותפים, בדיקת ראשוני, עצרת, שכיחות מילים.

private fun nums(s: String): List<Double> =
    Regex("-?\\d+(?:\\.\\d+)?").findAll(s.replace(",", "")).mapNotNull { it.value.toDoubleOrNull() }.toList()

private fun f(d: Double): String =
    if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString()
    else String.format("%.2f", d).trimEnd('0').trimEnd('.')

fun statsTool(query: String): String {
    val n = nums(query)
    if (n.size < 2) return "תני לי רשימת מספרים (לפחות שניים), למשל \"ממוצע של 3 5 8 10\"."
    val sum = n.sum()
    val avg = sum / n.size
    val sorted = n.sorted()
    val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2]
    else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
    return "על " + n.size + " מספרים:\n" +
        "• סכום: " + f(sum) + "\n" +
        "• ממוצע: " + f(avg) + "\n" +
        "• חציון: " + f(median) + "\n" +
        "• מינימום: " + f(sorted.first()) + "\n" +
        "• מקסימום: " + f(sorted.last())
}

fun percentChange(query: String): String {
    val n = nums(query)
    if (n.size < 2) return "תני לי שני מספרים: מ-X ל-Y. למשל \"מ-100 ל-150\"."
    val a = n[0]; val b = n[1]
    if (a == 0.0) return "אי אפשר לחשב שינוי באחוזים מערך התחלתי אפס."
    val change = (b - a) / abs(a) * 100
    val dir = if (change >= 0) "עלייה" else "ירידה"
    return "מ-" + f(a) + " ל-" + f(b) + ": " + dir + " של " + f(abs(change)) + "%"
}

fun gcdLcm(query: String): String {
    val n = nums(query).map { it.toLong() }.filter { it > 0 }
    if (n.size < 2) return "תני לי שני מספרים שלמים חיוביים."
    val a = n[0]; val b = n[1]
    val g = BigInteger.valueOf(a).gcd(BigInteger.valueOf(b)).toLong()
    val l = a / g * b
    return "עבור $a ו-$b:\n• מחלק משותף מרבי (GCD): $g\n• כפולה משותפת מינימלית (LCM): $l"
}

fun primeCheck(query: String): String {
    val x = nums(query).firstOrNull()?.toLong() ?: return "תני לי מספר שלם."
    if (x < 2) return "$x אינו ראשוני."
    var n = x
    val factors = ArrayList<Long>()
    var d = 2L
    while (d * d <= n) {
        while (n % d == 0L) { factors.add(d); n /= d }
        d++
    }
    if (n > 1) factors.add(n)
    return if (factors.size == 1) "$x הוא מספר ראשוני ✓"
    else "$x אינו ראשוני. פירוק לגורמים: " + factors.joinToString(" × ")
}

fun factorialTool(query: String): String {
    val x = nums(query).firstOrNull()?.toInt() ?: return "תני לי מספר שלם."
    if (x < 0) return "עצרת מוגדרת רק למספרים אי-שליליים."
    if (x > 2000) return "זה גדול מדי לחישוב (עד 2000)."
    var r = BigInteger.ONE
    for (i in 2..x) r = r.multiply(BigInteger.valueOf(i.toLong()))
    return "$x! = " + r.toString()
}

fun wordFrequency(text: String): String {
    val t = text.trim()
    if (t.isBlank()) return "תני לי טקסט לניתוח."
    val words = Regex("[\\p{L}\\p{N}']+").findAll(t.lowercase()).map { it.value }.toList()
    if (words.isEmpty()) return "לא מצאתי מילים."
    val freq = words.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8)
    return "מילים נפוצות (מתוך " + words.size + "):\n" +
        freq.joinToString("\n") { "• " + it.key + " — " + it.value }
}
