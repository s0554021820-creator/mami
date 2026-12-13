package com.mami.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// לקוח לשרת מאמי (Cloudflare Worker). כשיש כתובת שרת מוגדרת, מאמי מעבירה דרכו
// את קריאות ה-AI כך שהמפתחות יושבים בשרת ולא על המכשיר, ואפשר לתת AI/מחברים
// מובנים בלי שהמשתמש יביא מפתח. אם השרת לא זמין - נופלים חזרה למנועים המקומיים.

private fun normBase(url: String): String = url.trim().trimEnd('/')

// קריאת AI דרך השרת. messages = מערך {role, content} (כולל הודעת system ראשונה).
// מחזיר את הטקסט, או null אם נכשל (ואז הקורא ייפול חזרה למנוע מקומי).
fun serverChat(serverUrl: String, appToken: String, messages: JSONArray, maxTokens: Int = 2048): String? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/ai/chat").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        val body = JSONObject()
            .put("engine", "auto")
            .put("messages", messages)
            .put("max_tokens", maxTokens)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        if (!o.optBoolean("ok", false)) return null
        o.optString("text", "").ifBlank { null }
    } catch (e: Exception) {
        null
    }
}

// שמירת גיבוי/סנכרון בענן דרך השרת (לפי מזהה מכשיר).
fun serverSyncSave(serverUrl: String, appToken: String, deviceId: String, name: String, value: String): Boolean {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false
    return try {
        val conn = URL("$base/sync/save").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        val body = JSONObject().put("name", name).put("value", value)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        conn.responseCode in 200..299
    } catch (e: Exception) {
        false
    }
}

// טעינת גיבוי/סנכרון מהענן. מחזיר את הערך, או null.
fun serverSyncLoad(serverUrl: String, appToken: String, deviceId: String, name: String): String? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/sync/load?name=" + java.net.URLEncoder.encode(name, "UTF-8"))
            .openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        if (conn.responseCode !in 200..299) return null
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        if (!o.optBoolean("ok", false)) return null
        val v = o.optString("value", "")
        v.ifBlank { null }
    } catch (e: Exception) {
        null
    }
}

// בדיקת חיבור לשרת. מחזיר true אם /health עונה תקין.
fun serverHealth(serverUrl: String): Boolean {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false
    return try {
        val conn = URL("$base/health").openConnection() as HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        if (conn.responseCode !in 200..299) return false
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(resp).optBoolean("ok", false)
    } catch (e: Exception) {
        false
    }
}
