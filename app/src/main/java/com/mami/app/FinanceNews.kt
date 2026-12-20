package com.mami.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// כלי מודיעין שוק למשקיעים: חדשות פיננסיות, מה מדברים עליו ברשתות, ושערי קריפטו.
// כל אלה מספקים מידע גולמי שמאמי מצליבה ומנתחת - לא ייעוץ השקעות.

private fun finGet(urlStr: String, accept: String = ""): String? = try {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 15000
    conn.instanceFollowRedirects = true
    conn.setRequestProperty("User-Agent", BROWSER_UA)
    if (accept.isNotBlank()) conn.setRequestProperty("Accept", accept)
    if (conn.responseCode !in 200..299) { conn.disconnect(); null }
    else conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
} catch (e: Exception) { null }

// חדשות פיננסיות ממוקדות על חברה/מניה/סקטור, דרך Google News RSS (עם מועדי פרסום).
fun marketNews(topic: String, max: Int = 10): String? {
    if (topic.isBlank()) return "תגיד לי על איזו חברה/מניה/סקטור לחפש חדשות. לדוגמה: 'חדשות על אפל', 'חדשות על שבבים'."
    // מרחיב את השאילתה למיקוד פיננסי, ומושך גם מקורות באנגלית
    val q = "$topic (stock OR shares OR earnings OR מניה OR \"שוק ההון\")"
    val url = "https://news.google.com/rss/search?q=" + URLEncoder.encode(q, "UTF-8") + "&hl=en-US&gl=US&ceid=US:en"
    val xml = finGet(url) ?: return null
    val items = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).toList()
    if (items.isEmpty()) return "לא מצאתי חדשות פיננסיות עדכניות על \"$topic\"."
    val out = ArrayList<String>()
    for (it in items) {
        val block = it.groupValues[1]
        val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1) ?: continue
        val date = Regex("<pubDate>(.*?)</pubDate>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1) ?: ""
        val clean = title.replace("<![CDATA[", "").replace("]]>", "")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace(Regex("<[^>]+>"), "").trim()
        val shortDate = date.take(16)
        if (clean.isNotBlank()) out.add("• $clean" + (if (shortDate.isNotBlank()) "  ($shortDate)" else ""))
        if (out.size >= max) break
    }
    return "חדשות פיננסיות על \"$topic\":\n" + out.joinToString("\n") +
        "\n\n(נתח את הכותרות: סנטימנט חיובי/שלילי, אירועים מהותיים, והאם יש כאן עניין למשקיע. זה מידע, לא ייעוץ.)"
}

// מה מדברים עליו ברשתות/קבוצות המשקיעים - דרך Reddit (r/stocks, r/wallstreetbets וכו').
fun socialStocks(query: String, max: Int = 12): String? {
    val json = if (query.isBlank()) {
        finGet("https://www.reddit.com/r/stocks/hot.json?limit=$max")
    } else {
        finGet("https://www.reddit.com/search.json?q=" + URLEncoder.encode(query, "UTF-8") + "&sort=hot&limit=$max")
    } ?: return "לא הצלחתי לקרוא מהרשתות כרגע (ייתכן חסימה זמנית). נסה שוב עוד רגע."
    return try {
        val children = JSONObject(json).optJSONObject("data")?.optJSONArray("children")
            ?: return "לא מצאתי דיונים מתאימים."
        if (children.length() == 0) return "לא מצאתי דיונים מתאימים ברשתות על \"$query\"."
        val out = ArrayList<String>()
        for (i in 0 until children.length()) {
            val d = children.getJSONObject(i).optJSONObject("data") ?: continue
            val title = d.optString("title", "").trim()
            val sub = d.optString("subreddit_name_prefixed", "")
            val ups = d.optInt("ups", 0)
            val comments = d.optInt("num_comments", 0)
            if (title.isNotBlank()) out.add("• [$sub] $title  ($ups הצבעות, $comments תגובות)")
            if (out.size >= max) break
        }
        if (out.isEmpty()) "לא מצאתי דיונים מתאימים."
        else "מה מדברים עליו ברשת המשקיעים" + (if (query.isNotBlank()) " על \"$query\"" else "") + ":\n" +
            out.joinToString("\n") +
            "\n\n(שים לב: אלה דעות אנונימיות מהאינטרנט, לא מידע מאומת. זהה נושאים/מניות חוזרים וסנטימנט, אבל אל תסתמך על זה כעובדה.)"
    } catch (e: Exception) {
        "לא הצלחתי לפענח את הנתונים מהרשתות."
    }
}

// שער מטבע קריפטו עדכני דרך CoinGecko (בלי מפתח).
fun cryptoQuote(query: String): String? {
    val l = query.lowercase().trim()
    if (l.isBlank()) return "תגיד לי איזה מטבע קריפטו. לדוגמה: ביטקוין, אית'ריום, סולאנה."
    val id = when {
        l.contains("ביטקוין") || l.contains("bitcoin") || l.contains("btc") -> "bitcoin"
        l.contains("את'ר") || l.contains("אית'ר") || l.contains("אתריום") || l.contains("ethereum") || l.contains("eth") -> "ethereum"
        l.contains("סולאנה") || l.contains("solana") || l.contains("sol") -> "solana"
        l.contains("ריפל") || l.contains("xrp") || l.contains("ripple") -> "ripple"
        l.contains("קרדנו") || l.contains("cardano") || l.contains("ada") -> "cardano"
        l.contains("דוג") || l.contains("doge") -> "dogecoin"
        l.contains("בייננס") || l.contains("bnb") -> "binancecoin"
        l.contains("טון") || l.contains("toncoin") -> "the-open-network"
        else -> l.replace(" ", "-")
    }
    val json = finGet("https://api.coingecko.com/api/v3/simple/price?ids=$id&vs_currencies=usd,ils&include_24hr_change=true")
        ?: return "לא הצלחתי להביא שער קריפטו כרגע."
    return try {
        val o = JSONObject(json).optJSONObject(id)
            ?: return "לא זיהיתי את המטבע \"$query\". נסה שם מוכר כמו ביטקוין או אית'ריום."
        val usd = o.optDouble("usd", 0.0)
        val ils = o.optDouble("ils", 0.0)
        val change = o.optDouble("usd_24h_change", 0.0)
        val changeStr = (if (change >= 0) "+" else "") + String.format("%.2f", change) + "%"
        "$id:\n$${String.format("%,.2f", usd)} (₪${String.format("%,.2f", ils)})\nשינוי 24 שעות: $changeStr\n(מקור: CoinGecko. מידע, לא ייעוץ השקעות.)"
    } catch (e: Exception) {
        "לא הצלחתי לפענח את שער הקריפטו."
    }
}
