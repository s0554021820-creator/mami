package com.mami.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// ============================================================
// הצ'אט מול הסוכן בשרת (/agent/chat): Claude עם כלים אמיתיים (חיפוש ברשת, דפים,
// תלת־ממד ועוד). מחזיר את אותו JSON שמאמי כבר מבצעת ({say, remember, actions}).
// כשל לא נבלע: מוחזרת תשובה עם קוד השגיאה, בלי מעבר שקט למנוע חלש.
// ============================================================
data class AgentReply(val ok: Boolean, val text: String, val code: String = "", val tools: List<String> = emptyList())

fun serverAgent(
    serverUrl: String,
    appToken: String,
    deviceId: String,
    system: String,
    history: List<ChatMsg>,
    question: String,
    imageB64: String? = null
): AgentReply {
    val base = normBase(serverUrl)
    if (base.isBlank()) return AgentReply(false, "", "server_url_missing")
    val msgs = JSONArray()
    for (m in history.takeLast(16)) {
        val t = m.text.trim()
        if (t.isNotEmpty()) msgs.put(JSONObject().put("role", if (m.fromUser) "user" else "assistant").put("content", t.take(6000)))
    }
    msgs.put(JSONObject().put("role", "user").put("content", question))
    val body = JSONObject().put("system", system).put("messages", msgs)
    if (imageB64 != null) body.put("image", imageB64).put("imageType", "image/jpeg")
    return try {
        val conn = URL("$base/agent/chat").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 180000 // חיפוש ברשת וכמה סבבי כלים לוקחים זמן
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val http = conn.responseCode
        val raw = (if (http in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        val o = try { JSONObject(raw) } catch (e: Exception) { JSONObject() }
        val tools = o.optJSONArray("tools")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        if (http in 200..299 && o.optBoolean("ok")) {
            lastServerError = ""
            AgentReply(true, o.optString("text"), tools = tools)
        } else {
            val code = o.optString("code").ifBlank { if (http == 401 || http == 403) "app_token_rejected" else "http_$http" }
            lastServerError = code
            AgentReply(false, o.optString("error"), code, tools)
        }
    } catch (e: java.net.SocketTimeoutException) {
        AgentReply(false, "", "timeout")
    } catch (e: Exception) {
        AgentReply(false, e.message ?: "", "network_" + e.javaClass.simpleName)
    }
}

// הודעה קצרה וברורה לכל קוד שגיאה. הקוד עצמו תמיד מוצג.
fun agentErrorSay(r: AgentReply): String {
    val what = when (r.code) {
        "rate_limited" -> "נגמרה המכסה היומית שלך."
        "daily_budget" -> "נגמרה המכסה היומית של השירות."
        "claude_key_missing" -> "בשרת לא מוגדר מפתח Claude."
        "claude_key_invalid" -> "מפתח Claude בשרת לא תקין."
        "claude_rate_limited" -> "Claude עמוס כרגע."
        "claude_unavailable" -> "Claude לא זמין כרגע."
        "app_token_rejected" -> "השרת דחה את סיסמת האפליקציה. צריך לעדכן את מאמי."
        "timeout" -> "התשובה לקחה יותר מדי זמן."
        "server_url_missing" -> "לא מוגדרת כתובת שרת."
        else -> if (r.code.startsWith("network_")) "אין חיבור לשרת." else "השרת לא הצליח לענות."
    }
    return "$what (קוד: ${r.code})"
}

// מצב חיבור ומכסה אמיתיים מהשרת (להגדרות).
data class ServerStatus(val reachable: Boolean, val code: String, val usedToday: Int?, val limit: Int, val claude: Boolean, val database: Boolean)

fun serverStatus(serverUrl: String, appToken: String, deviceId: String): ServerStatus {
    val base = normBase(serverUrl)
    if (base.isBlank()) return ServerStatus(false, "server_url_missing", null, 0, false, false)
    return try {
        val conn = URL("$base/usage").openConnection() as HttpURLConnection
        conn.connectTimeout = 10000; conn.readTimeout = 15000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        val http = conn.responseCode
        if (http !in 200..299) return ServerStatus(false, if (http == 401) "app_token_rejected" else "http_$http", null, 0, false, false)
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        ServerStatus(true, "", if (o.isNull("ai_used_today")) null else o.optInt("ai_used_today"),
            o.optInt("ai_daily_limit", 800), o.optBoolean("claude"), o.optBoolean("database"))
    } catch (e: Exception) {
        ServerStatus(false, "network_" + e.javaClass.simpleName, null, 0, false, false)
    }
}
