package com.mami.app

// עוד כלים אופליין: אימות ת"ז ישראלית, צבע אקראי, ערבוב רשימה,
// כתב "ליט", היפוך טקסט (הפוך), וחילוץ אימיילים/קישורים/טלפונים.

// אימות מספר תעודת זהות ישראלי (אלגוריתם ספרת ביקורת).
fun checkIsraeliId(query: String): String {
    val digits = query.filter { it.isDigit() }
    if (digits.isEmpty() || digits.length > 9) return "תני לי מספר תעודת זהות (עד 9 ספרות)."
    val padded = digits.padStart(9, '0')
    var sum = 0
    for (i in 0 until 9) {
        var n = (padded[i] - '0') * (if (i % 2 == 0) 1 else 2)
        if (n > 9) n -= 9
        sum += n
    }
    return if (sum % 10 == 0) "תעודת הזהות " + digits + " תקינה ✓"
    else "תעודת הזהות " + digits + " אינה תקינה ✗ (ספרת הביקורת לא מתאימה)"
}

fun randomColor(): String {
    val rnd = java.util.Random()
    val r = rnd.nextInt(256); val g = rnd.nextInt(256); val b = rnd.nextInt(256)
    return "צבע אקראי: " + String.format("#%02X%02X%02X", r, g, b) + " (rgb($r, $g, $b))"
}

fun shuffleList(text: String): String {
    val items = text.split("\n", ",", "،").map { it.trim() }.filter { it.isNotBlank() }
    if (items.size < 2) return "תני לי רשימה (מופרדת בפסיקים או בשורות) לערבוב."
    return "ערבבתי:\n" + items.shuffled().joinToString("\n")
}

private val leetMap = mapOf('a' to "4", 'e' to "3", 'i' to "1", 'o' to "0", 's' to "5", 't' to "7", 'l' to "1", 'b' to "8", 'g' to "9")
fun leetSpeak(text: String): String {
    if (text.isBlank()) return "מה להמיר?"
    return "ליט: " + text.lowercase().map { leetMap[it] ?: it.toString() }.joinToString("")
}

private val flipMap = mapOf(
    'a' to 'ɐ', 'b' to 'q', 'c' to 'ɔ', 'd' to 'p', 'e' to 'ǝ', 'f' to 'ɟ', 'g' to 'ƃ', 'h' to 'ɥ',
    'i' to 'ᴉ', 'j' to 'ɾ', 'k' to 'ʞ', 'l' to 'l', 'm' to 'ɯ', 'n' to 'u', 'o' to 'o', 'p' to 'd',
    'q' to 'b', 'r' to 'ɹ', 's' to 's', 't' to 'ʇ', 'u' to 'n', 'v' to 'ʌ', 'w' to 'ʍ', 'x' to 'x',
    'y' to 'ʎ', 'z' to 'z',
    '1' to 'Ɩ', '2' to 'ᄅ', '3' to 'Ɛ', '4' to 'ㄣ', '5' to 'ϛ', '6' to '9', '7' to 'ㄥ', '8' to '8', '9' to '6', '0' to '0',
    '.' to '˙', ',' to '\'', '?' to '¿', '!' to '¡', '(' to ')', ')' to '('
)
fun flipText(text: String): String {
    if (text.isBlank()) return "מה להפוך?"
    return "הפוך (upside down): " + text.lowercase().map { flipMap[it] ?: it }.joinToString("").reversed()
}

// חילוץ אימיילים, קישורים ומספרי טלפון מטקסט.
fun extractInfo(text: String): String {
    if (text.isBlank()) return "תני לי טקסט שממנו לחלץ."
    val emails = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.-]+").findAll(text).map { it.value }.distinct().toList()
    val urls = Regex("https?://[^\\s]+").findAll(text).map { it.value }.distinct().toList()
    val phones = Regex("0\\d{1,2}[-\\s]?\\d{7}|\\+972[-\\s]?\\d{1,2}[-\\s]?\\d{7}").findAll(text).map { it.value }.distinct().toList()
    val parts = ArrayList<String>()
    if (emails.isNotEmpty()) parts.add("אימיילים:\n" + emails.joinToString("\n") { "• " + it })
    if (urls.isNotEmpty()) parts.add("קישורים:\n" + urls.joinToString("\n") { "• " + it })
    if (phones.isNotEmpty()) parts.add("טלפונים:\n" + phones.joinToString("\n") { "• " + it })
    return if (parts.isEmpty()) "לא מצאתי אימיילים, קישורים או מספרי טלפון בטקסט."
    else parts.joinToString("\n\n")
}
