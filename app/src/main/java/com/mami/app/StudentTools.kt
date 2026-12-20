package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt
import kotlin.math.sqrt

// כלים לסטודנטים ותלמידים

private fun stNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun stFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// ממוצע ציונים משוקלל לפי נקודות זכות
fun gpaCalc(q: String): String {
    // מחפש זוגות של ציון ונ"ז. אם יש רק ציונים - ממוצע פשוט
    val nums = stNums(q)
    if (nums.isEmpty()) return "תן לי ציונים (ואם יש, נקודות זכות). לדוגמה: 'ממוצע: 90 ב-4 נקודות, 80 ב-3 נקודות'."
    val l = q.lowercase()
    if (l.contains("נקוד") || l.contains("נ\"ז") || l.contains("משוקלל")) {
        // זוגות (ציון, נקודות)
        if (nums.size >= 2 && nums.size % 2 == 0) {
            var totalPoints = 0.0; var weighted = 0.0
            var i = 0
            while (i + 1 < nums.size) {
                val grade = nums[i]; val credits = nums[i + 1]
                weighted += grade * credits; totalPoints += credits
                i += 2
            }
            if (totalPoints > 0) {
                return "ממוצע משוקלל: ${stFmt((weighted / totalPoints * 100).roundToInt() / 100.0)} (סה\"כ ${stFmt(totalPoints)} נקודות זכות)."
            }
        }
    }
    // ממוצע פשוט
    val avg = nums.average()
    return "ממוצע הציונים: ${stFmt((avg * 100).roundToInt() / 100.0)} (${nums.size} ציונים)."
}

// איזה ציון צריך במבחן האחרון כדי להגיע לממוצע יעד
fun gradeNeeded(q: String): String {
    val nums = stNums(q)
    val l = q.lowercase()
    if (nums.size < 3) return "תן לי: הממוצע הנוכחי, משקל המבחן האחרון באחוזים, והממוצע שאתה רוצה. לדוגמה: 'יש לי 75, המבחן שווה 40%, רוצה 85'."
    val current = nums[0]
    val weightPct = nums.firstOrNull { it in 1.0..100.0 && it != current } ?: nums[1]
    val target = nums.lastOrNull { it != current && it != weightPct } ?: nums[2]
    val w = weightPct / 100
    // target = current*(1-w) + needed*w
    val needed = (target - current * (1 - w)) / w
    return when {
        needed <= 0 -> "הממוצע כבר מובטח. גם ציון 0 במבחן יספיק לממוצע $target."
        needed > 100 -> "כדי להגיע ל-$target תצטרך ${stFmt((needed * 10).roundToInt() / 10.0)} במבחן — וזה מעל 100, כלומר לא אפשרי עם המשקל הזה. היעד גבוה מדי."
        else -> "כדי להגיע לממוצע $target, צריך לפחות ${stFmt((needed * 10).roundToInt() / 10.0)} במבחן האחרון (שמשקלו ${stFmt(weightPct)}%)."
    }
}

// פתרון משוואה ריבועית ax^2+bx+c=0
fun quadratic(q: String): String {
    val nums = stNums(q)
    if (nums.size < 3) return "תן לי שלושה מקדמים a, b, c. לדוגמה: 'פתרי x^2 - 5x + 6' => 1, -5, 6."
    val a = nums[0]; val b = nums[1]; val c = nums[2]
    if (a == 0.0) {
        if (b == 0.0) return "זו לא משוואה תקינה (a ו-b שניהם 0)."
        return "זו משוואה לינארית: x = ${stFmt(-c / b)}"
    }
    val disc = b * b - 4 * a * c
    return when {
        disc > 0 -> {
            val x1 = (-b + sqrt(disc)) / (2 * a)
            val x2 = (-b - sqrt(disc)) / (2 * a)
            "דיסקרימיננטה = ${stFmt(disc)} (חיובית, שני פתרונות):\nx₁ = ${stFmt((x1 * 1000).roundToInt() / 1000.0)}\nx₂ = ${stFmt((x2 * 1000).roundToInt() / 1000.0)}"
        }
        disc == 0.0 -> "דיסקרימיננטה = 0 (פתרון כפול):\nx = ${stFmt((-b / (2 * a) * 1000).roundToInt() / 1000.0)}"
        else -> "דיסקרימיננטה = ${stFmt(disc)} (שלילית) — אין פתרונות ממשיים (רק מרוכבים)."
    }
}

// המרת אחוז ציון לציון מספרי ולהיפך / ציון מתוך סך נקודות
fun scoreCalc(q: String): String {
    val nums = stNums(q)
    if (nums.size < 2) return "תן לי כמה נקודות צברת ומתוך כמה. לדוגמה: 'קיבלתי 43 מתוך 50'."
    val got = nums[0]; val total = nums.firstOrNull { it > got } ?: nums[1]
    if (total <= 0) return "סך הנקודות צריך להיות גדול מאפס."
    val pct = got / total * 100
    return "ציון: ${stFmt((pct * 100).roundToInt() / 100.0)} (${stFmt(got)} מתוך ${stFmt(total)})."
}

// זמן קריאה/למידה משוער לפי מספר מילים
fun studyTime(q: String): String {
    val words = stNums(q).firstOrNull()?.toInt() ?: return "תגיד לי כמה מילים/עמודים. לדוגמה: 'כמה זמן לקרוא 5000 מילים'."
    val l = q.lowercase()
    val totalWords = if (l.contains("עמוד")) words * 500 else words
    val readMin = totalWords / 230.0 // קצב קריאה ממוצע
    val studyMin = totalWords / 100.0 // קצב למידה מעמיקה
    return "ל-${stFmt(totalWords.toDouble())} מילים:\nקריאה רגילה: ~${readMin.roundToInt()} דקות\nלמידה מעמיקה (עם הבנה וסיכום): ~${studyMin.roundToInt()} דקות."
}
