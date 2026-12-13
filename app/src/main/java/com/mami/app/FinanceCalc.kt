package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow
import kotlin.math.roundToInt

// מחשבונים פיננסיים נוספים למשקיעים (מיידיים, בלי רשת)

private fun fcNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun fcFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// תשואה על השקעה (ROI)
fun roiCalc(q: String): String {
    val nums = fcNums(q)
    if (nums.size < 2) return "צריך סכום השקעה וסכום שהתקבל (או רווח). לדוגמה: 'השקעתי 5000 וקיבלתי 6500'."
    val cost = nums[0]; val ret = nums[1]
    if (cost == 0.0) return "סכום ההשקעה לא יכול להיות אפס."
    val gain = ret - cost
    val roi = gain / cost * 100
    return "ROI: ${fcFmt((roi * 100).roundToInt() / 100.0)}%\nרווח נטו: ${fcFmt(gain)} (על השקעה של ${fcFmt(cost)})."
}

// כלל 72 - תוך כמה שנים ההשקעה מכפילה את עצמה
fun ruleOf72(q: String): String {
    val rate = fcNums(q).firstOrNull() ?: return "תגיד לי אחוז תשואה שנתי. לדוגמה: 'תוך כמה זמן יוכפל הכסף בריבית 8%'."
    if (rate <= 0) return "אחוז התשואה צריך להיות גדול מאפס."
    val years = 72 / rate
    return "לפי כלל 72, בתשואה שנתית של ${fcFmt(rate)}% הכסף יוכפל תוך כ-${fcFmt((years * 10).roundToInt() / 10.0)} שנים (הערכה)."
}

// התאמת ערך לאינפלציה - כמה יהיה שווה סכום בעוד שנים
fun inflationAdjust(q: String): String {
    val nums = fcNums(q)
    if (nums.size < 2) return "צריך סכום ומספר שנים (ואחוז אינפלציה, ברירת מחדל 3%). לדוגמה: 'כמה יהיו שווים 100000 בעוד 10 שנים באינפלציה 3%'."
    val amount = nums[0]
    val years = nums.firstOrNull { it in 1.0..100.0 && it != amount } ?: nums[1]
    val rate = (nums.firstOrNull { it in 0.1..30.0 && it != amount && it != years } ?: 3.0) / 100
    val realValue = amount / (1 + rate).pow(years)
    return "סכום של ${fcFmt(amount)} ₪ בעוד ${fcFmt(years)} שנים, באינפלציה ${fcFmt(rate * 100)}% בשנה:\nכוח הקנייה האמיתי שלו יהיה כ-${fcFmt(realValue.roundToInt().toDouble())} ₪ של היום."
}

// מכפיל רווח (P/E)
fun peRatio(q: String): String {
    val nums = fcNums(q)
    if (nums.size < 2) return "צריך מחיר מניה ורווח למניה (EPS). לדוגמה: 'מחיר 150 רווח למניה 7.5'."
    val price = nums[0]; val eps = nums[1]
    if (eps == 0.0) return "הרווח למניה לא יכול להיות אפס."
    val pe = price / eps
    val note = when {
        pe < 0 -> "(שלילי - החברה בהפסד)"
        pe < 15 -> "(נמוך יחסית - לעיתים מניית ערך)"
        pe < 25 -> "(טווח בינוני)"
        else -> "(גבוה - לעיתים ציפיות צמיחה גבוהות)"
    }
    return "מכפיל רווח P/E: ${fcFmt((pe * 100).roundToInt() / 100.0)} $note\n(מדד השוואתי בלבד, לא ייעוץ.)"
}

// מחיר ממוצע / נקודת איזון אחרי מיצוע (הוספת קנייה)
fun breakEvenAvg(q: String): String {
    val nums = fcNums(q)
    if (nums.size < 4) return "צריך: מחיר קנייה 1 וכמות 1, מחיר קנייה 2 וכמות 2. לדוגמה: 'קניתי 100 מניות ב-50, ועוד 50 מניות ב-40'."
    val (p1, q1, p2, q2) = listOf(nums[0], nums[1], nums[2], nums[3])
    val totalCost = p1 * q1 + p2 * q2
    val totalQty = q1 + q2
    if (totalQty == 0.0) return "סך הכמות לא יכול להיות אפס."
    val avg = totalCost / totalQty
    return "מחיר ממוצע למניה: ${fcFmt((avg * 100).roundToInt() / 100.0)}\nסה\"כ ${fcFmt(totalQty)} מניות בעלות כוללת ${fcFmt(totalCost)}.\nזו גם נקודת האיזון - מעליה אתה ברווח."
}

// חלוקת תיק - אחוז כל אחזקה
fun portfolioAlloc(q: String): String {
    val nums = fcNums(q)
    if (nums.size < 2) return "תן לי את הסכומים של האחזקות. לדוגמה: '40000 במניות, 30000 באג\"ח, 10000 במזומן'."
    val total = nums.sum()
    if (total == 0.0) return "הסכום הכולל אפס."
    val sb = StringBuilder("חלוקת התיק (סה\"כ ${fcFmt(total)}):\n")
    nums.forEachIndexed { i, v ->
        sb.append("אחזקה ${i + 1}: ${fcFmt(v)} = ${fcFmt((v / total * 1000).roundToInt() / 10.0)}%\n")
    }
    return sb.toString().trim()
}
