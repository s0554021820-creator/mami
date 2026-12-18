package com.mami.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// לקוח לסוכן השיחות ("ספידי") שרץ ב-Worker. מאמי מבקשת מהשרת להוציא שיחה
// למוקד, לנווט בתפריט, לזהות נציג ולחבר את המשתמש - והאפליקציה מושכת סטטוס חי.
// כל הטלפוניה (Twilio) יושבת בשרת; כאן רק קריאות HTTP מאובטחות ב-app-token.
object CallAgent {

    data class StartResult(val ok: Boolean, val id: String?, val error: String?, val message: String?)
    data class Status(
        val ok: Boolean,
        val status: String,
        val statusText: String,
        val done: Boolean,
        val company: String?,
        val summary: String?
    )

    private fun normBase(url: String): String = url.trim().trimEnd('/')

    private fun post(serverUrl: String, token: String, path: String, body: JSONObject): JSONObject? {
        val base = normBase(serverUrl)
        if (base.isBlank()) return null
        return try {
            val conn = URL("$base$path").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            if (token.isNotBlank()) conn.setRequestProperty("X-App-Token", token)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() } ?: return null
            JSONObject(resp)
        } catch (e: Exception) {
            null
        }
    }

    private fun get(serverUrl: String, token: String, path: String): JSONObject? {
        val base = normBase(serverUrl)
        if (base.isBlank()) return null
        return try {
            val conn = URL("$base$path").openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            if (token.isNotBlank()) conn.setRequestProperty("X-App-Token", token)
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() } ?: return null
            JSONObject(resp)
        } catch (e: Exception) {
            null
        }
    }

    // פתיחת שיחה. company = שם חברה/מוקד מהמאגר (אופציונלי), phone = מספר גולמי
    // (אם לא מהמאגר), department = מחלקה, goal = מטרת השיחה, userPhone = המספר
    // שלך לחיוג חוזר. מחזיר מזהה שיחה למעקב.
    fun start(
        serverUrl: String, token: String,
        company: String, phone: String, department: String, goal: String,
        userPhone: String, record: Boolean = false
    ): StartResult {
        val body = JSONObject()
            .put("company", company)
            .put("phone", phone)
            .put("department", department)
            .put("goal", goal)
            .put("userPhone", userPhone)
            .put("record", record)
        val o = post(serverUrl, token, "/call/start", body)
            ?: return StartResult(false, null, "network", "לא הצלחתי להתחבר לשרת השיחות.")
        return StartResult(
            o.optBoolean("ok", false),
            o.optString("id", "").ifBlank { null },
            o.optString("error", "").ifBlank { null },
            o.optString("message", "").ifBlank { null }
        )
    }

    fun status(serverUrl: String, token: String, id: String): Status? {
        val o = get(serverUrl, token, "/call/status?id=$id") ?: return null
        if (!o.optBoolean("ok", false)) return null
        return Status(
            true,
            o.optString("status", ""),
            o.optString("statusText", ""),
            o.optBoolean("done", false),
            o.optString("company", "").ifBlank { null },
            o.optString("summary", "").ifBlank { null }
        )
    }

    fun cancel(serverUrl: String, token: String, id: String) {
        post(serverUrl, token, "/call/cancel", JSONObject().put("id", id))
    }
}
