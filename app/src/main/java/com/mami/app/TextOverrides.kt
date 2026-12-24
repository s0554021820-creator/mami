package com.mami.app

import android.content.SharedPreferences
import org.json.JSONObject

// עריכת טקסטים בלי לגעת בקוד: דריסות טקסט נשמרות ב-prefs כמפה (id → טקסט).
// מסך הניהול המוסתר (בהגדרות) עורך אותן; התצוגה קוראת דרך TextOverrides.get.
// שמירה מקומית למכשיר הזה. (לשינוי לכל המשתמשים צריך קונפיג מהשרת - שלב הבא.)
object TextOverrides {
    private const val KEY = "text_overrides"
    private const val PIN_KEY = "admin_pin"

    // הטקסטים הניתנים לעריכה: id, תיאור למנהל, וברירת המחדל.
    val EDITABLE: List<Triple<String, String, String>> = listOf(
        Triple("home_subtitle", "כותרת משנה במסך הבית", "מה עושים עכשיו?"),
        Triple(
            "feedback_prompt", "טקסט עידוד בדיווח",
            "מצאת באג או יש רעיון? כתוב/י כאן. אפשר לצרף תמונות וסרטונים."
        ),
        Triple(
            "about", "על מאמי",
            "מאמי היא עוזרת AI חכמה בעברית: שולטת בטלפון, מתחברת לשירותים, בונה אפליקציות ומבצעת משימות - בשיחה חופשית."
        )
    )

    fun get(prefs: SharedPreferences, id: String, default: String): String {
        return try {
            val o = JSONObject(prefs.getString(KEY, "{}") ?: "{}")
            val v = o.optString(id, "")
            if (v.isNotBlank()) v else default
        } catch (e: Exception) { default }
    }

    fun set(prefs: SharedPreferences, id: String, value: String) {
        try {
            val o = JSONObject(prefs.getString(KEY, "{}") ?: "{}")
            if (value.isBlank()) o.remove(id) else o.put(id, value.trim())
            prefs.edit().putString(KEY, o.toString()).apply()
        } catch (e: Exception) {}
    }

    // PIN: נשמר כ-hash פשוט (לא טקסט גלוי). מגן על מסך הניהול במכשיר.
    fun hasPin(prefs: SharedPreferences): Boolean =
        !(prefs.getString(PIN_KEY, "") ?: "").isBlank()

    fun setPin(prefs: SharedPreferences, pin: String) {
        prefs.edit().putString(PIN_KEY, pin.trim().hashCode().toString()).apply()
    }

    fun checkPin(prefs: SharedPreferences, pin: String): Boolean =
        (prefs.getString(PIN_KEY, "") ?: "") == pin.trim().hashCode().toString()
}
