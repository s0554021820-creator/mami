package com.mami.app

// כותרות חדשות דרך ה-RSS הציבורי של Google News (עברית/ישראל).
// בלי מפתח API. מחזיר רשימת כותרות עדכניות, או null בכישלון.

fun fetchHeadlines(topic: String, max: Int = 7): String? {
    return try {
        val base = "https://news.google.com/rss"
        val url = if (topic.isBlank()) {
            "$base?hl=he&gl=IL&ceid=IL:he"
        } else {
            "$base/search?q=" + java.net.URLEncoder.encode(topic, "UTF-8") + "&hl=he&gl=IL&ceid=IL:he"
        }
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        if (conn.responseCode !in 200..299) { conn.disconnect(); return null }
        val xml = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        // כל פריט ב-RSS עטוף ב-<item>...<title>...</title>
        val items = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).toList()
        val titles = ArrayList<String>()
        for (it in items) {
            val t = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                .find(it.groupValues[1])?.groupValues?.get(1) ?: continue
            val clean = t.replace("<![CDATA[", "").replace("]]>", "")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace(Regex("<[^>]+>"), "").trim()
            if (clean.isNotBlank()) titles.add(clean)
            if (titles.size >= max) break
        }
        if (titles.isEmpty()) null
        else {
            val head = if (topic.isBlank()) "כותרות עדכניות:" else "כותרות בנושא \"$topic\":"
            head + "\n" + titles.joinToString("\n") { "• " + it }
        }
    } catch (e: Exception) {
        null
    }
}
