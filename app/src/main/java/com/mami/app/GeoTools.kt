package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// גיאומטריה, מרחקים והמרות מעשיות

private fun gNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun gNum(s: String): Double? = gNums(s).firstOrNull()

private fun gFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// שטח והיקף של צורות
fun geometry(q: String): String {
    val l = q.lowercase()
    val n = gNums(q)
    return when {
        l.contains("עיגול") || l.contains("מעגל") || l.contains("circle") -> {
            val r = n.firstOrNull() ?: return "צריך רדיוס."
            "עיגול ברדיוס ${gFmt(r)}:\nשטח: ${gFmt(PI * r * r)}\nהיקף: ${gFmt(2 * PI * r)}"
        }
        l.contains("ריבוע") || l.contains("square") -> {
            val s = n.firstOrNull() ?: return "צריך אורך צלע."
            "ריבוע בצלע ${gFmt(s)}:\nשטח: ${gFmt(s * s)}\nהיקף: ${gFmt(4 * s)}"
        }
        l.contains("מלבן") || l.contains("rectangle") -> {
            if (n.size < 2) return "צריך אורך ורוחב."
            "מלבן ${gFmt(n[0])}×${gFmt(n[1])}:\nשטח: ${gFmt(n[0] * n[1])}\nהיקף: ${gFmt(2 * (n[0] + n[1]))}"
        }
        l.contains("משולש") || l.contains("triangle") -> {
            if (n.size < 2) return "צריך בסיס וגובה (לשטח). לדוגמה: 'שטח משולש בסיס 10 גובה 6'."
            "משולש בסיס ${gFmt(n[0])} גובה ${gFmt(n[1])}:\nשטח: ${gFmt(n[0] * n[1] / 2)}"
        }
        l.contains("קוביה") || l.contains("cube") -> {
            val s = n.firstOrNull() ?: return "צריך אורך צלע."
            "קוביה בצלע ${gFmt(s)}:\nנפח: ${gFmt(s * s * s)}\nשטח פנים: ${gFmt(6 * s * s)}"
        }
        l.contains("כדור") || l.contains("sphere") -> {
            val r = n.firstOrNull() ?: return "צריך רדיוס."
            "כדור ברדיוס ${gFmt(r)}:\nנפח: ${gFmt(4.0 / 3 * PI * r * r * r)}\nשטח פנים: ${gFmt(4 * PI * r * r)}"
        }
        l.contains("גליל") || l.contains("cylinder") -> {
            if (n.size < 2) return "צריך רדיוס וגובה."
            "גליל רדיוס ${gFmt(n[0])} גובה ${gFmt(n[1])}:\nנפח: ${gFmt(PI * n[0] * n[0] * n[1])}"
        }
        else -> "איזו צורה? עיגול, ריבוע, מלבן, משולש, קוביה, כדור או גליל."
    }
}

// מרחק בין שתי נקודות ציון (קו אווירי, נוסחת Haversine)
fun coordDistance(q: String): String {
    val n = gNums(q)
    if (n.size < 4) return "צריך שתי נקודות: קו רוחב וקו אורך לכל אחת. לדוגמה: '31.77 35.21 32.08 34.78'."
    val (lat1, lon1, lat2, lon2) = listOf(n[0], n[1], n[2], n[3])
    val rEarth = 6371.0
    val dLat = (lat2 - lat1) * PI / 180
    val dLon = (lon2 - lon1) * PI / 180
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(lat1 * PI / 180) * cos(lat2 * PI / 180) * sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    val km = rEarth * c
    return "מרחק אווירי: ${gFmt((km * 10).roundToInt() / 10.0)} ק\"מ (${gFmt((km * 0.621371 * 10).roundToInt() / 10.0)} מייל)"
}

// המרות מטבח (כוסות/כפות/גרם/מ"ל) - הערכה
fun cookingConvert(q: String): String {
    val n = gNum(q) ?: return "צריך מספר. לדוגמה: 'כמה גרם ב-2 כוסות קמח'."
    val l = q.lowercase()
    // הערכות נפוצות
    return when {
        l.contains("כוס") && l.contains("קמח") -> "${gFmt(n)} כוסות קמח ≈ ${gFmt(n * 120)} גרם"
        l.contains("כוס") && l.contains("סוכר") -> "${gFmt(n)} כוסות סוכר ≈ ${gFmt(n * 200)} גרם"
        l.contains("כוס") && (l.contains("מים") || l.contains("נוזל") || l.contains("חלב")) ->
            "${gFmt(n)} כוסות נוזל ≈ ${gFmt(n * 240)} מ\"ל"
        l.contains("כוס") -> "${gFmt(n)} כוסות ≈ ${gFmt(n * 240)} מ\"ל (לנוזל) / בערך ${gFmt(n * 120)}-${gFmt(n * 200)} גרם לפי החומר"
        l.contains("כף") && !l.contains("כפית") -> "${gFmt(n)} כפות ≈ ${gFmt(n * 15)} מ\"ל (${gFmt(n * 15)} גרם לנוזל)"
        l.contains("כפית") -> "${gFmt(n)} כפיות ≈ ${gFmt(n * 5)} מ\"ל"
        else -> "ספר לי מה להמיר: כוסות/כפות/כפיות של קמח, סוכר או נוזל. ההמרות הן הערכה."
    }
}

// חוק אוהם (מתח/זרם/התנגדות)
fun ohmsLaw(q: String): String {
    val l = q.lowercase()
    val n = gNums(q)
    if (n.size < 2) return "צריך שני ערכים מתוך: מתח (V), זרם (A), התנגדות (Ω). לדוגמה: 'מתח 12 זרם 2'."
    // זיהוי לפי מילות מפתח
    val hasV = l.contains("מתח") || l.contains("וולט") || l.contains("volt")
    val hasI = l.contains("זרם") || l.contains("אמפר") || l.contains("amp")
    val hasR = l.contains("התנגדות") || l.contains("אוהם") || l.contains("ohm")
    return when {
        hasV && hasI -> { val r = n[0] / n[1]; "התנגדות: ${gFmt(r)} Ω (הספק: ${gFmt(n[0] * n[1])} W)" }
        hasV && hasR -> { val i = n[0] / n[1]; "זרם: ${gFmt(i)} A (הספק: ${gFmt(n[0] * i)} W)" }
        hasI && hasR -> { val v = n[0] * n[1]; "מתח: ${gFmt(v)} V (הספק: ${gFmt(v * n[0])} W)" }
        else -> { val r = n[0] / n[1]; "בהנחה מתח/זרם — התנגדות: ${gFmt(r)} Ω" }
    }
}

// המרת מידות אורך (מטר/קמ/מייל/רגל/אינץ')
fun lengthConvert(q: String): String {
    val n = gNum(q) ?: return "צריך מספר. לדוגמה: 'כמה אינץ' ב-30 ס\"מ'."
    val l = q.lowercase()
    // המרה ל-מטר כבסיס
    val meters = when {
        l.contains("קמ") || l.contains("קילומטר") || l.contains("km") -> n * 1000
        l.contains("מייל") || l.contains("mile") -> n * 1609.34
        l.contains("רגל") || l.contains("feet") || l.contains("foot") || l.contains("ft") -> n * 0.3048
        l.contains("אינץ") || l.contains("inch") -> n * 0.0254
        l.contains("ס\"מ") || l.contains("סמ") || l.contains("סנטימטר") || l.contains("cm") -> n * 0.01
        l.contains("מ\"מ") || l.contains("מילימטר") || l.contains("mm") -> n * 0.001
        l.contains("יארד") || l.contains("yard") -> n * 0.9144
        else -> n // מטר
    }
    return "${gFmt(n)} ≈\n${gFmt(meters)} מטר\n${gFmt(meters * 100)} ס\"מ\n${gFmt(meters / 1000)} ק\"מ\n${gFmt((meters / 0.0254 * 100).roundToInt() / 100.0)} אינץ'\n${gFmt((meters / 0.3048 * 100).roundToInt() / 100.0)} רגל\n${gFmt((meters / 1609.34 * 1000).roundToInt() / 1000.0)} מייל"
}

// המרת משקל (גרם/קג/ליברה/אונקיה)
fun weightConvert(q: String): String {
    val n = gNum(q) ?: return "צריך מספר. לדוגמה: 'כמה ליברות ב-10 קילו'."
    val l = q.lowercase()
    val grams = when {
        l.contains("קג") || l.contains("קילו") || l.contains("kg") -> n * 1000
        l.contains("ליבר") || l.contains("pound") || l.contains("lb") -> n * 453.592
        l.contains("אונקי") || l.contains("ounce") || l.contains("oz") -> n * 28.3495
        l.contains("טון") || l.contains("ton") -> n * 1_000_000
        else -> n // גרם
    }
    return "${gFmt(n)} ≈\n${gFmt(grams)} גרם\n${gFmt(grams / 1000)} ק\"ג\n${gFmt((grams / 453.592 * 100).roundToInt() / 100.0)} ליברה\n${gFmt((grams / 28.3495 * 10).roundToInt() / 10.0)} אונקיה"
}
