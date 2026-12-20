package com.mami.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

// ============================================================
// WidgetStore = מאמי "ממציאה" ווידג'טים למסך הבית לפי בקשה בצ'אט.
//
// איך זה עובד (ובכנות - מה אנדרואיד מאפשר):
// אי אפשר ליצור *סוג* ווידג'ט חדש בזמן ריצה - כל ווידג'ט חייב להיות מוגדר מראש.
// לכן יש ווידג'ט גמיש אחד ("לוח מאמי") שמאמי מציירת לתוכו *כל תוכן שתרצה* כתמונה:
// כותרת, שורות, צבע. אפשר להוסיף כמה עותקים, כל אחד עם "מפרט" (spec) משלו -
// פעולות שמאמי עשתה, יומן, תזכורות, הרגלים, או רשימה חופשית שהיא כותבת.
// התוכן מתרענן, והלחיצה על הווידג'ט פותחת את מאמי.
// ============================================================

object WidgetStore {

    private fun prefs(context: Context) =
        context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)

    // חנות הנתונים לפי החשבון (ל"פעולות") - בדיוק כמו באפליקציה.
    private fun dataPrefs(context: Context): android.content.SharedPreferences {
        val p = prefs(context)
        val email = p.getString("account_email", "") ?: ""
        return if (email.isBlank()) p
        else context.getSharedPreferences(
            "mami_u_" + email.lowercase().filter { it.isLetterOrDigit() },
            Context.MODE_PRIVATE
        )
    }

    // ---------- מפרט ווידג'ט ----------
    data class Spec(
        val id: String,
        val kind: String,      // actions | agenda | reminders | habits | custom
        val title: String,
        val color: Int,
        val lines: List<String>
    )

    private fun loadSpecsJson(context: Context): JSONArray =
        try { JSONArray(prefs(context).getString("widgets", "[]") ?: "[]") } catch (e: Exception) { JSONArray() }

    fun allSpecs(context: Context): List<Spec> {
        val arr = loadSpecsJson(context)
        val out = ArrayList<Spec>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val linesArr = o.optJSONArray("lines") ?: JSONArray()
            val lines = ArrayList<String>()
            for (j in 0 until linesArr.length()) lines.add(linesArr.optString(j))
            out.add(Spec(o.optString("id"), o.optString("kind", "custom"), o.optString("title"), o.optInt("color", defaultColor()), lines))
        }
        return out
    }

    private fun saveSpec(context: Context, spec: Spec) {
        val arr = loadSpecsJson(context)
        val out = JSONArray()
        var replaced = false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") == spec.id) { out.put(specToJson(spec)); replaced = true } else out.put(o)
        }
        if (!replaced) out.put(specToJson(spec))
        prefs(context).edit().putString("widgets", out.toString()).apply()
    }

    private fun specToJson(s: Spec) = JSONObject()
        .put("id", s.id).put("kind", s.kind).put("title", s.title).put("color", s.color)
        .put("lines", JSONArray().also { for (l in s.lines) it.put(l) })

    private fun specById(context: Context, id: String?): Spec? {
        if (id == null) return null
        return allSpecs(context).firstOrNull { it.id == id }
    }

    // ---------- קישור בין מופע-ווידג'ט (appWidgetId) למפרט ----------
    private fun bindMap(context: Context): JSONObject =
        try { JSONObject(prefs(context).getString("widget_bind", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }

    fun bindIfNeeded(context: Context, appWidgetId: Int) {
        val map = bindMap(context)
        if (map.has(appWidgetId.toString())) return
        val pending = prefs(context).getString("widget_pending", "") ?: ""
        val target = if (pending.isNotBlank()) pending else allSpecs(context).lastOrNull()?.id
        if (target != null) {
            map.put(appWidgetId.toString(), target)
            prefs(context).edit().putString("widget_bind", map.toString()).remove("widget_pending").apply()
        }
    }

    fun unbind(context: Context, appWidgetId: Int) {
        val map = bindMap(context)
        if (map.has(appWidgetId.toString())) {
            map.remove(appWidgetId.toString())
            prefs(context).edit().putString("widget_bind", map.toString()).apply()
        }
    }

    fun specForWidget(context: Context, appWidgetId: Int): Spec? {
        val map = bindMap(context)
        val id = map.optString(appWidgetId.toString(), "")
        return specById(context, id.ifBlank { null }) ?: allSpecs(context).lastOrNull()
    }

    // ---------- צבעים ----------
    private fun defaultColor() = Color.parseColor("#7C5CFF")
    private fun colorFor(hint: String): Int {
        val h = hint.trim().lowercase()
        return when {
            h.contains("blue") || h.contains("כחול") -> Color.parseColor("#2563EB")
            h.contains("green") || h.contains("ירוק") -> Color.parseColor("#16A34A")
            h.contains("purple") || h.contains("סגול") || h.contains("violet") -> Color.parseColor("#7C5CFF")
            h.contains("red") || h.contains("אדום") -> Color.parseColor("#E5484D")
            h.contains("orange") || h.contains("כתום") -> Color.parseColor("#F59E0B")
            h.contains("pink") || h.contains("ורוד") -> Color.parseColor("#EC4899")
            h.contains("teal") || h.contains("תכלת") || h.contains("aqua") -> Color.parseColor("#14B8A6")
            else -> defaultColor()
        }
    }

    private fun kindOf(raw: String): String {
        val q = raw.lowercase()
        return when {
            q.contains("action") || q.contains("פעולות") || q.contains("עשית") || q.contains("עשתה") || q.contains("יומן פעילות") || q.contains("לוג") -> "actions"
            q.contains("agenda") || q.contains("calendar") || q.contains("יומן") || q.contains("אירוע") || q.contains("פגיש") -> "agenda"
            q.contains("remind") || q.contains("תזכור") -> "reminders"
            q.contains("habit") || q.contains("הרגל") -> "habits"
            else -> "custom"
        }
    }

    // ---------- חישוב התוכן החי לכל סוג ----------
    fun computeLines(context: Context, kind: String, custom: List<String>): List<String> = try {
        when (kind) {
            "actions" -> loadLog(dataPrefs(context)).take(6).ifEmpty { listOf("עדיין לא ביצעתי פעולות") }
            "reminders" -> loadReminders(prefs(context)).take(6).map {
                (if (it.time.isNotBlank()) it.time + " · " else "") + it.text
            }.ifEmpty { listOf("אין תזכורות") }
            "habits" -> {
                val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                loadHabits(context).take(6).map { h ->
                    val mark = if (h.done.contains(today)) "✓ " else "• "
                    mark + h.name + "  (רצף " + habitStreak(h) + ")"
                }.ifEmpty { listOf("אין הרגלים במעקב") }
            }
            "agenda" -> readAgenda(context).take(6).ifEmpty { listOf("אין אירועים קרובים") }
            else -> custom.ifEmpty { listOf("(ריק)") }
        }
    } catch (e: Exception) {
        custom.ifEmpty { listOf("—") }
    }

    // קריאת אירועי יומן קרובים (48 שעות). דורש הרשאת READ_CALENDAR.
    private fun readAgenda(context: Context): List<String> {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            return listOf("צריך הרשאת יומן - פתח/י את מאמי ואשר/י")
        val now = System.currentTimeMillis()
        val end = now + 48L * 60 * 60 * 1000
        val uri = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString()).appendPath(end.toString()).build()
        val cols = arrayOf(
            android.provider.CalendarContract.Instances.TITLE,
            android.provider.CalendarContract.Instances.BEGIN
        )
        val out = ArrayList<String>()
        try {
            context.contentResolver.query(uri, cols, null, null, android.provider.CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                val fmt = java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale("he"))
                while (c.moveToNext() && out.size < 8) {
                    val title = c.getString(0) ?: "(ללא כותרת)"
                    val begin = c.getLong(1)
                    out.add(fmt.format(java.util.Date(begin)) + "  " + title)
                }
            }
        } catch (e: Exception) {}
        return out
    }

    // ---------- יצירה מתוך פעולת צ'אט ----------
    fun createFromAction(context: Context, a: MamiAction): String {
        val kind = kindOf((a.query + " " + a.text).trim())
        val color = colorFor(a.app)
        // ל-custom: השורה הראשונה = כותרת, השאר = פריטים.
        val customParts = a.text.split("\n", ";", "•", "|").map { it.trim() }.filter { it.isNotBlank() }
        val custom = if (kind == "custom" && customParts.size > 1) customParts.drop(1) else emptyList()
        val title = (if (kind == "custom" && customParts.isNotEmpty()) customParts.first() else a.text).ifBlank {
            when (kind) {
                "actions" -> "הפעולות של מאמי"
                "agenda" -> "היומן שלי"
                "reminders" -> "תזכורות"
                "habits" -> "הרגלים"
                else -> "מאמי"
            }
        }.take(40)
        val lines = computeLines(context, kind, custom)
        val spec = Spec("w" + System.currentTimeMillis(), kind, title, color, lines)
        saveSpec(context, spec)
        prefs(context).edit().putString("widget_pending", spec.id).apply()
        refreshAll(context)

        // מבקשים מהמשתמש להוסיף את הווידג'ט למסך הבית (פופ-אפ של המערכת).
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val awm = context.getSystemService(AppWidgetManager::class.java)
                val provider = ComponentName(context, MamiBoardWidget::class.java)
                if (awm != null && awm.isRequestPinAppWidgetSupported) {
                    awm.requestPinAppWidget(provider, null, null)
                    return "יצרתי ווידג'ט \"" + title + "\" ✅ אשר/י את ההוספה למסך הבית בחלון שקפץ. (אם כבר יש ווידג'ט של מאמי על המסך - הוא יתעדכן לזה.)"
                }
            } catch (e: Exception) {}
        }
        return "יצרתי ווידג'ט \"" + title + "\" ✅ כדי להוסיף אותו: לחיצה ארוכה על מסך הבית → ווידג'טים → מאמי (לוח מאמי)."
    }

    // ---------- רענון וציור ----------
    fun refreshAll(context: Context) {
        try {
            // מרעננים את התוכן השמור של כל מפרט (למקרה שהמקור השתנה).
            for (s in allSpecs(context)) {
                val fresh = computeLines(context, s.kind, s.lines)
                saveSpec(context, s.copy(lines = fresh))
            }
            val awm = AppWidgetManager.getInstance(context)
            val ids = awm.getAppWidgetIds(ComponentName(context, MamiBoardWidget::class.java))
            if (ids != null && ids.isNotEmpty()) MamiBoardWidget().onUpdate(context, awm, ids)
        } catch (e: Exception) {}
    }

    fun renderBitmap(context: Context, spec: Spec, wPx: Int, hPx: Int): Bitmap {
        val w = wPx.coerceIn(200, 1200)
        val h = hPx.coerceIn(200, 1200)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val pad = w * 0.08f

        // רקע כהה מעוגל
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#15141C") }
        val r = w * 0.09f
        cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, bg)

        // כותרת + נקודת צבע
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = spec.color }
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = w * 0.085f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val titleY = pad + titleP.textSize
        cv.drawText(ellipsize(spec.title, titleP, w - pad * 2 - w * 0.08f), w - pad, titleY, titleP)
        cv.drawCircle(pad + w * 0.03f, titleY - titleP.textSize * 0.35f, w * 0.03f, dot)

        // קו מפריד דק
        val sep = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2A2833"); strokeWidth = w * 0.004f }
        val sepY = titleY + w * 0.05f
        cv.drawLine(pad, sepY, w - pad, sepY, sep)

        // שורות תוכן
        val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D7D5E0")
            textSize = w * 0.058f
            textAlign = Paint.Align.RIGHT
        }
        val lh = lineP.textSize * 1.55f
        var y = sepY + lh
        val maxLines = ((h - sepY - pad) / lh).toInt().coerceIn(1, 8)
        for (line in spec.lines.take(maxLines)) {
            cv.drawText(ellipsize(line, lineP, w - pad * 2), w - pad, y, lineP)
            y += lh
        }

        return bmp
    }

    private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var t = text
        while (t.length > 1 && paint.measureText(t + "…") > maxW) t = t.substring(0, t.length - 1)
        return t + "…"
    }

    fun openIntent(context: Context, appWidgetId: Int): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
}
