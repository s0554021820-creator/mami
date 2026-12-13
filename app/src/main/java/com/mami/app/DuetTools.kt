package com.mami.app

// כלי פרודוקטיביות בהשראת עוזרי Workspace (Duet/Gemini):
// חילוץ מידע מובנה מטקסט חופשי - משימות, תאריכים, מספרים, טבלאות.

// חילוץ משימות / פריטי פעולה מטקסט (סיכום פגישה, מייל, הערות)
fun actionItems(q: String): String {
    if (q.isBlank()) return "תן לי טקסט (סיכום פגישה, מייל, הערות) ואחלץ ממנו משימות."
    val cues = listOf(
        "צריך", "יש ל", "לעשות", "חובה", "לבדוק", "לשלוח", "להתקשר", "לתאם", "לקבוע",
        "להכין", "לסיים", "לעדכן", "לברר", "לוודא", "לזכור", "מטלה", "משימה", "דדליין",
        "עד ", "follow up", "todo", "to do", "action", "need to", "must", "should"
    )
    val lines = q.split(Regex("[\\n•\\-–*]|(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 3 }
    val tasks = ArrayList<String>()
    for (line in lines) {
        val low = line.lowercase()
        if (cues.any { low.contains(it) }) {
            val clean = line.removePrefix("•").removePrefix("-").trim()
            if (clean.isNotBlank() && clean !in tasks) tasks.add(clean)
        }
    }
    if (tasks.isEmpty()) return "לא זיהיתי משימות ברורות בטקסט. אפשר שאנסח אותן בעצמי אם תבקש — תגיד לי מה המטרה."
    return "📋 משימות שזיהיתי (${tasks.size}):\n" + tasks.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
}

// חילוץ תאריכים ושעות שמוזכרים בטקסט (לתיאום פגישות/אירועים)
fun extractDates(q: String): String {
    if (q.isBlank()) return "תן לי טקסט ואחלץ ממנו תאריכים ושעות."
    val found = LinkedHashSet<String>()
    // תאריכים מספריים
    Regex("\\d{1,2}[./]\\d{1,2}(?:[./]\\d{2,4})?").findAll(q).forEach { found.add(it.value) }
    Regex("\\d{4}-\\d{1,2}-\\d{1,2}").findAll(q).forEach { found.add(it.value) }
    // שעות
    Regex("\\d{1,2}:\\d{2}").findAll(q).forEach { found.add(it.value) }
    // ימים ומילות זמן בעברית
    val dayWords = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת",
        "היום", "מחר", "מחרתיים", "אתמול", "בשבוע הבא", "בחודש הבא", "סוף השבוע")
    for (d in dayWords) if (q.contains(d)) found.add(d)
    // חודשים
    val months = listOf("ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני", "יולי", "אוגוסט",
        "ספטמבר", "אוקטובר", "נובמבר", "דצמבר")
    for (m in months) Regex("\\d{1,2}\\s+ב?$m").findAll(q).forEach { found.add(it.value.trim()) }
    if (found.isEmpty()) return "לא מצאתי תאריכים או שעות בטקסט."
    return "📅 תאריכים/שעות שנמצאו:\n" + found.joinToString("\n") { "• $it" } +
        "\n(רוצה שאקבע אחד מהם ביומן או כתזכורת? תגיד לי.)"
}

// חילוץ כל המספרים/הסכומים מטקסט (למשל מחשבונית או הודעה)
fun extractNumbers(q: String): String {
    if (q.isBlank()) return "תן לי טקסט ואחלץ ממנו את כל המספרים."
    val nums = Regex("-?\\d[\\d,]*(?:\\.\\d+)?").findAll(q).map { it.value }.toList()
    if (nums.isEmpty()) return "לא מצאתי מספרים בטקסט."
    val clean = nums.map { it.replace(",", "").toDoubleOrNull() ?: 0.0 }
    val sum = clean.sum()
    return "🔢 נמצאו ${nums.size} מספרים:\n" + nums.joinToString(", ") +
        "\nסכום כולל: ${if (sum == sum.toLong().toDouble()) sum.toLong().toString() else String.format("%.2f", sum)}"
}

// הפיכת רשימה לרשימת משימות עם תיבות סימון
fun checklist(q: String): String {
    val items = q.split(Regex("[\\n,]|(?<=[.!?])\\s+")).map {
        it.trim().removePrefix("•").removePrefix("-").trim()
    }.filter { it.length > 1 }
    if (items.isEmpty()) return "תן לי רשימת פריטים ואהפוך אותם לצ'קליסט."
    return "✅ צ'קליסט:\n" + items.joinToString("\n") { "☐ $it" }
}

// הפיכת טקסט מרובה-שורות לטבלת CSV (כל שורה -> שורה, רווחים/טאבים -> עמודות)
fun csvTable(q: String): String {
    val lines = q.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.size < 2) return "תן לי כמה שורות של נתונים (כל שורה = רשומה) ואהפוך ל-CSV."
    val rows = lines.map { line ->
        // מפצל לפי טאב, או 2+ רווחים, או פסיק
        line.split(Regex("\\t|\\s{2,}|,")).map { it.trim() }.filter { it.isNotBlank() }
    }
    val csv = rows.joinToString("\n") { row -> row.joinToString(",") { cell ->
        if (cell.contains(",") || cell.contains("\"")) "\"" + cell.replace("\"", "\"\"") + "\"" else cell
    } }
    return "טבלת CSV (אפשר לפתוח באקסל/שיטס):\n$csv"
}
