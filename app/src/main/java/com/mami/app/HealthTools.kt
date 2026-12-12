package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

// כלים לבריאות, זמן ויום-יום

private fun hNum(s: String): Double? =
    Regex("-?\\d+(?:[.,]\\d+)?").find(s)?.value?.replace(",", ".")?.toDoubleOrNull()

private fun hNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun hFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// כמה מים לשתות ביום לפי משקל
fun waterIntake(q: String): String {
    val weight = hNums(q).firstOrNull { it in 20.0..300.0 }
        ?: return "תגיד לי כמה אתה שוקל ואחשב כמה מים כדאי לשתות. לדוגמה: 'כמה מים לשתות אם אני 70 קילו'."
    val liters = weight * 0.033
    val cups = (liters * 1000 / 250).roundToInt()
    return "לפי משקל של ${hFmt(weight)} ק\"ג מומלץ לשתות בערך ${hFmt((liters * 10).roundToInt() / 10.0)} ליטר מים ביום (כ-$cups כוסות). זה הערכה כללית - בחום או במאמץ כדאי יותר."
}

// חישוב קלוריות בסיסי (BMR) - קצב חילוף חומרים במנוחה
fun calcBmr(q: String): String {
    val nums = hNums(q)
    if (nums.size < 3) return "צריך גיל, גובה (ס\"מ) ומשקל (ק\"ג). לדוגמה: 'BMR גיל 30 גובה 175 משקל 70'."
    val weight = nums.firstOrNull { it in 30.0..300.0 } ?: nums[2]
    val height = nums.firstOrNull { it in 100.0..250.0 } ?: nums[1]
    val age = nums.firstOrNull { it in 1.0..120.0 && it != weight && it != height } ?: nums[0]
    // נוסחת Mifflin-St Jeor (ממוצע בין גברים לנשים לניטרליות)
    val male = 10 * weight + 6.25 * height - 5 * age + 5
    val female = 10 * weight + 6.25 * height - 5 * age - 161
    val avg = ((male + female) / 2).roundToInt()
    return "קצב חילוף החומרים במנוחה (BMR) בערך: $avg קלוריות ביום. עם פעילות קלה הצורך היומי בדרך כלל גבוה ב-30%-50%. זו הערכה כללית בלבד, לא ייעוץ רפואי או תזונתי."
}

// המרת זמן - שעות/דקות/שניות
fun timeConvert(q: String): String {
    val n = hNum(q) ?: return "צריך מספר. לדוגמה: 'כמה דקות ב-2 שעות'."
    val l = q.lowercase()
    return when {
        l.contains("שני") && l.contains("דק") -> "${hFmt(n)} דקות = ${hFmt(n * 60)} שניות"
        l.contains("שעו") && (l.contains("דק") || l.contains("minute")) ->
            "${hFmt(n)} שעות = ${hFmt(n * 60)} דקות (${hFmt(n * 3600)} שניות)"
        l.contains("יום") || l.contains("ימים") ->
            "${hFmt(n)} ימים = ${hFmt(n * 24)} שעות (${hFmt(n * 1440)} דקות)"
        l.contains("שבוע") -> "${hFmt(n)} שבועות = ${hFmt(n * 7)} ימים (${hFmt(n * 168)} שעות)"
        l.contains("שני") -> {
            val h = (n / 3600).toInt(); val m = ((n % 3600) / 60).toInt(); val s = (n % 60).toInt()
            "${hFmt(n)} שניות = $h שעות, $m דקות ו-$s שניות"
        }
        else -> "${hFmt(n)} דקות = ${hFmt(n * 60)} שניות (${hFmt(n / 60)} שעות)"
    }
}

// חלוקת חשבון בין אנשים
fun splitBill(q: String): String {
    val nums = hNums(q)
    if (nums.size < 2) return "צריך סכום ומספר אנשים. לדוגמה: 'תחלקי 240 שקל בין 4 אנשים'."
    val people = nums.firstOrNull { it in 2.0..50.0 && it == it.toInt().toDouble() }?.toInt()
        ?: nums.last().toInt()
    val total = nums.firstOrNull { it != people.toDouble() } ?: nums[0]
    if (people < 1) return "מספר האנשים לא תקין."
    val each = total / people
    return "חלוקת ${hFmt(total)} ₪ בין $people אנשים:\nכל אחד משלם: ${hFmt(each)} ₪"
}

// המרת מטבע לפי שער שניתן, או הסבר
fun currencyNote(q: String): String {
    val nums = hNums(q)
    if (nums.size >= 2) {
        val amount = nums[0]
        val rate = nums[1]
        return "${hFmt(amount)} × שער ${hFmt(rate)} = ${hFmt(amount * rate)}"
    }
    return "כדי להמיר מטבע בזמן אמת אני צריכה חיבור לאינטרנט עם שער עדכני. תגיד לי את הסכום והשער ואחשב, או בקש ממני לחפש את השער הנוכחי."
}

// ספירת מילים/תווים/משפטים (מהיר)
fun quickCount(q: String): String {
    val text = q.trim()
    if (text.isBlank()) return "תן לי טקסט לספור."
    val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }.size
    val chars = text.length
    val charsNoSpace = text.replace(Regex("\\s"), "").length
    val sentences = text.split(Regex("[.!?]+")).filter { it.isNotBlank() }.size
    val lines = text.lines().size
    return "📊 ספירה:\nמילים: $words\nתווים: $chars (בלי רווחים: $charsNoSpace)\nמשפטים: $sentences\nשורות: $lines"
}

// חישוב גיל כלב/חתול בשנות אדם
fun petAge(q: String): String {
    val years = hNum(q) ?: return "תגיד לי בן כמה החיה. לדוגמה: 'בן כמה הכלב שלי בן 3 בשנות אדם'."
    val l = q.lowercase()
    val isCat = l.contains("חתול") || l.contains("cat")
    val human = if (isCat) {
        when {
            years <= 1 -> 15.0
            years <= 2 -> 24.0
            else -> 24 + (years - 2) * 4
        }
    } else {
        when {
            years <= 1 -> 15.0
            years <= 2 -> 24.0
            else -> 24 + (years - 2) * 5
        }
    }
    val animal = if (isCat) "חתול" else "כלב"
    return "$animal בן ${hFmt(years)} שנים ≈ ${hFmt(human)} בשנות אדם (הערכה כללית)."
}

// טיפ - חישוב טיפ ומחיר כולל (וריאציה עם חלוקה)
fun tipSplit(q: String): String {
    val nums = hNums(q)
    if (nums.isEmpty()) return "צריך סכום. לדוגמה: 'טיפ 15% על 200 שקל ל-4 אנשים'."
    val amount = nums[0]
    val pct = nums.firstOrNull { it in 1.0..30.0 && it != amount } ?: 12.0
    val people = nums.firstOrNull { it in 2.0..50.0 && it != amount && it != pct }?.toInt()
    val tip = amount * pct / 100
    val total = amount + tip
    var r = "חשבון ${hFmt(amount)} ₪ + טיפ ${hFmt(pct)}%:\nטיפ: ${hFmt(tip)} ₪\nסה\"כ: ${hFmt(total)} ₪"
    if (people != null && people > 1) r += "\nלכל אחד מ-$people: ${hFmt(total / people)} ₪"
    return r
}
