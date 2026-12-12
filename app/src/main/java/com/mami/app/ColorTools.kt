package com.mami.app

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

// חילוץ הצבעים הדומיננטיים מתמונה, כקודי HEX.
// דוגם רשת פיקסלים, מקבץ לדליים של 32 גוונים, ומחזיר את הנפוצים ביותר.

private fun hex(r: Int, g: Int, b: Int): String =
    String.format("#%02X%02X%02X", r, g, b)

fun dominantColors(bmp: Bitmap, count: Int = 5): List<Pair<String, Int>> {
    val buckets = HashMap<Int, IntArray>() // key -> [sumR, sumG, sumB, n]
    val step = 32
    val sample = try {
        Bitmap.createScaledBitmap(bmp, 80, 80, true)
    } catch (e: Exception) {
        bmp
    }
    val w = sample.width
    val h = sample.height
    for (y in 0 until h) {
        for (x in 0 until w) {
            val p = sample.getPixel(x, y)
            if (Color.alpha(p) < 128) continue
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            val key = (r / step) * 100 + (g / step) * 10 + (b / step)
            val arr = buckets.getOrPut(key) { IntArray(4) }
            arr[0] += r; arr[1] += g; arr[2] += b; arr[3] += 1
        }
    }
    val sorted = buckets.values.sortedByDescending { it[3] }
    val total = max(1, sorted.sumOf { it[3] })
    val out = ArrayList<Pair<String, Int>>()
    for (arr in sorted.take(count)) {
        val n = arr[3]
        val r = (arr[0] / n).coerceIn(0, 255)
        val g = (arr[1] / n).coerceIn(0, 255)
        val b = (arr[2] / n).coerceIn(0, 255)
        val pct = (n * 100 / total)
        out.add(Pair(hex(r, g, b), pct))
    }
    return out
}

fun dominantColorsText(bmp: Bitmap, count: Int = 5): String {
    val colors = dominantColors(bmp, count)
    if (colors.isEmpty()) return "לא הצלחתי לחלץ צבעים מהתמונה."
    return "הצבעים הדומיננטיים בתמונה:\n" +
        colors.joinToString("\n") { (hx, pct) -> "$hx — כ-$pct%" }
}
