package com.mami.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================
// יומן תקלות מקומי. נשאר *רק על הטלפון* (ב-SharedPreferences) ולא נשלח לשום מקום -
// כדי לשמור על הפרטיות. מטרתו: לראות *למה* משהו נכשל, במקום שגיאות שנבלעות בשקט
// ב-catch. כולל גם לכידת קריסות: אם מאמי קורסת, הסיבה נשמרת כאן כדי שאפשר יהיה
// לראות אותה אחר כך בהגדרות → "יומן תקלות".
// ============================================================
object MamiLog {
    private const val KEY = "mami_errlog"
    private const val MAX = 80
    @Volatile private var installed = false

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)

    @Synchronized
    fun e(ctx: Context, where: String, detail: String) {
        try {
            val p = prefs(ctx)
            val arr = try { JSONArray(p.getString(KEY, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
            val t = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date())
            val out = JSONArray()
            out.put("$t  [$where] " + detail.take(300))
            for (i in 0 until minOf(arr.length(), MAX - 1)) out.put(arr.optString(i))
            p.edit().putString(KEY, out.toString()).apply()
        } catch (e: Exception) {
            // תיעוד תקלה לעולם לא יפיל את האפליקציה.
        }
    }

    fun e(ctx: Context, where: String, t: Throwable) {
        val sw = java.io.StringWriter()
        t.printStackTrace(java.io.PrintWriter(sw))
        e(ctx, where, (t.message ?: t.javaClass.simpleName) + "\n" + sw.toString().take(1500))
    }

    fun recent(ctx: Context): List<String> {
        val arr = try { JSONArray(prefs(ctx).getString(KEY, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        return (0 until arr.length()).map { arr.optString(it) }
    }

    fun clear(ctx: Context) {
        try { prefs(ctx).edit().remove(KEY).apply() } catch (e: Exception) {}
    }

    // לכידת קריסות: שומר את סיבת הקריסה ליומן, ואז ממשיך להתנהגות הרגילה (המערכת
    // עדיין מציגה "האפליקציה נעצרה") - לא מסתיר קריסות, רק מתעד אותן כדי שתוכל לראות.
    fun installCrashHandler(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, ex ->
            try { e(app, "CRASH/" + thread.name, ex) } catch (t: Throwable) {}
            prev?.uncaughtException(thread, ex)
        }
    }
}
