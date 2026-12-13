package com.mami.app

import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

// עוד כלי חישוב והמרה מיידיים (בלי רשת, בלי תופעות לוואי).

private fun ctNum(s: String): Double? =
    Regex("-?\\d+(?:[.,]\\d+)?").find(s)?.value?.replace(",", ".")?.toDoubleOrNull()

private fun ctFx(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else String.format(Locale.US, "%.3f", d).trimEnd('0').trimEnd('.')

// המרת לחץ: bar / psi / kPa / atm / mmHg
fun pressureConvert(q: String): String {
    val v = ctNum(q) ?: return "לא הבנתי. דוגמה: \"2.2 bar ל-psi\""
    val t = q.lowercase()
    val toPa: Double = when {
        "psi" in t -> 6894.757
        "kpa" in t -> 1000.0
        "mpa" in t -> 1_000_000.0
        "atm" in t -> 101325.0
        "mmhg" in t || "torr" in t -> 133.322
        "bar" in t -> 100000.0
        else -> 100000.0
    }
    val pa = v * toPa
    return "לחץ של ${ctFx(v)}:\n" +
        "• ${ctFx(pa / 100000.0)} bar\n" +
        "• ${ctFx(pa / 6894.757)} psi\n" +
        "• ${ctFx(pa / 1000.0)} kPa\n" +
        "• ${ctFx(pa / 101325.0)} atm\n" +
        "• ${ctFx(pa / 133.322)} mmHg"
}

// המרת הספק: W / kW / hp (כוח סוס מטרי) / PS
fun powerConvert(q: String): String {
    val v = ctNum(q) ?: return "לא הבנתי. דוגמה: \"150 hp ל-kW\""
    val t = q.lowercase()
    val toW: Double = when {
        "kw" in t -> 1000.0
        "mw" in t -> 1_000_000.0
        "hp" in t || "כ\"ס" in q || "כוח סוס" in q || "ps" in t -> 735.49875
        else -> 1.0
    }
    val w = v * toW
    return "הספק של ${ctFx(v)}:\n" +
        "• ${ctFx(w)} W\n" +
        "• ${ctFx(w / 1000.0)} kW\n" +
        "• ${ctFx(w / 735.49875)} כוח סוס (hp/PS)"
}

// המרת אנרגיה: J / kJ / cal / kcal / Wh / kWh
fun energyConvert(q: String): String {
    val v = ctNum(q) ?: return "לא הבנתי. דוגמה: \"500 kcal ל-kJ\""
    val t = q.lowercase()
    val toJ: Double = when {
        "kwh" in t -> 3_600_000.0
        "wh" in t -> 3600.0
        "kcal" in t || "קלוריות" in q -> 4184.0
        "cal" in t -> 4.184
        "kj" in t -> 1000.0
        else -> 1.0
    }
    val j = v * toJ
    return "אנרגיה של ${ctFx(v)}:\n" +
        "• ${ctFx(j)} J\n" +
        "• ${ctFx(j / 1000.0)} kJ\n" +
        "• ${ctFx(j / 4184.0)} kcal\n" +
        "• ${ctFx(j / 3_600_000.0)} kWh"
}

// צריכת דלק: km/l <-> L/100km <-> mpg (US)
fun fuelEfficiency(q: String): String {
    val v = ctNum(q) ?: return "לא הבנתי. דוגמה: \"15 קמל\" או \"7 ל/100\""
    val t = q.lowercase()
    val kmpl: Double = when {
        "100" in t || "ל/100" in q || "l/100" in t -> if (v == 0.0) return "ערך לא תקין" else 100.0 / v
        "mpg" in t -> v * 0.425144
        else -> v
    }
    if (kmpl <= 0) return "ערך לא תקין"
    return "צריכת דלק:\n" +
        "• ${ctFx(kmpl)} קמ\"ל (km/l)\n" +
        "• ${ctFx(100.0 / kmpl)} ליטר ל-100 ק\"מ\n" +
        "• ${ctFx(kmpl / 0.425144)} MPG (ארה\"ב)"
}

// פענוח התנגדות נגד לפי טבעות צבע
private val CT_RES_COLORS = mapOf(
    "black" to 0, "שחור" to 0, "brown" to 1, "חום" to 1, "red" to 2, "אדום" to 2,
    "orange" to 3, "כתום" to 3, "yellow" to 4, "צהוב" to 4, "green" to 5, "ירוק" to 5,
    "blue" to 6, "כחול" to 6, "violet" to 7, "purple" to 7, "סגול" to 7,
    "gray" to 8, "grey" to 8, "אפור" to 8, "white" to 9, "לבן" to 9
)

fun resistorColor(q: String): String {
    val words = q.lowercase().split(Regex("[ ,،/]+")).filter { it.isNotBlank() }
    val bands = words.mapNotNull { CT_RES_COLORS[it] }
    if (bands.size < 3) return "צריך לפחות 3 צבעי טבעות. דוגמה: \"חום שחור אדום\" = 1kΩ"
    val digits = bands[0] * 10 + bands[1]
    val mult = 10.0.pow(bands[2])
    val ohms = digits * mult
    val pretty = when {
        ohms >= 1_000_000 -> ctFx(ohms / 1_000_000) + " MΩ"
        ohms >= 1000 -> ctFx(ohms / 1000) + " kΩ"
        else -> ctFx(ohms) + " Ω"
    }
    return "ערך הנגד: $pretty (${ctFx(ohms)} אוהם)"
}

// תחושת קור (Wind Chill) לפי טמפ' (°C) ומהירות רוח (קמ\"ש)
fun windChill(q: String): String {
    val nums = Regex("-?\\d+(?:[.,]\\d+)?").findAll(q).map { it.value.replace(",", ".").toDouble() }.toList()
    if (nums.size < 2) return "צריך טמפרטורה ומהירות רוח. דוגמה: \"5 מעלות רוח 20 קמש\""
    val tC = nums[0]
    val vKmh = nums[1]
    if (vKmh < 4.8) return "ברוח חלשה מ-5 קמ\"ש תחושת הקור כמעט שווה לטמפ' האמיתית (${ctFx(tC)}°C)."
    val wc = 13.12 + 0.6215 * tC - 11.37 * vKmh.pow(0.16) + 0.3965 * tC * vKmh.pow(0.16)
    return "בטמפ' ${ctFx(tC)}°C עם רוח ${ctFx(vKmh)} קמ\"ש, התחושה היא כמו ${wc.roundToInt()}°C."
}

// השוואת מחיר ליחידה: איזה מוצר משתלם יותר. מצפה לשני "מחיר/כמות".
fun unitPrice(q: String): String {
    val pairs = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:ש\"?ח|שקל|₪|\\$)?\\s*(?:ל|/|עבור|ב-?)?\\s*(\\d+(?:[.,]\\d+)?)")
        .findAll(q).map {
            val price = it.groupValues[1].replace(",", ".").toDouble()
            val qty = it.groupValues[2].replace(",", ".").toDouble()
            Pair(price, qty)
        }.filter { it.second > 0 }.toList()
    if (pairs.size < 2) return "צריך שני מוצרים: \"מחיר לכמות\". דוגמה: \"12 שקל ל-500 גרם מול 20 שקל ל-900 גרם\""
    val unit = pairs.mapIndexed { i, p -> Triple(i + 1, p.first / p.second, p) }
    val best = unit.minByOrNull { it.second }!!
    val lines = unit.joinToString("\n") {
        "• מוצר ${it.first}: ${ctFx(it.third.first)} ל-${ctFx(it.third.second)} = ${ctFx(it.second)} ליחידה" +
            (if (it.first == best.first) "  ✅ הכי משתלם" else "")
    }
    return "השוואת מחיר ליחידה:\n$lines"
}

// ציון באותיות לפי אחוז
fun gradeLetter(q: String): String {
    val v = ctNum(q) ?: return "צריך ציון באחוזים. דוגמה: \"87\""
    val letter = when {
        v >= 95 -> "A+ (מצוין מאוד)"
        v >= 90 -> "A (מצוין)"
        v >= 85 -> "B+ (טוב מאוד)"
        v >= 80 -> "B (טוב)"
        v >= 70 -> "C (ממוצע)"
        v >= 60 -> "D (עובר)"
        else -> "F (נכשל)"
    }
    return "ציון ${ctFx(v)} = $letter"
}

// כיוון רוח/מצפן לפי מעלות
fun windDirection(q: String): String {
    val v = ctNum(q) ?: return "צריך מעלות (0-360). דוגמה: \"225 מעלות\""
    val deg = ((v % 360) + 360) % 360
    val dirs = listOf("צפון", "צפון-מזרח", "מזרח", "דרום-מזרח", "דרום", "דרום-מערב", "מערב", "צפון-מערב")
    val idx = ((deg + 22.5) / 45).toInt() % 8
    return "${ctFx(deg)}° = כיוון ${dirs[idx]}"
}

// מהירות הקלדה (WPM) לפי מספר מילים וזמן בשניות
fun typingSpeed(q: String): String {
    val nums = Regex("\\d+(?:[.,]\\d+)?").findAll(q).map { it.value.replace(",", ".").toDouble() }.toList()
    if (nums.size < 2) return "צריך מספר מילים וזמן בשניות. דוגמה: \"80 מילים ב-60 שניות\""
    val words = nums[0]
    val secs = nums[1]
    if (secs <= 0) return "זמן לא תקין"
    val wpm = words / (secs / 60.0)
    val level = when {
        wpm >= 70 -> "מהיר מאוד (מקצועי)"
        wpm >= 50 -> "מהיר (מעל הממוצע)"
        wpm >= 35 -> "ממוצע"
        else -> "איטי - שווה להתאמן"
    }
    return "מהירות הקלדה: ${ctFx(wpm)} מילים לדקה (WPM) - $level"
}
