package com.mami.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

// ============================================================
// מחולל גרפים - יוצר תמונת PNG של גרף (עמודות / קו / עוגה) מנתונים,
// בלי שום ספרייה חיצונית, רק Canvas של אנדרואיד. נשמר בתיקיית Documents/Mami.
//
// פורמט הנתונים ש-Lion מעבירה ב-text: שורה לכל נקודה, "תווית: ערך"
// (אפשר גם "תווית|ערך" או "תווית,ערך"). הסוג (kind): bar / line / pie.
// ============================================================

private val CHART_COLORS = intArrayOf(
    Color.parseColor("#5B6680"), Color.parseColor("#7E8AA6"),
    Color.parseColor("#A3B18A"), Color.parseColor("#C89B7B"),
    Color.parseColor("#8E7CC3"), Color.parseColor("#6FA8A0"),
    Color.parseColor("#D08C8C"), Color.parseColor("#B0A160"),
    Color.parseColor("#7C9CB3"), Color.parseColor("#9C8AA5")
)

private fun parseData(content: String): List<Pair<String, Double>> {
    val out = ArrayList<Pair<String, Double>>()
    for (raw in content.replace("\r\n", "\n").split("\n")) {
        val line = raw.trim()
        if (line.isBlank()) continue
        val sep = when {
            line.contains(":") -> ":"
            line.contains("|") -> "|"
            line.contains("\t") -> "\t"
            else -> ","
        }
        val idx = line.lastIndexOf(sep)
        if (idx <= 0) continue
        val label = line.substring(0, idx).trim()
        val valStr = line.substring(idx + 1).trim().replace(",", "").replace("%", "")
        val v = valStr.toDoubleOrNull() ?: continue
        out.add(label to v)
    }
    return out
}

fun createChart(context: Context, kind: String, title: String, content: String): File? {
    return try {
        val data = parseData(content)
        if (data.isEmpty()) return null

        val w = 1200
        val h = 800
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2E37"); textSize = 44f
            isFakeBoldText = true; textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4A4F5A"); textSize = 28f; textAlign = Paint.Align.CENTER
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2E37"); textSize = 26f; textAlign = Paint.Align.CENTER
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D0D3DA"); strokeWidth = 2f
        }

        if (title.isNotBlank()) c.drawText(title, w / 2f, 64f, titlePaint)

        val top = 110f
        val bottom = h - 120f
        val left = 100f
        val right = w - 60f

        val k = kind.lowercase().trim()
        when {
            k.contains("pie") || k.contains("עוג") || k.contains("circle") -> {
                val total = data.sumOf { max(0.0, it.second) }.let { if (it <= 0.0) 1.0 else it }
                val cx = w * 0.38f
                val cy = (top + bottom) / 2f
                val radius = min(cx - left, (bottom - top) / 2f) * 0.95f
                val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                var start = -90f
                val slice = Paint(Paint.ANTI_ALIAS_FLAG)
                for ((i, d) in data.withIndex()) {
                    val sweep = (max(0.0, d.second) / total * 360.0).toFloat()
                    slice.color = CHART_COLORS[i % CHART_COLORS.size]
                    c.drawArc(oval, start, sweep, true, slice)
                    start += sweep
                }
                // מקרא (legend) בצד ימין
                var ly = top + 10f
                val legend = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f; color = Color.parseColor("#2A2E37") }
                val box = Paint(Paint.ANTI_ALIAS_FLAG)
                val lx = cx + radius + 60f
                for ((i, d) in data.withIndex()) {
                    box.color = CHART_COLORS[i % CHART_COLORS.size]
                    c.drawRect(lx, ly - 22f, lx + 30f, ly + 8f, box)
                    val pct = (max(0.0, d.second) / total * 100.0)
                    c.drawText(d.first + "  " + chartFmt(d.second) + " (" + chartFmt(pct) + "%)", lx + 44f, ly + 4f, legend.also { it.textAlign = Paint.Align.LEFT })
                    ly += 48f
                }
            }
            k.contains("line") || k.contains("קו") -> {
                val maxV = data.maxOf { it.second }.let { if (it <= 0.0) 1.0 else it }
                c.drawLine(left, top, left, bottom, axisPaint)
                c.drawLine(left, bottom, right, bottom, axisPaint)
                val stepX = (right - left) / max(1, data.size - 1)
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = CHART_COLORS[0]; strokeWidth = 5f; style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                }
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CHART_COLORS[0] }
                val path = android.graphics.Path()
                for ((i, d) in data.withIndex()) {
                    val x = left + stepX * i
                    val y = bottom - ((d.second / maxV) * (bottom - top)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                c.drawPath(path, linePaint)
                for ((i, d) in data.withIndex()) {
                    val x = left + stepX * i
                    val y = bottom - ((d.second / maxV) * (bottom - top)).toFloat()
                    c.drawCircle(x, y, 8f, dot)
                    c.drawText(chartFmt(d.second), x, y - 18f, valPaint)
                    c.drawText(d.first, x, bottom + 40f, labelPaint)
                }
            }
            else -> { // bar
                val maxV = data.maxOf { it.second }.let { if (it <= 0.0) 1.0 else it }
                c.drawLine(left, top, left, bottom, axisPaint)
                c.drawLine(left, bottom, right, bottom, axisPaint)
                val n = data.size
                val slot = (right - left) / n
                val barW = slot * 0.6f
                val bar = Paint(Paint.ANTI_ALIAS_FLAG)
                for ((i, d) in data.withIndex()) {
                    val cx = left + slot * i + slot / 2f
                    val bh = ((max(0.0, d.second) / maxV) * (bottom - top)).toFloat()
                    val r = RectF(cx - barW / 2f, bottom - bh, cx + barW / 2f, bottom)
                    bar.color = CHART_COLORS[i % CHART_COLORS.size]
                    c.drawRoundRect(r, 8f, 8f, bar)
                    c.drawText(chartFmt(d.second), cx, bottom - bh - 14f, valPaint)
                    c.drawText(ellipsize(d.first, labelPaint, slot - 8f), cx, bottom + 40f, labelPaint)
                }
            }
        }

        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val safe = title.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }
            .trim().ifBlank { "chart" }
        val out = File(dir, safe + "_" + System.currentTimeMillis() + ".png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        try {
            MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
        } catch (e: Exception) {
        }
        out
    } catch (e: Exception) {
        null
    }
}

private fun chartFmt(v: Double): String {
    return if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format("%.1f", v)
}

private fun ellipsize(s: String, paint: Paint, maxW: Float): String {
    if (paint.measureText(s) <= maxW) return s
    var t = s
    while (t.length > 1 && paint.measureText(t + "…") > maxW) t = t.dropLast(1)
    return t + "…"
}
