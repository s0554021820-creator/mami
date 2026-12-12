package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import kotlin.math.roundToInt

// כלי מידע ומחשבונים נוספים

private fun iNum(s: String): Double? =
    Regex("-?\\d+(?:[.,]\\d+)?").find(s)?.value?.replace(",", ".")?.toDoubleOrNull()

private fun iNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun iFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// בדיקת חוזק סיסמה
fun passwordStrength(pw: String): String {
    val p = pw.trim()
    if (p.isBlank()) return "תן לי סיסמה לבדיקה."
    var score = 0
    val notes = ArrayList<String>()
    if (p.length >= 8) score++ else notes.add("קצרה מ-8 תווים")
    if (p.length >= 12) score++
    if (p.any { it.isUpperCase() } && p.any { it.isLowerCase() }) score++ else notes.add("חסרות אותיות גדולות/קטנות מעורבות")
    if (p.any { it.isDigit() }) score++ else notes.add("אין ספרות")
    if (p.any { !it.isLetterOrDigit() }) score++ else notes.add("אין תווים מיוחדים (!@#...)")
    val level = when {
        score <= 1 -> "חלשה מאוד 🔴"
        score == 2 -> "חלשה 🟠"
        score == 3 -> "בינונית 🟡"
        score == 4 -> "חזקה 🟢"
        else -> "חזקה מאוד 💪🟢"
    }
    var r = "חוזק הסיסמה: $level (${score}/5)"
    if (notes.isNotEmpty()) r += "\nלשיפור: ${notes.joinToString(", ")}"
    return r
}

// המרת יחידות אחסון (KB/MB/GB/TB)
fun storageConvert(q: String): String {
    val n = iNum(q) ?: return "צריך מספר. לדוגמה: 'כמה MB ב-2 GB'."
    val l = q.lowercase()
    val from = when {
        l.contains("tb") || l.contains("טרה") -> 1024.0 * 1024 * 1024
        l.contains("gb") || l.contains("ג'יגה") || l.contains("ג׳יגה") || l.contains("גיגה") -> 1024.0 * 1024
        l.contains("kb") || l.contains("קילו") -> 1.0
        else -> 1024.0 // MB
    }
    val kb = n * from
    return "${iFmt(n)} ≈\n${iFmt(kb)} KB\n${iFmt(kb / 1024)} MB\n${iFmt(kb / 1024 / 1024)} GB\n${iFmt(kb / 1024 / 1024 / 1024)} TB"
}

// המרת זווית מעלות לרדיאנים ולהיפך
fun angleConvert(q: String): String {
    val n = iNum(q) ?: return "צריך מספר. לדוגמה: '90 מעלות לרדיאנים'."
    val l = q.lowercase()
    return if (l.contains("רדיא") || l.contains("radian")) {
        val deg = n * 180 / Math.PI
        "${iFmt(n)} רדיאנים = ${iFmt((deg * 100).roundToInt() / 100.0)} מעלות"
    } else {
        val rad = n * Math.PI / 180
        "${iFmt(n)} מעלות = ${iFmt((rad * 10000).roundToInt() / 10000.0)} רדיאנים"
    }
}

// עלות דלק לנסיעה
fun fuelCost(q: String): String {
    val nums = iNums(q)
    if (nums.size < 3) return "צריך מרחק (ק\"מ), צריכה (ק\"מ לליטר) ומחיר לליטר. לדוגמה: '300 קמ, 15 קמל, 7 שקל לליטר'."
    val distance = nums[0]
    val efficiency = nums[1]
    val price = nums[2]
    if (efficiency <= 0) return "צריכת הדלק חייבת להיות גדולה מאפס."
    val liters = distance / efficiency
    val cost = liters * price
    return "נסיעה של ${iFmt(distance)} ק\"מ:\nדלק: ${iFmt((liters * 10).roundToInt() / 10.0)} ליטר\nעלות: ${iFmt(cost)} ₪"
}

// עלות חשמל
fun electricityCost(q: String): String {
    val nums = iNums(q)
    if (nums.size < 2) return "צריך צריכה (קוט\"ש) ומחיר לקוט\"ש. לדוגמה: '150 קוטש במחיר 0.6 שקל'."
    val kwh = nums[0]
    val price = nums.firstOrNull { it != kwh && it < 10 } ?: nums[1]
    return "צריכה של ${iFmt(kwh)} קוט\"ש × ${iFmt(price)} ₪ = ${iFmt(kwh * price)} ₪"
}

// כמה ימים עד תאריך
fun daysUntil(q: String): String {
    val iso = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(q)
    val slash = Regex("(\\d{1,2})[/.](\\d{1,2})(?:[/.](\\d{2,4}))?").find(q)
    val now = Calendar.getInstance()
    val target = Calendar.getInstance()
    target.set(Calendar.HOUR_OF_DAY, 0); target.set(Calendar.MINUTE, 0); target.set(Calendar.SECOND, 0); target.set(Calendar.MILLISECOND, 0)
    when {
        iso != null -> {
            target.set(iso.groupValues[1].toInt(), iso.groupValues[2].toInt() - 1, iso.groupValues[3].toInt())
        }
        slash != null -> {
            val d = slash.groupValues[1].toInt()
            val mo = slash.groupValues[2].toInt()
            var y = slash.groupValues[3].toIntOrNull() ?: now.get(Calendar.YEAR)
            if (y < 100) y += 2000
            target.set(y, mo - 1, d)
            // אם התאריך כבר עבר השנה ולא צוינה שנה - קדם לשנה הבאה
            if (slash.groupValues[3].isBlank() && target.before(now)) target.add(Calendar.YEAR, 1)
        }
        else -> return "תן לי תאריך. לדוגמה: 'כמה ימים עד 1/1' או 'כמה ימים עד 2027-01-01'."
    }
    val today0 = Calendar.getInstance()
    today0.set(Calendar.HOUR_OF_DAY, 0); today0.set(Calendar.MINUTE, 0); today0.set(Calendar.SECOND, 0); today0.set(Calendar.MILLISECOND, 0)
    val diff = ((target.timeInMillis - today0.timeInMillis) / (1000L * 60 * 60 * 24)).toInt()
    return when {
        diff == 0 -> "זה היום! 🎉"
        diff > 0 -> "נותרו $diff ימים (כ-${iFmt((diff / 7.0 * 10).roundToInt() / 10.0)} שבועות)."
        else -> "התאריך הזה כבר עבר לפני ${-diff} ימים."
    }
}

// נומרולוגיה של שם (סכום ערכי אותיות מצטמצם לספרה)
fun numerology(q: String): String {
    val text = q.filter { it.isLetter() }
    if (text.isBlank()) return "תן לי שם או מילה."
    // גימטריה בסיסית לעברית, או a=1..z=26 לאנגלית
    val hebVal = mapOf(
        'א' to 1,'ב' to 2,'ג' to 3,'ד' to 4,'ה' to 5,'ו' to 6,'ז' to 7,'ח' to 8,'ט' to 9,
        'י' to 10,'כ' to 20,'ך' to 20,'ל' to 30,'מ' to 40,'ם' to 40,'נ' to 50,'ן' to 50,
        'ס' to 60,'ע' to 70,'פ' to 80,'ף' to 80,'צ' to 90,'ץ' to 90,'ק' to 100,'ר' to 200,'ש' to 300,'ת' to 400
    )
    var sum = 0
    for (c in text) {
        sum += hebVal[c] ?: (c.lowercaseChar() - 'a' + 1).coerceIn(0, 26)
    }
    var n = sum
    while (n > 9 && n != 11 && n != 22) {
        n = n.toString().sumOf { it - '0' }
    }
    val meaning = when (n) {
        1 -> "מנהיגות ועצמאות"
        2 -> "שיתוף פעולה ורגישות"
        3 -> "יצירתיות וביטוי"
        4 -> "יציבות וסדר"
        5 -> "חופש והרפתקה"
        6 -> "אחריות ונתינה"
        7 -> "חוכמה ורוחניות"
        8 -> "הצלחה ועוצמה"
        9 -> "אנושיות ונתינה"
        11 -> "מספר מאסטר - השראה"
        22 -> "מספר מאסטר - בנאי גדול"
        else -> "ייחודי"
    }
    return "נומרולוגיה: הסכום הוא $sum ומצטמצם ל-$n ($meaning). זה לשעשוע בלבד 😊"
}
