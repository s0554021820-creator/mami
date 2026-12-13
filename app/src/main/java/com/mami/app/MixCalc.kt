package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

// באטצ' מעורב: כושר, נסיעות ומשרד

private fun mcNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun mcFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// אזורי דופק לאימון לפי גיל
fun heartRateZones(q: String): String {
    val age = mcNums(q).firstOrNull()?.toInt() ?: return "תגיד לי את הגיל. לדוגמה: 'אזורי דופק לגיל 30'."
    if (age !in 5..120) return "הגיל לא נראה תקין."
    val maxHr = 220 - age
    fun z(lo: Double, hi: Double) = "${(maxHr * lo).roundToInt()}-${(maxHr * hi).roundToInt()}"
    return "דופק מרבי משוער: $maxHr פעימות לדקה (גיל $age)\n" +
        "🔵 חימום (50-60%): ${z(0.5, 0.6)}\n" +
        "🟢 שריפת שומן (60-70%): ${z(0.6, 0.7)}\n" +
        "🟡 אירובי (70-80%): ${z(0.7, 0.8)}\n" +
        "🟠 אנאירובי (80-90%): ${z(0.8, 0.9)}\n" +
        "🔴 מקסימום (90-100%): ${z(0.9, 1.0)}\n(הערכה כללית, לא ייעוץ רפואי.)"
}

// משקל מרבי להרמה (1RM) לפי נוסחת Epley
fun oneRepMax(q: String): String {
    val nums = mcNums(q)
    if (nums.size < 2) return "תגיד לי משקל ומספר חזרות. לדוגמה: 'הרמתי 80 קילו 5 חזרות'."
    val weight = nums[0]; val reps = nums[1]
    if (reps < 1) return "מספר החזרות צריך להיות לפחות 1."
    if (reps.toInt() == 1) return "זה כבר ה-1RM שלך: ${mcFmt(weight)} ק\"ג."
    val oneRm = weight * (1 + reps / 30)
    return "המשקל המרבי המשוער (1RM): ${mcFmt(oneRm.roundToInt().toDouble())} ק\"ג\n" +
        "(מ-${mcFmt(weight)} ק\"ג ל-${mcFmt(reps)} חזרות, נוסחת Epley. הערכה - תרים בזהירות ובהשגחה.)"
}

// חלוקת מאקרו-נוטריאנטים לפי קלוריות יומיות
fun macros(q: String): String {
    val cals = mcNums(q).firstOrNull() ?: return "תגיד לי כמה קלוריות ביום. לדוגמה: 'מאקרו ל-2000 קלוריות'."
    val l = q.lowercase()
    // יחסים: ברירת מחדל מאוזן 30/40/30 (חלבון/פחמ'/שומן)
    val (pPct, cPct, fPct) = when {
        l.contains("דל פחמ") || l.contains("קטו") || l.contains("keto") -> Triple(0.30, 0.10, 0.60)
        l.contains("עתיר חלבון") || l.contains("מסה") || l.contains("שריר") -> Triple(0.40, 0.40, 0.20)
        else -> Triple(0.30, 0.40, 0.30)
    }
    val protein = cals * pPct / 4
    val carbs = cals * cPct / 4
    val fat = cals * fPct / 9
    return "חלוקת מאקרו ל-${mcFmt(cals)} קלוריות:\n" +
        "🥩 חלבון: ${protein.roundToInt()} גרם (${(pPct * 100).roundToInt()}%)\n" +
        "🍞 פחמימות: ${carbs.roundToInt()} גרם (${(cPct * 100).roundToInt()}%)\n" +
        "🥑 שומן: ${fat.roundToInt()} גרם (${(fPct * 100).roundToInt()}%)\n(הערכה כללית.)"
}

// טווח משקל בריא לפי גובה (BMI 18.5-25)
fun idealWeight(q: String): String {
    val n = mcNums(q).firstOrNull() ?: return "תגיד לי את הגובה. לדוגמה: 'משקל בריא לגובה 175'."
    val heightM = if (n > 3) n / 100 else n
    if (heightM < 1.2 || heightM > 2.5) return "הגובה לא נראה תקין."
    val low = 18.5 * heightM * heightM
    val high = 25 * heightM * heightM
    return "לגובה ${mcFmt(heightM)} מ', טווח משקל בריא (לפי BMI 18.5-25):\n${mcFmt(low.roundToInt().toDouble())}-${mcFmt(high.roundToInt().toDouble())} ק\"ג.\n(מדד כללי בלבד, לא ייעוץ רפואי.)"
}

// הפרש שעות בין שתי ערים (שעון עולמי)
fun timezoneDiff(q: String): String {
    fun zoneFor(city: String): java.time.ZoneId? {
        val c = city.lowercase()
        val id = when {
            c.contains("ישראל") || c.contains("תל אביב") || c.contains("ירושלים") -> "Asia/Jerusalem"
            c.contains("ניו יורק") || c.contains("new york") -> "America/New_York"
            c.contains("לוס אנג") || c.contains("los angeles") || c.contains("קליפורניה") -> "America/Los_Angeles"
            c.contains("לונדון") || c.contains("london") -> "Europe/London"
            c.contains("פריז") || c.contains("paris") -> "Europe/Paris"
            c.contains("ברלין") || c.contains("berlin") -> "Europe/Berlin"
            c.contains("מוסקבה") || c.contains("moscow") -> "Europe/Moscow"
            c.contains("דובאי") || c.contains("dubai") -> "Asia/Dubai"
            c.contains("הודו") || c.contains("דלהי") || c.contains("india") -> "Asia/Kolkata"
            c.contains("סין") || c.contains("בייג") || c.contains("china") -> "Asia/Shanghai"
            c.contains("יפן") || c.contains("טוקיו") || c.contains("tokyo") -> "Asia/Tokyo"
            c.contains("סידני") || c.contains("אוסטרל") || c.contains("sydney") -> "Australia/Sydney"
            c.contains("ברזיל") || c.contains("סאו פאולו") -> "America/Sao_Paulo"
            c.contains("בנגקוק") || c.contains("תאילנד") -> "Asia/Bangkok"
            else -> null
        }
        return id?.let { java.time.ZoneId.of(it) }
    }
    // מנסה לחלץ שתי ערים מהטקסט (מופרדות ב"ל" / "ו" / "-" / "לבין")
    val parts = q.split("לבין", " ל-", " ל ", " ו-", " ו ", "-", "לעומת", "מול", ",").map { it.trim() }.filter { it.isNotBlank() }
    val zones = parts.mapNotNull { p -> zoneFor(p)?.let { p to it } }
    if (zones.size < 2) return "תגיד לי שתי ערים/מדינות. לדוגמה: 'הפרש שעות בין ישראל לניו יורק'. (ערים נתמכות: ישראל, ניו יורק, לוס אנג'לס, לונדון, פריז, ברלין, מוסקבה, דובאי, הודו, סין, יפן, סידני, ברזיל, בנגקוק)"
    val now = java.time.Instant.now()
    val z1 = zones[0].second.rules.getOffset(now).totalSeconds / 3600.0
    val z2 = zones[1].second.rules.getOffset(now).totalSeconds / 3600.0
    val diff = z2 - z1
    val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    val t1 = java.time.ZonedDateTime.now(zones[0].second).format(fmt)
    val t2 = java.time.ZonedDateTime.now(zones[1].second).format(fmt)
    val diffStr = when {
        diff == 0.0 -> "אותה שעה"
        diff > 0 -> "${zones[1].first} מקדימה את ${zones[0].first} ב-${mcFmt(Math.abs(diff))} שעות"
        else -> "${zones[1].first} מאחורי ${zones[0].first} ב-${mcFmt(Math.abs(diff))} שעות"
    }
    return "🌍 ${zones[0].first}: $t1  |  ${zones[1].first}: $t2\n$diffStr."
}

// הערכת מספר עמודים ממספר מילים
fun wordToPages(q: String): String {
    val words = mcNums(q).firstOrNull()?.toInt() ?: return "תגיד לי כמה מילים. לדוגמה: 'כמה עמודים ב-3000 מילים'."
    val single = words / 500.0
    val double0 = words / 250.0
    return "ל-$words מילים (גופן 12, שוליים רגילים):\nרווח יחיד: ~${(single * 10).roundToInt() / 10.0} עמודים\nרווח כפול: ~${(double0 * 10).roundToInt() / 10.0} עמודים"
}
