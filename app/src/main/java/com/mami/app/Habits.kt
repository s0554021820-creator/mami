package com.mami.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// מעקב הרגלים פשוט ועצמאי - נשמר מקומית במכשיר (SharedPreferences+JSON), בלי
// שרת ובלי תלות חיצונית. לכל הרגל: שם, מתי נוצר, ורשימת התאריכים שבהם סומן כבוצע.
// מחשב "רצף" (streak) - כמה ימים ברצף עד היום ההרגל נשמר.

data class HabitItem(val name: String, val createdAt: Long, val done: MutableList<String>)

private const val HABITS_KEY = "habits_list"

private fun todayStr(): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

private fun dayStr(offsetDays: Int): String {
    val c = java.util.Calendar.getInstance()
    c.add(java.util.Calendar.DAY_OF_YEAR, offsetDays)
    return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(c.time)
}

private fun habitPrefs(context: Context) =
    context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)

fun loadHabits(context: Context): MutableList<HabitItem> {
    return try {
        val arr = JSONArray(habitPrefs(context).getString(HABITS_KEY, "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val d = o.optJSONArray("done") ?: JSONArray()
            HabitItem(
                o.optString("name", ""),
                o.optLong("createdAt", System.currentTimeMillis()),
                (0 until d.length()).map { i -> d.optString(i, "") }.filter { s -> s.isNotBlank() }.toMutableList()
            )
        }.filter { it.name.isNotBlank() }.toMutableList()
    } catch (e: Exception) {
        mutableListOf()
    }
}

fun saveHabits(context: Context, list: List<HabitItem>) {
    val arr = JSONArray()
    for (h in list.take(100)) {
        arr.put(
            JSONObject()
                .put("name", h.name)
                .put("createdAt", h.createdAt)
                .put("done", JSONArray(h.done.distinct().takeLast(400)))
        )
    }
    habitPrefs(context).edit().putString(HABITS_KEY, arr.toString()).apply()
}

// רצף: כמה ימים ברצף עד היום (או אתמול, אם היום עוד לא סומן) ההרגל בוצע.
fun habitStreak(h: HabitItem): Int {
    val set = h.done.toHashSet()
    var streak = 0
    var offset = if (set.contains(todayStr())) 0 else -1
    // אם גם אתמול לא סומן - אין רצף פעיל.
    if (offset == -1 && !set.contains(dayStr(-1))) return 0
    while (set.contains(dayStr(offset))) {
        streak++
        offset--
    }
    return streak
}

private fun findHabit(list: List<HabitItem>, name: String): HabitItem? {
    val n = name.trim().lowercase()
    if (n.isBlank()) return null
    return list.firstOrNull { it.name.trim().lowercase() == n }
        ?: list.firstOrNull { it.name.trim().lowercase().contains(n) || n.contains(it.name.trim().lowercase()) }
}

// מטפל יחיד לכל פעולות ההרגלים. a.query = פקודה (add/done/list/remove/undo),
// a.text = שם ההרגל.
fun handleHabit(context: Context, a: MamiAction): String {
    val cmd = a.query.trim().lowercase()
    val name = a.text.trim()
    val list = loadHabits(context)

    return when {
        cmd == "add" || cmd == "new" -> {
            if (name.isBlank()) return "איזה הרגל להוסיף? (למשל: לשתות מים, ללמוד, להתאמן)"
            if (findHabit(list, name) != null) return "ההרגל \"$name\" כבר קיים במעקב."
            list.add(HabitItem(name, System.currentTimeMillis(), mutableListOf()))
            saveHabits(context, list)
            "הוספתי למעקב ההרגלים: \"$name\". בכל יום שזה נעשה, אפשר להגיד לי \"סימנתי $name\"."
        }
        cmd == "done" || cmd == "check" || cmd == "mark" -> {
            val h = findHabit(list, name) ?: run {
                // אם אין הרגל כזה - יוצרים אותו ומסמנים, כדי שלא יאבד מידע.
                val nh = HabitItem(name.ifBlank { return "איזה הרגל לסמן?" }, System.currentTimeMillis(), mutableListOf())
                list.add(nh); nh
            }
            if (h.done.contains(todayStr())) return "כבר סימנת היום את \"${h.name}\" (רצף: ${habitStreak(h)} ימים)"
            h.done.add(todayStr())
            saveHabits(context, list)
            val s = habitStreak(h)
            "סימנתי את \"${h.name}\" להיום. רצף נוכחי: $s ימים" + (if (s >= 7) ", שבוע שלם" else "")
        }
        cmd == "undo" || cmd == "uncheck" -> {
            val h = findHabit(list, name) ?: return "לא מצאתי הרגל בשם \"$name\"."
            if (!h.done.remove(todayStr())) return "ההרגל \"${h.name}\" לא היה מסומן היום."
            saveHabits(context, list)
            "ביטלתי את הסימון של \"${h.name}\" להיום."
        }
        cmd == "remove" || cmd == "delete" -> {
            val h = findHabit(list, name) ?: return "לא מצאתי הרגל בשם \"$name\"."
            list.remove(h)
            saveHabits(context, list)
            "הסרתי את \"${h.name}\" ממעקב ההרגלים."
        }
        else -> { // list / status
            if (list.isEmpty()) return "אין עדיין הרגלים במעקב. אפשר להגיד: \"תוסיפי הרגל לשתות מים\"."
            val today = todayStr()
            "ההרגלים שלך:\n" + list.joinToString("\n") { h ->
                val mark = if (h.done.contains(today)) "סומן היום" else "עוד לא היום"
                val s = habitStreak(h)
                "• ${h.name} (${mark})" + (if (s > 0) " — רצף $s ימים" else "")
            }
        }
    }
}
