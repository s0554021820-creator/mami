package com.mami.app

// כותרות חדשות דרך ה-RSS הציבורי של Google News (עברית/ישראל).
// בלי מפתח API. מחזיר כותרות עדכניות מקובצות לפי תחום, או null בכישלון.

private fun newsFeed(url: String, max: Int): List<String> {
    return try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        if (conn.responseCode !in 200..299) { conn.disconnect(); return emptyList() }
        val xml = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val items = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).toList()
        val out = ArrayList<String>()
        for (it in items) {
            val body = it.groupValues[1]
            val t = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                .find(body)?.groupValues?.get(1) ?: continue
            val clean = t.replace("<![CDATA[", "").replace("]]>", "")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&#34;", "\"").replace("&apos;", "'")
                .replace(Regex("<[^>]+>"), "").trim()
            if (clean.isNotBlank()) out.add(clean)
            if (out.size >= max) break
        }
        out
    } catch (e: Exception) {
        emptyList()
    }
}

private fun topicUrl(topic: String): String =
    "https://news.google.com/rss/headlines/section/topic/$topic?hl=he&gl=IL&ceid=IL:he"

fun fetchHeadlines(topic: String, max: Int = 7): String? {
    return try {
        // נושא ספציפי: חיפוש ממוקד עם יותר כותרות כדי לתת ל-Lion חומר לסיכום עשיר.
        if (topic.isNotBlank()) {
            val url = "https://news.google.com/rss/search?q=" +
                java.net.URLEncoder.encode(topic, "UTF-8") + "&hl=he&gl=IL&ceid=IL:he"
            val titles = newsFeed(url, 14)
            if (titles.isEmpty()) return null
            return "כותרות בנושא \"$topic\" (מקור: Google News, מהחדש לישן):\n" +
                titles.joinToString("\n") { "• " + it } +
                "\n\nהנחיה: בני סיכום עשיר ומסודר בעברית - פתחי במשפט מסגרת, קבצי לפי תתי-נושאים אם יש, " +
                "צייני שמות מקורות כשרלוונטי, וסיימי בשאלה אם להרחיב על פרט מסוים."
        }

        // כותרות כלליות: אוספים ממספר תחומים כדי לבנות מבזק מסודר לפי מדורים (בסגנון מבזק חדשות מלא).
        val sections = listOf(
            "ישראל" to topicUrl("NATION"),
            "עולם" to topicUrl("WORLD"),
            "כלכלה ועסקים" to topicUrl("BUSINESS"),
            "טכנולוגיה" to topicUrl("TECHNOLOGY"),
            "ספורט" to topicUrl("SPORTS")
        )
        val sb = StringBuilder()
        sb.append("כותרות עדכניות מ-Google News, מקובצות לפי מדור (מהחדש לישן):\n")
        var any = false
        for ((label, url) in sections) {
            val titles = newsFeed(url, 6)
            if (titles.isEmpty()) continue
            any = true
            sb.append("\n### ").append(label).append("\n")
            sb.append(titles.joinToString("\n") { "• " + it })
            sb.append("\n")
        }
        if (!any) {
            // גיבוי: הפיד הראשי אם מדורי הנושאים לא נענו.
            val titles = newsFeed("https://news.google.com/rss?hl=he&gl=IL&ceid=IL:he", 12)
            if (titles.isEmpty()) return null
            sb.append("\n").append(titles.joinToString("\n") { "• " + it }).append("\n")
        }
        sb.append(
            "\nהנחיה ל-Lion: הגישי מבזק חדשות עשיר ומסודר בעברית, מחולק לכותרות-מדור " +
                "(פוליטיקה וממשל, ביטחון וחוץ, כלכלה, טכנולוגיה, ספורט ותרבות, בעולם - לפי מה שרלוונטי). " +
                "תחת כל מדור תני 2-4 שורות עם פירוט קצר, לא רק כותרת יבשה. אל תמציאי פרטים שלא מופיעים כאן. " +
                "סיימי בשאלה אם להתמקד או להרחיב על אחד הנושאים."
        )
        sb.toString()
    } catch (e: Exception) {
        null
    }
}
