package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import kotlin.math.roundToInt

// כלי זמן ויחידות נוספים

private fun tuNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun tuFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// משך הזמן בין שתי שעות (HH:mm)
fun timeBetween(q: String): String {
    val times = Regex("(\\d{1,2}):(\\d{2})").findAll(q).toList()
    if (times.size < 2) return "תן לי שתי שעות. לדוגמה: 'כמה זמן בין 9:15 ל-17:45'."
    val m1 = times[0].groupValues[1].toInt() * 60 + times[0].groupValues[2].toInt()
    var m2 = times[1].groupValues[1].toInt() * 60 + times[1].groupValues[2].toInt()
    if (m2 < m1) m2 += 24 * 60 // חוצה חצות
    val diff = m2 - m1
    val h = diff / 60; val m = diff % 60
    return "משך הזמן: $h שעות ו-$m דקות (סה\"כ $diff דקות)."
}

// הוספה/הפחתה של זמן משעה נתונה (או מעכשיו)
fun timeAdd(q: String): String {
    val timeMatch = Regex("(\\d{1,2}):(\\d{2})").find(q)
    val cal = Calendar.getInstance()
    if (timeMatch != null) {
        cal.set(Calendar.HOUR_OF_DAY, timeMatch.groupValues[1].toInt())
        cal.set(Calendar.MINUTE, timeMatch.groupValues[2].toInt())
        cal.set(Calendar.SECOND, 0)
    }
    val l = q.lowercase()
    val subtract = l.contains("לפני") || l.contains("פחות") || l.contains("minus")
    // חילוץ שעות ודקות מההפרש (לא השעה עצמה)
    val afterTime = if (timeMatch != null) q.replace(timeMatch.value, "") else q
    val hoursM = Regex("(\\d+)\\s*שעו").find(afterTime)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val minsM = Regex("(\\d+)\\s*דק").find(afterTime)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    var totalMin = hoursM * 60 + minsM
    if (totalMin == 0) {
        // אולי מספר בודד = שעות
        val n = tuNums(afterTime).firstOrNull()?.toInt() ?: return "תגיד לי כמה זמן להוסיף. לדוגמה: 'מה השעה בעוד 3 שעות ו-20 דקות'."
        totalMin = n * 60
    }
    if (subtract) totalMin = -totalMin
    cal.add(Calendar.MINUTE, totalMin)
    val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
    val base = if (timeMatch != null) "מהשעה ${timeMatch.value}" else "מעכשיו"
    val dir = if (subtract) "לפני" else "בעוד"
    return "$base, $dir ${if (hoursM > 0) "$hoursM שעות " else ""}${if (minsM > 0) "ו-$minsM דקות" else ""}: השעה תהיה ${fmt.format(cal.time)}."
}

// מספר השבוע בשנה ומספר היום בשנה
fun weekNumber(q: String): String {
    val iso = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(q)
    val cal = Calendar.getInstance()
    if (iso != null) {
        cal.set(iso.groupValues[1].toInt(), iso.groupValues[2].toInt() - 1, iso.groupValues[3].toInt())
    }
    val week = cal.get(Calendar.WEEK_OF_YEAR)
    val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val year = cal.get(Calendar.YEAR)
    val daysLeft = (if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 366 else 365) - dayOfYear
    val label = if (iso != null) "התאריך שנתת" else "היום"
    return "$label:\nשבוע מספר $week בשנה\nיום מספר $dayOfYear בשנה (נותרו $daysLeft ימים עד סוף השנה)."
}

// המרת יחידות שטח (מ"ר / דונם / אקר / הקטר)
fun areaUnit(q: String): String {
    val n = tuNums(q).firstOrNull() ?: return "תן לי מספר. לדוגמה: 'כמה מטר מרובע בדונם'."
    val l = q.lowercase()
    val sqm = when {
        l.contains("דונם") -> n * 1000
        l.contains("אקר") || l.contains("acre") -> n * 4046.86
        l.contains("הקטר") || l.contains("hectare") -> n * 10000
        l.contains("קמ\"ר") || l.contains("קמר") || l.contains("קילומטר מרובע") -> n * 1_000_000
        else -> n // מ"ר
    }
    return "${tuFmt(n)} ≈\n${tuFmt((sqm * 100).roundToInt() / 100.0)} מ\"ר\n${tuFmt((sqm / 1000 * 1000).roundToInt() / 1000.0)} דונם\n${tuFmt((sqm / 10000 * 1000).roundToInt() / 1000.0)} הקטר\n${tuFmt((sqm / 4046.86 * 1000).roundToInt() / 1000.0)} אקר"
}

// המרת יחידות מהירות (קמ"ש / מייל לשעה / קשר / מטר לשנייה)
fun speedUnit(q: String): String {
    val n = tuNums(q).firstOrNull() ?: return "תן לי מספר. לדוגמה: 'כמה מייל לשעה ב-100 קמש'."
    val l = q.lowercase()
    val kmh = when {
        l.contains("מייל") || l.contains("mph") -> n * 1.60934
        l.contains("קשר") || l.contains("knot") -> n * 1.852
        l.contains("מטר לשנ") || l.contains("m/s") || l.contains("מ\"ש") -> n * 3.6
        else -> n // קמ"ש
    }
    return "${tuFmt(n)} ≈\n${tuFmt((kmh * 10).roundToInt() / 10.0)} קמ\"ש\n${tuFmt((kmh / 1.60934 * 10).roundToInt() / 10.0)} מייל/שעה\n${tuFmt((kmh / 1.852 * 10).roundToInt() / 10.0)} קשר\n${tuFmt((kmh / 3.6 * 10).roundToInt() / 10.0)} מטר/שנייה"
}

// המרת יחידות נפח (ליטר / גלון / מ"ל / קוב)
fun volumeUnit(q: String): String {
    val n = tuNums(q).firstOrNull() ?: return "תן לי מספר. לדוגמה: 'כמה ליטר בגלון'."
    val l = q.lowercase()
    val liters = when {
        l.contains("גלון") || l.contains("gallon") -> n * 3.78541
        l.contains("מ\"ל") || l.contains("מיליל") || l.contains("ml") -> n / 1000
        l.contains("קוב") || l.contains("מ\"ק") || l.contains("מטר מעוקב") -> n * 1000
        l.contains("כוס") -> n * 0.24
        else -> n // ליטר
    }
    return "${tuFmt(n)} ≈\n${tuFmt((liters * 100).roundToInt() / 100.0)} ליטר\n${tuFmt((liters * 1000).roundToInt().toDouble())} מ\"ל\n${tuFmt((liters / 3.78541 * 100).roundToInt() / 100.0)} גלון\n${tuFmt((liters / 1000 * 10000).roundToInt() / 10000.0)} מ\"ק (קוב)"
}
