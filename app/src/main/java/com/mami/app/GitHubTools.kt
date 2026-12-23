package com.mami.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// שליטה ב-GitHub דרך ה-API הרשמי, עם Personal Access Token של המשתמש.
// קריאות (repos/קבצים/קומיטים/issues/חיפוש) + כתיבה (פתיחת issue, שמירת קובץ/קומיט).

private const val GH_API = "https://api.github.com"

private fun ghConn(url: String, token: String, method: String = "GET"): HttpURLConnection {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.requestMethod = method
    conn.connectTimeout = 15000
    conn.readTimeout = 25000
    conn.setRequestProperty("Authorization", "Bearer $token")
    conn.setRequestProperty("Accept", "application/vnd.github+json")
    conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
    conn.setRequestProperty("User-Agent", "MamiApp")
    return conn
}

private fun ghGet(url: String, token: String): String? {
    val conn = ghConn(url, token)
    return try {
        if (conn.responseCode !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            "שגיאה מ-GitHub (קוד ${conn.responseCode})" + (if (err.contains("Bad credentials")) " - הטוקן לא תקין. בדקי את הטוקן בהגדרות." else "")
        } else conn.inputStream.bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

private fun ghSend(url: String, token: String, method: String, body: JSONObject): String? {
    val conn = ghConn(url, token, method)
    return try {
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val ok = conn.responseCode in 200..299
        val stream = if (ok) conn.inputStream else conn.errorStream
        val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (ok) resp else "שגיאה מ-GitHub (קוד ${conn.responseCode})"
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

private fun needToken(token: String): String? =
    if (token.isBlank()) "אין טוקן GitHub שמור. אפשר לכתוב בצ'אט \"תחברי את GitHub\" (צריך Personal Access Token מ-github.com/settings/tokens)." else null

// רשימת הריפוזיטוריז של המשתמש
fun githubRepos(token: String): String {
    needToken(token)?.let { return it }
    val raw = ghGet("$GH_API/user/repos?per_page=30&sort=updated", token) ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val arr = JSONArray(raw)
        if (arr.length() == 0) return "אין ריפוזיטוריז בחשבון."
        val sb = StringBuilder("הריפוזיטוריז שלך (האחרונים):\n")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            sb.append("• ").append(o.optString("full_name"))
                .append(if (o.optBoolean("private")) " (פרטי)" else "")
            val desc = o.optString("description", "")
            if (desc.isNotBlank() && desc != "null") sb.append(" - ").append(desc)
            sb.append("\n")
        }
        sb.toString().trim()
    } catch (e: Exception) { "לא הצלחתי לקרוא את רשימת הריפוזיטוריז." }
}

// קריאת קובץ מריפו (repo = owner/name, path = נתיב הקובץ)
fun githubReadFile(token: String, repo: String, path: String): String {
    needToken(token)?.let { return it }
    if (repo.isBlank() || path.isBlank()) return "צריך שם ריפו (owner/name) ונתיב קובץ."
    val raw = ghGet("$GH_API/repos/$repo/contents/$path", token) ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val o = JSONObject(raw)
        val content = o.optString("content", "").replace("\n", "")
        if (content.isBlank()) return "הקובץ ריק או שזו תיקייה."
        val decoded = String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8)
        "תוכן $path מתוך $repo:\n\n" + decoded.take(9000)
    } catch (e: Exception) { "לא הצלחתי לקרוא את הקובץ (ייתכן שזו תיקייה או קובץ בינארי)." }
}

// קומיטים אחרונים
fun githubCommits(token: String, repo: String): String {
    needToken(token)?.let { return it }
    if (repo.isBlank()) return "צריך שם ריפו (owner/name)."
    val raw = ghGet("$GH_API/repos/$repo/commits?per_page=10", token) ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val arr = JSONArray(raw)
        if (arr.length() == 0) return "אין קומיטים."
        val sb = StringBuilder("קומיטים אחרונים ב-$repo:\n")
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i).optJSONObject("commit")
            val msg = c?.optString("message", "")?.lineSequence()?.firstOrNull() ?: ""
            val author = c?.optJSONObject("author")?.optString("name", "") ?: ""
            sb.append("• ").append(msg).append(if (author.isNotBlank()) " ($author)" else "").append("\n")
        }
        sb.toString().trim()
    } catch (e: Exception) { "לא הצלחתי לקרוא את הקומיטים." }
}

// issues פתוחים
fun githubIssues(token: String, repo: String): String {
    needToken(token)?.let { return it }
    if (repo.isBlank()) return "צריך שם ריפו (owner/name)."
    val raw = ghGet("$GH_API/repos/$repo/issues?per_page=15&state=open", token) ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val arr = JSONArray(raw)
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { !it.has("pull_request") }
        if (items.isEmpty()) return "אין issues פתוחים ב-$repo."
        val sb = StringBuilder("Issues פתוחים ב-$repo:\n")
        for (o in items) sb.append("• #").append(o.optInt("number")).append(" ").append(o.optString("title")).append("\n")
        sb.toString().trim()
    } catch (e: Exception) { "לא הצלחתי לקרוא את ה-issues." }
}

// חיפוש ריפוזיטוריז
fun githubSearch(token: String, query: String): String {
    needToken(token)?.let { return it }
    if (query.isBlank()) return "צריך מה לחפש."
    val raw = ghGet("$GH_API/search/repositories?per_page=10&q=" + java.net.URLEncoder.encode(query, "UTF-8"), token)
        ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val arr = JSONObject(raw).optJSONArray("items") ?: return "אין תוצאות."
        if (arr.length() == 0) return "אין תוצאות לחיפוש \"$query\"."
        val sb = StringBuilder("תוצאות חיפוש ב-GitHub עבור \"$query\":\n")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            sb.append("• ").append(o.optString("full_name")).append(" ⭐").append(o.optInt("stargazers_count")).append("\n")
        }
        sb.toString().trim()
    } catch (e: Exception) { "החיפוש נכשל." }
}

// פתיחת issue חדש (כתיבה - דורש אישור)
fun githubCreateIssue(token: String, repo: String, title: String, body: String): String {
    needToken(token)?.let { return it }
    if (repo.isBlank() || title.isBlank()) return "צריך שם ריפו (owner/name) וכותרת ל-issue."
    val payload = JSONObject().put("title", title).put("body", body)
    val raw = ghSend("$GH_API/repos/$repo/issues", token, "POST", payload) ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val o = JSONObject(raw)
        "פתחתי issue חדש: #" + o.optInt("number") + " \"" + o.optString("title") + "\"\n" + o.optString("html_url")
    } catch (e: Exception) { "ה-issue אולי נפתח, אך לא הצלחתי לקרוא את התשובה." }
}

// יצירה/עדכון של קובץ (קומיט) - כתיבה, דורש אישור
fun githubWriteFile(token: String, repo: String, path: String, content: String, message: String): String {
    needToken(token)?.let { return it }
    if (repo.isBlank() || path.isBlank()) return "צריך שם ריפו (owner/name) ונתיב קובץ."
    // בודקים אם הקובץ קיים כדי לקבל sha (נדרש לעדכון)
    var sha: String? = null
    val existing = ghGet("$GH_API/repos/$repo/contents/$path", token)
    if (existing != null && !existing.startsWith("שגיאה")) {
        try { sha = JSONObject(existing).optString("sha", "").ifBlank { null } } catch (e: Exception) {}
    }
    val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    val payload = JSONObject()
        .put("message", message.ifBlank { "Update $path via Mami" })
        .put("content", b64)
    if (sha != null) payload.put("sha", sha)
    val raw = ghSend("$GH_API/repos/$repo/contents/$path", token, "PUT", payload) ?: return "לא הצלחתי להתחבר ל-GitHub."
    if (raw.startsWith("שגיאה")) return raw
    return try {
        val o = JSONObject(raw)
        val link = o.optJSONObject("content")?.optString("html_url", "") ?: ""
        (if (sha != null) "עדכנתי את הקובץ $path ב-$repo" else "יצרתי את הקובץ $path ב-$repo") +
            (if (link.isNotBlank()) "\n$link" else "")
    } catch (e: Exception) { "הקובץ אולי נשמר, אך לא הצלחתי לקרוא את התשובה." }
}
