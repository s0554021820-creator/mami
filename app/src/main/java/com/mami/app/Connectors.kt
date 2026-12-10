package com.mami.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

// ============================================================
// מחבר ל-Google Drive / Gmail / יומן גוגל (חיבור חיצוני).
// כדי שזה יעבוד בפועל, המשתמשת צריכה ליצור בעצמה פרויקט ב-Google Cloud
// Console, להפעיל שם את ה-API הרלוונטי (Drive/Gmail/Calendar), וליצור
// "מזהה OAuth מסוג Android" עם שם החבילה com.mami.app וה-SHA-1 של
// mami.keystore (זה תהליך חד-פעמי, דומה למה שעשינו עבור מפתח קלוד, אבל
// יותר מורכב). עד אז הקוד כאן מוכן ומחכה, אבל כפתור ההתחברות לא יצליח
// להתחבר בפועל כי גוגל לא תכיר את האפליקציה.
// ============================================================

const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
const val GMAIL_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
const val CALENDAR_SCOPE = "https://www.googleapis.com/auth/calendar.readonly"

fun googleSignInClient(context: Context): GoogleSignInClient {
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .requestScopes(Scope(DRIVE_SCOPE), Scope(GMAIL_SCOPE), Scope(CALENDAR_SCOPE))
        .build()
    return GoogleSignIn.getClient(context, gso)
}

fun googleSignInIntent(context: Context): Intent = googleSignInClient(context).signInIntent

fun googleAccountFromResult(intent: Intent?): GoogleSignInAccount? {
    return try {
        GoogleSignIn.getSignedInAccountFromIntent(intent)
            .getResult(com.google.android.gms.common.api.ApiException::class.java)
    } catch (e: Exception) {
        null
    }
}

fun googleSignedInAccount(context: Context): GoogleSignInAccount? {
    return GoogleSignIn.getLastSignedInAccount(context)
}

fun googleSignOut(context: Context) {
    try {
        googleSignInClient(context).signOut()
    } catch (e: Exception) {
    }
}

// חובה להריץ ברקע (לא בתהליך הראשי) - פונה לרשת.
fun googleAccessToken(context: Context, account: GoogleSignInAccount, scope: String): String? {
    val acc = account.account ?: return null
    return try {
        GoogleAuthUtil.getToken(context, acc, "oauth2:$scope")
    } catch (e: Exception) {
        null
    }
}

data class DriveFileEntry(val id: String, val name: String, val mime: String)

fun driveSearchFiles(token: String, query: String): List<DriveFileEntry> {
    val q = "name contains '" + query.replace("'", " ").replace("\\", " ") + "' and trashed = false"
    val url = "https://www.googleapis.com/drive/v3/files?q=" + Uri.encode(q) +
        "&pageSize=10&fields=" + Uri.encode("files(id,name,mimeType)")
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return emptyList()
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("files") ?: JSONArray()
        val out = ArrayList<DriveFileEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(DriveFileEntry(o.getString("id"), o.optString("name", ""), o.optString("mimeType", "")))
        }
        out
    } catch (e: Exception) {
        emptyList()
    } finally {
        conn.disconnect()
    }
}

// קוראת תוכן טקסטואלי של קובץ Drive. מסמכי Google (Docs/Sheets/Slides)
// עוברים ייצוא ל-text/plain או csv כי אי אפשר להוריד אותם ישירות.
fun driveReadFileText(token: String, file: DriveFileEntry, maxChars: Int = 20000): String {
    val exportMime = when (file.mime) {
        "application/vnd.google-apps.document" -> "text/plain"
        "application/vnd.google-apps.spreadsheet" -> "text/csv"
        "application/vnd.google-apps.presentation" -> "text/plain"
        else -> null
    }
    val url = if (exportMime != null) {
        "https://www.googleapis.com/drive/v3/files/" + file.id + "/export?mimeType=" + Uri.encode(exportMime)
    } else {
        "https://www.googleapis.com/drive/v3/files/" + file.id + "?alt=media"
    }
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return ""
        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.take(maxChars)
    } catch (e: Exception) {
        ""
    } finally {
        conn.disconnect()
    }
}

data class CalendarEventEntry(val summary: String, val start: String)

fun calendarUpcomingEvents(token: String, maxResults: Int = 10): List<CalendarEventEntry> {
    val now = java.time.Instant.now().toString()
    val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events?" +
        "timeMin=" + Uri.encode(now) + "&maxResults=$maxResults&singleEvents=true&orderBy=startTime"
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return emptyList()
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("items") ?: JSONArray()
        val out = ArrayList<CalendarEventEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val start = o.optJSONObject("start")?.let { it.optString("dateTime", it.optString("date", "")) } ?: ""
            out.add(CalendarEventEntry(o.optString("summary", "(ללא כותרת)"), start))
        }
        out
    } catch (e: Exception) {
        emptyList()
    } finally {
        conn.disconnect()
    }
}

data class GmailMessageEntry(val id: String, val snippet: String, val subject: String, val from: String)

fun gmailRecentMessages(token: String, query: String = "", maxResults: Int = 8): List<GmailMessageEntry> {
    val listUrl = "https://www.googleapis.com/gmail/v1/users/me/messages?maxResults=$maxResults" +
        (if (query.isNotBlank()) "&q=" + Uri.encode(query) else "")
    val ids = ArrayList<String>()
    var conn = URL(listUrl).openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return emptyList()
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("messages") ?: JSONArray()
        for (i in 0 until arr.length()) ids.add(arr.getJSONObject(i).getString("id"))
    } catch (e: Exception) {
        return emptyList()
    } finally {
        conn.disconnect()
    }
    val out = ArrayList<GmailMessageEntry>()
    for (id in ids) {
        val detailUrl = "https://www.googleapis.com/gmail/v1/users/me/messages/$id?format=metadata&metadataHeaders=Subject&metadataHeaders=From"
        conn = URL(detailUrl).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (conn.responseCode !in 200..299) continue
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body)
            val headers = o.optJSONObject("payload")?.optJSONArray("headers") ?: JSONArray()
            var subject = ""
            var from = ""
            for (i in 0 until headers.length()) {
                val h = headers.getJSONObject(i)
                when (h.optString("name")) {
                    "Subject" -> subject = h.optString("value", "")
                    "From" -> from = h.optString("value", "")
                }
            }
            out.add(GmailMessageEntry(id, o.optString("snippet", ""), subject, from))
        } catch (e: Exception) {
        } finally {
            conn.disconnect()
        }
    }
    return out
}
