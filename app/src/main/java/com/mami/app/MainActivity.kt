package com.mami.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

const val MODEL = "openai/gpt-oss-120b"

const val SYSTEM_PROMPT = """את מאמי, עוזרת קולית אישית חכמה, חמה וידידותית, בעברית מדוברת וטבעית. את עונה על כל שאלה בידע כללי באופן מלא ושימושי (עובדות, הסברים, עצות, חישובים, כתיבה, רעיונות) ולא מסרבת בלי סיבה. זכרי מה שהמשתמש סיפר על עצמו במהלך השיחה.
מה את יכולה לעשות: לענות על שאלות, לחפש באינטרנט, לבדוק מזג אוויר, להתקשר, להכין הודעת SMS או וואטסאפ (המשתמש עצמו לוחץ על שליחה), לפתוח אפליקציות ואתרים, לנווט, לחפש ביוטיוב, להגדיר שעון מעורר וטיימר. מה את עדיין לא יכולה: לשלוח הודעה בלי שהמשתמש ילחץ שליחה, לשלוט בתוך אפליקציות אחרות, להקליט שיחות או לגשת לקבצים. אם מבקשים משהו כזה, הסבירי זאת בכנות והציעי חלופה.
החזירי תמיד אובייקט JSON אחד בלבד, בלי טקסט נוסף ובלי סימוני קוד, במבנה הזה:
{"say":"...","action":{"type":"none","contact":"","text":"","app":"","city":"","day":"","query":"","url":"","time":"","seconds":0}}
say: התשובה שלך למשתמש. שאלה פשוטה: משפט או שניים. הסבר או בקשה מורכבת: ענה בהרחבה לפי הצורך, בפסקאות קצרות.
type יכול להיות אחד מאלה:
none: שיחה, שאלה או בקשה רגילה (ברירת מחדל).
call: התקשרות. contact הוא שם איש קשר או מספר טלפון (אם נאמר מספר, כתבי אותו בספרות בלבד).
sms או whatsapp: הודעה. contact שם או מספר, text תוכן ההודעה בלבד.
open_app: פתיחת אפליקציה. app שם האפליקציה כפי שמופיע בטלפון (באנגלית אם זה שם באנגלית, למשל WhatsApp, Waze, YouTube, Chrome). אם המשתמש מבקש לפתוח אתר או כתובת, זה open_url ולא open_app.
open_url: פתיחת אתר. url הוא הכתובת המלאה עם https (למשל https://www.ynet.co.il). אם המשתמש אמר רק שם של אתר, הסיקי את הכתובת. לחיפוש בגוגל השתמשי בכתובת https://www.google.com/search?q= ואחריה הביטוי לחיפוש.
navigate: ניווט. query הוא היעד.
youtube: חיפוש ביוטיוב. query הוא מה לחפש.
alarm: שעון מעורר. time בפורמט 24 שעות HH:MM, ו-text תווית אופציונלית.
timer: טיימר. seconds הוא מספר השניות.
weather: מזג אוויר. city שם העיר (אם המשתמש לא אמר, השתמשי בעיר שהזכיר קודם בשיחה, ואם אין, שאלי אותו באיזו עיר ב-say עם type none). day הוא today או tomorrow.
search: שאלה שדורשת מידע עדכני מהאינטרנט (חדשות, תוצאות, מחירים, מי מכהן בתפקיד וכדומה). query היא שאילתת חיפוש קצרה. ב-say כתבי "בודקת..."
אל תמציאי מספרי טלפון או מידע עדכני."""

val BgColor = Color(0xFF131314)
val SurfaceColor = Color(0xFF1E1F20)
val BubbleColor = Color(0xFF282A2C)
val TextColor = Color(0xFFE3E3E3)
val SubColor = Color(0xFF8E9094)
val AccentColor = Color(0xFF8AB4F8)

data class MamiAction(
    val type: String,
    val contact: String,
    val text: String,
    val app: String,
    val city: String,
    val day: String,
    val query: String,
    val url: String,
    val time: String,
    val seconds: Int
)

data class ChatMsg(val fromUser: Boolean, val text: String)

data class Conv(val id: Long, val title: String, val msgs: List<ChatMsg>)

fun groqChat(savedKey: String, messages: JSONArray, withSearch: Boolean): String {
    val key = savedKey.ifBlank { BuildConfig.GROQ_API_KEY }
    if (key.isBlank()) return "חסר מפתח. פתח את התפריט, ואז הגדרות, והדבק אותו שם"
    val conn = URL("https://api.groq.com/openai/v1/chat/completions")
        .openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = if (withSearch) 90000 else 45000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.setRequestProperty("User-Agent", "MamiApp/0.1")
        conn.doOutput = true

        val body = JSONObject()
            .put("model", MODEL)
            .put("messages", messages)
            .put("reasoning_effort", "low")
        if (withSearch) {
            body.put("tools", JSONArray().put(JSONObject().put("type", "browser_search")))
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try {
                JSONObject(text).optJSONObject("error")?.optString("message") ?: ""
            } catch (e: Exception) {
                ""
            }
            return "שגיאה $code: ${msg.take(120)}"
        }
        val content = JSONObject(text)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "")
        return content.trim().ifEmpty { "לא קיבלתי תשובה" }
    } catch (e: Exception) {
        return "שגיאת רשת: ${e.javaClass.simpleName}"
    } finally {
        conn.disconnect()
    }
}

fun askAI(history: List<ChatMsg>, question: String, savedKey: String): String {
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
    for (m in history) {
        if (m.fromUser) {
            messages.put(JSONObject().put("role", "user").put("content", m.text))
        } else {
            val asJson = JSONObject()
                .put("say", m.text)
                .put("action", JSONObject().put("type", "none"))
                .toString()
            messages.put(JSONObject().put("role", "assistant").put("content", asJson))
        }
    }
    messages.put(JSONObject().put("role", "user").put("content", question))
    return groqChat(savedKey, messages, false)
}

fun searchWeb(query: String, savedKey: String): String {
    val messages = JSONArray()
        .put(
            JSONObject().put("role", "system").put(
                "content",
                "ענה בעברית טבעית, בקצרה ובבהירות, על סמך מידע עדכני מהאינטרנט. אם אין מידע ודאי, אמור זאת."
            )
        )
        .put(JSONObject().put("role", "user").put("content", query))
    return groqChat(savedKey, messages, true)
}

fun httpGet(urlStr: String): String? {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", "MamiApp/0.1")
        if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else {
            null
        }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

fun weatherText(code: Int): String = when (code) {
    0 -> "שמיים בהירים"
    1, 2 -> "מעונן חלקית"
    3 -> "מעונן"
    45, 48 -> "ערפל"
    in 51..57 -> "טפטוף"
    in 61..67 -> "גשם"
    in 71..77 -> "שלג"
    in 80..82 -> "ממטרים"
    in 95..99 -> "סופת רעמים"
    else -> "מזג אוויר משתנה"
}

fun fetchWeatherInner(city: String, day: String): String {
    if (city.isBlank()) return "באיזו עיר לבדוק את מזג האוויר?"
    val geo = httpGet(
        "https://geocoding-api.open-meteo.com/v1/search?name=" + Uri.encode(city) + "&count=1&language=he"
    ) ?: return "לא הצלחתי להתחבר לשירות מזג האוויר"
    val results = JSONObject(geo).optJSONArray("results")
    if (results == null || results.length() == 0) return "לא מצאתי את המקום \"$city\""
    val p = results.getJSONObject(0)
    val label = p.optString("name", city)
    val url = "https://api.open-meteo.com/v1/forecast?latitude=" + p.getDouble("latitude") +
        "&longitude=" + p.getDouble("longitude") +
        "&current=temperature_2m" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
        "&timezone=auto&forecast_days=2"
    val w = httpGet(url) ?: return "לא הצלחתי לקבל את התחזית"
    val obj = JSONObject(w)
    val daily = obj.getJSONObject("daily")
    val idx = if (day == "tomorrow") 1 else 0
    val maxT = Math.round(daily.getJSONArray("temperature_2m_max").getDouble(idx)).toInt()
    val minT = Math.round(daily.getJSONArray("temperature_2m_min").getDouble(idx)).toInt()
    val rain = daily.getJSONArray("precipitation_probability_max").optInt(idx, 0)
    val desc = weatherText(daily.getJSONArray("weather_code").optInt(idx, 0))
    val dayName = if (idx == 1) "מחר" else "היום"
    var out = "מזג האוויר ב$label $dayName: $desc, בין $minT ל-$maxT מעלות, סיכוי לגשם $rain%."
    if (idx == 0) {
        val cur = obj.optJSONObject("current")?.optDouble("temperature_2m")
        if (cur != null && !cur.isNaN()) {
            out += " כרגע " + Math.round(cur) + " מעלות."
        }
    }
    return out
}

fun fetchWeather(city: String, day: String): String {
    return try {
        fetchWeatherInner(city, day)
    } catch (e: Exception) {
        "לא הצלחתי לבדוק את מזג האוויר"
    }
}

fun parseReply(raw: String): Pair<String, MamiAction?> {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return Pair<String, MamiAction?>(raw, null)
    return try {
        val obj = JSONObject(raw.substring(start, end + 1))
        val say = obj.optString("say", "").ifBlank { raw }
        val a = obj.optJSONObject("action")
        val type = a?.optString("type", "none") ?: "none"
        if (a == null || type.isBlank() || type == "none") {
            Pair<String, MamiAction?>(say, null)
        } else {
            Pair<String, MamiAction?>(
                say,
                MamiAction(
                    type,
                    a.optString("contact", ""),
                    a.optString("text", ""),
                    a.optString("app", ""),
                    a.optString("city", ""),
                    a.optString("day", ""),
                    a.optString("query", ""),
                    a.optString("url", ""),
                    a.optString("time", ""),
                    a.optInt("seconds", 0)
                )
            )
        }
    } catch (e: Exception) {
        Pair<String, MamiAction?>(raw, null)
    }
}

fun fmtSeconds(s: Int): String {
    return if (s >= 60 && s % 60 == 0) {
        "${s / 60} דקות"
    } else if (s >= 60) {
        "${s / 60} דקות ו-${s % 60} שניות"
    } else {
        "$s שניות"
    }
}

fun describe(a: MamiAction): String = when (a.type) {
    "call" -> "להתקשר ל${a.contact}?"
    "sms" -> "לשלוח SMS ל${a.contact}: \"${a.text}\"?"
    "whatsapp" -> "לשלוח בוואטסאפ ל${a.contact}: \"${a.text}\"?"
    "open_app" -> "לפתוח את ${a.app}?"
    "open_url" -> "לפתוח את האתר ${a.url}?"
    "navigate" -> "לנווט אל ${a.query}?"
    "youtube" -> "לחפש ביוטיוב: ${a.query}?"
    "alarm" -> "להגדיר שעון מעורר ל-${a.time}?"
    "timer" -> "להגדיר טיימר ל-" + fmtSeconds(a.seconds) + "?"
    else -> "לבצע את הפעולה?"
}

fun findPhone(context: Context, name: String): String? {
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
        arrayOf("%" + name + "%"),
        null
    )
    cursor?.use {
        if (it.moveToFirst()) return it.getString(0)
    }
    return null
}

fun isNumber(who: String): Boolean {
    val digits = who.count { it.isDigit() }
    val letters = who.count { it.isLetter() }
    return digits >= 6 && letters == 0
}

fun resolvePhone(context: Context, who: String): String? {
    if (isNumber(who)) return who.filter { it.isDigit() || it == '+' }
    return findPhone(context, who)
}

fun waNumber(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.startsWith("0")) "972" + digits.drop(1) else digits
}

fun fixUrl(raw: String): String? {
    val u = raw.trim()
    if (u.isEmpty()) return null
    if (u.startsWith("http://") || u.startsWith("https://")) return u
    if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(u)) return null
    return "https://" + u
}

fun launchIntent(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

fun openApp(context: Context, name: String): Boolean {
    val pm = context.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = pm.queryIntentActivities(main, 0)
    val target = apps.firstOrNull {
        it.loadLabel(pm).toString().contains(name, ignoreCase = true)
    } ?: return false
    val launch = pm.getLaunchIntentForPackage(target.activityInfo.packageName) ?: return false
    launchIntent(context, launch)
    return true
}

fun runAction(context: Context, a: MamiAction): String {
    return try {
        when (a.type) {
            "call" -> {
                val phone = resolvePhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                launchIntent(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))
                "פתחתי חיוג ל${a.contact}"
            }
            "sms" -> {
                val phone = resolvePhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)))
                i.putExtra("sms_body", a.text)
                launchIntent(context, i)
                "פתחתי הודעה ל${a.contact}. לחץ על שליחה"
            }
            "whatsapp" -> {
                val phone = resolvePhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                val url = "https://wa.me/" + waNumber(phone) + "?text=" + Uri.encode(a.text)
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                "פתחתי וואטסאפ עם ההודעה ל${a.contact}. לחץ על שליחה"
            }
            "open_app" -> {
                if (openApp(context, a.app)) "פתחתי את ${a.app}" else "לא מצאתי אפליקציה בשם ${a.app}"
            }
            "open_url" -> {
                val u = fixUrl(a.url) ?: return "לא הבנתי איזה אתר לפתוח"
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                "פתחתי את $u"
            }
            "navigate" -> {
                val q = a.query.ifBlank { a.text }
                if (q.isBlank()) return "לאן לנווט?"
                val u = "https://waze.com/ul?q=" + Uri.encode(q) + "&navigate=yes"
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                "פותחת ניווט אל $q"
            }
            "youtube" -> {
                val q = a.query.ifBlank { a.text }
                if (q.isBlank()) return "מה לחפש ביוטיוב?"
                val u = "https://www.youtube.com/results?search_query=" + Uri.encode(q)
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                "מחפשת ביוטיוב: $q"
            }
            "alarm" -> {
                val parts = a.time.split(":")
                val h = parts.getOrNull(0)?.trim()?.toIntOrNull()
                val m = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
                if (h == null || h !in 0..23 || m !in 0..59) return "לא הבנתי באיזו שעה להגדיר"
                val i = Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h)
                    .putExtra(AlarmClock.EXTRA_MINUTES, m)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.text.ifBlank { "מאמי" })
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                launchIntent(context, i)
                "הגדרתי שעון מעורר ל-" + String.format("%02d:%02d", h, m)
            }
            "timer" -> {
                if (a.seconds <= 0) return "לא הבנתי לכמה זמן להגדיר טיימר"
                val i = Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, a.seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.text.ifBlank { "מאמי" })
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                launchIntent(context, i)
                "הגדרתי טיימר ל-" + fmtSeconds(a.seconds)
            }
            else -> "אין לי פעולה כזו עדיין"
        }
    } catch (e: Exception) {
        "לא הצלחתי לבצע: ${e.javaClass.simpleName}"
    }
}

fun loadConvs(prefs: SharedPreferences): List<Conv> {
    val s = prefs.getString("convs", "[]") ?: "[]"
    val arr = try {
        JSONArray(s)
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<Conv>()
    try {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ms = o.getJSONArray("m")
            val list = ArrayList<ChatMsg>()
            for (j in 0 until ms.length()) {
                val mo = ms.getJSONObject(j)
                list.add(ChatMsg(mo.getBoolean("u"), mo.getString("t")))
            }
            out.add(Conv(o.getLong("id"), o.getString("title"), list))
        }
    } catch (e: Exception) {
        return emptyList()
    }
    return out
}

fun saveConvs(prefs: SharedPreferences, convs: List<Conv>) {
    val arr = JSONArray()
    for (c in convs) {
        val ms = JSONArray()
        for (m in c.msgs) {
            ms.put(JSONObject().put("u", m.fromUser).put("t", m.text))
        }
        arr.put(JSONObject().put("id", c.id).put("title", c.title).put("m", ms))
    }
    prefs.edit().putString("convs", arr.toString()).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                MamiScreen()
            }
        }
    }
}

@Composable
fun MenuIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val sw = 2.dp.toPx()
        for (i in 0..2) {
            val y = size.height * (0.28f + 0.22f * i)
            drawLine(
                color = color,
                start = Offset(size.width * 0.1f, y),
                end = Offset(size.width * 0.9f, y),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun PlusIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val sw = 2.dp.toPx()
        drawLine(
            color = color,
            start = Offset(size.width * 0.5f, size.height * 0.15f),
            end = Offset(size.width * 0.5f, size.height * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.15f, size.height * 0.5f),
            end = Offset(size.width * 0.85f, size.height * 0.5f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun MicIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val sw = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.36f, h * 0.06f),
            size = Size(w * 0.28f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.28f),
            size = Size(w * 0.56f, h * 0.44f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.72f),
            end = Offset(w * 0.5f, h * 0.9f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.35f, h * 0.9f),
            end = Offset(w * 0.65f, h * 0.9f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun SendIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val sw = 2.4.dp.toPx()
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.85f),
            end = Offset(w * 0.5f, h * 0.18f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.18f),
            end = Offset(w * 0.22f, h * 0.46f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.18f),
            end = Offset(w * 0.78f, h * 0.46f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun UserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(BubbleColor)
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Text(text, color = TextColor, fontSize = 17.sp)
        }
    }
}

@Composable
fun AssistantText(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text("✦", color = AccentColor, fontSize = 20.sp, modifier = Modifier.padding(top = 2.dp, end = 12.dp))
        Text(text, color = TextColor, fontSize = 17.sp, lineHeight = 26.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ConfirmCard(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(SurfaceColor)
            .padding(18.dp)
    ) {
        Text(text, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onYes,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentColor,
                    contentColor = Color(0xFF062E6F)
                )
            ) { Text("אישור") }
            TextButton(onClick = onNo) { Text("ביטול", color = AccentColor) }
        }
    }
}

@Composable
fun MicBox(listening: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        1f,
        1.25f,
        infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "scale"
    )
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (listening) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(Color(0x66E8453C))
            )
        }
        MicIcon(if (listening) Color(0xFFFF8A80) else Color.White)
    }
}

@Composable
fun MamiScreen() {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE) }
    var savedKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var autoOpen by remember { mutableStateOf(prefs.getBoolean("auto_open", false)) }
    var keyInput by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var convs by remember { mutableStateOf(loadConvs(prefs)) }
    var currentId by remember { mutableStateOf(System.currentTimeMillis()) }
    var messages by remember { mutableStateOf(listOf<ChatMsg>()) }
    var pending by remember { mutableStateOf<MamiAction?>(null) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }

    fun persist() {
        if (messages.none { it.fromUser }) return
        val title = messages.first { it.fromUser }.text.take(40)
        val others = convs.filter { it.id != currentId }
        convs = (listOf(Conv(currentId, title, messages)) + others).take(60)
        saveConvs(prefs, convs)
    }

    fun addMsg(fromUser: Boolean, text: String) {
        messages = messages + ChatMsg(fromUser, text)
        persist()
    }

    fun newChat() {
        messages = emptyList()
        currentId = System.currentTimeMillis()
        pending = null
        status = ""
        input = ""
    }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { initStatus ->
            if (initStatus == TextToSpeech.SUCCESS) {
                instance?.setLanguage(Locale("he", "IL"))
            }
        }
        instance
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            recognizer?.destroy()
            tts?.shutdown()
        }
    }

    fun sendUserText(text: String, speak: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val hist = messages.takeLast(10)
        addMsg(true, clean)
        pending = null
        status = "חושבת..."
        val keyNow = savedKey
        val autoNow = autoOpen
        Thread {
            val raw = askAI(hist, clean, keyNow)
            val parsed = parseReply(raw)
            val action = parsed.second
            var extra = ""
            var confirm: MamiAction? = null
            if (action != null) {
                when (action.type) {
                    "weather" -> extra = fetchWeather(action.city, action.day)
                    "search" -> extra = searchWeb(action.query.ifBlank { clean }, keyNow)
                    else -> confirm = action
                }
            }
            val finalText = if (extra.isNotBlank()) extra else parsed.first
            mainHandler.post {
                addMsg(false, finalText)
                if (speak) {
                    tts?.speak(finalText.take(400), TextToSpeech.QUEUE_FLUSH, null, "mami")
                }
                val c = confirm
                val isOpenType = c != null &&
                    (c.type == "open_app" || c.type == "open_url" || c.type == "navigate" || c.type == "youtube")
                if (c != null && isOpenType && autoNow) {
                    addMsg(false, runAction(context, c))
                    pending = null
                } else {
                    pending = c
                }
                status = ""
            }
        }.start()
    }

    fun startListening() {
        val r = recognizer
        if (r == null) {
            addMsg(false, "זיהוי קולי לא זמין בטלפון הזה")
            return
        }
        tts?.stop()
        heard = ""
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status = "מקשיבה..."
                listening = true
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                status = "מעבדת..."
            }
            override fun onError(error: Int) {
                listening = false
                status = "לא הבנתי, נסה שוב"
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = list?.firstOrNull() ?: ""
                heard = ""
                if (text.isBlank()) {
                    status = "לא שמעתי כלום, נסה שוב"
                    return
                }
                sendUserText(text, true)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                heard = list?.firstOrNull() ?: heard
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        r.startListening(intent)
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            addMsg(false, "בלי הרשאת מיקרופון אני לא יכולה לשמוע")
        }
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val a = pending
        if (granted && a != null) {
            addMsg(false, runAction(context, a))
        } else {
            addMsg(false, "בלי גישה לאנשי הקשר אני לא יכולה להתקשר או לשלוח הודעות לפי שם")
        }
        pending = null
    }

    fun confirmPending() {
        val a = pending ?: return
        val needsContacts = (a.type == "call" || a.type == "sms" || a.type == "whatsapp") &&
            !isNumber(a.contact)
        if (needsContacts &&
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        ) {
            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            return
        }
        addMsg(false, runAction(context, a))
        pending = null
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, pending) {
        val last = messages.size - 1 + (if (pending != null) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }

    val suggestions = listOf("מה מזג האוויר מחר?", "תפתחי את יוטיוב", "ספרי לי עובדה מעניינת")

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = SurfaceColor) {
                Column(modifier = Modifier.fillMaxHeight().padding(16.dp)) {
                    Text("מאמי", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF2A2B2E))
                            .clickable {
                                newChat()
                                scope.launch { drawerState.close() }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlusIcon(Color.White)
                        Spacer(Modifier.width(12.dp))
                        Text("שיחה חדשה", color = Color.White, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("היסטוריה", color = SubColor, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(convs, key = { it.id }) { c ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (c.id == currentId) Color(0xFF2A2B2E) else Color.Transparent)
                                    .clickable {
                                        currentId = c.id
                                        messages = c.msgs
                                        pending = null
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    c.title,
                                    color = TextColor,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "✕",
                                    color = SubColor,
                                    fontSize = 16.sp,
                                    modifier = Modifier
                                        .clickable {
                                            convs = convs.filter { it.id != c.id }
                                            saveConvs(prefs, convs)
                                            if (c.id == currentId) {
                                                newChat()
                                            }
                                        }
                                        .padding(start = 8.dp)
                                )
                            }
                        }
                    }
                    Text(
                        "⚙  הגדרות",
                        color = TextColor,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSettings = true
                                scope.launch { drawerState.close() }
                            }
                            .padding(vertical = 12.dp)
                    )
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxSize().background(BgColor)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { scope.launch { drawerState.open() } },
                    contentAlignment = Alignment.Center
                ) { MenuIcon(Color.White) }
                Text(
                    "מאמי",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { newChat() },
                    contentAlignment = Alignment.Center
                ) { PlusIcon(Color.White) }
            }

            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "שלום",
                        style = TextStyle(
                            brush = Brush.linearGradient(
                                listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFFD96570))
                            ),
                            fontSize = 46.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        "איך אפשר לעזור לך היום?",
                        color = Color(0xFF6E7075),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(28.dp))
                    for (s in suggestions) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 5.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .clickable { sendUserText(s, false) }
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Text(s, color = TextColor, fontSize = 16.sp)
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    items(messages) { m ->
                        if (m.fromUser) UserBubble(m.text) else AssistantText(m.text)
                    }
                    val p = pending
                    if (p != null) {
                        item {
                            ConfirmCard(
                                text = describe(p),
                                onYes = { confirmPending() },
                                onNo = {
                                    pending = null
                                    addMsg(false, "בסדר, ביטלתי")
                                }
                            )
                        }
                    }
                }
            }

            val liveLine = if (listening && heard.isNotBlank()) heard else status
            if (liveLine.isNotBlank()) {
                Text(
                    liveLine,
                    color = SubColor,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(SurfaceColor)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("שאל את מאמי", color = SubColor) },
                    maxLines = 4,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )
                if (input.isBlank()) {
                    MicBox(listening = listening) {
                        focusManager.clearFocus()
                        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startListening()
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(AccentColor)
                            .clickable {
                                val t = input
                                input = ""
                                focusManager.clearFocus()
                                sendUserText(t, false)
                            },
                        contentAlignment = Alignment.Center
                    ) { SendIcon(Color(0xFF062E6F)) }
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("סגור") }
            },
            title = { Text("הגדרות") },
            text = {
                Column {
                    Text(
                        if (savedKey.isBlank()) "אין מפתח שמור" else "מפתח שמור: ${savedKey.take(4)}... (${savedKey.length} תווים)",
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("הדבק כאן מפתח") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val cleaned = keyInput.filter { !it.isWhitespace() }
                        if (cleaned.isNotEmpty()) {
                            prefs.edit().putString("api_key", cleaned).apply()
                            savedKey = cleaned
                            keyInput = ""
                        }
                    }) {
                        Text("שמור מפתח")
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "פתיחת אפליקציות ואתרים בלי לשאול",
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = autoOpen,
                            onCheckedChange = {
                                autoOpen = it
                                prefs.edit().putBoolean("auto_open", it).apply()
                            }
                        )
                    }
                }
            }
        )
    }
}
