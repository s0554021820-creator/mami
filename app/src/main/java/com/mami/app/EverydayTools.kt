package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt

// כלים יומיומיים שימושיים

private fun evNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun evFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// חישוב פרופורציה (כלל השלושה): אם A שווה B, אז C שווה כמה?
fun proportion(q: String): String {
    val nums = evNums(q)
    if (nums.size < 3) return "צריך שלושה מספרים ליחס. לדוגמה: 'אם 3 תפוחים עולים 12 שקל, כמה יעלו 5'."
    val (a, b, c) = listOf(nums[0], nums[1], nums[2])
    if (a == 0.0) return "המספר הראשון לא יכול להיות אפס."
    val result = b * c / a
    return "לפי היחס ($a → $b):\n$c → ${evFmt((result * 100).roundToInt() / 100.0)}"
}

// המרת שבר לעשרוני ולאחוז (ולהיפך אם ניתן עשרוני)
fun fractionConvert(q: String): String {
    val frac = Regex("(\\d+)\\s*/\\s*(\\d+)").find(q)
    if (frac != null) {
        val num = frac.groupValues[1].toDouble()
        val den = frac.groupValues[2].toDouble()
        if (den == 0.0) return "אי אפשר לחלק באפס."
        val dec = num / den
        return "$num/${den.toInt()} = ${evFmt((dec * 10000).roundToInt() / 10000.0)} = ${evFmt((dec * 10000).roundToInt() / 100.0)}%"
    }
    // עשרוני -> שבר מקורב
    val dec = evNums(q).firstOrNull() ?: return "תן לי שבר (כמו 3/4) או מספר עשרוני. לדוגמה: 'תמירי 3/8 לאחוז'."
    val pct = dec * 100
    // שבר פשוט: כפל ב-1000 וצמצם
    var den = 1000L
    var n = (dec * den).roundToInt().toLong()
    fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
    val g = gcd(abs(n), den).coerceAtLeast(1)
    n /= g; den /= g
    return "${evFmt(dec)} = $n/$den = ${evFmt((pct * 100).roundToInt() / 100.0)}%"
}

// עיצוב מספר גדול עם מפרידי אלפים ובקיצור (אלף/מיליון)
fun numberFormat(q: String): String {
    val n = evNums(q).firstOrNull() ?: return "תן לי מספר לעיצוב. לדוגמה: 'תעצבי את המספר 1234567'."
    val withCommas = String.format("%,d", n.toLong()) + (if (n != n.toLong().toDouble()) ("." + evFmt(n).substringAfter(".", "")) else "")
    val shortForm = when {
        abs(n) >= 1_000_000_000 -> evFmt((n / 1_000_000_000 * 100).roundToInt() / 100.0) + " מיליארד"
        abs(n) >= 1_000_000 -> evFmt((n / 1_000_000 * 100).roundToInt() / 100.0) + " מיליון"
        abs(n) >= 1_000 -> evFmt((n / 1_000 * 100).roundToInt() / 100.0) + " אלף"
        else -> evFmt(n)
    }
    return "המספר ${evFmt(n)}:\nעם מפרידים: $withCommas\nבקיצור: $shortForm"
}

// שתי הנחות עוקבות (למשל 20% ואז עוד 10%)
fun discountChain(q: String): String {
    val nums = evNums(q)
    if (nums.size < 2) return "צריך מחיר ושתי הנחות (או יותר). לדוגמה: 'מחיר 500, הנחה 20% ואז עוד 10%'."
    val price = nums.maxOrNull() ?: nums[0]
    val discounts = nums.filter { it != price && it in 0.1..100.0 }
    if (discounts.isEmpty()) return "לא מצאתי אחוזי הנחה."
    var current = price
    val steps = StringBuilder()
    for (d in discounts) {
        val after = current * (1 - d / 100)
        steps.append("אחרי ${evFmt(d)}%: ${evFmt((after * 100).roundToInt() / 100.0)} ₪\n")
        current = after
    }
    val totalPct = (1 - current / price) * 100
    return "מחיר התחלתי: ${evFmt(price)} ₪\n$steps" +
        "מחיר סופי: ${evFmt((current * 100).roundToInt() / 100.0)} ₪ (הנחה כוללת אפקטיבית ${evFmt((totalPct * 10).roundToInt() / 10.0)}%, לא סכום ההנחות!)"
}

// קצב ריצה/הליכה (דקות לק"מ) מזמן ומרחק
fun runningPace(q: String): String {
    val nums = evNums(q)
    val l = q.lowercase()
    if (nums.size < 2) return "צריך מרחק (ק\"מ) וזמן (דקות). לדוגמה: 'רצתי 5 ק\"מ ב-30 דקות'."
    // זמן לרוב גדול מהמרחק
    val distance = nums.firstOrNull { it in 0.1..100.0 } ?: nums[0]
    val minutes = nums.lastOrNull { it != distance } ?: nums[1]
    if (distance == 0.0) return "המרחק לא יכול להיות אפס."
    val pace = minutes / distance
    val paceMin = pace.toInt()
    val paceSec = ((pace - paceMin) * 60).roundToInt()
    val kmh = distance / (minutes / 60)
    return "קצב: $paceMin:${paceSec.toString().padStart(2, '0')} דקות לק\"מ\nמהירות ממוצעת: ${evFmt((kmh * 10).roundToInt() / 10.0)} קמ\"ש"
}
