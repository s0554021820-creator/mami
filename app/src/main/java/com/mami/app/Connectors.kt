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
// הרשאה צרה וממוקדת - רק לתיקייה הנסתרת והפרטית של מאמי עצמה בדרייב של המשתמשת
// (appDataFolder), לא לכל הקבצים שלה. זה מה שמאפשר גיבוי/שחזור הגדרות ושיחות
// בלי לבקש גישה רחבה יותר ממה שבאמת צריך.
const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
// הרשאות חדשות: שליחת מייל (לא רק קריאה), הוספת אירועים ליומן (לא רק קריאה),
// וקריאת אנשי קשר של גוגל. חשוב: כל שינוי ברשימת ההרשאות האלה אומר שמשתמשת שכבר
// התחברה בעבר תצטרך להתחבר מחדש פעם אחת כדי לאשר את ההרשאות הנוספות.
const val GMAIL_SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send"
const val CALENDAR_EVENTS_SCOPE = "https://www.googleapis.com/auth/calendar.events"
const val CONTACTS_SCOPE = "https://www.googleapis.com/auth/contacts.readonly"
// הרשאת כתיבה ל-Drive מסוג drive.file: מאפשרת למאמי ליצור ולערוך רק קבצים
// שהיא עצמה יצרה - לא גישה לכל הקבצים של המשתמשת. כך "שמרי לדרייב" עובד בבטחה.
const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

fun googleSignInClient(context: Context): GoogleSignInClient {
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .requestScopes(
            Scope(DRIVE_SCOPE),
            Scope(GMAIL_SCOPE),
            Scope(CALENDAR_SCOPE),
            Scope(DRIVE_APPDATA_SCOPE),
            Scope(GMAIL_SEND_SCOPE),
            Scope(CALENDAR_EVENTS_SCOPE),
            Scope(CONTACTS_SCOPE),
            Scope(DRIVE_FILE_SCOPE)
        )
        .build()
    return GoogleSignIn.getClient(context, gso)
}

fun googleSignInIntent(context: Context): Intent = googleSignInClient(context).signInIntent

// התחברות קלה למסך הכניסה: מבקשת רק אימייל ופרופיל בסיסי (scope רגיל, בלי אימות
// גוגל) - כך שכל משתמש יכול להתחבר מיד. ההרשאות הכבדות (Drive/Gmail/יומן) מתבקשות
// בנפרד, רק כשהמשתמש מפעיל מחבר, דרך googleSignInClient.
fun googleLoginClient(context: Context): GoogleSignInClient {
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .build()
    return GoogleSignIn.getClient(context, gso)
}

fun googleLoginIntent(context: Context): Intent = googleLoginClient(context).signInIntent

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

// יוצרת קובץ טקסט חדש וגלוי בדרייב של המשתמשת (בשורש) ומחזירה קישור צפייה, או null.
// משתמשת בהרשאת drive.file - מאמי יכולה לגעת רק בקבצים שהיא יצרה.
fun driveCreateTextFile(token: String, name: String, content: String, mime: String = "text/plain"): String? {
    val fileName = if (name.isBlank()) "מאמי_${System.currentTimeMillis()}.txt" else name
    val boundary = "mami" + System.currentTimeMillis()
    val metaJson = JSONObject().put("name", fileName).toString()
    val body = buildString {
        append("--").append(boundary).append("\r\n")
        append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        append(metaJson).append("\r\n")
        append("--").append(boundary).append("\r\n")
        append("Content-Type: ").append(mime).append("; charset=UTF-8\r\n\r\n")
        append(content).append("\r\n")
        append("--").append(boundary).append("--")
    }
    val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=" + Uri.encode("id,name,webViewLink")
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        o.optString("webViewLink", "").ifBlank { o.optString("name", fileName) }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

// יוצר מסמך Google Docs אמיתי וניתן לעריכה (לא קובץ טקסט), ע"י העלאת הטקסט
// עם mimeType של מסמך גוגל - דרייב ממיר אותו אוטומטית למסמך. מחזיר קישור לצפייה/עריכה.
fun driveCreateGoogleDoc(token: String, name: String, content: String): String? {
    val fileName = if (name.isBlank()) "מאמי_${System.currentTimeMillis()}" else name
    val boundary = "mamidoc" + System.currentTimeMillis()
    val metaJson = JSONObject()
        .put("name", fileName)
        .put("mimeType", "application/vnd.google-apps.document")
        .toString()
    val body = buildString {
        append("--").append(boundary).append("\r\n")
        append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        append(metaJson).append("\r\n")
        append("--").append(boundary).append("\r\n")
        append("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
        append(content).append("\r\n")
        append("--").append(boundary).append("--")
    }
    val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=" +
        Uri.encode("id,name,webViewLink")
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(resp)
        o.optString("webViewLink", "").ifBlank { o.optString("name", fileName) }
    } catch (e: Exception) {
        null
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

// זמנים תפוסים ביומן בטווח נתון (freeBusy API) - מוחזרים כזוגות (התחלה, סיום)
// במילישניות. משמש לחישוב חלונות פנויים לקביעת פגישות.
fun calendarFreeBusy(token: String, timeMinIso: String, timeMaxIso: String): List<Pair<Long, Long>> {
    val reqBody = JSONObject()
        .put("timeMin", timeMinIso)
        .put("timeMax", timeMaxIso)
        .put("items", JSONArray().put(JSONObject().put("id", "primary")))
        .toString()
    val conn = URL("https://www.googleapis.com/calendar/v3/freeBusy").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.outputStream.use { it.write(reqBody.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return emptyList()
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val busy = JSONObject(body).optJSONObject("calendars")
            ?.optJSONObject("primary")?.optJSONArray("busy") ?: JSONArray()
        val out = ArrayList<Pair<Long, Long>>()
        for (i in 0 until busy.length()) {
            val o = busy.getJSONObject(i)
            try {
                val s = java.time.OffsetDateTime.parse(o.getString("start")).toInstant().toEpochMilli()
                val e = java.time.OffsetDateTime.parse(o.getString("end")).toInstant().toEpochMilli()
                out.add(s to e)
            } catch (e: Exception) {}
        }
        out.sortedBy { it.first }
    } catch (e: Exception) {
        emptyList()
    } finally {
        conn.disconnect()
    }
}

// מחשב חלונות פנויים בתוך חלון עבודה, בהינתן טווחי זמן תפוסים. מחזיר רשימת
// מחרוזות "HH:mm–HH:mm" של חלונות שאורכם לפחות durationMin דקות.
fun computeFreeSlots(
    windowStart: Long, windowEnd: Long,
    busy: List<Pair<Long, Long>>, durationMin: Int, zone: java.time.ZoneId
): List<String> {
    val durMs = durationMin * 60_000L
    val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    fun range(s: Long, e: Long): String =
        java.time.Instant.ofEpochMilli(s).atZone(zone).format(fmt) + "–" +
        java.time.Instant.ofEpochMilli(e).atZone(zone).format(fmt)
    // איחוד טווחים תפוסים חופפים
    val merged = ArrayList<Pair<Long, Long>>()
    for (b in busy.sortedBy { it.first }) {
        if (merged.isNotEmpty() && b.first <= merged.last().second) {
            val last = merged.removeAt(merged.size - 1)
            merged.add(last.first to maxOf(last.second, b.second))
        } else merged.add(b)
    }
    val out = ArrayList<String>()
    var cursor = windowStart
    for (b in merged) {
        val bs = b.first.coerceAtLeast(windowStart)
        val be = b.second.coerceAtMost(windowEnd)
        if (bs > cursor && bs - cursor >= durMs) out.add(range(cursor, bs))
        if (be > cursor) cursor = be
    }
    if (windowEnd - cursor >= durMs) out.add(range(cursor, windowEnd))
    return out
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

// מפענחת את גוף ההודעה המלא (text/plain, ואם אין אז HTML מנוקה) מתוך payload של Gmail.
private fun gmailDecodePart(part: JSONObject): String {
    val mime = part.optString("mimeType", "")
    val bodyData = part.optJSONObject("body")?.optString("data", "") ?: ""
    if (bodyData.isNotBlank() && (mime == "text/plain")) {
        return try {
            String(android.util.Base64.decode(bodyData, android.util.Base64.URL_SAFE), Charsets.UTF_8)
        } catch (e: Exception) { "" }
    }
    // חיפוש רקורסיבי בתוך parts
    val parts = part.optJSONArray("parts") ?: return run {
        // אם אין text/plain אבל יש HTML - ננקה תגיות
        if (bodyData.isNotBlank() && mime == "text/html") {
            try {
                val html = String(android.util.Base64.decode(bodyData, android.util.Base64.URL_SAFE), Charsets.UTF_8)
                html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
            } catch (e: Exception) { "" }
        } else ""
    }
    // קודם text/plain, אם אין אז HTML
    for (i in 0 until parts.length()) {
        val p = parts.getJSONObject(i)
        if (p.optString("mimeType") == "text/plain") {
            val t = gmailDecodePart(p)
            if (t.isNotBlank()) return t
        }
    }
    for (i in 0 until parts.length()) {
        val t = gmailDecodePart(parts.getJSONObject(i))
        if (t.isNotBlank()) return t
    }
    return ""
}

// קוראת את המייל המלא הראשון שמתאים לשאילתה (נושא + שולח + גוף מלא).
fun gmailReadFull(token: String, query: String, maxChars: Int = 8000): String? {
    val listUrl = "https://www.googleapis.com/gmail/v1/users/me/messages?maxResults=1" +
        (if (query.isNotBlank()) "&q=" + Uri.encode(query) else "")
    var conn = URL(listUrl).openConnection() as HttpURLConnection
    val id: String
    try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return null
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("messages") ?: return null
        if (arr.length() == 0) return ""
        id = arr.getJSONObject(0).getString("id")
    } catch (e: Exception) {
        return null
    } finally {
        conn.disconnect()
    }
    conn = URL("https://www.googleapis.com/gmail/v1/users/me/messages/$id?format=full").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return null
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val o = JSONObject(body)
        val payload = o.optJSONObject("payload") ?: return o.optString("snippet", "")
        val headers = payload.optJSONArray("headers") ?: JSONArray()
        var subject = ""; var from = ""; var date = ""
        for (i in 0 until headers.length()) {
            val h = headers.getJSONObject(i)
            when (h.optString("name")) {
                "Subject" -> subject = h.optString("value", "")
                "From" -> from = h.optString("value", "")
                "Date" -> date = h.optString("value", "")
            }
        }
        val text = gmailDecodePart(payload).ifBlank { o.optString("snippet", "") }
        buildString {
            append("מאת: ").append(from).append("\n")
            append("נושא: ").append(subject).append("\n")
            if (date.isNotBlank()) append("תאריך: ").append(date).append("\n")
            append("\n").append(text.take(maxChars))
        }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

// אירועי יומן ליום/טווח מסוים (ברירת מחדל: היום). dayIso בפורמט YYYY-MM-DD.
fun calendarEventsForDay(token: String, dayIso: String): List<CalendarEventEntry> {
    val zone = java.time.ZoneId.systemDefault()
    val day = try { java.time.LocalDate.parse(dayIso) } catch (e: Exception) { java.time.LocalDate.now() }
    val timeMin = day.atStartOfDay(zone).toOffsetDateTime().toString()
    val timeMax = day.plusDays(1).atStartOfDay(zone).toOffsetDateTime().toString()
    val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events?" +
        "timeMin=" + Uri.encode(timeMin) + "&timeMax=" + Uri.encode(timeMax) +
        "&maxResults=20&singleEvents=true&orderBy=startTime"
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

// שליחת מייל אמיתי דרך Gmail API (לא רק קריאה). בונה הודעת MIME פשוטה ומקודדת
// Base64url כמו שגוגל דורשת. זו פעולה בלתי הפיכה - נשלח בפועל ברגע שמאמי מחליטה
// לקרוא לפעולה הזו, בלי אישור נוסף במסך - חשוב לדעת את זה.
fun gmailSendMessage(token: String, to: String, subject: String, body: String): Boolean {
    val raw = buildString {
        append("To: ").append(to).append("\r\n")
        append("Subject: ").append(subject).append("\r\n")
        append("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
        append(body)
    }
    val encoded = android.util.Base64.encodeToString(
        raw.toByteArray(Charsets.UTF_8),
        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
    )
    val json = JSONObject().put("raw", encoded).toString()
    val conn = URL("https://www.googleapis.com/gmail/v1/users/me/messages/send").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        conn.responseCode in 200..299
    } catch (e: Exception) {
        false
    } finally {
        conn.disconnect()
    }
}

// יצירת אירוע אמיתי ביומן גוגל (לא רק קריאה). startIso חייב להיות תאריך+שעה מלאים
// (כמו "2026-12-15T10:00:00+02:00"); אם לא מועברת שעת סיום, נקבעת שעה אחת אוטומטית.
fun calendarCreateEvent(token: String, summary: String, startIso: String, endIso: String? = null): Boolean {
    val end = endIso ?: try {
        java.time.OffsetDateTime.parse(startIso).plusHours(1).toString()
    } catch (e: Exception) {
        startIso
    }
    val json = JSONObject()
        .put("summary", summary)
        .put("start", JSONObject().put("dateTime", startIso))
        .put("end", JSONObject().put("dateTime", end))
        .toString()
    val conn = URL("https://www.googleapis.com/calendar/v3/calendars/primary/events").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        conn.responseCode in 200..299
    } catch (e: Exception) {
        false
    } finally {
        conn.disconnect()
    }
}

data class GoogleContactEntry(val name: String, val phone: String, val email: String)

// מחפשת באנשי הקשר של חשבון גוגל (People API) לפי התאמת שם חלקית. טוענת עד 200
// אנשי קשר ומסננת בצד הלקוח - פשוט ואמין יותר מ"searchContacts" של גוגל, שדורש
// שלב "חימום" נפרד לפני שהוא מחזיר תוצאות טובות. שימו לב: אם חשבון הגוגל הזה כבר
// מסונכרן כברירת מחדל במכשיר, אנשי הקשר האלה כנראה כבר מופיעים גם באנשי הקשר
// הרגילים של הטלפון - זו תוספת שימושית בעיקר כשאין סנכרון כזה.
fun googleContactsSearch(token: String, query: String): List<GoogleContactEntry> {
    val url = "https://people.googleapis.com/v1/people/me/connections?personFields=" +
        Uri.encode("names,phoneNumbers,emailAddresses") + "&pageSize=200"
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return emptyList()
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("connections") ?: JSONArray()
        val q = query.trim()
        val out = ArrayList<GoogleContactEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optJSONArray("names")?.optJSONObject(0)?.optString("displayName", "") ?: ""
            if (q.isNotBlank() && !name.contains(q, ignoreCase = true)) continue
            val phone = o.optJSONArray("phoneNumbers")?.optJSONObject(0)?.optString("value", "") ?: ""
            val email = o.optJSONArray("emailAddresses")?.optJSONObject(0)?.optString("value", "") ?: ""
            if (name.isNotBlank()) out.add(GoogleContactEntry(name, phone, email))
        }
        out.take(10)
    } catch (e: Exception) {
        emptyList()
    } finally {
        conn.disconnect()
    }
}

// ============================================================
// גיבוי/שחזור הגדרות ושיחות דרך התיקייה הנסתרת של מאמי בדרייב (appDataFolder) -
// בלי שרת משלנו: כל חשבון גוגל מקבל עותק פרטי משלו, נסתר, שרק מאמי יכולה לגעת
// בו. הפעולה יזומה (כפתור "גיבוי"/"שחזור" בהגדרות) ולא אוטומטית, כדי שלא
// יידרס בטעות משהו חדש יותר בלי שהמשתמשת ביקשה.
// ============================================================

private const val BACKUP_FILE_NAME = "mami_backup.json"

private fun driveAppDataFindFileId(token: String, name: String): String? {
    val q = "name = '" + name.replace("'", " ") + "' and trashed = false"
    val url = "https://www.googleapis.com/drive/v3/files?q=" + Uri.encode(q) +
        "&spaces=appDataFolder&fields=" + Uri.encode("files(id,name)")
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return null
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("files") ?: JSONArray()
        if (arr.length() == 0) null else arr.getJSONObject(0).getString("id")
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

// שומרת (יוצרת או מעדכנת) קובץ גיבוי אחד בתיקייה הנסתרת. מחזירה true בהצלחה.
fun driveAppDataSave(token: String, content: String, name: String = BACKUP_FILE_NAME): Boolean {
    val existingId = driveAppDataFindFileId(token, name)
    val boundary = "mami" + System.currentTimeMillis()
    val metaJson = if (existingId == null) {
        JSONObject().put("name", name).put("parents", JSONArray().put("appDataFolder")).toString()
    } else {
        JSONObject().put("name", name).toString()
    }
    val body = buildString {
        append("--").append(boundary).append("\r\n")
        append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        append(metaJson).append("\r\n")
        append("--").append(boundary).append("\r\n")
        append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        append(content).append("\r\n")
        append("--").append(boundary).append("--")
    }
    val url = if (existingId == null) {
        "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
    } else {
        "https://www.googleapis.com/upload/drive/v3/files/" + existingId + "?uploadType=multipart"
    }
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = if (existingId == null) "POST" else "PATCH"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        conn.responseCode in 200..299
    } catch (e: Exception) {
        false
    } finally {
        conn.disconnect()
    }
}

// טוענת את תוכן קובץ הגיבוי מהתיקייה הנסתרת, או null אם אין גיבוי קודם / נכשל.
fun driveAppDataLoad(token: String, name: String = BACKUP_FILE_NAME): String? {
    val id = driveAppDataFindFileId(token, name) ?: return null
    val conn = URL("https://www.googleapis.com/drive/v3/files/" + id + "?alt=media").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode !in 200..299) return null
        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

// הופך SharedPreferences ל-JSON (מצד הגיבוי) וחזרה (מצד השחזור). keyFilter מאפשר
// להחריג דברים רגישים (כמו מפתחות API מוצפנים) מהגיבוי בענן.
fun prefsToJson(p: android.content.SharedPreferences, keyFilter: (String) -> Boolean = { true }): JSONObject {
    val o = JSONObject()
    for ((k, v) in p.all) {
        if (!keyFilter(k)) continue
        when (v) {
            is String -> o.put(k, v)
            is Boolean -> o.put(k, v)
            is Int -> o.put(k, v)
            is Long -> o.put(k, v)
            is Float -> o.put(k, v.toDouble())
            else -> {}
        }
    }
    return o
}

fun jsonToPrefs(p: android.content.SharedPreferences, o: JSONObject) {
    val editor = p.edit()
    val keys = o.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        when (val v = o.get(k)) {
            is String -> editor.putString(k, v)
            is Boolean -> editor.putBoolean(k, v)
            is Int -> editor.putInt(k, v)
            is Long -> editor.putLong(k, v)
            is Double -> editor.putFloat(k, v.toFloat())
            else -> {}
        }
    }
    editor.apply()
}

// מסננת מפתחות רגישים (מפתחות API, גם מוצפנים) כדי שלא יעלו לענן בטעות.
private val SAFE_PREF_KEY: (String) -> Boolean = { k ->
    !k.contains("key", ignoreCase = true) && !k.endsWith("_enc")
}

fun buildCloudBackup(prefs: android.content.SharedPreferences, dataPrefs: android.content.SharedPreferences): String {
    val root = JSONObject()
        .put("settings", prefsToJson(prefs, SAFE_PREF_KEY))
        .put("data", prefsToJson(dataPrefs, SAFE_PREF_KEY))
        .put("saved_at", System.currentTimeMillis())
    return root.toString()
}

fun restoreCloudBackup(
    prefs: android.content.SharedPreferences,
    dataPrefs: android.content.SharedPreferences,
    json: String
): Boolean {
    return try {
        val root = JSONObject(json)
        root.optJSONObject("settings")?.let { jsonToPrefs(prefs, it) }
        root.optJSONObject("data")?.let { jsonToPrefs(dataPrefs, it) }
        true
    } catch (e: Exception) {
        false
    }
}

// שחזור מלא שמזהה לבד לאיזה חשבון שייך הגיבוי, ושם את נתוני השיחות/זיכרון
// בקובץ ההעדפות הנכון של אותו חשבון. מחזיר את המייל של החשבון ששוחזר (או "").
fun restoreCloudBackupFull(context: Context, prefs: android.content.SharedPreferences, json: String): String? {
    return try {
        val root = JSONObject(json)
        val settings = root.optJSONObject("settings")
        settings?.let { jsonToPrefs(prefs, it) }
        val email = settings?.optString("account_email", "")?.trim() ?: ""
        val dataPrefs = if (email.isBlank()) prefs else context.getSharedPreferences(
            "mami_u_" + email.lowercase().filter { it.isLetterOrDigit() },
            Context.MODE_PRIVATE
        )
        root.optJSONObject("data")?.let { jsonToPrefs(dataPrefs, it) }
        email
    } catch (e: Exception) {
        null
    }
}
