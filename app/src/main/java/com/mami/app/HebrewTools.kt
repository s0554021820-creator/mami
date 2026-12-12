package com.mami.app

// כלים בעברית: גימטריה (אופליין) ותאריך עברי (דרך לוח השנה המובנה של אנדרואיד).

// ערכי אותיות לגימטריה (כולל אותיות סופיות = כערך הרגיל).
private val gematriaMap: Map<Char, Int> = mapOf(
    'א' to 1, 'ב' to 2, 'ג' to 3, 'ד' to 4, 'ה' to 5, 'ו' to 6, 'ז' to 7, 'ח' to 8, 'ט' to 9,
    'י' to 10, 'כ' to 20, 'ך' to 20, 'ל' to 30, 'מ' to 40, 'ם' to 40, 'נ' to 50, 'ן' to 50,
    'ס' to 60, 'ע' to 70, 'פ' to 80, 'ף' to 80, 'צ' to 90, 'ץ' to 90,
    'ק' to 100, 'ר' to 200, 'ש' to 300, 'ת' to 400
)

fun gematria(text: String): String {
    val words = text.trim().split(Regex("\\s+")).filter { w -> w.any { it in gematriaMap } }
    if (words.isEmpty()) return "לא מצאתי אותיות עבריות לחישוב גימטריה."
    val lines = ArrayList<String>()
    var grand = 0
    for (w in words) {
        val clean = w.filter { it in gematriaMap }
        if (clean.isEmpty()) continue
        val sum = clean.sumOf { gematriaMap[it] ?: 0 }
        grand += sum
        lines.add("\"" + clean + "\" = " + sum)
    }
    return if (lines.size == 1) "גימטריה: " + lines[0]
    else "גימטריה:\n" + lines.joinToString("\n") { "• " + it } + "\n\nסך הכול: " + grand
}

// המרת מספר (1-999) למספר עברי באותיות, עם גרש/גרשיים.
private fun toHebrewNumeral(nIn: Int): String {
    var n = nIn
    if (n <= 0) return n.toString()
    val sb = StringBuilder()
    val hundreds = listOf(400 to 'ת', 300 to 'ש', 200 to 'ר', 100 to 'ק')
    while (n >= 100) {
        val h = hundreds.firstOrNull { n >= it.first }
        if (h == null) break
        sb.append(h.second)
        n -= h.first
    }
    val tensMap = listOf(90 to "צ", 80 to "פ", 70 to "ע", 60 to "ס", 50 to "נ", 40 to "מ", 30 to "ל", 20 to "כ", 10 to "י")
    val onesMap = listOf(9 to "ט", 8 to "ח", 7 to "ז", 6 to "ו", 5 to "ה", 4 to "ד", 3 to "ג", 2 to "ב", 1 to "א")
    // מקרים מיוחדים 15/16
    if (n == 15) { sb.append("טו"); n = 0 }
    else if (n == 16) { sb.append("טז"); n = 0 }
    if (n >= 10) {
        val t = tensMap.firstOrNull { n >= it.first }
        if (t != null) { sb.append(t.second); n -= t.first }
    }
    if (n in 1..9) {
        val o = onesMap.firstOrNull { it.first == n }
        if (o != null) sb.append(o.second)
    }
    val s = sb.toString()
    // גרשיים לפני האות האחרונה אם יש יותר מאות אחת, אחרת גרש
    return when {
        s.length == 1 -> s + "׳"
        s.length >= 2 -> s.substring(0, s.length - 1) + "״" + s.substring(s.length - 1)
        else -> s
    }
}

private val hebMonthNames = arrayOf(
    "תשרי", "חשון", "כסלו", "טבת", "שבט", "אדר א׳", "אדר", "ניסן", "אייר", "סיון", "תמוז", "אב", "אלול"
)

fun hebrewDateToday(): String {
    return try {
        val cal = android.icu.util.HebrewCalendar()
        val day = cal.get(android.icu.util.Calendar.DATE)
        val month = cal.get(android.icu.util.Calendar.MONTH)
        val year = cal.get(android.icu.util.Calendar.YEAR)
        val monthName = hebMonthNames.getOrElse(month) { "" }
        val dayHeb = toHebrewNumeral(day)
        // שנה: 5785 => ה׳ + גימטריה של 785
        val yearRemainder = year % 1000
        val yearHeb = "ה׳" + toHebrewNumeral(yearRemainder)
        "התאריך העברי היום: " + dayHeb + " ב" + monthName + " " + yearHeb +
            " (" + day + " ב" + monthName + " " + year + ")"
    } catch (e: Exception) {
        "לא הצלחתי לחשב את התאריך העברי."
    }
}
