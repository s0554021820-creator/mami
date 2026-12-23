package com.mami.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// לקוח לשרת מאמי (Cloudflare Worker). כשיש כתובת שרת מוגדרת, מאמי מעבירה דרכו
// את קריאות ה-AI כך שהמפתחות יושבים בשרת ולא על המכשיר, ואפשר לתת AI/מחברים
// מובנים בלי שהמשתמש יביא מפתח. אם השרת לא זמין - נופלים חזרה למנועים המקומיים.

// ============================================================
// AI מובנה "מאחורי הקלעים": כתובת השרת והטוקן של האפליקציה מגיעים מובנים בתוך
// האפליקציה, כך שהמשתמשת לא צריכה להגדיר כלום - מאמי פשוט עובדת מהרגע הראשון
// (בדיוק כמו Gemini/ChatGPT). המפתחות האמיתיים של ה-AI (Groq/Claude/NVIDIA)
// נשארים כסודות בשרת Cloudflare ולא נחשפים לעולם. הטוקן של האפליקציה רק מזהה את
// האפליקציה מול השרת (שער כניסה) - הוא לא פותח גישה למפתחות עצמם. הוא מוזרק לתוך
// ה-APK בזמן הבנייה מתוך Secret (BuildConfig.SERVER_TOKEN) ולכן אינו נמצא בקוד
// המקור הציבורי. הכתובת אינה סוד (רק נקודת קצה).
val DEFAULT_SERVER_URL: String = BuildConfig.SERVER_URL
val DEFAULT_SERVER_TOKEN: String = BuildConfig.SERVER_TOKEN

// הכתובת/הטוקן בפועל: אם המשתמשת (או מפתח) הגדירה ידנית משהו משלה - משתמשים בזה;
// אחרת נופלים לברירת המחדל המובנית. כך החיבור עובד אוטומטית בלי שום הגדרה.
fun effectiveServerUrl(prefs: SharedPreferences): String {
    val u = (prefs.getString("mami_server_url", "") ?: "").trim()
    return if (u.isNotBlank()) u else DEFAULT_SERVER_URL
}

fun effectiveServerToken(prefs: SharedPreferences): String {
    val t = loadApiKey(prefs, "mami_server_token").trim()
    return if (t.isNotBlank()) t else DEFAULT_SERVER_TOKEN
}

internal fun normBase(url: String): String = url.trim().trimEnd('/')

// הסיבה האחרונה לכך שקריאה לשרת ה-AI נכשלה (לאבחון ידידותי למשתמש). ריק = הצליח.
var lastServerError: String = ""

// מזהה מכשיר יציב (נוצר פעם אחת ונשמר). משמש לסנכרון בענן ולקישור טלגרם, כך
// שכל הנתונים בשרת שייכים למכשיר הזה בלבד.
fun stableDeviceId(prefs: SharedPreferences): String {
    val existing = (prefs.getString("mami_device_id", "") ?: "").trim()
    if (existing.isNotBlank()) return existing
    val id = java.util.UUID.randomUUID().toString()
    prefs.edit().putString("mami_device_id", id).apply()
    return id
}

// יוצר קוד קישור חד-פעמי (6 ספרות) כדי לחבר את הטלגרם לחשבון. מחזיר את הקוד, או
// null אם השרת עדיין לא תומך בזה (אין KV). רשת - להריץ מחוץ ל-thread הראשי.
fun serverLinkNew(serverUrl: String, appToken: String, deviceId: String): String? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/link/new").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        if (!o.optBoolean("ok", false)) return null
        o.optString("code", "").ifBlank { null }
    } catch (e: Exception) {
        null
    }
}

// קריאת AI דרך השרת. messages = מערך {role, content} (כולל הודעת system ראשונה).
// מחזיר את הטקסט, או null אם נכשל (ואז הקורא ייפול חזרה למנוע מקומי).
fun serverChat(
    serverUrl: String,
    appToken: String,
    messages: JSONArray,
    maxTokens: Int = 2048,
    deviceId: String = "",
    imageB64: String? = null,
    imageType: String = "image/jpeg"
): String? {
    val base = normBase(serverUrl)
    if (base.isBlank()) { lastServerError = "לא הוגדרה כתובת שרת"; return null }
    return try {
        val conn = URL("$base/ai/chat").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        // ראייה (תמונה) יכולה לקחת קצת יותר זמן, אז נותנים חלון קריאה גדול יותר.
        conn.readTimeout = if (imageB64 != null) 90000 else 60000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        // מזהה מכשיר (אם יש) - כדי שהגבלת הקצב בשרת תהיה לכל מכשיר, לא לפי IP משותף.
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        val body = JSONObject()
            .put("engine", "auto")
            .put("messages", messages)
            .put("max_tokens", maxTokens)
        if (imageB64 != null) {
            body.put("image", imageB64)
            body.put("imageType", imageType)
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            // ניסיון לשלוף הודעה ידידותית מגוף השגיאה (למשל "say" במקרה של מכסה).
            val errBody = try {
                conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (e: Exception) { "" }
            val saySrv = try { JSONObject(errBody).optString("say", "") } catch (e: Exception) { "" }
            lastServerError = when {
                code == 401 || code == 403 ->
                    "סיסמת האפליקציה לא תואמת לשרת (קוד $code). צריך להתקין את הגרסה העדכנית של מאמי מ-GitHub Actions."
                code == 429 -> saySrv.ifBlank { "הגעת למכסת הבקשות להיום (קוד 429). נסה/י שוב מחר." }
                code in 500..599 -> "השרת נתקל בשגיאה זמנית (קוד $code). נסה/י שוב בעוד רגע."
                else -> "השרת החזיר קוד $code."
            }
            if (appToken.isBlank() && (code == 401 || code == 403)) {
                lastServerError = "אין סיסמת אפליקציה מוגדרת ב-APK הזה (קוד $code). צריך להתקין את הגרסה העדכנית של מאמי מ-GitHub Actions."
            }
            return null
        }
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        if (!o.optBoolean("ok", false)) {
            lastServerError = "השרת לא הצליח לענות: " + o.optString("error", "שגיאה לא ידועה")
            return null
        }
        val text = o.optString("text", "")
        if (text.isBlank()) { lastServerError = "השרת החזיר תשובה ריקה."; return null }
        lastServerError = ""
        text
    } catch (e: Exception) {
        lastServerError = "לא ניתן להגיע לשרת (" + (e.message ?: e.javaClass.simpleName) + "). בדוק/י חיבור לאינטרנט."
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

// ================= מעקבים בענן ("המחשב של מאמי") =================
// מוסיף מעקב: kind = price|text|gone, keyword = טקסט/עוגן, op = lte|gte, threshold = סף מחיר.
// מחזיר (הצליח, הודעה). המעקב רץ בשרת לפי cron ומודיע בטלגרם כשהתנאי מתקיים.
fun serverWatchAdd(
    serverUrl: String, appToken: String, deviceId: String,
    url: String, kind: String, keyword: String, op: String, threshold: Double, note: String
): Triple<Boolean, String, Boolean> {
    val base = normBase(serverUrl)
    if (base.isBlank()) return Triple(false, "לא הוגדרה כתובת שרת", false)
    return try {
        val conn = URL("$base/watch/add").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        val body = JSONObject()
            .put("url", url).put("kind", kind).put("keyword", keyword)
            .put("op", op).put("threshold", threshold).put("note", note)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = try { conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (e: Exception) { "" }
            val say = try { JSONObject(err).optString("say", "") } catch (e: Exception) { "" }
            return Triple(false, say.ifBlank {
                if (code == 401 || code == 403) "סיסמת האפליקציה לא תואמת לשרת. צריך גרסה עדכנית."
                else "השרת החזיר קוד $code"
            }, false)
        }
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        Triple(true, "המעקב נוסף", o.optBoolean("linked", false))
    } catch (e: Exception) {
        Triple(false, "לא ניתן להגיע לשרת (" + (e.message ?: "שגיאה") + ")", false)
    }
}

// רשימת המעקבים הפעילים (כטקסט ידידותי למשתמש). מחזיר null אם נכשל.
fun serverWatchList(serverUrl: String, appToken: String, deviceId: String): String? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/watch/list").openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        if (conn.responseCode !in 200..299) return null
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        if (!o.optBoolean("ok", false)) return null
        val arr = o.optJSONArray("watches") ?: JSONArray()
        if (arr.length() == 0) return "אין מעקבים פעילים כרגע."
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            val w = arr.optJSONObject(i) ?: continue
            val kind = w.optString("kind")
            val note = w.optString("note").ifBlank { w.optString("url") }
            val status = w.optString("status")
            val cond = when (kind) {
                "price" -> "מחיר " + (if (w.optString("op") == "gte") "≥ " else "≤ ") + w.optDouble("threshold", 0.0)
                "text" -> "כשמופיע: \"" + w.optString("keyword") + "\""
                "gone" -> "כשנעלם: \"" + w.optString("keyword") + "\""
                else -> kind
            }
            val mark = when {
                status == "hit" -> " (הופעל)"
                w.optString("last_value") == "no_price" -> " (עוד לא מצאתי מחיר בדף)"
                w.optString("last_value") == "never_seen" -> " (הטקסט הזה עוד לא הופיע בדף)"
                else -> ""
            }
            sb.append("• ").append(note).append(" — ").append(cond).append(mark).append("\n")
        }
        sb.toString().trim()
    } catch (e: Exception) {
        null
    }
}

// מסיר מעקב לפי מזהה, או את כולם אם id ריק (מסיר אחד-אחד). מחזיר כמה הוסרו.
fun serverWatchRemove(serverUrl: String, appToken: String, deviceId: String, id: String): Boolean {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false
    return try {
        val conn = URL("$base/watch/remove").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        conn.outputStream.use { it.write(JSONObject().put("id", id).toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return false
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(resp).optBoolean("ok", false)
    } catch (e: Exception) {
        false
    }
}

// רשימת מזהי המעקבים (לצורך הסרה לפי שם/הכל). מחזיר רשימת (id, note, kind).
fun serverWatchIdsOrNull(serverUrl: String, appToken: String, deviceId: String): List<Triple<String, String, String>>? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/watch/list").openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        if (conn.responseCode !in 200..299) return null
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val arr = o.optJSONArray("watches") ?: return emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val w = arr.optJSONObject(i) ?: return@mapNotNull null
            Triple(w.optString("id"), w.optString("note").ifBlank { w.optString("url") }, w.optString("kind"))
        }
    } catch (e: Exception) {
        null
    }
}

fun serverWatchIds(serverUrl: String, appToken: String, deviceId: String): List<Triple<String, String, String>> =
    serverWatchIdsOrNull(serverUrl, appToken, deviceId) ?: emptyList()

// מעקבים שהופעלו אבל ההודעה עליהם עוד לא נמסרה: (id, תיאור, כתובת).
fun serverWatchHits(serverUrl: String, appToken: String, deviceId: String): List<Triple<String, String, String>> {
    val base = normBase(serverUrl)
    if (base.isBlank()) return emptyList()
    return try {
        val conn = URL("$base/watch/list").openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        conn.setRequestProperty("X-Device-Id", deviceId)
        if (conn.responseCode !in 200..299) return emptyList()
        val arr = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("watches") ?: return emptyList()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filter { it.optString("status") == "hit" && it.optInt("notified", 1) == 0 }
            .map { Triple(it.optString("id"), it.optString("note").ifBlank { "הדף שביקשת לעקוב אחריו" }, it.optString("url")) }
    } catch (e: Exception) { emptyList() }
}

fun serverWatchAck(serverUrl: String, appToken: String, deviceId: String, id: String): Boolean =
    postId(serverUrl, appToken, deviceId, "watch/ack", id)

// ================= משימות (TaskEngine + GoalsQueue) =================
// יוצר משימה רב-שלבית. steps = מערך JSON של צעדים ({connector, op, args, risk}).
// מחזיר (הצליח, הודעה). השרת מריץ מיד עד ALLOW/ASK_USER ומחזיר את המצב.
fun serverGoalAdd(
    serverUrl: String, appToken: String, deviceId: String,
    title: String, source: String, stepsJson: JSONArray
): Pair<Boolean, String> {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false to "לא הוגדרה כתובת שרת"
    return try {
        val conn = URL("$base/goal/add").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 45000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        val body = JSONObject().put("title", title).put("source", source).put("steps", stepsJson)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) {
            val err = try { conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "" } catch (e: Exception) { "" }
            val say = try { JSONObject(err).optString("say", "") } catch (e: Exception) { "" }
            return false to say.ifBlank { "השרת החזיר קוד " + conn.responseCode }
        }
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        if (!o.optBoolean("ok", false)) return false to o.optString("error", "שגיאה")
        val g = o.optJSONObject("goal")
        val status = g?.optString("status") ?: "queued"
        val approval = g?.optString("approval") ?: ""
        true to when (status) {
            "needs_approval" -> "המשימה הוכנה ועוצרת לאישורך: " + approval
            "completed" -> "המשימה הושלמה."
            "waiting" -> "המשימה רצה ברקע, אעדכן כשיהיה חדש."
            "handoff" -> "המשימה מוכנה, ונשאר לך להשלים אותה."
            "failed" -> "המשימה נכשלה."
            else -> "המשימה נוצרה ורצה ברקע."
        }
    } catch (e: Exception) {
        false to ("לא ניתן להגיע לשרת (" + (e.message ?: "שגיאה") + ")")
    }
}

fun serverGoalList(serverUrl: String, appToken: String, deviceId: String): List<JSONObject>? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/goal/list").openConnection() as HttpURLConnection
        conn.requestMethod = "GET"; conn.connectTimeout = 15000; conn.readTimeout = 30000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        if (conn.responseCode !in 200..299) return null
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        if (!o.optBoolean("ok", false)) return null
        val arr = o.optJSONArray("goals") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    } catch (e: Exception) { null }
}

fun serverGoalDone(serverUrl: String, appToken: String, deviceId: String, id: String): Boolean =
    goalAction(serverUrl, appToken, deviceId, "done", id)

private fun goalAction(serverUrl: String, appToken: String, deviceId: String, pathSeg: String, id: String): Boolean =
    postId(serverUrl, appToken, deviceId, "goal/$pathSeg", id)

private fun postId(serverUrl: String, appToken: String, deviceId: String, path: String, id: String): Boolean {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false
    return try {
        val conn = URL("$base/$path").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.connectTimeout = 15000; conn.readTimeout = 45000; conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        conn.outputStream.use { it.write(JSONObject().put("id", id).toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return false
        JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optBoolean("ok", false)
    } catch (e: Exception) { false }
}

fun serverGoalApprove(serverUrl: String, appToken: String, deviceId: String, id: String): Boolean =
    goalAction(serverUrl, appToken, deviceId, "approve", id)

fun serverGoalCancel(serverUrl: String, appToken: String, deviceId: String, id: String): Boolean =
    goalAction(serverUrl, appToken, deviceId, "cancel", id)

// ================= שובל ביקורת (AuditTrail) =================
// מחזיר רשימת רשומות ביקורת (ts, connector, op, risk, status, detail) כטקסט מובנה,
// או null בכישלון. משמש את מסך "מה מאמי עשתה בשבילי".
fun serverAuditList(serverUrl: String, appToken: String, deviceId: String, limit: Int = 50): List<JSONObject>? {
    val base = normBase(serverUrl)
    if (base.isBlank()) return null
    return try {
        val conn = URL("$base/audit/list?limit=$limit").openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        if (conn.responseCode !in 200..299) return null
        val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        if (!o.optBoolean("ok", false)) return null
        val arr = o.optJSONArray("entries") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    } catch (e: Exception) {
        null
    }
}

// מוחק את כל שובל הביקורת של המכשיר. מחזיר true אם הצליח.
fun serverAuditClear(serverUrl: String, appToken: String, deviceId: String): Boolean {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false
    return try {
        val conn = URL("$base/audit/clear").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return false
        JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optBoolean("ok", false)
    } catch (e: Exception) {
        false
    }
}

// שליחת דיווח/משוב לבעל האפליקציה דרך השרת. התמונות/סרטונים מועברים כ-base64.
// החזרה: Pair(הצליח?, הודעה ידידותית למשתמש). היעד (מייל הבעלים) לעולם לא נשלח
// ולא נחשף ללקוח - הוא סוד שרת בלבד.
fun serverFeedback(
    serverUrl: String,
    appToken: String,
    deviceId: String,
    kind: String,           // "bug" | "idea" | "comment"
    text: String,
    attachments: JSONArray, // [{name, mime, b64}]
    appVersion: String = ""
): Pair<Boolean, String> {
    val base = normBase(serverUrl)
    if (base.isBlank()) return false to "אין חיבור לשרת כרגע. נסה/י שוב מאוחר יותר."
    return try {
        val conn = URL("$base/feedback").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        if (appToken.isNotBlank()) conn.setRequestProperty("X-App-Token", appToken)
        if (deviceId.isNotBlank()) conn.setRequestProperty("X-Device-Id", deviceId)
        val body = JSONObject()
            .put("kind", kind)
            .put("text", text)
            .put("attachments", attachments)
            .put("appVersion", appVersion)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val respBody = try {
            (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        } catch (e: Exception) { "" }
        val say = try { JSONObject(respBody).optString("say", "") } catch (e: Exception) { "" }
        if (code in 200..299) true to say.ifBlank { "הדיווח נשלח, תודה! 🙏" }
        else false to say.ifBlank { "הדיווח לא נשלח (קוד $code). נסה/י שוב מאוחר יותר." }
    } catch (e: Exception) {
        false to ("לא הצלחתי לשלוח (" + (e.message ?: "שגיאה") + "). בדוק/י חיבור לאינטרנט.")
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
