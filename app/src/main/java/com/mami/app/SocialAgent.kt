package com.mami.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

// ============================================================
// הוראות קבועות לרשתות חברתיות - סוכן הרשתות של Lion.
//
// בניגוד לסוכן הוואטסאפ (שעונה לבד ברקע דרך תשובה שקטה מההתראה), ברשתות אין
// שליחה שקטה אוטומטית - כל פעולה (לייק/תגובה/פרסום) נעשית דרך הנגישות על המסך
// שהמשתמש רואה ומאשר. לכן "הוראה קבועה" ברשתות = כלל התנהגות/סגנון ש-Lion תחיל
// בכל פעם שהיא עושה פעולה ברשת, בלי שהמשתמש יחזור עליו. ההוראות נשמרות כפי
// שנאמרו ומוזרקות להוראות-המערכת של Lion, כך שהיא תמיד פועלת לפיהן.
//
// כך זה כן אמיתי: אין כאן בוט שרץ לבד ברקע ועושה לייקים/תגובות המוניים (זה נגד
// תנאי הרשתות) - אלא זיכרון קבוע של "ככה אני רוצה שתעשי ברשתות".
// ============================================================

object SocialAgent {
    const val PREF_ON = "social_agent_on"
    const val PREF_RULES = "social_agent_rules"

    fun isEnabled(p: SharedPreferences) = p.getBoolean(PREF_ON, false)
    fun setEnabled(p: SharedPreferences, on: Boolean) = p.edit().putBoolean(PREF_ON, on).apply()

    data class Rule(val text: String, val platform: String, val ts: Long)

    fun rules(p: SharedPreferences): List<Rule> {
        return try {
            val arr = JSONArray(p.getString(PREF_RULES, "[]") ?: "[]")
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Rule(o.optString("text"), o.optString("platform"), o.optLong("ts"))
            }.filter { it.text.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(p: SharedPreferences, list: List<Rule>) {
        val arr = JSONArray()
        for (r in list.takeLast(40)) {
            arr.put(JSONObject().put("text", r.text).put("platform", r.platform).put("ts", r.ts))
        }
        p.edit().putString(PREF_RULES, arr.toString()).apply()
    }

    fun addRule(p: SharedPreferences, text: String, platform: String = ""): List<Rule> {
        val t = text.trim()
        if (t.isBlank()) return rules(p)
        val list = rules(p) + Rule(t, platform.trim(), System.currentTimeMillis())
        save(p, list)
        return list
    }

    fun removeRule(p: SharedPreferences, index: Int): List<Rule> {
        val list = rules(p).toMutableList()
        if (index in list.indices) list.removeAt(index)
        save(p, list)
        return list
    }

    fun clearRules(p: SharedPreferences) = p.edit().putString(PREF_RULES, "[]").apply()

    // הבלוק שמוזרק להוראות-המערכת של Lion. ריק אם הסוכן כבוי או אין הוראות.
    fun promptBlock(p: SharedPreferences): String {
        if (!isEnabled(p)) return ""
        val rl = rules(p)
        if (rl.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("הוראות קבועות לפעולות ברשתות החברתיות (לייק/תגובה/פרסום) - החילי אותן בכל פעם שאת עושה פעולה ברשת, בלי לבקש מהמשתמש לחזור עליהן:")
        for (r in rl) {
            sb.append("\n- ")
            if (r.platform.isNotBlank()) { sb.append("("); sb.append(r.platform); sb.append(") ") }
            sb.append(r.text)
        }
        return sb.toString()
    }
}
