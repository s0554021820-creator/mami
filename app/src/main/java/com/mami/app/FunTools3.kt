package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random

// כלים מעשיים ומשעשעים נוספים

private fun f3Nums(s: String): List<Double> =
    Regex("-?\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun f3Fmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// הגרלת מספרי לוטו (6 מתוך 37 + המספר החזק 1-7)
fun lottery(q: String): String {
    val l = q.lowercase()
    if (l.contains("פיס") || l.contains("צ'אנס") || l.contains("chance")) {
        val suits = listOf("♠ עלה", "♥ לב", "♦ יהלום", "♣ תלתן")
        val cards = listOf("7", "8", "9", "10", "נסיך", "מלכה", "מלך", "אס")
        val draw = suits.map { "$it ${cards.random()}" }
        return "🎴 צ'אנס:\n" + draw.joinToString("\n")
    }
    val main = HashSet<Int>()
    while (main.size < 6) main.add(Random.nextInt(1, 38))
    val strong = Random.nextInt(1, 8)
    return "🎰 הגרלת לוטו (לבידור בלבד):\nמספרים: ${main.sorted().joinToString(", ")}\nהמספר החזק: $strong"
}

// חלוקה אקראית לקבוצות
fun teamSplit(q: String): String {
    // מספר הקבוצות = המספר הראשון אם צוין, אחרת 2
    val teamsCount = Regex("(\\d+)\\s*קבוצ").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 2
    val cleaned = q.replace(Regex("\\d+\\s*קבוצות?"), "").replace(Regex("(חלקי|תחלקי|חלק|ל-)"), "")
    val names = cleaned.split(",", "\n", " ו").map { it.trim() }
        .filter { it.isNotBlank() && it.length > 1 }
    if (names.size < 2) return "תן לי שמות מופרדים בפסיק ואחלק לקבוצות. לדוגמה: 'תחלקי ל-2 קבוצות: דני, יוסי, רינה, משה'."
    val shuffled = names.shuffled()
    val teams = Array(teamsCount.coerceIn(2, 10)) { ArrayList<String>() }
    shuffled.forEachIndexed { i, name -> teams[i % teams.size].add(name) }
    val sb = StringBuilder("🎽 חלוקה לקבוצות:\n")
    teams.forEachIndexed { i, t -> sb.append("קבוצה ${i + 1}: ${t.joinToString(", ")}\n") }
    return sb.toString().trim()
}

// כמה לחסוך בחודש כדי להגיע ליעד
fun savingsGoal(q: String): String {
    val nums = f3Nums(q)
    if (nums.size < 2) return "צריך סכום יעד ומספר חודשים. לדוגמה: 'לחסוך 12000 תוך 10 חודשים'."
    val goal = nums[0]
    val months = nums.firstOrNull { it != goal && it in 1.0..600.0 } ?: nums[1]
    if (months <= 0) return "מספר החודשים צריך להיות גדול מאפס."
    val perMonth = goal / months
    return "כדי לחסוך ${f3Fmt(goal)} ₪ תוך ${f3Fmt(months)} חודשים:\nצריך להפריש ${f3Fmt(perMonth)} ₪ בחודש (${f3Fmt(perMonth / 4.33)} ₪ בשבוע)."
}

// מחשבון שינה - מתי ללכת לישון או מתי להתעורר (מחזורי שינה של 90 דקות)
fun sleepCalc(q: String): String {
    val timeMatch = Regex("(\\d{1,2}):(\\d{2})").find(q)
    val l = q.lowercase()
    // מצב 1: "אני צריך להתעורר ב-7:00" -> מתי ללכת לישון
    // מצב 2: "אם אלך לישון עכשיו/ב-23:00" -> מתי להתעורר
    val now = java.util.Calendar.getInstance()
    val base = java.util.Calendar.getInstance()
    if (timeMatch != null) {
        base.set(java.util.Calendar.HOUR_OF_DAY, timeMatch.groupValues[1].toInt())
        base.set(java.util.Calendar.MINUTE, timeMatch.groupValues[2].toInt())
        base.set(java.util.Calendar.SECOND, 0)
    }
    val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
    fun add(cal: java.util.Calendar, minutes: Int): String {
        val c = cal.clone() as java.util.Calendar
        c.add(java.util.Calendar.MINUTE, minutes)
        return fmt.format(c.time)
    }
    return if (l.contains("להתעורר") || l.contains("לקום") || l.contains("מתעורר")) {
        // רוצה להתעורר בשעה מסוימת -> חשב זמני שינה (6,5,4 מחזורים + 15 דק' להירדם)
        if (timeMatch == null) return "תגיד לי באיזו שעה אתה רוצה להתעורר. לדוגמה: 'מתי ללכת לישון אם אני קם ב-7:00'."
        val wake = base
        val opts = listOf(6, 5, 4).map { cycles ->
            val c = wake.clone() as java.util.Calendar
            c.add(java.util.Calendar.MINUTE, -(cycles * 90 + 15))
            "${fmt.format(c.time)} (${cycles} מחזורים)"
        }
        "כדי לקום ב-${fmt.format(wake.time)} רענן, כדאי ללכת לישון באחת מהשעות:\n${opts.joinToString("\n")}"
    } else {
        // הולך לישון עכשיו/בשעה -> מתי להתעורר
        val bed = if (timeMatch != null) base else now
        val delay = 15 // דקות להירדם
        val opts = listOf(6, 5, 4).map { cycles ->
            "${add(bed, delay + cycles * 90)} (${cycles} מחזורים)"
        }
        val when0 = if (timeMatch != null) "אם תלך לישון ב-${fmt.format(bed.time)}" else "אם תלך לישון עכשיו"
        "$when0, שעות התעוררות טובות (בסוף מחזור שינה):\n${opts.joinToString("\n")}"
    }
}

// הערכת קלוריות שנשרפות לפי פעילות ומשקל וזמן
fun caloriesBurned(q: String): String {
    val nums = f3Nums(q)
    if (nums.isEmpty()) return "תגיד לי משקל, זמן בדקות וסוג פעילות. לדוגמה: 'כמה קלוריות שורפים בהליכה 30 דקות ב-70 קילו'."
    val l = q.lowercase()
    // MET לפי פעילות
    val met = when {
        l.contains("ריצה") || l.contains("לרוץ") -> 9.8
        l.contains("הליכה") || l.contains("ללכת") -> 3.8
        l.contains("אופני") -> 7.5
        l.contains("שחי") -> 7.0
        l.contains("יוגה") -> 2.5
        l.contains("ריקוד") || l.contains("לרקוד") -> 5.0
        l.contains("כושר") || l.contains("משקולות") -> 5.5
        l.contains("קפיצ") || l.contains("חבל") -> 11.0
        else -> 4.0
    }
    val weight = nums.firstOrNull { it in 30.0..300.0 } ?: 70.0
    val minutes = nums.firstOrNull { it != weight && it in 1.0..600.0 } ?: 30.0
    val cals = met * weight * (minutes / 60.0)
    return "בפעילות הזו, בערך ${f3Fmt(cals.toInt().toDouble())} קלוריות ב-${f3Fmt(minutes)} דקות (במשקל ${f3Fmt(weight)} ק\"ג). הערכה כללית."
}
