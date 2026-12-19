package com.mami.app

// שליפת התמלול (כתוביות) של סרטון יוטיוב, כדי ש-Lion תוכל לסכם אותו.
// עובד בלי מפתח API: קורא את דף הצפייה, מאתר את כתובת הכתוביות ומוריד את הטקסט.
// שביר מעצם טבעו (תלוי במבנה הדף של יוטיוב) - מחזיר null כשלא מצליח.

private fun extractVideoId(url: String): String? {
    val patterns = listOf(
        Regex("[?&]v=([A-Za-z0-9_-]{11})"),
        Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
        Regex("youtube\\.com/shorts/([A-Za-z0-9_-]{11})"),
        Regex("youtube\\.com/embed/([A-Za-z0-9_-]{11})")
    )
    for (p in patterns) {
        val m = p.find(url)
        if (m != null) return m.groupValues[1]
    }
    // אולי הועבר מזהה בלבד
    if (Regex("^[A-Za-z0-9_-]{11}$").matches(url.trim())) return url.trim()
    return null
}

private fun httpGet(url: String, timeoutMs: Int = 15000): String? {
    return try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9,he;q=0.8")
        val code = conn.responseCode
        if (code !in 200..299) { conn.disconnect(); return null }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        text
    } catch (e: Exception) {
        null
    }
}

private fun decodeEntities(s: String): String =
    s.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&#0?10;", "\n")
        .replace(Regex("<[^>]+>"), " ")

// מחזיר את כתובת ה-baseUrl של מסלול הכתוביות הראשון, ומעדיף עברית/אנגלית.
private fun findCaptionUrl(pageHtml: String): String? {
    val idx = pageHtml.indexOf("\"captionTracks\":")
    if (idx < 0) return null
    val start = pageHtml.indexOf('[', idx)
    val end = pageHtml.indexOf(']', start)
    if (start < 0 || end < 0) return null
    val arr = pageHtml.substring(start, end + 1)
    val urls = Regex("\"baseUrl\":\"(.*?)\"").findAll(arr).map { it.groupValues[1] }.toList()
    if (urls.isEmpty()) return null
    val langs = Regex("\"languageCode\":\"(.*?)\"").findAll(arr).map { it.groupValues[1] }.toList()
    // העדפה: עברית, ואז אנגלית, אחרת הראשון
    val preferred = langs.indexOfFirst { it.startsWith("he") }
        .let { if (it >= 0) it else langs.indexOfFirst { l -> l.startsWith("en") } }
    val pick = if (preferred in urls.indices) urls[preferred] else urls[0]
    return pick.replace("\\u0026", "&").replace("\\/", "/")
}

fun youtubeTranscript(url: String, maxChars: Int = 8000): String? {
    val id = extractVideoId(url) ?: return null
    val page = httpGet("https://www.youtube.com/watch?v=$id&hl=en") ?: return null
    val capUrl = findCaptionUrl(page) ?: return null
    val xml = httpGet(capUrl) ?: return null
    val lines = Regex("<text[^>]*>(.*?)</text>", RegexOption.DOT_MATCHES_ALL)
        .findAll(xml)
        .map { decodeEntities(it.groupValues[1]).trim() }
        .filter { it.isNotBlank() }
        .toList()
    if (lines.isEmpty()) return null
    val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
        .find(page)?.groupValues?.get(1)?.let { decodeEntities(it).trim() } ?: ""
    val body = lines.joinToString(" ")
    return ((if (title.isNotBlank()) "כותרת הסרטון: $title\n\n" else "") +
        "תמלול:\n" + body).take(maxChars)
}
