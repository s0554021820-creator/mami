package com.mami.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// עדכון אוטומטי של מאמי: בודק אם יצאה גרסה חדשה ב-GitHub Releases (התג הקבוע
// "latest"), משווה את מספר הבנייה, ואם יש חדשה - מוריד את ה-APK ופותח את מתקין
// המערכת. ככה לא צריך לחפש ולהוריד ידנית בכל פעם - מאמי מביאה את העדכון לבד.
// (התקנה שקטה לגמרי, בלי שום לחיצה, אפשרית רק דרך חנות או הרשאת בעלים - לכן
//  אנדרואיד עדיין מבקש אישור "התקן" פעם אחת; הורדת העדכון עצמה אוטומטית.)
object Updater {
    private const val API =
        "https://api.github.com/repos/s0554021820-creator/mami/releases/tags/latest"
    private const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000 // פעם ב-6 שעות

    data class Info(val buildNumber: Int, val apkUrl: String, val notes: String)

    // בודק ברקע, ואם יש עדכון - מוריד ומתקין לבד בלי לשאול (כמו עדכון אוטומטי).
    // throttled לפעם ב-6 שעות (אלא אם force). אנדרואיד עדיין מציג מסך "התקן" פעם
    // אחת, כי התקנה שקטה לגמרי אפשרית רק דרך חנות/הרשאת בעלים - זו מגבלת מערכת.
    fun checkInBackground(activity: Activity, force: Boolean = false) {
        val prefs = activity.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_update_check", 0L)
        val now = System.currentTimeMillis()
        if (!force && now - last < CHECK_INTERVAL_MS) return
        // לא מתעדכנים לפני סיום מסך הפתיחה, וגם לא בבנייה מקומית/בדיקה (מספר בנייה 0).
        if (!force && (!prefs.getBoolean("onboarded", false) || BuildConfig.BUILD_NUMBER == 0)) return
        Thread {
            val info = fetchLatest() ?: return@Thread
            prefs.edit().putLong("last_update_check", now).apply()
            if (info.buildNumber <= BuildConfig.BUILD_NUMBER) return@Thread
            // עדכון אוטומטי: מודיעים בקצרה ומורידים+מתקינים לבד, בלי דיאלוג אישור.
            activity.runOnUiThread {
                try { Toast.makeText(activity, "מאמי מתעדכנת לגרסה חדשה…", Toast.LENGTH_SHORT).show() } catch (e: Exception) {}
            }
            downloadAndInstall(activity, info.apkUrl)
        }.start()
    }

    // מוריד את ה-APK ופותח את מתקין המערכת. מחזיר true אם הצליח להתחיל התקנה.
    fun downloadAndInstall(context: Context, apkUrl: String): Boolean {
        return try {
            // אנדרואיד 8+: חובה אישור חד-פעמי של "התקנת אפליקציות לא ידועות" למאמי,
            // אחרת ההתקנה פשוט לא מתחילה. אם אין - שולחים את המשתמש למסך האישור.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()) {
                try {
                    val si = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + context.packageName)
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(si)
                } catch (e: Exception) {}
                toast(context, "כדי שמאמי תתעדכן לבד, אשר/י למאמי 'התקנת אפליקציות לא ידועות', ואז העדכון יותקן בפעם הבאה.")
                return false
            }
            val bytes = downloadBytesCapped(apkUrl, 300L * 1024 * 1024) ?: run {
                toast(context, "לא הצלחתי להוריד את העדכון. נסה/י שוב מאוחר יותר.")
                return false
            }
            // כותבים לתיקיית האפליקציה עצמה - לא דורש הרשאת אחסון וניתן לכתוב תמיד
            // (כתיבה ל-Downloads הציבורי נכשלת באנדרואיד 10+ בלי "גישה לכל הקבצים").
            val dir = context.getExternalFilesDir(null) ?: context.cacheDir
            val f = File(dir, "mami_update.apk")
            f.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(i)
            true
        } catch (e: Exception) {
            toast(context, "ההורדה הצליחה, אך לא הצלחתי לפתוח את המתקין. נסה/י שוב מאוחר יותר.")
            false
        }
    }

    private fun fetchLatest(): Info? {
        return try {
            val conn = URL(API).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "MamiApp")
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(resp)
            val body = o.optString("body", "")
            val m = Regex("build:\\s*(\\d+)").find(body) ?: return null
            val buildNumber = m.groupValues[1].toIntOrNull() ?: return null
            val assets = o.optJSONArray("assets") ?: return null
            var apkUrl = ""
            for (idx in 0 until assets.length()) {
                val a = assets.getJSONObject(idx)
                if (a.optString("name").endsWith(".apk")) {
                    apkUrl = a.optString("browser_download_url"); break
                }
            }
            if (apkUrl.isBlank()) return null
            Info(buildNumber, apkUrl, body)
        } catch (e: Exception) {
            null
        }
    }

    private fun toast(context: Context, msg: String) {
        try {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {}
    }
}
