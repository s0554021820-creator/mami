package com.mami.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// --- תמיכה ב-Claude (Anthropic API) כמנוע AI נוסף לצד Groq ---
// המשתמש יוצר מפתח משלו בקונסולה של Anthropic (console.anthropic.com), מדביק
// אותו בהגדרות מאמי, ובוחר שם גם איזה מנוע AI להשתמש בו (Groq או Claude).
// Haiku זול ומהיר - מתאים לשיחה יומיומית. Sonnet חזק יותר אבל יקר משמעותית.
const val CLAUDE_HAIKU_MODEL = "claude-haiku-5-5"
const val CLAUDE_SONNET_MODEL = "claude-sonnet-5-5"

// בונה את רשימת ההודעות (user/assistant בלבד - אין "system" בתוך ה-messages
// של קלוד, זה שדה נפרד למעלה) מתוך אותה היסטוריה שכבר קיימת לשיחה עם Groq,
// כדי שההתנהגות וההקשר יישארו זהים בין שני המנועים.
fun claudeMessagesFromHistory(history: List<ChatMsg>, question: String): JSONArray {
    val messages = JSONArray()
    for (m in history.takeLast(16)) {
        if (m.fromUser) {
            messages.put(JSONObject().put("role", "user").put("content", m.text))
        } else {
            val asJson = JSONObject()
                .put("say", m.text)
                .put("remember", JSONArray())
                .put("actions", JSONArray())
                .toString()
            messages.put(JSONObject().put("role", "assistant").put("content", asJson))
        }
    }
    messages.put(JSONObject().put("role", "user").put("content", question))
    return messages
}

fun claudeOnce(apiKey: String, model: String, system: String, messages: JSONArray): Pair<Int, String> {
    val conn = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-api-key", apiKey)
        conn.setRequestProperty("anthropic-version", "2023-06-01")
        conn.doOutput = true
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", system)
            .put("messages", messages)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try {
                JSONObject(text).optJSONObject("error")?.optString("message") ?: ""
            } catch (e: Exception) {
                ""
            }
            return Pair(code, msg)
        }
        val contentArr = JSONObject(text).optJSONArray("content")
        val sb = StringBuilder()
        if (contentArr != null) {
            for (i in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(i)
                if (block != null && block.optString("type") == "text") {
                    sb.append(block.optString("text", ""))
                }
            }
        }
        return Pair(200, sb.toString().trim())
    } catch (e: Exception) {
        return Pair(-1, e.javaClass.simpleName)
    } finally {
        conn.disconnect()
    }
}

fun claudeChat(apiKey: String, model: String, system: String, messages: JSONArray): String {
    // אם המשתמשת לא הדביקה מפתח משלה בהגדרות, נופלים למפתח שמוזרק בבנייה
    // (GitHub Secrets) - בדיוק כמו שכבר עובד עם Groq.
    val key = apiKey.ifBlank { BuildConfig.CLAUDE_API_KEY }
    if (key.isBlank()) return "חסר מפתח API של קלוד. פתחי את התפריט, הגדרות, ושם תחת \"מנוע AI\" הדביקי אותו."
    val r = claudeOnce(key, model, system, messages)
    if (r.first == 200) return r.second.ifEmpty { "לא קיבלתי תשובה" }
    if (r.first == -1) return "שגיאת רשת: " + r.second
    if (r.first == 401) return "המפתח של קלוד לא תקין. בדקי אותו בהגדרות"
    if (r.first == 403) return "המפתח לא מורשה לבקשה הזו. בדקי בהגדרות"
    if (r.first == 429) return "הגעת למגבלת הקצב של קלוד כרגע. נסי שוב בעוד כמה שניות."
    if (r.first == 400 && r.second.contains("credit", ignoreCase = true)) {
        return "נגמרה היתרה בחשבון ה-API של קלוד. אפשר להוסיף קרדיטים בקונסולה של Anthropic (console.anthropic.com, חיוב)."
    }
    return "שגיאה " + r.first + ": " + r.second.take(150)
}

// גרסה ל"שרשרת גיבוי" אוטומטית - מחזירה null בכישלון כדי לעבור בשקט למנוע הבא.
fun claudeTry(apiKey: String, model: String, system: String, messages: JSONArray): String? {
    val key = apiKey.ifBlank { BuildConfig.CLAUDE_API_KEY }
    if (key.isBlank()) return null
    val r = claudeOnce(key, model, system, messages)
    if (r.first == 200 && r.second.isNotBlank()) return r.second
    return null
}
