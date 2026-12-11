package com.mami.app

import java.net.HttpURLConnection
import java.net.URL

// ============================================================
// בדיקת מהירות אינטרנט פשוטה: מורידה קובץ ומודדת את הקצב בפועל.
// לקרוא רק מ-thread רקע (חוסם על הרשת).
// ============================================================
fun runSpeedTest(): String {
    // קובץ בדיקה של Cloudflare (מהיר ואמין). מורידים עד ~8MB או עד 10 שניות.
    val url = "https://speed.cloudflare.com/__down?bytes=8000000"
    return try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 15000
        conn.requestMethod = "GET"
        conn.useCaches = false
        val start = System.nanoTime()
        var total = 0L
        conn.inputStream.use { input ->
            val buf = ByteArray(16384)
            val deadline = System.currentTimeMillis() + 10000
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (System.currentTimeMillis() > deadline) break
            }
        }
        conn.disconnect()
        val seconds = (System.nanoTime() - start) / 1_000_000_000.0
        if (total < 1000 || seconds <= 0.0) {
            "לא הצלחתי למדוד מהירות אינטרנט כרגע."
        } else {
            val mbps = (total * 8.0) / (seconds * 1_000_000.0)
            val mbStr = String.format(java.util.Locale("he"), "%.1f", mbps)
            val quality = when {
                mbps >= 50 -> "מהיר מאוד"
                mbps >= 20 -> "מהיר"
                mbps >= 5 -> "סביר"
                else -> "איטי"
            }
            "מהירות ההורדה שלך: כ-" + mbStr + " Mbps (" + quality + "). " +
                "נמדדה ע\"י הורדת " + (total / 1_000_000) + "MB."
        }
    } catch (e: Exception) {
        "לא הצלחתי למדוד מהירות אינטרנט (אולי אין חיבור כרגע)."
    }
}
