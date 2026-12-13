package com.mami.app

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

// עוד כלי חישוב מיידיים (בלי רשת).

private fun mtNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun mtFx(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else String.format(Locale.US, "%.2f", d).trimEnd('0').trimEnd('.')

// מדד חום (Heat Index) - תחושת חום לפי טמפ' (°C) ולחות יחסית (%)
fun heatIndex(q: String): String {
    val n = mtNums(q)
    if (n.size < 2) return "צריך טמפרטורה ולחות באחוזים. דוגמה: \"32 מעלות לחות 70\""
    val tC = n[0]; val rh = n[1]
    if (tC < 27) return "בטמפ' ${mtFx(tC)}°C מדד החום לא משמעותי - התחושה דומה לטמפ' האמיתית."
    val tF = tC * 9 / 5 + 32
    val hiF = -42.379 + 2.04901523 * tF + 10.14333127 * rh - 0.22475541 * tF * rh -
        0.00683783 * tF * tF - 0.05481717 * rh * rh + 0.00122874 * tF * tF * rh +
        0.00085282 * tF * rh * rh - 0.00000199 * tF * tF * rh * rh
    val hiC = (hiF - 32) * 5 / 9
    return "בטמפ' ${mtFx(tC)}°C עם ${mtFx(rh)}% לחות, התחושה היא כמו ${hiC.roundToInt()}°C."
}

// נקודת טל (Dew Point) לפי טמפ' ולחות
fun dewPoint(q: String): String {
    val n = mtNums(q)
    if (n.size < 2) return "צריך טמפרטורה ולחות באחוזים. דוגמה: \"25 מעלות לחות 60\""
    val tC = n[0]; val rh = n[1]
    val a = 17.27; val b = 237.7
    val alpha = (a * tC) / (b + tC) + ln(rh / 100.0)
    val dp = (b * alpha) / (a - alpha)
    return "נקודת הטל: ${mtFx(dp)}°C (הטמפ' שבה יתחיל עיבוי/טל בלחות הזו)."
}

// זמן הורדה לפי גודל קובץ (MB/GB) ומהירות (Mbps)
fun downloadTime(q: String): String {
    val n = mtNums(q)
    if (n.size < 2) return "צריך גודל קובץ ומהירות. דוגמה: \"קובץ 700 MB במהירות 50 מגהביט\""
    val t = q.lowercase()
    val sizeMB = if ("gb" in t || "ג'יגה" in q || "גיגה" in q) n[0] * 1024 else n[0]
    val mbps = n[1]
    if (mbps <= 0) return "מהירות לא תקינה"
    val seconds = (sizeMB * 8) / mbps
    val txt = when {
        seconds < 60 -> "${mtFx(seconds)} שניות"
        seconds < 3600 -> "${mtFx(seconds / 60)} דקות"
        else -> "${mtFx(seconds / 3600)} שעות"
    }
    return "הורדת קובץ של ${mtFx(sizeMB)} MB במהירות ${mtFx(mbps)} מגהביט/שנייה תיקח בערך $txt."
}

// זמן קריאה לפי מספר מילים (ברירת מחדל 200 מילים לדקה)
fun readingTime(q: String): String {
    val n = mtNums(q)
    val words = n.firstOrNull() ?: return "צריך מספר מילים. דוגמה: \"1500 מילים\""
    val minutes = words / 200.0
    val txt = if (minutes < 1) "פחות מדקה" else "${mtFx(minutes)} דקות"
    return "קריאת $words מילים תיקח בערך $txt (בקצב קריאה ממוצע)."
}

// הטלת מטבע
fun coinFlip(): String =
    if (Math.random() < 0.5) "יצא: עץ 🪙" else "יצא: פלי 🪙"

// המרת מידת נעליים בין EU / US / UK (בקירוב, לפי אורך)
fun shoeSize(q: String): String {
    val n = mtNums(q)
    val v = n.firstOrNull() ?: return "צריך מידה ומערכת. דוגמה: \"42 EU ל-US\""
    val t = q.lowercase()
    // ממירים הכל ל-EU כבסיס
    val eu = when {
        "us" in t -> v + 33
        "uk" in t -> v + 33.5
        else -> v // EU
    }
    val us = eu - 33
    val uk = eu - 33.5
    return "מידת נעל (בקירוב):\n• EU ${mtFx(eu)}\n• US ${mtFx(us)}\n• UK ${mtFx(uk)}\n(המרה מקורבת - כדאי לבדוק מול טבלת היצרן.)"
}

// חלוקת זהב - מחלק מספר לשני חלקים ביחס הזהב (1.618)
fun goldenRatio(q: String): String {
    val v = mtNums(q).firstOrNull() ?: return "צריך מספר. דוגמה: \"100\""
    val phi = 1.6180339887
    val large = v / phi
    val small = v - large
    return "חלוקת ${mtFx(v)} ביחס הזהב (φ=1.618):\n• חלק גדול: ${mtFx(large)}\n• חלק קטן: ${mtFx(small)}\n(היחס ${mtFx(large)} / ${mtFx(small)} ≈ 1.618)"
}

// פישוט יחס a:b
fun ratioSimplify(q: String): String {
    val n = mtNums(q)
    if (n.size < 2) return "צריך שני מספרים. דוגמה: \"יחס 1920 ל-1080\""
    var a = n[0].toLong(); var b = n[1].toLong()
    if (a == 0L || b == 0L) return "ערכים לא תקינים"
    fun gcd(x: Long, y: Long): Long { var p = abs(x); var q2 = abs(y); while (q2 != 0L) { val r = p % q2; p = q2; q2 = r }; return p }
    val g = gcd(a, b)
    return "היחס ${n[0].toLong()}:${n[1].toLong()} מפושט הוא ${a / g}:${b / g}"
}

// פירוק לגורמים ראשוניים
fun primeFactors(q: String): String {
    val v = mtNums(q).firstOrNull()?.toLong() ?: return "צריך מספר שלם. דוגמה: \"360\""
    if (v < 2) return "צריך מספר שלם גדול מ-1"
    var num = v
    val factors = ArrayList<Long>()
    var d = 2L
    while (d * d <= num) {
        while (num % d == 0L) { factors.add(d); num /= d }
        d++
    }
    if (num > 1) factors.add(num)
    val grouped = factors.groupingBy { it }.eachCount()
        .entries.joinToString(" × ") { if (it.value > 1) "${it.key}^${it.value}" else "${it.key}" }
    return "פירוק $v לגורמים ראשוניים:\n$v = ${factors.joinToString(" × ")}" +
        (if (factors.size > 1) "\nבחזקות: $grouped" else " (ראשוני)")
}

// גיל בכוכבי לכת אחרים (אורך שנה שונה)
fun planetAge(q: String): String {
    val years = mtNums(q).firstOrNull() ?: return "צריך גיל בשנים. דוגמה: \"30\""
    val periods = mapOf(
        "מרקורי" to 0.2408467, "ונוס" to 0.61519726, "מאדים" to 1.8808158,
        "צדק" to 11.862615, "שבתאי" to 29.447498, "אורנוס" to 84.016846, "נפטון" to 164.79132
    )
    val sb = StringBuilder("אם אתה בן ${mtFx(years)} על כדור הארץ, הגיל שלך הוא:\n")
    for ((planet, p) in periods) {
        sb.append("• ").append(planet).append(": ").append(mtFx(years / p)).append(" שנים\n")
    }
    return sb.toString().trimEnd()
}
