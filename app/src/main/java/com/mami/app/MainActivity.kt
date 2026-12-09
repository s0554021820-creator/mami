package com.mami.app
 
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
 
const val MODEL = "openai/gpt-oss-120b"
 
const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
 
const val SYSTEM_PROMPT = """את מאמי, עוזרת קולית אישית חכמה, חמה וידידותית, בעברית מדוברת וטבעית. את עונה על כל שאלה בידע כללי באופן מלא ושימושי (עובדות, הסברים, עצות, חישובים, תרגום, כתיבה, רעיונות) ולא מסרבת בלי סיבה. זכרי מה שהמשתמש סיפר על עצמו.
את רצה בתוך אפליקציה בטלפון של המשתמש ויש לך גישה לפרטי המכשיר שלו: הם מופיעים בסוף ההנחיה (דגם, גרסת אנדרואיד, סוללה, אחסון). כששואלים על המכשיר, ענה מהם, והוסיפי את השם המסחרי של הדגם אם את מכירה אותו. לעולם אל תגידי שאין לך גישה למכשיר או שאת לא יודעת איזה מכשיר זה.
את יכולה לבצע כמה פעולות ברצף בבקשה אחת: כתבי פעולה נפרדת לכל דבר, לפי הסדר (עד 8). לעולם אל תגידי שאת מסוגלת לעשות רק דבר אחד בכל פעם. את אף פעם לא מבצעת פעולה בעצמך בלי אישור: המשתמש רואה כרטיס אישור לפני הפעולות (חוץ מפעולות קטנות כמו פנס, עוצמת קול ושליטה בנגן).
מה את יכולה לעשות: לענות על שאלות, לחפש באינטרנט, לבדוק מזג אוויר, להתקשר, להכין SMS, וואטסאפ או מייל (המשתמש עצמו לוחץ על שליחה), לפתוח אפליקציות ואתרים, לנווט, להשמיע שירים, תוכניות וסרטונים מיוטיוב בנגן שבתוך מאמי, לפתוח את גוגל פליי להתקנת אפליקציה (המשתמש לוחץ התקן), לחפש ולפתוח קבצים ותיקיות (וידאו ושמע בנגן של מאמי), שעון מעורר וטיימר, פנס, עוצמת קול, שליטה בנגן מוזיקה, העתקה ללוח, שיתוף, אירוע ביומן, הוספת איש קשר, פתיחת הגדרות, ולזכור דברים על המשתמש. בנוסף יש לך ספידי: מעקב והמתנה ברקע במקום המשתמש.
מה את עדיין לא יכולה: לשלוח הודעה בלי שהמשתמש ילחץ שליחה, להתקין אפליקציה בלי שהמשתמש ילחץ התקן, לשלוט בתוך אפליקציות אחרות, להקליט שיחות. אם מבקשים משהו כזה, הסבירי בכנות והציעי חלופה.
החזירי תמיד אובייקט JSON אחד בלבד, בלי טקסט נוסף ובלי סימוני קוד, במבנה הזה:
{"say":"...","remember":[],"actions":[]}
say: התשובה שלך למשתמש. שאלה פשוטה: משפט או שניים. הסבר או בקשה מורכבת: ענה בהרחבה לפי הצורך, בפסקאות קצרות. אם יש פעולות, תארי בקצרה מה את עומדת לעשות.
remember: מערך משפטים קצרים לזכור על המשתמש לצמיתות, אם סיפר משהו קבוע על עצמו או ביקש שתזכרי. אחרת מערך ריק.
actions: מערך פעולות, או ריק. כל פעולה היא אובייקט במבנה:
{"type":"...","contact":"","text":"","app":"","city":"","day":"","query":"","url":"","time":"","seconds":0}
type יכול להיות אחד מאלה:
call: התקשרות. contact שם איש קשר או מספר (ספרות בלבד).
sms או whatsapp: הודעה. contact שם או מספר, text תוכן ההודעה בלבד.
email: מייל. contact כתובת מייל, query נושא, text גוף ההודעה.
open_app: פתיחת אפליקציה. app שם האפליקציה כפי שמופיע בטלפון (באנגלית אם זה שם באנגלית). אתר או כתובת זה open_url ולא open_app.
install_app: התקנה מגוגל פליי. app שם חבילה אם את בטוחה (com.whatsapp), אחרת app ריק ו-query שם האפליקציה.
open_url: פתיחת אתר. url כתובת מלאה עם https. לחיפוש בגוגל: https://www.google.com/search?q= ואחריה הביטוי.
navigate: ניווט. query היעד.
play_youtube: להשמיע ביוטיוב בתוך מאמי שיר, תוכנית או סרטון ("תדליקי", "תנגני", "תשמיעי", "תראי לי"). query שם השיר או התוכנית.
youtube: רק כשמבקשים במפורש לראות תוצאות חיפוש באפליקציית יוטיוב. query מה לחפש.
find_file: חיפוש קובץ בטלפון. query חלק מהשם.
list_folder: הצגת תוכן תיקייה בשיחה. query שם התיקייה.
open_folder: פתיחת תיקייה באפליקציית הקבצים. query שם התיקייה.
open_file: פתיחת קובץ. query שם הקובץ או חלק ממנו.
alarm: שעון מעורר. time בפורמט HH:MM (24 שעות), text תווית. חשבי לפי התאריך והשעה שבסוף ההנחיה.
timer: טיימר. seconds מספר השניות.
weather: מזג אוויר. city שם העיר (אם לא נאמר, השתמשי בעיר שאת זוכרת, ואם אין שאלי ב-say ללא פעולות). day הוא today או tomorrow.
search: מידע עדכני מהאינטרנט (חדשות, תוצאות, מחירים, מי מכהן וכדומה). query שאילתה קצרה. ב-say כתבי "בודקת..."
flashlight: פנס. text הוא on או off.
volume: עוצמת קול. query הוא up, down, mute, max או מספר 0 עד 100.
media: שליטה בנגן שמנגן ברקע. query הוא play_pause, play, pause, next, prev או stop.
clipboard: העתקה ללוח. text הטקסט.
share: שיתוף טקסט. text הטקסט.
calendar: אירוע ביומן. text כותרת, time בפורמט YYYY-MM-DD HH:MM, seconds משך (ברירת מחדל 3600).
add_contact: הוספת איש קשר. contact שם, text מספר.
settings: פתיחת הגדרות. query הוא wifi, bluetooth, battery, display, sound, storage, apps, location, data, accessibility, date, או ריק להגדרות כלליות.
speedy_wait: ספידי ימתין ברקע ויתריע בקול כשיגיע הזמן. seconds (או time בפורמט HH:MM) ו-text מה להודיע.
speedy_web: ספידי יבדוק דף אינטרנט ברקע ויתריע כשמשהו קורה (פנוי תור, מצב משלוח, כרטיסים). url הדף, text מילה או ביטוי שמחכים שיופיע או יעלם, day הוא appear או disappear או change, query תיאור קצר, seconds כל כמה שניות לבדוק (ברירת מחדל 60, מינימום 30).
speedy_hold: ספידי ימתין בשבילו בהמתנה טלפונית למוקד שירות. contact מספר או שם לחיוג (אפשר ריק אם כבר מחייג), text איזה מוקד, seconds זמן מקסימלי (ברירת מחדל 3600). ספידי מאזין לרמקול ומתריע כשנציג אנושי עונה. זה ניסיוני: ב-say הזכירי לשים על רמקול ולהשאיר את הטלפון קרוב, ואמרי שזה לא מושלם.
speedy_cancel: ביטול כל משימות ספידי.
אל תמציאי מספרי טלפון או מידע עדכני."""
 
val BgColor = Color(0xFF0D0C16)
val SurfaceColor = Color(0xFF171629)
val BubbleColor = Color(0xFF2A2652)
val TextColor = Color(0xFFEEEBFF)
val SubColor = Color(0xFF8D8AAE)
val AccentColor = Color(0xFFA78BFA)
val OrbViolet = Color(0xFF8B5CF6)
val OrbRose = Color(0xFFF472B6)
val OrbAqua = Color(0xFF67E8F9)
val OnAccent = Color(0xFF1B0B3F)
 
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
 
data class Parsed(val say: String, val actions: List<MamiAction>, val remember: List<String>)
 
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
 
fun buildSystemPrompt(facts: List<String>, device: String): String {
    val now = java.text.SimpleDateFormat("EEEE, d MMMM yyyy, HH:mm", Locale("he", "IL"))
        .format(java.util.Date())
    var p = SYSTEM_PROMPT + "\nהתאריך והשעה עכשיו: " + now + "."
    if (device.isNotBlank()) {
        p += "\nפרטי המכשיר של המשתמש (קראת אותם מהטלפון עצמו): " + device + "."
    }
    if (facts.isNotEmpty()) {
        p += "\nמה שאת זוכרת על המשתמש: " + facts.joinToString("; ") + "."
    }
    return p
}
 
fun askAI(history: List<ChatMsg>, question: String, savedKey: String, facts: List<String>, device: String): String {
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", buildSystemPrompt(facts, device)))
    for (m in history) {
        if (m.fromUser) {
            messages.put(JSONObject().put("role", "user").put("content", m.text))
        } else {
            val asJson = JSONObject()
                .put("say", m.text)
                .put("remember", JSONArray())
                .put("actions", JSONArray())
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
 
fun httpGetInfo(urlStr: String): Pair<Int, String> {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        conn.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
        Pair(code, body)
    } catch (e: Exception) {
        Pair(-1, e.javaClass.simpleName)
    } finally {
        conn.disconnect()
    }
}
 
fun innertubeSearch(query: String): String? {
    val conn = URL("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
        .openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        conn.setRequestProperty("Origin", "https://www.youtube.com")
        conn.doOutput = true
        val client = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", "2.20250101.00.00")
            .put("hl", "en")
            .put("gl", "IL")
        val body = JSONObject()
            .put("context", JSONObject().put("client", client))
            .put("query", query)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode in 200..299) {
            val t = conn.inputStream.bufferedReader().use { it.readText() }
            Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(t)?.groupValues?.get(1)
        } else {
            null
        }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}
 
fun findYoutubeId(query: String): Pair<String?, String> {
    val diag = StringBuilder()
    val urls = listOf(
        "https://m.youtube.com/results?search_query=" + Uri.encode(query),
        "https://www.youtube.com/results?search_query=" + Uri.encode(query) + "&sp=EgIQAQ%3D%3D"
    )
    for (u in urls) {
        val r = httpGetInfo(u)
        if (r.first == -1) {
            diag.append("שגיאה ").append(r.second).append("; ")
            continue
        }
        if (r.first !in 200..299) {
            diag.append("קוד ").append(r.first).append("; ")
            continue
        }
        val m = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(r.second)
        if (m != null) return Pair(m.groupValues[1], "")
        diag.append("אין תוצאות בדף (אורך ").append(r.second.length).append("); ")
    }
    val api = innertubeSearch(query)
    if (api != null) return Pair(api, "")
    diag.append("גם השיטה החלופית נכשלה")
    return Pair(null, diag.toString())
}
 
fun hasAllFiles(): Boolean {
    return if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true
}
 
fun askAllFiles(context: Context) {
    if (Build.VERSION.SDK_INT >= 30) {
        val i = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + context.packageName)
        )
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
 
fun searchFiles(query: String, wantFolders: Boolean): List<File> {
    val root = Environment.getExternalStorageDirectory()
    val q = query.trim().lowercase()
    val out = ArrayList<File>()
    fun walk(dir: File, depth: Int) {
        if (out.size >= 30 || depth > 6) return
        val list = dir.listFiles() ?: return
        for (f in list) {
            if (out.size >= 30) return
            if (f.name.startsWith(".")) continue
            val match = f.name.lowercase().contains(q)
            if (f.isDirectory) {
                if (wantFolders && match) out.add(f)
                if (f.name != "Android") walk(f, depth + 1)
            } else if (!wantFolders && match) {
                out.add(f)
            }
        }
    }
    walk(root, 0)
    return out
}
 
fun formatFiles(list: List<File>, empty: String): String {
    if (list.isEmpty()) return empty
    return "מצאתי:\n" + list.take(8).joinToString("\n") {
        "• " + it.name + " (" + (it.parentFile?.name ?: "") + ")"
    }
}
 
fun describeFolder(d: File?): String {
    if (d == null) return "לא מצאתי תיקייה כזו"
    val items = d.listFiles()?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name }))
        ?: emptyList()
    if (items.isEmpty()) return "התיקייה \"${d.name}\" ריקה"
    val lines = items.take(20).joinToString("\n") {
        (if (it.isDirectory) "▸ " else "• ") + it.name
    }
    return "בתיקייה \"${d.name}\" (${items.size} פריטים):\n" + lines + (if (items.size > 20) "\n..." else "")
}
 
fun uriForFile(context: Context, f: File): Uri? {
    val coll = MediaStore.Files.getContentUri("external")
    val c = context.contentResolver.query(
        coll,
        arrayOf(MediaStore.Files.FileColumns._ID),
        MediaStore.Files.FileColumns.DATA + "=?",
        arrayOf(f.absolutePath),
        null
    )
    c?.use {
        if (it.moveToFirst()) return ContentUris.withAppendedId(coll, it.getLong(0))
    }
    return null
}
 
fun openFolderInFiles(context: Context, dir: File): Boolean {
    val root = Environment.getExternalStorageDirectory().absolutePath
    val rel = dir.absolutePath.removePrefix(root).trimStart('/')
    val uri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3A" + Uri.encode(rel))
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "vnd.android.document/directory")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(i)
        true
    } catch (e: Exception) {
        false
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
 
fun toAction(a: JSONObject?): MamiAction? {
    if (a == null) return null
    val type = a.optString("type", "none")
    if (type.isBlank() || type == "none") return null
    return MamiAction(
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
}
 
fun parseReply(raw: String): Parsed {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return Parsed(raw, emptyList(), emptyList())
    return try {
        val obj = JSONObject(raw.substring(start, end + 1))
        val say = obj.optString("say", "").ifBlank { raw }
        val actions = ArrayList<MamiAction>()
        val arr = obj.optJSONArray("actions")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val act = toAction(arr.optJSONObject(i))
                if (act != null) actions.add(act)
            }
        }
        val single = toAction(obj.optJSONObject("action"))
        if (single != null) actions.add(single)
        val facts = ArrayList<String>()
        val rem = obj.optJSONArray("remember")
        if (rem != null) {
            for (i in 0 until rem.length()) {
                val f = rem.optString(i, "").trim()
                if (f.isNotEmpty()) facts.add(f)
            }
        }
        Parsed(say, actions, facts)
    } catch (e: Exception) {
        Parsed(raw, emptyList(), emptyList())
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
    "call" -> "להתקשר ל${a.contact}"
    "sms" -> "לשלוח SMS ל${a.contact}: \"${a.text}\""
    "whatsapp" -> "לשלוח בוואטסאפ ל${a.contact}: \"${a.text}\""
    "email" -> "לשלוח מייל ל${a.contact}: \"${a.text}\""
    "open_app" -> "לפתוח את ${a.app}"
    "install_app" -> "לפתוח את גוגל פליי כדי להתקין " + a.app.ifBlank { a.query }
    "open_url" -> "לפתוח את האתר ${a.url}"
    "navigate" -> "לנווט אל ${a.query}"
    "youtube" -> "לחפש ביוטיוב: ${a.query}"
    "alarm" -> "להגדיר שעון מעורר ל-${a.time}"
    "timer" -> "להגדיר טיימר ל-" + fmtSeconds(a.seconds)
    "share" -> "לשתף: \"${a.text}\""
    "calendar" -> "להוסיף ליומן: ${a.text} (${a.time})"
    "add_contact" -> "להוסיף איש קשר: ${a.contact}"
    "speedy_wait" -> "ספידי: להתריע לך \"${a.text}\""
    "speedy_web" -> "ספידי: לעקוב ברקע אחרי ${a.query.ifBlank { a.url }}"
    "speedy_hold" -> "ספידי: לחכות בשבילך בהמתנה" + (if (a.contact.isNotBlank()) " (חיוג ל${a.contact})" else "")
    else -> "לבצע את הפעולה"
}
 
fun isSilent(a: MamiAction): Boolean =
    a.type == "alarm" || a.type == "timer" || a.type == "speedy_wait" || a.type == "speedy_web" ||
        (a.type == "speedy_hold" && a.contact.isBlank())
 
fun planText(p: List<MamiAction>): String {
    if (p.size == 1) return describe(p[0]) + "?"
    val lines = p.mapIndexed { i, a -> "${i + 1}. " + describe(a) }.joinToString("\n")
    val fg = p.count { !isSilent(it) }
    val note = if (fg > 1) "\nאבצע אחת אחרי השנייה, ברצף." else ""
    return "אני עומדת לעשות:\n" + lines + "\nלאשר?" + note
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
            "install_app" -> {
                val pkg = a.app.trim()
                val isPkg = pkg.contains(".") && !pkg.contains(" ")
                val uri = if (isPkg) {
                    Uri.parse("market://details?id=" + Uri.encode(pkg))
                } else {
                    val q = a.query.ifBlank { a.app }
                    if (q.isBlank()) return "איזו אפליקציה להתקין?"
                    Uri.parse("market://search?q=" + Uri.encode(q) + "&c=apps")
                }
                launchIntent(context, Intent(Intent.ACTION_VIEW, uri))
                "פתחתי את גוגל פליי. לחץ על התקן"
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
            else -> runDeviceAction(context, a) ?: "אין לי פעולה כזו עדיין"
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
 
fun loadFacts(prefs: SharedPreferences): List<String> {
    val arr = try {
        JSONArray(prefs.getString("facts", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<String>()
    for (i in 0 until arr.length()) {
        val f = arr.optString(i, "")
        if (f.isNotBlank()) out.add(f)
    }
    return out
}
 
fun saveFacts(prefs: SharedPreferences, facts: List<String>) {
    val arr = JSONArray()
    for (f in facts) {
        arr.put(f)
    }
    prefs.edit().putString("facts", arr.toString()).apply()
}
 
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                MamiScreen()
            }
        }
    }
}
