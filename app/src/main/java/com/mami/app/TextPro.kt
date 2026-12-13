package com.mami.app

// כלי טקסט ופרודוקטיביות

// הסרת שורות כפולות (שומר על הסדר)
fun removeDuplicates(q: String): String {
    val lines = q.lines()
    if (lines.size < 2) {
        // אולי מילים מופרדות בפסיק
        val items = q.split(",").map { it.trim() }.filter { it.isNotBlank() }
        if (items.size < 2) return "תן לי רשימה (שורות או פריטים מופרדים בפסיק) להסרת כפילויות."
        val unique = items.distinct()
        return "ללא כפילויות (${unique.size} מתוך ${items.size}):\n" + unique.joinToString(", ")
    }
    val nonBlank = lines.filter { it.isNotBlank() }
    val unique = nonBlank.distinct()
    return "הוסרו ${nonBlank.size - unique.size} כפילויות (${unique.size} שורות נשארו):\n" + unique.joinToString("\n")
}

// מספור שורות
fun addLineNumbers(q: String): String {
    val lines = q.lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return "תן לי טקסט עם שורות למספר."
    return lines.mapIndexed { i, line -> "${i + 1}. $line" }.joinToString("\n")
}

// ניקוי טקסט - הסרת רווחים מיותרים ושורות ריקות כפולות
fun trimText(q: String): String {
    if (q.isBlank()) return "תן לי טקסט לניקוי."
    val cleaned = q.lines()
        .joinToString("\n") { it.trim().replace(Regex("[ \\t]+"), " ") }
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
    return "טקסט מנוקה:\n$cleaned"
}

// בדיקת תקינות כתובת מייל
fun emailValid(q: String): String {
    val candidate = q.trim().split(Regex("\\s+")).firstOrNull { it.contains("@") } ?: q.trim()
    val valid = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(candidate)
    return if (valid) "הכתובת \"$candidate\" תקינה ✅"
    else "הכתובת \"$candidate\" לא נראית תקינה ❌ (בדוק @ וסיומת דומיין כמו .com)."
}

// זיהוי סוג כרטיס אשראי לפי המספר
fun cardType(q: String): String {
    val digits = q.filter { it.isDigit() }
    if (digits.length < 12) return "תן לי מספר כרטיס אשראי (לפחות 12 ספרות) לזיהוי הסוג."
    val type = when {
        digits.startsWith("4") -> "Visa"
        Regex("^5[1-5]").containsMatchIn(digits) || Regex("^2[2-7]").containsMatchIn(digits) -> "Mastercard"
        Regex("^3[47]").containsMatchIn(digits) -> "American Express"
        digits.startsWith("6") -> "Discover"
        Regex("^35").containsMatchIn(digits) -> "JCB"
        Regex("^3[068]").containsMatchIn(digits) -> "Diners Club"
        else -> "לא מזוהה"
    }
    // בדיקת Luhn
    val luhnOk = run {
        var sum = 0; var alt = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (alt) { d *= 2; if (d > 9) d -= 9 }
            sum += d; alt = !alt
        }
        sum % 10 == 0
    }
    return "סוג הכרטיס: $type\nבדיקת תקינות (Luhn): ${if (luhnOk) "תקין ✅" else "לא תקין ❌"}"
}

// היפוך סדר המילים במשפט
fun reverseWords(q: String): String {
    val words = q.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.size < 2) return "תן לי משפט עם כמה מילים להיפוך הסדר."
    return words.reversed().joinToString(" ")
}
