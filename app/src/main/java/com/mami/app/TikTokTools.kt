package com.mami.app

// תמיכה בטיקטוק בלי מפתח API:
// 1. פתירת קישור מקוצר (vm.tiktok.com) לכתובת המלאה.
// 2. שליפת פרטי הסרטון דרך ה-oEmbed הציבורי של טיקטוק (כיתוב + שם היוצר + תמונה).
// טיקטוק לא חושפת תמלול מלא בלי מפתח, אז Lion מתארת לפי הכיתוב ומציעה לפתוח את הסרטון.

import org.json.JSONObject

// עוקב אחרי ההפניות כדי להפוך קישור מקוצר לכתובת הסרטון המלאה.
fun resolveTikTokUrl(url: String): String {
    return try {
        var current = url.trim()
        var hops = 0
        while (hops < 5) {
            val conn = java.net.URL(current).openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 12000
            conn.readTimeout = 12000
            conn.setRequestProperty("User-Agent", BROWSER_UA)
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location")
            conn.disconnect()
            if (code in 300..399 && !loc.isNullOrBlank()) {
                current = if (loc.startsWith("http")) loc else java.net.URL(java.net.URL(current), loc).toString()
                hops++
            } else break
        }
        // מנקים פרמטרי מעקב
        current.substringBefore("?").ifBlank { current }
    } catch (e: Exception) {
        url
    }
}

fun tiktokInfo(input: String): String {
    val raw = Regex("https?://\\S+").find(input)?.value ?: input.trim()
    if (!raw.startsWith("http")) {
        return "לא זיהיתי קישור טיקטוק תקין. שלח/י קישור שמתחיל ב-http."
    }
    val full = resolveTikTokUrl(raw)
    return try {
        val oembed = "https://www.tiktok.com/oembed?url=" +
            java.net.URLEncoder.encode(full, "UTF-8")
        val conn = java.net.URL(oembed).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 12000
        conn.readTimeout = 12000
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return "מצאתי את הסרטון אבל טיקטוק לא החזירה פרטים כרגע. אפשר לפתוח ולצפות: " + full
        }
        val txt = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val o = JSONObject(txt)
        val title = o.optString("title", "").trim()
        val author = o.optString("author_name", "").trim()
        val sb = StringBuilder("פרטי סרטון טיקטוק:\n")
        if (author.isNotBlank()) sb.append("יוצר: @").append(author).append("\n")
        if (title.isNotBlank()) sb.append("כיתוב/תיאור: ").append(title).append("\n")
        sb.append("קישור: ").append(full).append("\n")
        sb.append(
            "\nהנחיה ל-Lion: תארי בקצרה על מה הסרטון לפי הכיתוב והיוצר (בלי להמציא תוכן שלא כתוב), " +
                "והציעי לפתוח אותו לצפייה עם open_url על הקישור. שימי לב: אין תמלול מלא זמין מטיקטוק בלי מפתח."
        )
        sb.toString()
    } catch (e: Exception) {
        "מצאתי את הסרטון אבל לא הצלחתי לשלוף פרטים. אפשר לפתוח ולצפות: " + full
    }
}
