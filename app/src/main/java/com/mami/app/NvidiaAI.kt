package com.mami.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// --- תמיכה ב-NVIDIA (build.nvidia.com / integrate.api.nvidia.com) כמנוע AI נוסף ---
// מפתח אחד של NVIDIA נותן גישה למגוון מודלים חזקים (לא כולל Gemini - זה מודל של גוגל
// בלבד). ה-API תואם לפורמט של OpenAI, אותו דבר ש-Groq משתמש בו, אז ההודעות
// (system + היסטוריה + שאלה) נבנות באותה צורה בדיוק.
const val NVIDIA_DEFAULT_MODEL = "meta/llama-3.3-70b-instruct"

fun nvidiaMessagesFromHistory(system: String, history: List<ChatMsg>, question: String): JSONArray {
    val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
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

fun nvidiaOnce(apiKey: String, model: String, messages: JSONArray): Pair<Int, String> {
    val conn = URL("https://integrate.api.nvidia.com/v1/chat/completions").openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $apiKey")
        conn.doOutput = true
        val body = JSONObject().put("model", model).put("messages", messages)
            .put("max_tokens", 2048)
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
        val content = JSONObject(text)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "")
        return Pair(200, content.trim())
    } catch (e: Exception) {
        return Pair(-1, e.javaClass.simpleName)
    } finally {
        conn.disconnect()
    }
}

// גרסה "רגילה" - תמיד מחזירה טקסט (גם הודעת שגיאה בעברית), לבחירה ידנית מפורשת של NVIDIA.
fun nvidiaChat(apiKey: String, model: String, messages: JSONArray): String {
    val key = apiKey.ifBlank { BuildConfig.NVIDIA_API_KEY }
    if (key.isBlank()) return "חסר מפתח API של NVIDIA. פתחי את התפריט, הגדרות, ושם תחת \"מנוע AI\" הדביקי אותו."
    val r = nvidiaOnce(key, model, messages)
    if (r.first == 200) return r.second.ifEmpty { "לא קיבלתי תשובה" }
    if (r.first == -1) return "שגיאת רשת: " + r.second
    if (r.first == 401) return "המפתח של NVIDIA לא תקין. בדקי אותו בהגדרות"
    if (r.first == 429) return "הגעת למגבלת הקצב של NVIDIA כרגע. נסי שוב בעוד כמה שניות."
    return "שגיאה " + r.first + ": " + r.second.take(150)
}

// גרסה ל"שרשרת גיבוי" אוטומטית - מחזירה null בכישלון (כדי שהקוד הקורא יוכל
// לעבור למנוע הבא בשקט, בלי להציג למשתמש הודעת שגיאה טכנית).
fun nvidiaTry(apiKey: String, model: String, messages: JSONArray): String? {
    val key = apiKey.ifBlank { BuildConfig.NVIDIA_API_KEY }
    if (key.isBlank()) return null
    val r = nvidiaOnce(key, model, messages)
    if (r.first == 200 && r.second.isNotBlank()) return r.second
    return null
}
