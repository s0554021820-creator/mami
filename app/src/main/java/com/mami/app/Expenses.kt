package com.mami.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

// מעקב הוצאות פשוט - בדיוק אותה שיטת שמירה כמו הפתקים (SharedPreferences+JSON),
// פר-חשבון (dataPrefs), בלי שום שרת או תלות חיצונית. אין כאן סנכרון בין מכשירים
// או גיבוי אוטומטי - רק מה שכבר קיים דרך "גיבוי לדרייב" הכללי, אם מחוברים לגוגל.

data class ExpenseItem(val amount: Double, val category: String, val note: String, val timestamp: Long)

fun loadExpenses(p: SharedPreferences): List<ExpenseItem> {
    return try {
        val arr = JSONArray(p.getString("expenses_list", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ExpenseItem(
                o.optDouble("amount", 0.0),
                o.optString("category", "כללי"),
                o.optString("note", ""),
                o.optLong("timestamp", System.currentTimeMillis())
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveExpenses(p: SharedPreferences, list: List<ExpenseItem>) {
    val arr = JSONArray()
    for (e in list.takeLast(1000)) {
        arr.put(
            JSONObject()
                .put("amount", e.amount)
                .put("category", e.category)
                .put("note", e.note)
                .put("timestamp", e.timestamp)
        )
    }
    p.edit().putString("expenses_list", arr.toString()).apply()
}

private fun fmtAmount(v: Double): String {
    return if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(java.util.Locale.US, "%.2f", v)
}

// מסכמת הוצאות לפי קטגוריה, בחודש הקלנדרי הנוכחי בלבד.
fun summarizeExpensesThisMonth(list: List<ExpenseItem>): String {
    val now = java.util.Calendar.getInstance()
    val month = now.get(java.util.Calendar.MONTH)
    val year = now.get(java.util.Calendar.YEAR)
    val thisMonth = list.filter {
        val c = java.util.Calendar.getInstance()
        c.timeInMillis = it.timestamp
        c.get(java.util.Calendar.MONTH) == month && c.get(java.util.Calendar.YEAR) == year
    }
    if (thisMonth.isEmpty()) return "לא רשמת הוצאות החודש"
    val total = thisMonth.sumOf { it.amount }
    val byCategory = thisMonth.groupBy { it.category }
        .mapValues { (_, items) -> items.sumOf { i -> i.amount } }
        .entries.sortedByDescending { it.value }
    val lines = byCategory.joinToString("\n") { "• " + it.key + ": " + fmtAmount(it.value) }
    return "סך הכול החודש: " + fmtAmount(total) + "\n" + lines
}
