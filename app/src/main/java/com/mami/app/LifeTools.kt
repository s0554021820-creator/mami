package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

// כלי חיים שימושיים - המרות, מחשבונים וכלים יומיומיים

private fun firstNumber(s: String): Double? =
    Regex("-?\\d+(?:[.,]\\d+)?").find(s)?.value?.replace(",", ".")?.toDoubleOrNull()

private fun allNumbers(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun fmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// המרת טמפרטורה - צלזיוס / פרנהייט / קלווין
fun convertTemp(q: String): String {
    val n = firstNumber(q) ?: return "לא הצלחתי למצוא מספר להמרה."
    val l = q.lowercase()
    return when {
        l.contains("פרנהייט") || l.contains("fahrenheit") || Regex("\\bf\\b").containsMatchIn(l) -> {
            val c = (n - 32) * 5 / 9
            "${fmt(n)}°F = ${fmt(c)}°C (${fmt(c + 273.15)}K)"
        }
        l.contains("קלווין") || l.contains("kelvin") || Regex("\\bk\\b").containsMatchIn(l) -> {
            val c = n - 273.15
            "${fmt(n)}K = ${fmt(c)}°C (${fmt(c * 9 / 5 + 32)}°F)"
        }
        else -> {
            val f = n * 9 / 5 + 32
            "${fmt(n)}°C = ${fmt(f)}°F (${fmt(n + 273.15)}K)"
        }
    }
}

// מחשבון BMI - מדד מסת גוף
fun calcBmi(q: String): String {
    val nums = allNumbers(q)
    if (nums.size < 2) return "צריך גובה ומשקל. לדוגמה: 'BMI גובה 1.75 משקל 70'."
    // זיהוי: הגובה הוא המספר שבין 1.2-2.5 (מטרים) או 120-250 (ס\"מ)
    var heightM = nums.firstOrNull { it in 1.2..2.5 } ?: nums.firstOrNull { it in 120.0..250.0 }?.div(100)
    var weight = nums.firstOrNull { it in 20.0..400.0 && it != heightM?.times(100) }
    if (heightM == null || weight == null) { heightM = nums[0]; weight = nums[1]; if (heightM!! > 3) heightM = heightM!! / 100 }
    val bmi = weight!! / (heightM!! * heightM!!)
    val cat = when {
        bmi < 18.5 -> "תת-משקל"
        bmi < 25 -> "משקל תקין"
        bmi < 30 -> "עודף משקל"
        else -> "השמנה"
    }
    return "ה-BMI שלך: ${fmt((bmi * 10).roundToInt() / 10.0)} ($cat). זכור שזה מדד כללי בלבד ולא ייעוץ רפואי."
}

// מחשבון מע"מ (ישראל - ברירת מחדל 18%)
fun calcVat(q: String): String {
    val n = firstNumber(q) ?: return "צריך סכום. לדוגמה: 'מע\"מ על 100 שקל'."
    val rate = allNumbers(q).firstOrNull { it in 1.0..30.0 && it != n }?.div(100) ?: 0.18
    val pct = (rate * 100).roundToInt()
    val l = q.lowercase()
    return if (l.contains("כולל") || l.contains("לפני")) {
        // המחיר כולל מע"מ - נפרק אותו
        val before = n / (1 + rate)
        "מחיר ${fmt(n)} ₪ כולל מע\"מ $pct%:\nלפני מע\"מ: ${fmt(before)} ₪\nמע\"מ: ${fmt(n - before)} ₪"
    } else {
        val vat = n * rate
        "מחיר ${fmt(n)} ₪ + מע\"מ $pct%:\nמע\"מ: ${fmt(vat)} ₪\nסה\"כ לתשלום: ${fmt(n + vat)} ₪"
    }
}

// מחשבון הנחה
fun calcDiscount(q: String): String {
    val nums = allNumbers(q)
    if (nums.size < 2) return "צריך מחיר ואחוז הנחה. לדוגמה: 'הנחה 20% על 150 שקל'."
    val pct = nums.firstOrNull { it in 1.0..100.0 } ?: return "לא מצאתי אחוז הנחה."
    val price = nums.firstOrNull { it != pct } ?: nums[0]
    val saved = price * pct / 100
    return "מחיר ${fmt(price)} ₪ עם ${fmt(pct)}% הנחה:\nחיסכון: ${fmt(saved)} ₪\nמחיר סופי: ${fmt(price - saved)} ₪"
}

// ריבית דריבית
fun compoundInterest(q: String): String {
    val nums = allNumbers(q)
    if (nums.size < 3) return "צריך סכום, אחוז ריבית שנתי ומספר שנים. לדוגמה: '10000 בריבית 5% ל-3 שנים'."
    val principal = nums[0]
    val rate = nums[1] / 100
    val years = nums[2]
    val result = principal * (1 + rate).pow(years)
    return "השקעה של ${fmt(principal)} ₪ בריבית ${fmt(nums[1])}% שנתית למשך ${fmt(years)} שנים:\nסכום סופי: ${fmt(result)} ₪\nרווח: ${fmt(result - principal)} ₪"
}

// זריקת קוביה / הטלת מטבע / מספר אקראי
fun rollDice(q: String): String {
    val l = q.lowercase()
    if (l.contains("מטבע") || l.contains("coin") || l.contains("עץ") || l.contains("פלי")) {
        return if (Random.nextBoolean()) "🪙 עץ" else "🪙 פלי"
    }
    val count = Regex("(\\d+)\\s*קובי").find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 1
    val rolls = (1..count.coerceIn(1, 20)).map { Random.nextInt(1, 7) }
    return if (rolls.size == 1) "🎲 יצא ${rolls[0]}"
    else "🎲 יצאו: ${rolls.joinToString(", ")} (סה\"כ ${rolls.sum()})"
}

// מספר אקראי בטווח
fun randomNumber(q: String): String {
    val nums = allNumbers(q).map { it.toInt() }
    val (min, max) = when {
        nums.size >= 2 -> nums[0].coerceAtMost(nums[1]) to nums[0].coerceAtLeast(nums[1])
        nums.size == 1 -> 1 to nums[0]
        else -> 1 to 100
    }
    if (min == max) return "המספר הוא $min"
    return "🔢 מספר אקראי בין $min ל-$max: ${Random.nextInt(min, max + 1)}"
}

// בחירה אקראית מרשימה
fun pickRandom(q: String): String {
    val items = q.split(",", " או ", "\n", "/").map { it.trim() }
        .filter { it.isNotBlank() && !it.lowercase().contains("בחר") && !it.lowercase().contains("תבחר") }
    if (items.size < 2) return "תן לי כמה אפשרויות מופרדות בפסיק ואבחר אחת."
    return "✨ בחרתי: ${items.random()}"
}

// מהירות / מרחק / זמן
fun speedCalc(q: String): String {
    val nums = allNumbers(q)
    val l = q.lowercase()
    if (nums.size < 2) return "צריך שני ערכים. לדוגמה: 'מרחק 120 קמ ב-2 שעות'."
    return when {
        l.contains("מהירות") && !l.contains("כמה זמן") -> {
            val speed = nums[0] / nums[1]
            "מהירות ממוצעת: ${fmt(speed)} קמ\"ש"
        }
        l.contains("זמן") -> {
            val time = nums[0] / nums[1]
            "זמן נסיעה: ${fmt(time)} שעות (${fmt(time * 60)} דקות)"
        }
        else -> {
            val speed = nums[0] / nums[1]
            "מהירות ממוצעת: ${fmt(speed)} קמ\"ש"
        }
    }
}

// מזל (אסטרולוגיה) לפי תאריך לידה
fun zodiacSign(q: String): String {
    val nums = allNumbers(q).map { it.toInt() }
    if (nums.size < 2) return "תן לי יום וחודש לידה. לדוגמה: '15 ביולי' או '15/7'."
    // מנסה לזהות יום וחודש
    val day = nums.firstOrNull { it in 1..31 } ?: return "לא זיהיתי יום."
    val month = nums.firstOrNull { it in 1..12 && it != day } ?: nums.getOrNull(1) ?: return "לא זיהיתי חודש."
    val sign = when {
        (month == 3 && day >= 21) || (month == 4 && day <= 19) -> "טלה ♈"
        (month == 4 && day >= 20) || (month == 5 && day <= 20) -> "שור ♉"
        (month == 5 && day >= 21) || (month == 6 && day <= 20) -> "תאומים ♊"
        (month == 6 && day >= 21) || (month == 7 && day <= 22) -> "סרטן ♋"
        (month == 7 && day >= 23) || (month == 8 && day <= 22) -> "אריה ♌"
        (month == 8 && day >= 23) || (month == 9 && day <= 22) -> "בתולה ♍"
        (month == 9 && day >= 23) || (month == 10 && day <= 22) -> "מאזניים ♎"
        (month == 10 && day >= 23) || (month == 11 && day <= 21) -> "עקרב ♏"
        (month == 11 && day >= 22) || (month == 12 && day <= 21) -> "קשת ♐"
        (month == 12 && day >= 22) || (month == 1 && day <= 19) -> "גדי ♑"
        (month == 1 && day >= 20) || (month == 2 && day <= 18) -> "דלי ♒"
        else -> "דגים ♓"
    }
    return "מזל: $sign"
}
