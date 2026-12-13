package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.pow
import kotlin.math.roundToInt

// כלים למשקיעים בשוק ההון

private fun invNums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun invFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// רווח/הפסד על עסקה במניה
fun stockProfit(q: String): String {
    val nums = invNums(q)
    if (nums.size < 2) return "צריך מחיר קנייה ומחיר מכירה (וכמות אופציונלי). לדוגמה: 'קניתי ב-100 מכרתי ב-130, 50 מניות'."
    val buy = nums[0]; val sell = nums[1]
    val qty = nums.getOrNull(2) ?: 1.0
    val profit = (sell - buy) * qty
    val pct = (sell - buy) / buy * 100
    val sign = if (profit >= 0) "רווח" else "הפסד"
    return "$sign של ${invFmt(Math.abs(profit))} (על ${invFmt(qty)} מניות)\nתשואה: ${invFmt((pct * 100).roundToInt() / 100.0)}%\nשווי קנייה: ${invFmt(buy * qty)} → שווי מכירה: ${invFmt(sell * qty)}"
}

// תשואה שנתית ממוצעת (CAGR)
fun cagrCalc(q: String): String {
    val nums = invNums(q)
    if (nums.size < 3) return "צריך סכום התחלתי, סכום סופי ומספר שנים. לדוגמה: 'מ-10000 ל-18000 תוך 5 שנים'."
    val start = nums[0]; val end = nums[1]; val years = nums[2]
    if (start <= 0 || years <= 0) return "הסכום ההתחלתי ומספר השנים צריכים להיות גדולים מאפס."
    val cagr = (end / start).pow(1.0 / years) - 1
    val totalReturn = (end - start) / start * 100
    return "תשואה שנתית ממוצעת (CAGR): ${invFmt((cagr * 10000).roundToInt() / 100.0)}%\nתשואה כוללת: ${invFmt((totalReturn * 100).roundToInt() / 100.0)}% על ${invFmt(years)} שנים."
}

// גודל פוזיציה לפי ניהול סיכונים
fun riskPosition(q: String): String {
    val nums = invNums(q)
    if (nums.size < 3) return "צריך הון תיק, אחוז סיכון לעסקה ומרחק הסטופ באחוזים. לדוגמה: 'תיק 100000, סיכון 1%, סטופ 5%'."
    val capital = nums[0]
    val riskPct = nums.firstOrNull { it in 0.1..10.0 } ?: nums[1]
    val stopPct = nums.lastOrNull { it in 0.1..50.0 && it != riskPct } ?: nums[2]
    val riskAmount = capital * riskPct / 100
    val positionSize = riskAmount / (stopPct / 100)
    return "ניהול סיכונים:\nסכום מקסימלי בסיכון: ${invFmt(riskAmount)} (${invFmt(riskPct)}% מהתיק)\nגודל פוזיציה מומלץ: ${invFmt((positionSize).roundToInt().toDouble())} (עם סטופ ${invFmt(stopPct)}%).\nזו הערכה לניהול סיכונים, לא ייעוץ השקעות."
}

// תשואת דיבידנד
fun dividendYield(q: String): String {
    val nums = invNums(q)
    if (nums.size < 2) return "צריך מחיר מניה ודיבידנד שנתי. לדוגמה: 'מניה ב-200 שמחלקת 8 דיבידנד'."
    val price = nums[0]; val div = nums[1]
    val yield0 = div / price * 100
    return "תשואת דיבידנד: ${invFmt((yield0 * 100).roundToInt() / 100.0)}% (דיבידנד ${invFmt(div)} על מחיר ${invFmt(price)})."
}

// שער מניה בזמן אמת (דרך Stooq, בלי מפתח) - פעולת רשת
fun stockQuote(symbol: String): String? {
    val sym = symbol.trim().uppercase().replace(" ", "")
    if (sym.isBlank()) return "תגיד לי סימול מניה. לדוגמה: AAPL או MSFT."
    // Stooq דורש סיומת שוק; למניות אמריקאיות .US
    val candidates = if (sym.contains(".")) listOf(sym) else listOf("$sym.US", sym)
    for (s in candidates) {
        val url = "https://stooq.com/q/l/?s=" + s.lowercase() + "&f=sd2t2ohlcv&h&e=csv"
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000; conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "Mami/1.0")
            if (conn.responseCode !in 200..299) { conn.disconnect(); continue }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val lines = body.trim().lines()
            if (lines.size < 2) continue
            val cols = lines[1].split(",")
            // Symbol,Date,Time,Open,High,Low,Close,Volume
            if (cols.size < 7) continue
            val close = cols[6]
            if (close == "N/D" || close.isBlank()) continue
            val open = cols.getOrNull(3) ?: "?"
            val high = cols.getOrNull(4) ?: "?"
            val low = cols.getOrNull(5) ?: "?"
            val date = cols.getOrNull(1) ?: ""
            val changeStr = try {
                val o = open.toDouble(); val c = close.toDouble()
                val ch = (c - o) / o * 100
                " (" + (if (ch >= 0) "+" else "") + invFmt((ch * 100).roundToInt() / 100.0) + "% מהפתיחה)"
            } catch (e: Exception) { "" }
            return "📈 $sym: $close$changeStr\nפתיחה: $open | גבוה: $high | נמוך: $low\nנכון ל-$date (מקור: Stooq). לא ייעוץ השקעות."
        } catch (e: Exception) {
            // ננסה את המועמד הבא
        }
    }
    return "לא הצלחתי למצוא שער עדכני לסימול \"$sym\". בדוק שהסימול נכון (למשל AAPL, MSFT, TSLA)."
}
