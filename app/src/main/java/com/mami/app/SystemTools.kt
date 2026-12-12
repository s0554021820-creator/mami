package com.mami.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import kotlin.math.roundToInt

// ============================================================
// כלי מערכת: סוללה, פנס, אחסון, רשת, המרת יחידות, יצירת סיסמה.
// רובם אופליין לגמרי ומיידיים.
// ============================================================

// מצב הסוללה: אחוז + האם בטעינה.
fun batteryStatus(context: Context): String {
    return try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryIntent = context.registerReceiver(null, filter)
        val statusCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = statusCode == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusCode == BatteryManager.BATTERY_STATUS_FULL
        val full = statusCode == BatteryManager.BATTERY_STATUS_FULL
        val head = if (pct >= 0) "הסוללה על $pct%" else "מצב הסוללה"
        head + when {
            full -> " — טעונה במלואה 🔋"
            charging -> " — בטעינה ⚡"
            pct in 0..15 -> " — כדאי לטעון 🪫"
            else -> ""
        }
    } catch (e: Exception) {
        "לא הצלחתי לקרוא את מצב הסוללה."
    }
}

// מצב האחסון: פנוי מתוך סך הכל.
fun storageInfo(context: Context): String {
    return try {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes
        val free = stat.availableBytes
        val used = total - free
        fun gb(b: Long) = (b.toDouble() / (1024 * 1024 * 1024))
        val freeGb = gb(free)
        val totalGb = gb(total)
        val usedPct = if (total > 0) (used * 100 / total).toInt() else 0
        String.format("אחסון: %.1fGB פנויים מתוך %.1fGB (תפוס %d%%)", freeGb, totalGb, usedPct)
    } catch (e: Exception) {
        "לא הצלחתי לקרוא את מצב האחסון."
    }
}

// מצב הרשת: סוג החיבור ושם רשת ה-Wi-Fi אם יש.
fun networkInfo(context: Context): String {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return "אין כרגע חיבור לאינטרנט."
        val caps = cm.getNetworkCapabilities(net) ?: return "אין כרגע חיבור לאינטרנט."
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val wifi = context.applicationContext
                    .getSystemService(Context.WIFI_SERVICE) as WifiManager
                val ssid = try { wifi.connectionInfo.ssid?.trim('"') } catch (e: Exception) { null }
                if (!ssid.isNullOrBlank() && ssid != "<unknown ssid>")
                    "מחוברת ל-Wi-Fi: $ssid 📶"
                else "מחוברת ל-Wi-Fi 📶"
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "מחוברת לרשת סלולרית 📱"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "מחוברת בכבל רשת"
            else -> "מחוברת לאינטרנט"
        }
    } catch (e: Exception) {
        "לא הצלחתי לבדוק את מצב הרשת."
    }
}

// יצירת סיסמה חזקה. query יכול להכיל אורך (מספר).
fun generatePassword(query: String): String {
    val len = Regex("\\d+").find(query)?.value?.toIntOrNull()?.coerceIn(6, 64) ?: 16
    val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    val lower = "abcdefghijkmnopqrstuvwxyz"
    val digits = "23456789"
    val symbols = "!@#\$%^&*-_=+?"
    val all = upper + lower + digits + symbols
    val rnd = java.security.SecureRandom()
    val sb = StringBuilder()
    // לוודא שיש לפחות אחד מכל סוג
    sb.append(upper[rnd.nextInt(upper.length)])
    sb.append(lower[rnd.nextInt(lower.length)])
    sb.append(digits[rnd.nextInt(digits.length)])
    sb.append(symbols[rnd.nextInt(symbols.length)])
    while (sb.length < len) sb.append(all[rnd.nextInt(all.length)])
    val shuffled = sb.toList().shuffled(kotlin.random.Random(rnd.nextLong())).joinToString("")
    return "סיסמה חזקה ($len תווים):\n$shuffled\n\n(העתק ושמור במקום בטוח)"
}

// המרת יחידות אופליין: אורך, משקל, טמפרטורה, נפח, שטח, מהירות, זמן, דיגיטלי.
private data class UnitDef(val names: List<String>, val toBase: Double)

private val unitGroups: List<Pair<String, List<UnitDef>>> = listOf(
    "length" to listOf(
        UnitDef(listOf("mm", "מ\"מ", "מילימטר"), 0.001),
        UnitDef(listOf("cm", "ס\"מ", "סנטימטר"), 0.01),
        UnitDef(listOf("m", "מטר", "מ'"), 1.0),
        UnitDef(listOf("km", "ק\"מ", "קילומטר"), 1000.0),
        UnitDef(listOf("inch", "in", "אינץ'", "אינטש"), 0.0254),
        UnitDef(listOf("ft", "foot", "feet", "רגל"), 0.3048),
        UnitDef(listOf("mile", "miles", "מייל"), 1609.344),
        UnitDef(listOf("yard", "yd", "יארד"), 0.9144)
    ),
    "weight" to listOf(
        UnitDef(listOf("mg", "מ\"ג"), 0.001),
        UnitDef(listOf("g", "גרם"), 1.0),
        UnitDef(listOf("kg", "ק\"ג", "קילו", "קילוגרם"), 1000.0),
        UnitDef(listOf("ton", "טון"), 1_000_000.0),
        UnitDef(listOf("lb", "pound", "פאונד", "ליברה"), 453.592),
        UnitDef(listOf("oz", "ounce", "אונקיה"), 28.3495)
    ),
    "volume" to listOf(
        UnitDef(listOf("ml", "מ\"ל"), 0.001),
        UnitDef(listOf("l", "liter", "litre", "ליטר"), 1.0),
        UnitDef(listOf("gallon", "gal", "גלון"), 3.78541),
        UnitDef(listOf("cup", "כוס"), 0.236588)
    ),
    "speed" to listOf(
        UnitDef(listOf("kmh", "kph", "קמ\"ש"), 1.0),
        UnitDef(listOf("mph"), 1.609344),
        UnitDef(listOf("ms", "mps"), 3.6),
        UnitDef(listOf("knot", "knots", "קשר"), 1.852)
    )
)

fun convertUnits(query: String): String? {
    val q = query.lowercase().replace(",", "")
    val num = Regex("-?\\d+(\\.\\d+)?").find(q)?.value?.toDoubleOrNull() ?: return null

    // טמפרטורה - טיפול מיוחד
    val hasC = Regex("(?<!\\w)(c|celsius|צלזיוס|מעלות)(?!\\w)").containsMatchIn(q)
    val hasF = Regex("(?<!\\w)(f|fahrenheit|פרנהייט)(?!\\w)").containsMatchIn(q)
    if (hasC && hasF) {
        return if (q.indexOf("c").coerceAtLeast(q.indexOf("צלזיוס")) < q.indexOf("f").coerceAtLeast(q.indexOf("פרנהייט"))) {
            val r = num * 9 / 5 + 32
            String.format("%.1f°C = %.1f°F", num, r)
        } else {
            val r = (num - 32) * 5 / 9
            String.format("%.1f°F = %.1f°C", num, r)
        }
    }

    // מצא שתי יחידות מאותה קבוצה, לפי סדר הופעתן בטקסט (כדי לשמור על כיוון ההמרה)
    for ((_, defs) in unitGroups) {
        val found = ArrayList<Pair<Int, UnitDef>>() // (מיקום בטקסט, יחידה)
        for (d in defs) {
            var best = -1
            for (name in d.names) {
                val m = Regex("(?<![\\p{L}])" + Regex.escape(name.lowercase()) + "(?![\\p{L}])").find(q)
                if (m != null && (best < 0 || m.range.first < best)) best = m.range.first
            }
            if (best >= 0) found.add(Pair(best, d))
        }
        found.sortBy { it.first }
        if (found.size >= 2) {
            val from = found[0].second
            val to = found[1].second
            val result = num * from.toBase / to.toBase
            val r = if (result == result.roundToInt().toDouble()) result.roundToInt().toString()
            else String.format("%.3f", result).trimEnd('0').trimEnd('.')
            return "$num ${from.names[0]} = $r ${to.names[0]}"
        }
    }
    return null
}
