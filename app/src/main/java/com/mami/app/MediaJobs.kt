package com.mami.app

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// ============================================================================
// סרטונים: מתחילים רק אחרי "אישור" בכרטיס (MamiScreen.runOne → start), ואז האפליקציה
// בודקת התקדמות ברקע ומוסיפה הודעה לצ'אט כשהסרטון מוכן או נכשל (עם קוד).
// עבודות פתוחות נשמרות ב-prefs, כך שאם האפליקציה נסגרה - הבדיקה ממשיכה בפתיחה הבאה.
// הכול כאן ולא בתוך MamiScreen, כדי לא להגדיל את הפונקציה הענקית (VerifyError).
// ============================================================================
object MediaJobs {
    private const val KEY = "media_pending_jobs"
    val tick = androidx.compose.runtime.mutableIntStateOf(0)

    private fun pending(p: SharedPreferences): List<String> = try {
        val a = JSONArray(p.getString(KEY, "[]")); List(a.length()) { a.getString(it) }
    } catch (e: Exception) { emptyList() }

    private fun save(p: SharedPreferences, ids: List<String>) =
        p.edit().putString(KEY, JSONArray(ids.distinct().takeLast(10)).toString()).apply()

    private fun req(p: SharedPreferences, path: String, body: JSONObject?): Pair<Int, JSONObject?> {
        val base = normBase(effectiveServerUrl(p))
        if (base.isBlank()) return -1 to JSONObject().put("code", "server_url_missing")
        return try {
            val c = URL(base + path).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 70000
            effectiveServerToken(p).takeIf { it.isNotBlank() }?.let { c.setRequestProperty("X-App-Token", it) }
            c.setRequestProperty("X-Device-Id", stableDeviceId(p))
            if (body != null) {
                c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            code to (try { JSONObject(txt) } catch (e: Exception) { null })
        } catch (e: Exception) { -1 to JSONObject().put("code", "network_" + e.javaClass.simpleName) }
    }

    // אחרי אישור בכרטיס. מחזיר שורה קצרה לצ'אט.
    fun start(p: SharedPreferences, jobId: String, onText: (String) -> Unit) {
        Thread {
            val (http, o) = req(p, "/media/video/start", JSONObject().put("id", jobId))
            val text = if (http in 200..299 && o?.optBoolean("ok") == true) {
                save(p, pending(p) + jobId)
                tick.intValue++
                "מייצרת סרטון… זה לוקח כמה דקות. אעדכן כאן כשהוא מוכן."
            } else {
                val code = o?.optString("code").orEmpty().ifBlank { if (http == 401) "app_token_rejected" else "http_$http" }
                "הסרטון לא התחיל (קוד: $code)." + hint(code)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { onText(text) }
        }.start()
    }

    fun hint(code: String): String = when (code) {
        "quota_exceeded" -> " נגמרה מכסת הסרטונים להיום."
        "media_busy" -> " יש כבר סרטון בהכנה, אפשר לבקש שוב כשהוא יסתיים."
        "media_rate_limited", "media_timeout", "media_network_error" -> " אפשר לכתוב \"נסי שוב\"."
        "approval_expired" -> " האישור פג, אפשר לבקש שוב."
        else -> ""
    }

    // בדיקת עבודות פתוחות כל 10 שניות, כל עוד יש כאלה.
    @Composable
    fun Effect(p: SharedPreferences, onText: (String) -> Unit) {
        LaunchedEffect(tick.intValue) {
            while (pending(p).isNotEmpty()) {
                for (id in pending(p)) {
                    val (_, o) = withContext(Dispatchers.IO) { req(p, "/media/job?id=$id", null) }
                    val st = o?.optString("status").orEmpty()
                    when {
                        st == "done" -> { save(p, pending(p) - id); onText("סרטון: מוכן\n" + o!!.optString("url")) }
                        st == "failed" || st == "expired" || o?.optString("code") == "job_not_found" -> {
                            save(p, pending(p) - id)
                            val code = o?.optString("code").orEmpty().ifBlank { st }
                            onText("הסרטון נכשל (קוד: $code)." + hint(code))
                        }
                    }
                }
                delay(10_000)
            }
        }
    }
}

// קישור לתמונה שמאמי יצרה (שורת "תמונה: ..." ואחריה כתובת /f/.../image.*) - לתצוגה מקדימה בבועה.
fun mediaImageUrl(text: String): String? =
    Regex("""https?://\S+/f/[a-z0-9]{20}/[^\s]+\.(png|jpe?g|webp)""").find(text)?.value
