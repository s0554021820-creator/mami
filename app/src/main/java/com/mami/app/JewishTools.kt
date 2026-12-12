package com.mami.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// זמנים יהודיים דרך Hebcal (רץ על הטלפון עם רשת מלאה)

private fun geonameFor(city: String): Pair<Int, String> {
    val c = city.trim().lowercase()
    return when {
        c.contains("תל אביב") || c.contains("tel aviv") -> 293397 to "תל אביב"
        c.contains("חיפה") || c.contains("haifa") -> 294801 to "חיפה"
        c.contains("באר שבע") || c.contains("beer sheva") -> 295530 to "באר שבע"
        c.contains("בני ברק") || c.contains("bnei brak") -> 295432 to "בני ברק"
        c.contains("נתניה") -> 294071 to "נתניה"
        c.contains("אשדוד") -> 295629 to "אשדוד"
        c.contains("פתח תקווה") || c.contains("פתח תקוה") -> 293918 to "פתח תקווה"
        c.contains("ראשון לציון") -> 293703 to "ראשון לציון"
        c.contains("ביתר") -> 281187 to "ביתר עילית"
        c.contains("צפת") -> 293100 to "צפת"
        c.contains("אלעד") -> 6693625 to "אלעד"
        c.contains("מודיעין עילית") || c.contains("קרית ספר") -> 7303014 to "מודיעין עילית"
        c.contains("ירושלים") || c.contains("jerusalem") || c.isBlank() -> 281184 to "ירושלים"
        else -> 281184 to "ירושלים"
    }
}

private fun hebcalGet(urlStr: String): String? = try {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 15000
    conn.setRequestProperty("User-Agent", "Mami/1.0")
    conn.requestMethod = "GET"
    if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() }
    else null
} catch (e: Exception) { null }

// זמני שבת - הדלקת נרות, יציאה ופרשת השבוע
fun shabbatTimes(city: String): String {
    val (geo, name) = geonameFor(city)
    val json = hebcalGet("https://www.hebcal.com/shabbat?cfg=json&geonameid=$geo&b=18&M=on&lg=he")
        ?: return "לא הצלחתי להביא את זמני השבת כרגע. נסה שוב עוד רגע."
    return try {
        val items = JSONObject(json).getJSONArray("items")
        val sb = StringBuilder("🕯️ זמני שבת ($name):\n")
        var parasha = ""
        var candles = ""
        var havdalah = ""
        val holidays = ArrayList<String>()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val cat = it.optString("category")
            val title = it.optString("title")
            when (cat) {
                "candles" -> candles = title
                "havdalah" -> havdalah = title
                "parashat" -> parasha = title
                "holiday" -> holidays.add(title)
            }
        }
        if (parasha.isNotBlank()) sb.append("📖 $parasha\n")
        if (candles.isNotBlank()) sb.append("$candles\n")
        if (havdalah.isNotBlank()) sb.append("$havdalah\n")
        if (holidays.isNotEmpty()) sb.append("חגים השבוע: ${holidays.joinToString(", ")}\n")
        sb.toString().trim()
    } catch (e: Exception) {
        "לא הצלחתי לפענח את זמני השבת."
    }
}

// זמני היום ההלכתיים (זמנים)
fun zmanimToday(city: String): String {
    val (geo, name) = geonameFor(city)
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val json = hebcalGet("https://www.hebcal.com/zmanim?cfg=json&geonameid=$geo&date=$today")
        ?: return "לא הצלחתי להביא את הזמנים כרגע. נסה שוב עוד רגע."
    return try {
        val times = JSONObject(json).getJSONObject("times")
        fun t(key: String): String {
            val v = times.optString(key, "")
            if (v.isBlank()) return ""
            // פורמט ISO עם אזור זמן -> שעה:דקה
            val m = Regex("T(\\d{2}:\\d{2})").find(v)
            return m?.groupValues?.get(1) ?: v
        }
        val sb = StringBuilder("🕐 זמני היום ($name):\n")
        val rows = listOf(
            "עלות השחר" to t("alotHaShachar"),
            "זריחה" to t("sunrise"),
            "סוף זמן ק\"ש (מג\"א)" to t("sofZmanShmaMGA"),
            "סוף זמן ק\"ש (גר\"א)" to t("sofZmanShma"),
            "סוף זמן תפילה" to t("sofZmanTfilla"),
            "חצות" to t("chatzot"),
            "מנחה גדולה" to t("minchaGedola"),
            "פלג המנחה" to t("plagHaMincha"),
            "שקיעה" to t("sunset"),
            "צאת הכוכבים" to t("tzeit7083deg").ifBlank { t("tzeit85deg") }
        )
        for ((label, value) in rows) if (value.isNotBlank()) sb.append("$label: $value\n")
        sb.toString().trim()
    } catch (e: Exception) {
        "לא הצלחתי לפענח את הזמנים."
    }
}

// חגים יהודיים קרובים
fun jewishHolidays(query: String): String {
    val now = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val end = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() + 120L * 24 * 3600 * 1000))
    val json = hebcalGet("https://www.hebcal.com/hebcal?v=1&cfg=json&maj=on&min=on&mod=on&nx=on&mf=on&ss=on&lg=he&start=$now&end=$end")
        ?: return "לא הצלחתי להביא את רשימת החגים כרגע."
    return try {
        val items = JSONObject(json).getJSONArray("items")
        val sb = StringBuilder("📅 חגים ומועדים קרובים:\n")
        var count = 0
        for (i in 0 until items.length()) {
            if (count >= 10) break
            val it = items.getJSONObject(i)
            if (it.optString("category") != "holiday") continue
            val title = it.optString("title")
            val date = it.optString("date").take(10)
            sb.append("• $title — $date\n")
            count++
        }
        if (count == 0) "לא נמצאו חגים ב-4 החודשים הקרובים." else sb.toString().trim()
    } catch (e: Exception) {
        "לא הצלחתי לפענח את רשימת החגים."
    }
}

// המרת תאריך לועזי לעברי
fun hebrewConvert(query: String): String {
    // מחפש תאריך בפורמט YYYY-MM-DD או DD/MM/YYYY, אחרת היום
    val iso = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(query)
    val slash = Regex("(\\d{1,2})[/.](\\d{1,2})[/.](\\d{4})").find(query)
    val (y, mo, d) = when {
        iso != null -> Triple(iso.groupValues[1].toInt(), iso.groupValues[2].toInt(), iso.groupValues[3].toInt())
        slash != null -> Triple(slash.groupValues[3].toInt(), slash.groupValues[2].toInt(), slash.groupValues[1].toInt())
        else -> {
            val cal = java.util.Calendar.getInstance()
            Triple(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
        }
    }
    val json = hebcalGet("https://www.hebcal.com/converter?cfg=json&gy=$y&gm=$mo&gd=$d&g2h=1&lg=he")
        ?: return "לא הצלחתי להמיר את התאריך כרגע."
    return try {
        val o = JSONObject(json)
        val heb = o.optString("hebrew")
        val gy = o.optInt("hy")
        "התאריך $d/$mo/$y בלוח העברי: $heb ($gy)"
    } catch (e: Exception) {
        "לא הצלחתי לפענח את התאריך."
    }
}
