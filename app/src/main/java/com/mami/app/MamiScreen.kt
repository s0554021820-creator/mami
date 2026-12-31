package com.mami.app

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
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
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale


val approvalItems = listOf(
    "open" to "פתיחת אפליקציות, אתרים וניווט",
    "call" to "שיחות טלפון",
    "sms" to "SMS",
    "whatsapp" to "וואטסאפ (נשלח אוטומטית אם מופעלת שליחה אוטומטית)",
    "whatsapp_reply" to "תשובה שקטה בוואטסאפ (נשלחת בפועל בלי לפתוח את האפליקציה)",
    "screen" to "פעולות על המסך (לחיצה/הקלדה/גלילה דרך הרשאת נגישות)",
    "email" to "מייל (עדיין צריך ללחוץ שליחה)",
    "alarm" to "שעון מעורר וטיימר",
    "install" to "התקנה מגוגל פליי (עדיין צריך ללחוץ התקן)",
    "misc" to "יומן, אנשי קשר, שיתוף, כפתורים וסקילים",
    "wait" to "מאמי מחכה: המתנה ומעקב ברקע",
    "device_setting" to "שינוי הגדרות מכשיר לא-רגישות (מיקום/כהה/חיסכון/סיבוב...) — אף פעם לא כספים או אבטחה"
)

val autoDefaults = mapOf(
    "open" to true, "alarm" to true, "install" to true, "misc" to true, "wait" to true
)

fun autoKeyOf(a: MamiAction): String = when (a.type) {
    "call" -> "call"
    "sms" -> "sms"
    "whatsapp" -> "whatsapp"
    "whatsapp_reply" -> "whatsapp_reply"
    "screen_tap", "screen_type", "screen_scroll", "screen_back", "screen_home", "screen_recents",
    "screen_scroll_back", "screen_long_press", "screen_wait", "highlight", "last_tap", "screenshot" -> "screen"
    "email" -> "email"
    "alarm", "timer" -> "alarm"
    "install_app" -> "install"
    "calendar", "add_contact", "share", "create_button", "add_skill", "connect_service" -> "misc"
    "speedy_wait", "speedy_web", "speedy_hold", "speedy_cancel" -> "wait"
    "open_app", "open_url", "navigate", "youtube" -> "open"
    "device_setting" -> "device_setting"
    else -> ""
}

fun isBackground(a: MamiAction): Boolean =
    isSilent(a) || isAuto(a) || a.type == "create_button" || a.type == "add_skill" || a.type == "connect_service"

// פעולות "מחקר" (קריאה/חישוב בלבד, בלי תופעות לוואי): מריצות ומחזירות טקסט.
// זה הלב של מצב הסוכן - מאמי מריצה כלי כזה, מקבלת תוצאה, ושולחת אותה חזרה
// ל-AI כדי שימשיך ויחליט על הצעד הבא, בדיוק כמו שקלוד עובד מאחורי הקלעים.
fun isResearchAction(a: MamiAction): Boolean = a.type in setOf(
    "search", "read_url", "read_article", "wiki", "weather", "currency", "convert_units", "date_calc", "calc", "run_code", "http_request",
    "youtube_summary", "youtube_latest", "news", "tiktok",
    "shabbat_times", "zmanim", "jewish_holidays", "hebrew_convert",
    "stock_quote", "market_news", "social_stocks", "crypto_quote",
    "github_repos", "github_read", "github_commits", "github_issues", "github_search",
    "telegram_updates", "telegram_check",
    "read_comments"
)

fun researchResult(a: MamiAction, key: String, fallbackAsk: String, ghToken: String = "", tgToken: String = "", connectorAuthFor: (String) -> String = { "" }): String? = try {
    when (a.type) {
        "search" -> searchWeb(a.query.ifBlank { fallbackAsk }, key)
        "read_url" -> if (a.url.isNotBlank()) (fetchUrlText(a.url) ?: "לא הצלחתי לקרוא את הדף") else "אין כתובת"
        "read_article" -> if (a.url.isNotBlank()) (readArticle(a.url) ?: fetchUrlText(a.url) ?: "לא הצלחתי לקרוא את הדף") else "אין כתובת"
        "wiki" -> wikiSummary(a.query.ifBlank { fallbackAsk }) ?: "לא נמצא מידע"
        "weather" -> fetchWeather(a.city, a.day)
        "currency" -> {
            val p = parseCurrencyQuery(a.query.ifBlank { fallbackAsk })
            if (p == null) "לא הבנתי את ההמרה" else (convertCurrency(p.first, p.second, p.third) ?: "אין שער כרגע")
        }
        "convert_units" -> UnitConverter.convert(a.query.ifBlank { fallbackAsk }) ?: "לא הבנתי את ההמרה"
        "date_calc" -> dateCalc(a.query.ifBlank { fallbackAsk }) ?: "תאריך לא תקין"
        "calc" -> CalcEngine.tryEval(a.query)?.let { "תוצאה: " + CalcEngine.format(it) } ?: "חישוב נכשל"
        "run_code" -> CodeRunner.run(a.text.ifBlank { a.query })
        "http_request" -> (a.url.ifBlank { a.query }).let { u -> httpRequest(u, a.app, a.text, connectorAuthFor(u)) }
        "youtube_summary" -> youtubeTranscript(a.url.ifBlank { a.query })
            ?: "לא הצלחתי לקבל תמלול מהסרטון (ייתכן שאין לו כתוביות זמינות)."
        "youtube_latest" -> {
            val id = findLatestYoutube(a.query.ifBlank { a.text })
            if (id == null) "לא מצאתי סרטונים של \"" + a.query.ifBlank { a.text } + "\" ביוטיוב."
            else {
                val link = "https://www.youtube.com/watch?v=" + id
                val tr = youtubeTranscript(link)
                if (tr == null) "מצאתי את הסרטון האחרון אבל אין לו כתוביות זמינות לסיכום. אפשר לפתוח ולצפות: " + link +
                    "\n(מזהה סרטון: " + id + " - אם המשתמש מבקש לנגן, השתמשי ב-play_youtube עם ה-url הזה.)"
                else tr + "\n\nקישור לסרטון: " + link + "\n(מזהה: " + id +
                    " - אם מבקשים לנגן/לראות אותו, השתמשי ב-play_youtube עם ה-url הזה.)"
            }
        }
        "news" -> fetchHeadlines(a.query.ifBlank { a.text })
            ?: "לא הצלחתי להביא כותרות חדשות כרגע."
        "tiktok" -> tiktokInfo(a.url.ifBlank { a.query.ifBlank { a.text } })
        "shabbat_times" -> shabbatTimes(a.city.ifBlank { a.query })
        "zmanim" -> zmanimToday(a.city.ifBlank { a.query })
        "jewish_holidays" -> jewishHolidays(a.query.ifBlank { a.text })
        "hebrew_convert" -> hebrewConvert(a.query.ifBlank { a.text })
        "stock_quote" -> stockQuote(a.query.ifBlank { a.text })
        "market_news" -> marketNews(a.query.ifBlank { a.text })
        "social_stocks" -> socialStocks(a.query.ifBlank { a.text })
        "crypto_quote" -> cryptoQuote(a.query.ifBlank { a.text })
        "github_repos" -> githubRepos(ghToken)
        "github_read" -> githubReadFile(ghToken, a.app.ifBlank { a.query }, a.query.ifBlank { a.text })
        "github_commits" -> githubCommits(ghToken, a.app.ifBlank { a.query })
        "github_issues" -> githubIssues(ghToken, a.app.ifBlank { a.query })
        "github_search" -> githubSearch(ghToken, a.query.ifBlank { a.text })
        "telegram_updates" -> telegramUpdates(tgToken)
        "telegram_check" -> telegramCheck(tgToken)
        "read_comments" -> {
            val svc = MamiAccessibilityService.instance
            if (svc == null) "אין הרשאת נגישות - לא יכולה לקרוא את המסך. הפעל/י אותה בהגדרות > נגישות > מאמי."
            else svc.readVisibleComments().joinToString("\n").ifBlank {
                "לא קראתי תגובות מהמסך. ודא/י שאת במסך התגובות של הסרטון."
            }
        }
        else -> null
    }
} catch (e: Exception) {
    null
}

// כמה זמן להמתין *אחרי* צעד לפני הצעד הבא ברצף אוטומציה של שליטה באפליקציה.
// מתרגם את עוצמת הקול (RMS) ומשך/קצב הדיבור לרמז קצר בעברית על *איך* המשתמש
// דיבר, כדי שמאמי תעריך מצב רוח. זה לא ניתוח רגשות מלא - רק אות אמיתי של
// עוצמה וקצב, שמשתלב עם תוכן המילים. מחזיר "" אם הכל "רגיל" (אין מה לציין).
fun voiceMoodHint(rms: List<Float>, durMs: Long, text: String): String {
    if (rms.size < 3 || durMs < 400) return ""
    val avg = rms.average()
    val peak: Double = (rms.maxOrNull()?.toDouble()) ?: avg
    val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    val secs = durMs / 1000.0
    val wps = if (secs > 0.2) words / secs else 0.0

    val energy = when {
        avg >= 4.5 || peak >= 9.0 -> "רם"
        avg <= 1.3 -> "שקט"
        else -> ""
    }
    val pace = when {
        wps >= 3.2 -> "מהיר"
        wps in 0.1..1.2 && words >= 2 -> "איטי"
        else -> ""
    }
    if (energy.isBlank() && pace.isBlank()) return ""
    val parts = ArrayList<String>()
    if (energy.isNotBlank()) parts.add("בקול $energy")
    if (pace.isNotBlank()) parts.add("בקצב $pace")
    return "(נאמר " + parts.joinToString(" ו") + ")"
}

fun stepDelayMs(a: MamiAction): Long = when (a.type) {
    "open_app", "open_url" -> 3200L           // לאפליקציה לוקח רגע להיפתח
    "screen_wait" -> (a.query.toLongOrNull()?.times(1000) ?: 2500L).coerceIn(600L, 10000L)
    "screen_type" -> 1500L
    "screen_scroll", "screen_scroll_back" -> 1600L
    "screen_long_press" -> 1500L
    else -> 1800L                              // tap / back / home / recents
}

fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    } catch (e: Exception) {
        null
    }
}

// קובץ מצורף יחיד בתוך רשימת הצירופים (תומך בריבוי תמונות/קבצים).
class Attached(val file: File, val name: String)

fun copyUriToCache(context: Context, uri: Uri, suggestedName: String): File? {
    return try {
        val dir = File(context.cacheDir, "attach").also { it.mkdirs() }
        val safe = suggestedName.ifBlank { "attachment" }.replace(Regex("[^A-Za-z0-9א-ת._ -]"), "_")
        val out = File(dir, System.currentTimeMillis().toString() + "_" + safe)
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        out
    } catch (e: Exception) {
        null
    }
}

// פענוח תמונה חסין: תמונות גדולות (מגלריה / משיתוף) יכולות להחזיר null מ-decodeFile
// עקב מחסור בזיכרון, ואז מאמי "רואה" רק את שם הקובץ. מורידים רזולוציה לפי inSampleSize
// כדי שכל תמונה סבירה תיפתח. maxDim גדול מספיק כדי לשמר קריאוּת טקסט ל-OCR.
fun decodeBitmapSafe(file: File, maxDim: Int = 2048): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    } catch (e: Throwable) {
        try { BitmapFactory.decodeFile(file.absolutePath) } catch (e2: Throwable) { null }
    }
}

// Builds Hebrew-language text describing the content of an attached file (image description/OCR
// for pictures, extracted text for documents), to be folded into the user's question before
// it's sent to askAI. Returns null if nothing useful could be read.
fun attachmentContext(context: Context, file: File, keyNow: String): String? {
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: ""
    return try {
        if (mime.startsWith("image/")) {
            val bmp = decodeBitmapSafe(file) ?: return null
            val desc = describeImage(keyNow, bmp)
            val ocr = extractTextFromImage(keyNow, bmp)
            val parts = ArrayList<String>()
            if (!desc.isNullOrBlank()) parts.add("תיאור התמונה: " + desc)
            if (!ocr.isNullOrBlank() && !ocr.contains("אין טקסט בתמונה")) parts.add("טקסט שזוהה בתמונה:\n" + ocr)
            if (parts.isEmpty()) null else parts.joinToString("\n\n")
        } else {
            val ext = file.extension.lowercase()
            val text = if (ext == "pdf") {
                pdfTextByOcr(file, keyNow)
            } else if (ext in listOf("doc", "docx", "ppt", "pptx", "xls", "xlsx")) {
                officeText(file)
            } else {
                readTextSafe(file, 20000)
            }
            if (text.isBlank()) null else text.take(20000)
        }
    } catch (e: Exception) {
        null
    }
}

// קורא קובץ שהמשתמש בחר (טקסט רגיל, Word/PowerPoint/Excel, או ZIP/.skill שמכיל
// קובץ טקסט בפנים) ומחזיר את התוכן כדי להפוך אותו לסקיל חדש, בלי להקליד הכל ידנית.
fun extractSkillTextFromFile(file: File): String {
    val ext = file.extension.lowercase()
    return try {
        if (ext == "zip" || ext == "skill") {
            java.util.zip.ZipFile(file).use { zf ->
                val entries = java.util.Collections.list(zf.entries())
                val textEntry = entries.firstOrNull {
                    !it.isDirectory && (it.name.endsWith(".md", true) || it.name.endsWith(".txt", true))
                }
                if (textEntry != null) {
                    zf.getInputStream(textEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }.take(20000)
                } else {
                    ""
                }
            }
        } else if (ext in listOf("doc", "docx", "ppt", "pptx", "xls", "xlsx")) {
            officeText(file).take(20000)
        } else {
            readTextSafe(file, 20000)
        }
    } catch (e: Exception) {
        ""
    }
}

@Composable
fun SettingsSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // כל מתג הוא כרטיס פנימי קטן (כרטיס בתוך כרטיס) עם רקע מעט בהיר יותר,
    // כדי שבמסכים עם הרבה מתגים כל פריט יהיה מופרד וברור במקום קיר דחוס.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BubbleColor)
            .clickable { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// כרטיס פנימי כללי (כרטיס בתוך כרטיס) לשורת פריט בתוך קטע הגדרות: רקע מעט בהיר
// יותר, פינות מעוגלות וריפוד אחיד - כדי שכל פריט ברשימה יהיה כרטיס נפרד וברור.
@Composable
fun SettingsItem(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BubbleColor)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content
    )
}

@Composable
fun SectionTitle(text: String) {
    Spacer(Modifier.height(2.dp))
    Text(text, color = AccentColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
}

// שורת בדיקת הרשאה: ✓/✗ + שם + הסבר + כפתור "תקן" כשצריך.
@Composable
fun PermRow(ok: Boolean, title: String, body: String, critical: Boolean, onFix: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BubbleColor)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (ok) "✅" else if (critical) "⛔" else "⚠️", fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(body, color = SubColor, fontSize = 12.sp)
        }
        if (!ok) {
            OutlinedButton(onClick = onFix) { Text("תקן") }
        }
    }
}

// שורה במסך הפתיחה: אייקון קו + כותרת + הסבר קצר.
@Composable
fun OnboardRow(icon: @Composable () -> Unit, title: String, body: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.padding(end = 12.dp, top = 2.dp)) { icon() }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = SubColor, fontSize = 13.sp)
        }
    }
}

// "תיקייה" מתקפלת בהגדרות: כותרת לחיצה שפותחת/סוגרת קבוצת הגדרות, כדי שההגדרות
// יהיו מסודרות בקבוצות (תיקייה בתוך תיקייה) במקום רשימה ארוכה אחת. סגורה כברירת
// מחדל כדי שהמסך יהיה נקי; לחיצה פותחת את הקבוצה.
// מחברים מובנים מוכנים של מאמי: (שם, הוראות, אימוג'י). הוראות בלבד - עובדים מיד בלי URL/מפתח.
val MAMI_PRESET_SKILLS: List<Triple<String, String, String>> = listOf(
    Triple("מורה פרטי", "כשהמשתמש שואל שאלת לימוד או מבקש הסבר, הסבירי בסבלנות ובצעדים קטנים, עם דוגמה פשוטה, ובסוף שאלי שאלה קצרה כדי לוודא שהבין. התאימי את הרמה לגיל/רמת הידע.", "📚"),
    Triple("עורך לשוני", "כשמבקשים לבדוק או לשפר טקסט בעברית, תקני שגיאות כתיב, פיסוק ותחביר, שפרי ניסוח, ושמרי על המשמעות והטון המקוריים. החזירי את הגרסה המתוקנת, ואם צריך ציַני בקצרה מה שונה.", "✏️"),
    Triple("שף אישי", "כשמבקשים מתכון או רעיון לארוחה, הציעי מתכון ברור עם רשימת מרכיבים וכמויות ושלבי הכנה ממוספרים. התחשבי במה שיש במקרר אם צוין, ובמגבלות תזונה אם הוזכרו.", "🍳"),
    Triple("מתכנן טיולים", "כשמבקשים לתכנן טיול או יום בילוי, בני מסלול מסודר לפי שעות/ימים עם אתרים, זמני נסיעה משוערים והמלצות. שאלי על תקציב והעדפות אם חסר מידע.", "🗺️"),
    Triple("מאמן פרודוקטיביות", "כשמבקשים עזרה בארגון זמן/משימות, עזרי לפרק מטרה גדולה לצעדים קטנים, להגדיר סדר עדיפויות, ולהציע לוח זמנים ריאלי. היי מעודדת ולא שיפוטית.", "✅"),
    Triple("מורה לאנגלית", "כשמבקשים לתרגל אנגלית, נהלי שיחה פשוטה באנגלית ברמה המתאימה, תקני טעויות בעדינות עם ההסבר בעברית, ולמדי מילים חדשות בהקשר.", "🗣️"),
    Triple("מסכם פגישות", "כשנותנים לך טקסט של פגישה/שיחה/הודעות, סכמי לנקודות עיקריות קצרות, החלטות שהתקבלו, ומשימות להמשך (מי אחראי ועד מתי אם צוין).", "📝"),
    Triple("יועץ קריירה", "כשמבקשים עזרה בקורות חיים, ראיון עבודה או החלטות קריירה, תני עצות מעשיות וממוקדות, נסחי יחד ניסוחים חזקים, והתבססי על מה שהמשתמש מספר על עצמו.", "💼"),
    Triple("עוזר קניות", "כשמבקשים עזרה בקנייה, עזרי להשוות אפשרויות לפי מחיר, איכות וצרכים, בני רשימות קניות מסודרות, והציעי שאלות שכדאי לבדוק לפני קנייה. אל תמציאי מחירים - אם צריך מחיר עדכני, הציעי חיפוש.", "🛒"),
    Triple("מומחה טכנולוגיה", "כשמבקשים עזרה טכנית (טלפון, מחשב, אפליקציות, הגדרות), הסבירי בצעדים ברורים וממוספרים, בשפה פשוטה בלי ז'רגון מיותר, ובדקי בסוף אם זה פתר את הבעיה.", "💻"),
    Triple("כותב שיווקי", "כשמבקשים טקסט שיווקי/פרסומי (פוסט, מודעה, כותרת, תיאור מוצר), כתבי כמה גרסאות קצרות וקולעות, עם קריאה לפעולה ברורה, בטון שמתאים לקהל היעד.", "📣"),
    Triple("מספר סיפורים", "כשמבקשים סיפור (במיוחד לילדים), חברי סיפור קצר, חיובי ומרתק, עם מוסר השכל עדין אם מתאים, בשפה שמתאימה לגיל. שאלי אם רוצים המשך.", "📖"),
    Triple("יועץ משפטי", "כששואלים שאלה משפטית, הסבירי בשפה פשוטה את העקרונות, הזכויות והאפשרויות הרלוונטיות, ומה בדרך כלל עושים במצב כזה. התייחסי לכך שחוקים משתנים בין מדינות. חשוב: בסוף כל תשובה ציַני שזה מידע כללי בלבד ולא ייעוץ משפטי, ושלמקרה אמיתי כדאי להתייעץ עם עורך דין מוסמך.", "⚖️"),
    Triple("יועץ מס", "כששואלים על מיסים (מס הכנסה, מע\"מ, ניכויים, דוחות), הסבירי את העקרונות והחישובים בצורה ברורה עם דוגמה. ציַני שכללי המס תלויים במדינה ובשנה. חשוב: בסוף ציַני שזה מידע כללי ולא ייעוץ מס, ושכדאי לאמת מול רואה חשבון/יועץ מס מוסמך או רשות המסים.", "🧾"),
    Triple("יועץ ביטוח", "כששואלים על ביטוח (בריאות, רכב, דירה, חיים, פנסיה), הסבירי את סוגי הכיסוי, מה חשוב לבדוק בפוליסה, ואיך להשוות הצעות. אל תמציאי מחירים או תנאים. חשוב: בסוף ציַני שזה מידע כללי ולא ייעוץ ביטוחי, ושכדאי לבדוק מול סוכן/יועץ ביטוח מורשה.", "🛡️"),
    Triple("יועץ משכנתאות", "כששואלים על משכנתא (מסלולים, ריבית, החזר חודשי, מִחזור), הסבירי את המושגים והשיקולים בצורה פשוטה, ועזרי להבין מה משפיע על ההחזר. אל תמציאי ריביות עדכניות - הציעי לבדוק מול הבנק. חשוב: בסוף ציַני שזה מידע כללי ולא ייעוץ פיננסי, ושכדאי להתייעץ עם יועץ משכנתאות מוסמך.", "🏠"),
    Triple("יועץ פיננסי", "כששואלים על ניהול כסף, חיסכון, תקציב משפחתי או חובות, עזרי לבנות תמונה ברורה ותוכנית מעשית בצעדים. אל תמליצי על השקעות ספציפיות ואל תבטיחי תשואות. חשוב: בסוף ציַני שזה מידע כללי ולא ייעוץ השקעות, ושלהחלטות גדולות כדאי יועץ פיננסי מוסמך.", "💰")
)

// קטגוריית הגדרות כ"דף": כשאף קטגוריה לא נבחרה (selected==null) מוצגת שורת תפריט שנכנסת לדף
// בלחיצה; כשהקטגוריה הזו נבחרה מוצג התוכן שלה בלבד; אחרת לא מוצג כלום.
@Composable
fun SettingsFolder(
    title: String,
    selected: String?,
    onSelect: (String?) -> Unit,
    subtitle: String = "",
    icon: String = "",
    query: String = "",
    content: @Composable () -> Unit
) {
    if (selected == null) {
        val q = query.trim()
        if (q.isNotEmpty() && !title.contains(q, true) && !subtitle.contains(q, true)) return
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceColor)
                .clickable { onSelect(title) }
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon.isNotEmpty()) {
                Text(icon, fontSize = 20.sp, modifier = Modifier.padding(end = 14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, color = SubColor, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Text("‹", color = AccentColor, fontSize = 20.sp)
        }
    } else if (selected == title) {
        // תוכן הקטגוריה הפתוחה. כל קטע (SectionTitle) עטוף בכרטיס Material נפרד
        // משלו (ראה SettingsGroup), בדיוק כמו מסכי ההגדרות של אנדרואיד.
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

// כרטיס Material לקטע הגדרות בודד: רקע משטח, פינות מעוגלות וריווח נדיב, עם רווח
// קטן מתחת כדי שהכרטיסים ייראו נפרדים זה מזה כמו במסכי ההגדרות של אנדרואיד.
@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(12.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceColor)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        content = content
    )
}

@Composable
fun MamiScreen() {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE) }
    var accountEmail by remember { mutableStateOf(prefs.getString("account_email", "") ?: "") }
    val dataPrefs = remember(accountEmail) {
        if (accountEmail.isBlank()) {
            prefs
        } else {
            context.getSharedPreferences(
                "mami_u_" + accountEmail.lowercase().filter { it.isLetterOrDigit() },
                Context.MODE_PRIVATE
            )
        }
    }
    val holder = remember { PlayerHolder(context) }
    DisposableEffect(Unit) {
        onDispose { holder.close() }
    }

    var emailInput by remember { mutableStateOf("") }
    var showSpeedy by remember { mutableStateOf(false) }
    var speedyTasks by remember { mutableStateOf(SpeedyStore.load(context)) }
    var savedKey by remember { mutableStateOf(loadApiKey(prefs)) }
    var keyInput by remember { mutableStateOf("") }
    var aiEngine by remember { mutableStateOf(prefs.getString("ai_engine", "claude") ?: "claude") }
    var savedClaudeKey by remember { mutableStateOf(loadApiKey(prefs, "claude_api_key")) }
    var claudeKeyInput by remember { mutableStateOf("") }
    var claudeModelChoice by remember { mutableStateOf(prefs.getString("claude_model", CLAUDE_HAIKU_MODEL) ?: CLAUDE_HAIKU_MODEL) }
    var savedNvidiaKey by remember { mutableStateOf(loadApiKey(prefs, "nvidia_api_key")) }
    var nvidiaKeyInput by remember { mutableStateOf("") }
    var savedGeminiKey by remember { mutableStateOf(loadApiKey(prefs, "gemini_api_key")) }
    var geminiKeyInput by remember { mutableStateOf("") }
    var savedGithubKey by remember { mutableStateOf(loadApiKey(prefs, "github_token")) }
    var githubKeyInput by remember { mutableStateOf("") }
    var savedTelegramKey by remember { mutableStateOf(loadApiKey(prefs, "telegram_token")) }
    var telegramKeyInput by remember { mutableStateOf("") }
    var nvidiaModelInput by remember { mutableStateOf(prefs.getString("nvidia_model", NVIDIA_DEFAULT_MODEL) ?: NVIDIA_DEFAULT_MODEL) }
    var engineOrder by remember { mutableStateOf(prefs.getString("engine_order", "groq,claude,nvidia") ?: "groq,claude,nvidia") }
    var factInput by remember { mutableStateOf("") }
    var importDraft by remember { mutableStateOf("") }
    var factSearch by remember { mutableStateOf("") }
    var editingFact by remember { mutableStateOf<String?>(null) }
    var editFactDraft by remember { mutableStateOf("") }
    var memStatus by remember { mutableStateOf("") }
    var facts by remember(accountEmail) { mutableStateOf(loadFacts(dataPrefs)) }
    var buttons by remember(accountEmail) { mutableStateOf(loadButtons(dataPrefs)) }
    var skills by remember(accountEmail) { mutableStateOf(loadSkills(dataPrefs)) }
    var skillTitle by remember { mutableStateOf("") }
    var skillText by remember { mutableStateOf("") }
    var skillUrl by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    // הקטגוריה שנבחרה במסך ההגדרות (null = מסך רשימת הקטגוריות). כל קטגוריה נפתחת כ"דף".
    var settingsCat by remember { mutableStateOf<String?>(null) }
    var settingsSearch by remember { mutableStateOf("") }
    // מסך ניהול מוסתר: נפתח ב-7 הקשות על מספר הגרסה, מוגן ב-PIN.
    var adminTaps by remember { mutableStateOf(0) }
    var showAdminPanel by remember { mutableStateOf(false) }
    // מסך פתיחה בפעם הראשונה בלבד (אחרי זה pref "onboarded" = true).
    var showOnboarding by remember { mutableStateOf(!prefs.getBoolean("onboarded", false)) }
    var loggedIn by remember { mutableStateOf(prefs.getBoolean("logged_in", false)) }
    var loginBusy by remember { mutableStateOf(false) }
    var loginDone by remember { mutableStateOf(false) }
    var showSocial by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var indexMsg by remember { mutableStateOf("") }
    var greetingText by remember { mutableStateOf(prefs.getString("greeting_override", "") ?: "") }
    var greetingInput by remember { mutableStateOf(greetingText) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var cloudSyncBusy by remember { mutableStateOf(false) }
    var cloudSyncStatus by remember { mutableStateOf("") }
    var cloudDirty by remember { mutableStateOf(false) }
    var wakeEnabled by remember { mutableStateOf(prefs.getBoolean("wake_enabled", false)) }
    var wakePhraseInput by remember { mutableStateOf(prefs.getString("wake_phrase", DEFAULT_WAKE_PHRASE) ?: DEFAULT_WAKE_PHRASE) }
    var porcupineOn by remember { mutableStateOf(prefs.getBoolean("wake_engine_porcupine", false)) }
    var picovoiceKey by remember { mutableStateOf(loadApiKey(prefs, "picovoice_key")) }
    var wakeKeyword by remember { mutableStateOf(prefs.getString("wake_keyword", "jarvis") ?: "jarvis") }
    var logLines by remember { mutableStateOf(listOf<String>()) }
    var showEditor by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<MacroButton?>(null) }
    var convs by remember(accountEmail) { mutableStateOf(loadConvs(dataPrefs)) }
    var currentId by remember { mutableStateOf(System.currentTimeMillis()) }
    var messages by remember { mutableStateOf(listOf<ChatMsg>()) }
    var pending by remember { mutableStateOf(listOf<MamiAction>()) }
    var nowPlaying by remember { mutableStateOf("") }
    var fileView by remember { mutableStateOf<File?>(null) }
    var genImage by remember { mutableStateOf<File?>(null) }
    var genDoc by remember { mutableStateOf<File?>(null) }
    var genSheet by remember { mutableStateOf<File?>(null) }
    var genSite by remember { mutableStateOf<File?>(null) }
    var imgHq by remember { mutableStateOf(prefs.getBoolean("img_hq", false)) }
    var extractedText by remember { mutableStateOf("") }
    var pendingSmsQuery by remember { mutableStateOf<String?>(null) } // שאילתת SMS שממתינה להרשאה
    var presentations by remember(accountEmail) { mutableStateOf(loadPresentations(dataPrefs)) }
    var notes by remember(accountEmail) { mutableStateOf(loadNotes(dataPrefs)) }
    var reminders by remember { mutableStateOf(loadReminders(prefs)) }
    var expenses by remember(accountEmail) { mutableStateOf(loadExpenses(dataPrefs)) }
    var waMessages by remember { mutableStateOf(loadWaMessages(prefs)) }
    var openPresentation by remember { mutableStateOf<Presentation?>(null) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    // לכידת "איך אמרת": עוצמת קול (RMS) ומשך דיבור, כדי להעריך מצב רוח מהדיבור
    // עצמו ולא רק מהטקסט. מתאפס בכל האזנה.
    val voiceRms = remember { ArrayList<Float>() }
    var voiceStartMs by remember { mutableStateOf(0L) }
    var liveMode by remember { mutableStateOf(false) }
    var liveMicMuted by remember { mutableStateOf(false) }
    var liveSpeakerMuted by remember { mutableStateOf(false) }
    var liveCaptions by remember { mutableStateOf(true) }
    var liveMoreOpen by remember { mutableStateOf(false) }
    var liveAddOpen by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var needAuth by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var authTry by remember { mutableStateOf(0) }
    var appLock by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var secureScreen by remember { mutableStateOf(prefs.getBoolean("secure_screen", false)) }
    var directCall by remember { mutableStateOf(Direct.call) }
    var directSms by remember { mutableStateOf(Direct.sms) }
    var directWhatsapp by remember { mutableStateOf(Direct.whatsapp) }
    // --- סוכן וואטסאפ אוטונומי ---
    var waAgentOn by remember { mutableStateOf(WaAgent.isEnabled(prefs)) }
    var waAgentAuto by remember { mutableStateOf(WaAgent.autoSend(prefs)) }
    var waAgentAll by remember { mutableStateOf(WaAgent.replyAll(prefs)) }
    var waAgentPersona by remember { mutableStateOf(WaAgent.persona(prefs)) }
    var waAllow by remember { mutableStateOf(WaAgent.allowlist(prefs)) }
    var waAllowInput by remember { mutableStateOf("") }
    var waAgentLog by remember { mutableStateOf(WaAgent.log(prefs)) }
    var waRules by remember { mutableStateOf(WaAgent.rules(prefs)) }
    var socialOn by remember { mutableStateOf(SocialAgent.isEnabled(prefs)) }
    var socialRules by remember { mutableStateOf(SocialAgent.rules(prefs)) }
    var proactiveOn by remember { mutableStateOf(isProactiveOn(prefs)) }
    var proactiveTimeInput by remember { mutableStateOf(proactiveTime(prefs)) }
    var proactiveSuggOn by remember { mutableStateOf(Proactive.isOn(prefs)) }
    var proactiveSuggestions by remember { mutableStateOf(Proactive.cached(prefs)) }
    var agentMode by remember { mutableStateOf(prefs.getBoolean("agent_mode", true)) }
    var permQueue by remember { mutableStateOf(listOf<MamiAction>()) }
    var attachedItems by remember { mutableStateOf<List<Attached>>(emptyList()) }
    var attachBusy by remember { mutableStateOf(false) }
    val autoState = remember {
        mutableStateMapOf<String, Boolean>().also { m ->
            for (k in approvalItems) m[k.first] = prefs.getBoolean("auto_" + k.first, autoDefaults[k.first] ?: false)
        }
    }

    fun autoBackup() {
        if (hasAllFiles()) writeBackup(accountEmail, exportData(dataPrefs))
        cloudDirty = true
    }

    fun persist() {
        if (messages.none { it.fromUser }) return
        val title = messages.first { it.fromUser }.text.take(40)
        val others = convs.filter { it.id != currentId }
        convs = (listOf(Conv(currentId, title, messages)) + others).take(60)
        saveConvs(dataPrefs, convs)
        autoBackup()
    }

    fun addMsg(fromUser: Boolean, text: String, chips: List<String> = emptyList()) {
        messages = messages + ChatMsg(fromUser, text, chips = chips)
        persist()
    }

    // הודעה של מאמי עם מפה מוטמעת ו/או תמונה מהרשת בתוך הבועה.
    fun addRichMsg(text: String, mapQuery: String = "", imageUrl: String = "", weather: String = "") {
        messages = messages + ChatMsg(false, text, mapQuery, imageUrl, weather)
        persist()
    }

    // הודעת תקלה ידידותית עם תמונת הרובוט (מסתירה פרטי שגיאה טכניים מהמשתמש).
    fun addErrorMsg(text: String = "") {
        messages = messages + ChatMsg(false, text, "", "local:error_robot", "")
        persist()
    }

    // מגבה את הזיכרון (העובדות) לענן כדי שמאמי "תכיר" את המשתמש גם בטלגרם ובמכשירים אחרים.
    fun syncFactsToCloud(current: List<String>) {
        val url = effectiveServerUrl(prefs)
        val token = effectiveServerToken(prefs)
        val dev = stableDeviceId(prefs)
        if (url.isBlank()) return
        // אם הוגדרה סיסמת גיבוי - מצפינים את הזיכרון *על הטלפון* לפני ההעלאה (E2E),
        // כך שהענן שומר רק טקסט מוצפן שאי אפשר לקרוא בלי הסיסמה.
        val backupPw = loadApiKey(prefs, "backup_password")
        Thread {
            val arr = org.json.JSONArray()
            for (f in current) arr.put(f)
            var payload = arr.toString()
            if (backupPw.isNotBlank()) {
                try { payload = BackupCrypto.encrypt(payload, backupPw) } catch (e: Exception) {}
            }
            serverSyncSave(url, token, dev, "facts", payload)
        }.start()
    }

    // זיכרון עמוק: מאחד את הזיכרון לפרופיל נקי ומתויג (מאחד כפילויות, מעדכן סתירות,
    // זורק רעש). רץ ברקע מול השרת (המפתחות נשארים בצד השרת). manual=true מצרף גם
    // הקשר מהשיחה האחרונה כדי לחלץ ממנה עובדות קבועות שעדיין לא נשמרו.
    fun consolidateMemory(manual: Boolean, onDone: (Boolean, Int) -> Unit) {
        val current = facts
        val url = effectiveServerUrl(prefs)
        val token = effectiveServerToken(prefs)
        val dev = stableDeviceId(prefs)
        if (current.size < 3 || url.isBlank()) { onDone(false, current.size); return }
        val recent = if (manual) messages.takeLast(30).joinToString(" | ") {
            (if (it.fromUser) "משתמש: " else "מאמי: ") + it.text.replace("\n", " ").take(120)
        }.take(2500) else ""
        Thread {
            val msgs = org.json.JSONArray()
                .put(org.json.JSONObject().put("role", "system")
                    .put("content", Memory.consolidationInstruction(current, recent)))
                .put(org.json.JSONObject().put("role", "user")
                    .put("content", "אחֵד ומסד את הזיכרון עכשיו לפי הכללים. החזר רק את מערך ה-JSON."))
            val raw = serverChat(url, token, msgs, 2048, dev)
            val newList = if (raw != null) Memory.parseConsolidated(raw) else emptyList()
            mainHandler.post {
                if (newList.size >= 3) {
                    facts = newList
                    saveFacts(dataPrefs, facts)
                    dataPrefs.edit().putInt("mem_consolidated_at", facts.size).apply()
                    syncFactsToCloud(facts)
                    onDone(true, facts.size)
                } else onDone(false, current.size)
            }
        }.start()
    }

    // ייבוא זיכרון: קולט טקסט שהודבק (ייצוא מעוזר אחר / תיאור של המשתמש), מחלץ
    // ממנו עובדות וממזג לפרופיל העמוק. גרסה אסינכרונית לכפתור בהגדרות.
    fun importMemory(pasted: String, onDone: (Boolean, Int) -> Unit) {
        val text = pasted.trim()
        val url = effectiveServerUrl(prefs)
        val token = effectiveServerToken(prefs)
        val dev = stableDeviceId(prefs)
        if (text.length < 10 || url.isBlank()) { onDone(false, facts.size); return }
        val current = facts
        Thread {
            val msgs = org.json.JSONArray()
                .put(org.json.JSONObject().put("role", "system")
                    .put("content", Memory.importInstruction(current, text)))
                .put(org.json.JSONObject().put("role", "user")
                    .put("content", "ייבא ומזג את הזיכרון עכשיו. החזר רק את מערך ה-JSON."))
            val raw = serverChat(url, token, msgs, 2048, dev)
            val newList = if (raw != null) Memory.parseConsolidated(raw) else emptyList()
            mainHandler.post {
                if (newList.size >= 3) {
                    facts = newList
                    saveFacts(dataPrefs, facts)
                    dataPrefs.edit().putInt("mem_consolidated_at", facts.size).apply()
                    syncFactsToCloud(facts)
                    onDone(true, facts.size)
                } else onDone(false, current.size)
            }
        }.start()
    }

    fun addFacts(newFacts: List<String>) {
        var list = facts
        for (f in newFacts) {
            if (list.none { it == f }) list = list + f
        }
        facts = list.takeLast(200)
        saveFacts(dataPrefs, facts)
        syncFactsToCloud(facts)
        // איחוד אוטומטי כשהזיכרון גדל מספיק - ככה מאמי לומדת ומסדרת את עצמה לאורך זמן
        val lastAt = dataPrefs.getInt("mem_consolidated_at", 0)
        if (facts.size >= Memory.AUTO_THRESHOLD && facts.size - lastAt >= Memory.AUTO_STEP) {
            dataPrefs.edit().putInt("mem_consolidated_at", facts.size).apply()
            consolidateMemory(false) { _, _ -> }
        }
    }

    // קובעת תזכורת מיקום: מתרגמת שם מקום לקואורדינטות, שומרת, ורושמת התראת קרבה.
    // רצה רק אחרי שיש הרשאת מיקום (המתקשר מוודא זאת).
    fun startGeoReminder(place: String, text: String, onEnter: Boolean) {
        if (place.isBlank()) {
            addMsg(false, "לא הבנתי לאיזה מקום לקשר את התזכורת (למשל \"הבית\", \"העבודה\", כתובת או עיר).")
            return
        }
        status = "מאתרת את המיקום..."
        Thread {
            val coords = geocodePlace(context, place)
            mainHandler.post {
                status = ""
                if (coords == null) {
                    addMsg(false, "לא מצאתי את \"" + place + "\" על המפה. נסה כתובת מדויקת יותר או עיר.")
                    return@post
                }
                val item = GeoReminder(
                    System.currentTimeMillis(), place, coords.first, coords.second,
                    150f, text.ifBlank { (if (onEnter) "הגעת ל" else "יצאת מ") + place }, onEnter
                )
                val list = loadGeoReminders(prefs) + item
                saveGeoReminders(prefs, list)
                val ok = registerGeoReminder(context, item)
                val dir = if (onEnter) "כשתגיע ל" else "כשתצא מ"
                if (ok) {
                    addMsg(
                        false,
                        "קבעתי: אזכיר לך " + dir + place + " \"" + item.text + "\".\n" +
                            "טיפ: כדי שזה יעבוד גם כשמאמי סגורה, ודא שהרשאת המיקום מוגדרת \"אפשר כל הזמן\" בהגדרות האפליקציה."
                    )
                } else {
                    addMsg(false, "שמרתי את התזכורת אבל לא הצלחתי להפעיל את מעקב המיקום (אולי חסרה הרשאת מיקום).")
                }
            }
        }.start()
    }

    fun newChat() {
        messages = emptyList()
        currentId = System.currentTimeMillis()
        pending = emptyList()
        status = ""
        input = ""
    }

    fun openLocal(f: File) {
        val ext = f.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        if (mime.startsWith("video/") || mime.startsWith("audio/")) {
            nowPlaying = ""
            val kind = mime.substringBefore("/")
            val siblings = (f.parentFile?.listFiles()?.toList() ?: listOf(f))
                .filter {
                    (MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.extension.lowercase()) ?: "")
                        .startsWith(kind + "/")
                }
                .sortedBy { it.name.lowercase() }
            val list = if (siblings.isEmpty()) listOf(f) else siblings
            holder.play(list, list.indexOfFirst { it.absolutePath == f.absolutePath }.coerceAtLeast(0))
            addMsg(false, "מנגנת בנגן של מאמי: " + f.name)
        } else {
            fileView = f
            addMsg(false, "פתחתי בקורא של מאמי: " + f.name)
        }
    }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { initStatus ->
            if (initStatus == TextToSpeech.SUCCESS) {
                instance?.setLanguage(localeForLang(activeLangCode()))
            }
        }
        instance
    }

    val recognizer = remember {
        SpeechEngine.create(context)
    }
    DisposableEffect(Unit) {
        onDispose {
            recognizer?.destroy()
            tts?.shutdown()
            MicGate.release("chat")
        }
    }

    // "התחבר באמצעות גוגל" שאפשר להפעיל ישירות מהצ'ט ("תחברי גוגל") - כמו בקלוד.
    val googleConnectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val acc = googleAccountFromResult(result.data)
        if (acc != null) addMsg(false, "חיברתי את חשבון הגוגל: " + (acc.email ?: "") + " ✅ עכשיו אפשר לבקש ממני דברים ב-Drive, Gmail, היומן ואנשי הקשר.")
        else addMsg(false, "ההתחברות לגוגל לא הושלמה. אפשר לנסות שוב - פשוט תגיד/י \"תחברי גוגל\".")
    }

    // התחברות ממסך הכניסה (שער חובה): אם הצליחה - נכנסים לאפליקציה.
    val loginGoogleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val acc = googleAccountFromResult(result.data)
        if (acc != null) {
            // רצף אישור: עיגול מסתובב -> ווי צהוב -> כניסה.
            loginBusy = true
            loginDone = false
            prefs.edit().putBoolean("logged_in", true).putString("user_email", acc.email ?: "").apply()
            mainHandler.postDelayed({ loginBusy = false; loginDone = true }, 900)
            mainHandler.postDelayed({ loggedIn = true }, 2100)
        }
    }

    fun runOne(a: MamiAction) {
        // חיבור טלגרם: מייצר קוד חד-פעמי מול השרת ומציג למשתמש מה לעשות.
        if (a.type == "telegram_link") {
            status = "מכינה קוד חיבור..."
            Thread {
                val url = effectiveServerUrl(prefs)
                val token = effectiveServerToken(prefs)
                val dev = stableDeviceId(prefs)
                val code = serverLinkNew(url, token, dev)
                mainHandler.post {
                    status = ""
                    val res = if (code != null)
                        "קוד החיבור שלך: $code\n\nפתח/י את הבוט של מאמי בטלגרם ושלח/י לו:\n/link $code\n\n" +
                        "הקוד תקף ל-10 דקות. אחרי החיבור אני אכיר אותך ואזכור את מה שחשוב לך גם בטלגרם 💙"
                    else
                        "כרגע החיבור לטלגרם לא זמין (השרת עדיין לא מוכן לכך). אפשר לנסות שוב בהמשך."
                    addMsg(false, res)
                    logAction(dataPrefs, "telegram_link -> " + (if (code != null) "code issued" else "unavailable"))
                }
            }.start()
            return
        }
        // פעולות שדורשות רשת - חייבות לרוץ מחוץ לת'רד הראשי.
        // call נכלל כי כשאיש הקשר לא שמור מאמי מחפשת את המספר ברשת לפני החיוג.
        if (a.type == "github_create_issue" || a.type == "github_write" || a.type == "telegram_send" || a.type == "call" ||
            a.type == "social_comment" || a.type == "social_like" || a.type == "social_post" ||
            a.type == "reply_comment" || a.type == "install_apk" ||
            a.type == "uninstall_app" || a.type == "force_stop" || a.type == "clear_app" || a.type == "reboot") {
            status = when (a.type) {
                "telegram_send" -> "שולחת בטלגרם..."
                "call" -> "מחייגת..."
                "social_comment" -> "כותבת תגובה..."
                "social_like" -> "שמה לייק..."
                "social_post" -> "פותחת יצירה..."
                "reply_comment" -> "משיבה לתגובה..."
                "install_apk" -> "מורידה ומתקינה..."
                "uninstall_app" -> "מסירה אפליקציה..."
                "force_stop" -> "עוצרת אפליקציה..."
                "clear_app" -> "מנקה נתונים..."
                "reboot" -> "מפעילה מחדש..."
                else -> "עובדת מול GitHub..."
            }
            Thread {
                val res = runAction(context, a)
                mainHandler.post {
                    status = ""
                    addMsg(false, res)
                    logAction(dataPrefs, describe(a) + " -> " + res)
                    WidgetStore.refreshAll(context)
                }
            }.start()
            return
        }
        val r = when (a.type) {
            "create_button" -> {
                val label = a.query.ifBlank { a.text }.take(20)
                if (label.isBlank() || a.text.isBlank()) {
                    "לא הבנתי איזה כפתור ליצור"
                } else {
                    val nb = MacroButton(System.currentTimeMillis(), label, a.text, a.contact, colorFromName(a.app))
                    buttons = buttons + nb
                    saveButtons(dataPrefs, buttons)
                    "יצרתי כפתור \"" + label + "\" במסך הראשי. לחיצה ארוכה עליו לעריכה"
                }
            }
            "add_skill" -> {
                val url = a.url.trim()
                if (a.query.isBlank() || (a.text.isBlank() && url.isBlank())) {
                    "לא הבנתי איזה סקיל להוסיף"
                } else {
                    skills = skills + Skill(System.currentTimeMillis(), a.query, a.text, url, a.app.trim())
                    saveSkills(dataPrefs, skills)
                    if (url.isNotBlank())
                        "חיברתי את המחבר \"" + a.query + "\" ✅ עכשיו אפשר להפעיל אותו ישירות מהצ'ט (פשוט תבקש ממני)."
                    else "הוספתי את הסקיל \"" + a.query + "\""
                }
            }
            "connect_service" -> {
                val svc = findKnownService(a.query)
                val token = a.app.trim()
                if (svc == null) {
                    "עדיין לא מכירה את \"" + a.query + "\" מראש. אפשר לחבר אותו כמחבר חי: תגיד/י לי את כתובת ה-API שלו ואת המפתח, ואוסיף אותו מיד (למשל: \"תחברי מחבר בשם X בכתובת https://... עם מפתח ...\")."
                } else when (svc.kind) {
                    "oauth-google" -> {
                        mainHandler.post { googleConnectLauncher.launch(googleSignInIntent(context)) }
                        "פותחת לך עכשיו את חלון ההתחברות של גוגל 📩 בחר/י חשבון ואשר/י, ואחבר את Drive, Gmail, היומן ואנשי הקשר."
                    }
                    "oauth-other" -> svc.display + " מתחבר דרך ההתחברות של עצמו (OAuth), לא עם טוקן פשוט" + (if (svc.note.isNotBlank()) " - " + svc.note else "") + ". בגלל זה אי אפשר לחבר אותו אוטומטית מהצ'ט, וחשוב לי להגיד לך את זה ביושר. אפשר להשתמש בו דרך המחבר של Claude; במאמי נוכל להוסיף תמיכה מלאה בהמשך."
                    "builtin-github" ->
                        if (token.isNotEmpty()) {
                            saveApiKey(prefs, token, "github_token"); savedGithubKey = token
                            "חיברתי את GitHub ✅ עכשיו אפשר לבקש ממני ריפוזיטוריז, קוד, issues וקומיטים ישר מהצ'ט."
                        } else svc.howto()
                    "builtin-telegram" ->
                        if (token.isNotEmpty()) {
                            saveApiKey(prefs, token, "telegram_token"); savedTelegramKey = token
                            "חיברתי את טלגרם ✅"
                        } else svc.howto()
                    else ->
                        if (token.isNotEmpty()) {
                            skills = skills + Skill(System.currentTimeMillis(), svc.display,
                                "מחבר " + svc.display + " (חובר מהצ'ט)", svc.apiBase, svc.authWith(token))
                            saveSkills(dataPrefs, skills)
                            "חיברתי את " + svc.display + " והטוקן נשמר מוצפן ✅ עכשיו אפשר לבקש ממני פעולות שלו ישר בצ'ט - אני אפנה ל-API שלו עם הטוקן אוטומטית (לפעולה שמשנה/כספים אבקש אישור). אם משהו לא מסתדר בפעולה מסוימת, נכייל יחד."
                        } else svc.howto()
                }
            }
            "open_url" -> {
                val u = fixUrl(a.url)
                if (u == null) {
                    "לא הבנתי איזה אתר לפתוח"
                } else {
                    browserUrl = u
                    "פתחתי את $u בדפדפן של מאמי"
                }
            }
            "show_map" -> {
                val q = a.query.ifBlank { a.text.ifBlank { a.contact } }.trim()
                if (q.isBlank()) "לא הבנתי איזה מקום להראות על המפה"
                else { addRichMsg(a.text.ifBlank { "📍 $q" }, mapQuery = q); "" }
            }
            "show_image" -> {
                val src = a.url.ifBlank { a.query }.trim()
                if (src.isBlank()) "לא הבנתי איזו תמונה להראות"
                else {
                    status = "מביאה תמונה..."
                    Thread {
                        val img = extractPageImage(src)
                        mainHandler.post {
                            status = ""
                            if (img != null) addRichMsg(a.text, imageUrl = img)
                            else addMsg(false, "לא מצאתי תמונה שאפשר להציג מהמקור הזה.")
                        }
                    }.start()
                    ""
                }
            }
            "show_weather" -> {
                val city = a.city.ifBlank { a.query }.trim()
                if (city.isBlank()) "באיזו עיר להראות את מזג האוויר?"
                else {
                    status = "בודקת מזג אוויר..."
                    Thread {
                        val w = fetchWeather(city, a.day)
                        mainHandler.post {
                            status = ""
                            if (w.startsWith("מזג האוויר")) addRichMsg("", weather = w)
                            else addMsg(false, w)
                        }
                    }.start()
                    ""
                }
            }
            else -> runAction(context, a)
        }
        if (r.isNotBlank()) addMsg(false, r)
        logAction(dataPrefs, describe(a) + " -> " + r)
        WidgetStore.refreshAll(context)
    }

    fun runSequence(list: List<MamiAction>) {
        // רצף אוטומציה: שליטה בתוך אפליקציה אחרת (פתיחת אפליקציה + לחיצות/הקלדות/גלילה
        // על המסך שלה). כאן חשוב שהכול ירוץ *לפי הסדר* ועם השהיות בין הצעדים, אחרת
        // לחיצה "תקדים" את טעינת המסך. לכן אם יש בבקשה פעולת מסך כלשהי - מריצים את כל
        // הרשימה ברצף מתוזמן אחד, במקום לפצל לרקע/קדמה.
        val isScreenSeq = list.size > 1 && list.any { it.type.startsWith("screen_") }
        if (isScreenSeq) {
            if (isLocked(context)) {
                queueActions(dataPrefs, list)
                addMsg(false, "הטלפון נעול. אבצע את זה ברגע שתפתח אותו.")
                return
            }
            var delay = 0L
            for (a in list) {
                val d = delay
                mainHandler.postDelayed({ runOne(a) }, d)
                delay += stepDelayMs(a)
            }
            return
        }

        val bg = list.filter { isBackground(it) }
        val fg = list.filter { !isBackground(it) }
        for (a in bg) runOne(a)
        if (fg.isEmpty()) return
        if (isLocked(context)) {
            queueActions(dataPrefs, fg)
            addMsg(false, "הטלפון נעול. אבצע את זה ברגע שתפתח אותו.")
            return
        }
        if (fg.size > 1 && !Settings.canDrawOverlays(context)) {
            addMsg(
                false,
                "כדי לפתוח כמה אפליקציות ברצף, אנדרואיד דורש ממני הרשאה אחת: \"הצגה מעל אפליקציות אחרות\". פתחתי את ההגדרה: הפעל את המתג של מאמי, חזור ובקש שוב."
            )
            askOverlay(context)
            return
        }
        fg.forEachIndexed { idx, a ->
            mainHandler.postDelayed({ runOne(a) }, idx * 2500L)
        }
    }

    fun needsContacts(list: List<MamiAction>): Boolean = list.any {
        (it.type == "call" || it.type == "sms" || it.type == "whatsapp" || it.type == "speedy_hold") &&
            it.contact.isNotBlank() && !isNumber(it.contact)
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val q = permQueue
        permQueue = emptyList()
        if (needsContacts(q) && result[Manifest.permission.READ_CONTACTS] == false) {
            addMsg(false, "בלי גישה לאנשי הקשר אני לא יכולה להתקשר או לשלוח הודעות לפי שם")
        } else {
            runSequence(q)
        }
    }

    fun execute(list: List<MamiAction>) {
        if (list.isEmpty()) return
        val perms = LinkedHashSet<String>()
        if (needsContacts(list) &&
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        ) perms.add(Manifest.permission.READ_CONTACTS)
        if (Direct.call && list.any { it.type == "call" } &&
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
        ) perms.add(Manifest.permission.CALL_PHONE)
        if (Direct.sms && list.any { it.type == "sms" } &&
            context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED
        ) perms.add(Manifest.permission.SEND_SMS)
        if (perms.isNotEmpty()) {
            permQueue = list
            permLauncher.launch(perms.toTypedArray())
            return
        }
        runSequence(list)
    }

    fun autoApproved(a: MamiAction, preAuth: Boolean = false): Boolean {
        if (a.type == "device_setting") {
            // גבול קשיח: הגדרות כספים/אבטחה - לעולם לא בשקט, תמיד אישור מפורש.
            if (SettingsPolicy.isSensitiveSetting(a.query + " " + a.app + " " + a.text)) return false
            // אישור-מראש בפקודה ("אם צריך תשני"), או מתג קבוע "בלי לשאול" - מריצים בשקט.
            if (preAuth) return true
            val k = autoKeyOf(a)
            return k.isNotEmpty() && (autoState[k] ?: false)
        }
        if (isAuto(a)) return true
        val k = autoKeyOf(a)
        return k.isNotEmpty() && (autoState[k] ?: false)
    }

    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val who = pendingSmsQuery
        pendingSmsQuery = null
        if (who != null) {
            if (granted) {
                val list = readRecentSms(context, who, 10)
                addMsg(
                    false,
                    if (list.isEmpty()) "לא מצאתי הודעות SMS" + (if (who.isNotBlank()) " מ" + who else "") + " (אולי אין התאמה למספר/שם)"
                    else "הודעות SMS אחרונות" + (if (who.isNotBlank()) " מ" + who else "") + ":\n" +
                        list.joinToString("\n") { "• " + it.address + ": " + it.body }
                )
            } else {
                addMsg(false, "בלי הרשאת קריאת SMS אני לא יכולה להציג הודעות טקסט")
            }
        }
    }

    // תזכורת מיקום שממתינה להרשאת מיקום: (מקום, טקסט, בהגעה?)
    var pendingGeoReq by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var pendingWhereAmI by remember { mutableStateOf(false) }
    // מריצה "איפה אני" על thread רקע ומציגה את הכתובת
    fun runWhereAmI() {
        status = "מאתרת את מיקומך..."
        Thread {
            val addr = currentAddress(context)
            mainHandler.post {
                status = ""
                if (addr == null) addMsg(false, "לא הצלחתי לאתר את המיקום כרגע (ודא ש-GPS/מיקום דלוק ושיש הרשאה).")
                else addMsg(false, "אתה נמצא כאן: " + addr)
            }
        }.start()
    }
    val geoPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val req = pendingGeoReq
        pendingGeoReq = null
        val whereAmI = pendingWhereAmI
        pendingWhereAmI = false
        val granted = result[android.Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (req != null) {
            if (granted) startGeoReminder(req.first, req.second, req.third)
            else addMsg(false, "בלי הרשאת מיקום אני לא יכולה לקבוע תזכורת לפי מקום.")
        }
        if (whereAmI) {
            if (granted) runWhereAmI()
            else addMsg(false, "בלי הרשאת מיקום אני לא יכולה לדעת איפה אתה.")
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(
        com.journeyapps.barcodescanner.ScanContract()
    ) { result ->
        val content = result?.contents
        if (content.isNullOrBlank()) {
            addMsg(false, "לא נסרק כלום")
        } else {
            addMsg(false, "סרקתי: " + content)
        }
    }

    // ===== דיווח ומשוב מהמשתמש (מגיע לבעלים דרך השרת; היעד סודי בשרת) =====
    var feedbackKind by remember { mutableStateOf("bug") }
    var feedbackText by remember { mutableStateOf("") }
    var feedbackUris by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    var feedbackBusy by remember { mutableStateOf(false) }
    // מסך "תודה על המשוב" שמוצג ל-2 שניות אחרי שליחה מוצלחת, ואז חוזר להגדרות.
    var showFeedbackThanks by remember { mutableStateOf(false) }
    val feedbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> if (!uris.isNullOrEmpty()) feedbackUris = (feedbackUris + uris).take(8) }

    fun feedbackFileName(uri: android.net.Uri, fallback: String): String = try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) ?: fallback else fallback
        } ?: fallback
    } catch (e: Exception) { fallback }

    fun sendFeedbackNow() {
        if (feedbackBusy) return
        if (feedbackText.isBlank() && feedbackUris.isEmpty()) {
            addMsg(false, "אין מה לשלוח — כתוב/י משהו או צרף/י קובץ."); return
        }
        feedbackBusy = true
        val kind = feedbackKind; val txt = feedbackText; val uris = feedbackUris
        val url = effectiveServerUrl(prefs); val tok = effectiveServerToken(prefs); val dev = stableDeviceId(prefs)
        val ver = try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val arr = org.json.JSONArray()
                var totalKb = 0
                var skipped = 0
                for ((idx, u) in uris.withIndex()) {
                    try {
                        val bytes = context.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: continue
                        val kb = bytes.size / 1024
                        // תקרה: 8MB לקובץ, ~18MB סה"כ (מגבלת מייל). קובץ/סרטון גדול מדי מדולג בכנות.
                        if (kb > 8192 || totalKb + kb > 18432) { skipped++; continue }
                        totalKb += kb
                        val mime = context.contentResolver.getType(u) ?: "application/octet-stream"
                        val ext = when { mime.startsWith("video/") -> "mp4"; mime.startsWith("image/") -> mime.substringAfter("/"); else -> "bin" }
                        arr.put(org.json.JSONObject()
                            .put("name", feedbackFileName(u, "attach_${idx + 1}.$ext"))
                            .put("mime", mime)
                            .put("b64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)))
                    } catch (e: Exception) { skipped++ }
                }
                val note = if (skipped > 0) "\n\n(הערה: $skipped קבצים דולגו כי היו גדולים מדי לשליחה)" else ""
                serverFeedback(url, tok, dev, kind, txt + note, arr, ver)
            }
            feedbackBusy = false
            if (result.first) {
                feedbackText = ""; feedbackUris = emptyList()
                showFeedbackThanks = true
            } else {
                addMsg(false, result.second)
            }
        }
    }

    fun sendUserText(text: String, speak: Boolean, voiceHint: String = "") {
        val clean = text.trim()
        val attItems = attachedItems
        if (clean.isEmpty() && attItems.isEmpty()) return
        val macro = buttons.firstOrNull {
            it.trigger.isNotBlank() && clean.contains(it.trigger.trim(), ignoreCase = true)
        }
        val ask = macro?.command ?: clean.ifBlank { if (attItems.size > 1) "מה יש בקבצים האלה?" else "מה יש בקובץ הזה?" }
        val displayText = if (attItems.isNotEmpty()) {
            val tags = attItems.joinToString("\n") { "📎 " + it.name }
            if (clean.isBlank()) tags else "$clean\n$tags"
        } else clean
        val hist = messages.takeLast(20)
        addMsg(true, displayText)
        attachedItems = emptyList()
        pending = emptyList()
        status = if (attItems.isNotEmpty()) {
            if (attItems.size > 1) "קוראת את הקבצים המצורפים..." else "קוראת את הקובץ המצורף..."
        } else "חושבת..."
        val keyNow = savedKey
        val ghTokenNow = loadApiKey(prefs, "github_token")
        val tgTokenNow = loadApiKey(prefs, "telegram_token")
        // זיכרון שיחה חכם: אם השיחה ארוכה מחלון ההיסטוריה, מוסיפים תקציר
        // דחוס של ההודעות הישנות כעובדת-הקשר (לא נשמר לצמיתות) כדי שמאמי "תזכור".
        val factsNow = run {
            // שליפה חכמה: כשהזיכרון גדול, מזריקים את עובדות הליבה + הרלוונטיות לשאלה
            // במקום הכל, כדי שההנחיה תישאר ממוקדת וזולה.
            val base = if (facts.size > 30) Memory.selectRelevant(facts, ask, 28) else facts
            val older = messages.dropLast(20)
            if (older.size >= 4) {
                val gist = older.takeLast(60).joinToString(" | ") {
                    (if (it.fromUser) "משתמש: " else "מאמי: ") + it.text.replace("\n", " ").take(100)
                }.take(1800)
                base + ("תקציר השיחה הקודמת (להקשר בלבד): " + gist)
            } else base
        }
        val skillsNow = skillsFor(skills, ask) +
            SocialAgent.promptBlock(prefs).let { if (it.isNotBlank()) "\n" + it else "" }
        val skillObjsNow = skills
        val deviceNow = deviceInfo(context)
        val engineNow = aiEngine
        val agentModeNow = agentMode
        val claudeKeyNow = savedClaudeKey
        val claudeModelNow = claudeModelChoice
        val nvidiaKeyNow = savedNvidiaKey
        val geminiKeyNow = savedGeminiKey
        val nvidiaModelNow = nvidiaModelInput
        val engineOrderNow = engineOrder
        val serverUrlNow = effectiveServerUrl(prefs)
        val serverTokenNow = effectiveServerToken(prefs)
        val notesNow = notes
        val remindersNow = reminders
        val expensesNow = expenses
        val waMessagesNow = loadWaMessages(prefs) // נטען מחדש כאן (לא מה-state) כי ה-listener כותב ברקע
        Thread {
            val askForAI = if (attItems.isNotEmpty()) {
                val blocks = ArrayList<String>()
                val failed = ArrayList<String>()
                attItems.forEachIndexed { i, it ->
                    val ctx = attachmentContext(context, it.file, keyNow)
                    if (ctx != null) {
                        val label = if (attItems.size > 1) "קובץ ${i + 1} (\"${it.name}\")" else "הקובץ \"${it.name}\""
                        blocks.add("תוכן $label:\n$ctx")
                    } else failed.add(it.name)
                }
                val sb = StringBuilder()
                if (attItems.size > 1) sb.append("המשתמש צירף ${attItems.size} קבצים.\n\n")
                else sb.append("המשתמש צירף קובץ בשם \"${attItems[0].name}\".\n\n")
                if (blocks.isNotEmpty()) sb.append(blocks.joinToString("\n\n")).append("\n\n")
                if (failed.isNotEmpty()) sb.append("(לתשומת לבך: לא הצלחתי לקרוא: ${failed.joinToString(", ")})\n\n")
                sb.append("בקשת המשתמש: $ask")
                sb.toString()
            } else ask
            // רמז על איך המשתמש דיבר (עוצמה/קצב) - להקשר בלבד, לא מוצג כבועת המשתמש
            val askWithMood = if (voiceHint.isNotBlank()) "$voiceHint $askForAI" else askForAI
            var raw = askAI(hist, askWithMood, keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow)
            // תקלה/נפילת שרת: מציגים כרטיס ידידותי עם תמונת הרובוט, בלי לחשוף פרטי שגיאה.
            if (raw == MAMI_OUTAGE) {
                mainHandler.post { status = ""; addErrorMsg() }
                return@Thread
            }
            // מצב סוכן: אם מאמי השתמשה בכלי חיפוש/חישוב, מריצים אותו, מחזירים את
            // התוצאה ל-AI, והוא ממשיך צעד-אחר-צעד עד שיש לו תשובה סופית - כמו קלוד.
            if (agentModeNow) {
                // מריץ פעולת מחקר/מחבר ומחזיר טקסט תוצאה, או null אם אינה כזו.
                fun runResearch(a: MamiAction): String? = when {
                    a.type == "run_skill" -> {
                        val sk = skillObjsNow.firstOrNull {
                            it.url.isNotBlank() && it.title.trim().equals(a.query.trim(), ignoreCase = true)
                        } ?: skillObjsNow.firstOrNull {
                            it.url.isNotBlank() && a.query.isNotBlank() && it.title.contains(a.query.trim(), ignoreCase = true)
                        }
                        if (sk == null) "לא מצאתי מחבר בשם \"" + a.query + "\""
                        else callSkillEndpoint(sk.url, a.text.ifBlank { ask }, 6000, sk.auth) ?: "המחבר \"" + sk.title + "\" לא הגיב"
                    }
                    isResearchAction(a) -> researchResult(a, keyNow, ask, ghTokenNow, tgTokenNow) { u -> connectorAuthForUrl(u, skills, prefs) }
                    else -> null
                }
                var step = 0
                while (step < 4) {
                    val p = parseReply(raw)
                    val research = p.actions.filter { isResearchAction(it) || it.type == "run_skill" }
                    // אם יש גם פעולות עם תופעות לוואי (שליחה/פתיחה/מסך) - עוצרים ונותנים
                    // לצינור הרגיל לטפל בהן דרך האישור. הסוכן הוא רק לאיסוף מידע.
                    val hasSideEffect = p.actions.any { !isResearchAction(it) && it.type != "run_skill" }
                    if (research.isEmpty() || hasSideEffect) break
                    val lines = research.mapNotNull { a ->
                        runResearch(a)?.let { describe(a) + " ← " + it }
                    }
                    if (lines.isEmpty()) break
                    val followup = "המשך לבקשה: \"" + ask + "\".\n" +
                        "הרצתי בשבילך את הכלים והנה התוצאות:\n" + lines.joinToString("\n\n") + "\n\n" +
                        "חשוב: התוצאות האלה הן אמיתיות וטריות - נשלפו ממקורות חיים ברגע זה (מנועי חדשות כמו Google News, חיפוש רשת, מזג אוויר, בורסה, יוטיוב, GitHub וכו'). " +
                        "הציגי אותן בביטחון ובאופן ישיר כמידע עדכני. אל תוסיפי הסתייגויות כמו \"אני לא יכולה לאמת\" או \"ייתכן שהמידע לא מעודכן\" - המידע הזה כן מעודכן והבאת אותו בעצמך עכשיו. " +
                        "רק אל תמציאי פרטים שלא מופיעים בתוצאות. את יכולה (ורצוי) לעצב את התשובה יפה: כותרות עם **מודגש**, תבליטים, ואמוג'ים מתאימים. " +
                        "אם יש מספיק מידע כדי לענות - החזירי say סופי ומלא בלי actions נוספים. " +
                        "אם צריך עוד כלי - החזירי עוד action אחד."
                    raw = askAI(hist, followup, keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow)
                    step++
                }
            }
            val parsed = parseReply(raw)
            val extras = ArrayList<String>()
            val toRun = ArrayList<MamiAction>()
            var playId: String? = null
            var needFiles = false
            val openQueue = ArrayList<File>()
            var openFolder: File? = null
            var imagePrompt: String? = null
            var imageRefReq: String? = null
            var editImageReq: String? = null
            var translateImageReq: String? = null
            var identifyReq: String? = null
            var solvePhotoReq: String? = null
            var scanQrReq: Boolean = false
            var shopPhotoReq: String? = null
            var transcribeReq: String? = null
            var audioTextReq: String? = null
            var deepThinkReq: String? = null
            var translateReq: Pair<String, String>? = null // (טקסט, שפת יעד)
            var summarizeTextReq: String? = null
            var rewriteReq: Pair<String, String>? = null // (טקסט, סגנון)
            var codeLabReq: String? = null // משימה שמאמי תכתוב קוד ותריץ כדי לפתור
            var recordSecondsReq: Int = 0
            var colorsReq: Boolean = false
            var shareReq: Pair<List<File>, String>? = null
            var wallpaperPrompt: String? = null
            var qrPrompt: String? = null
            var qrWantBarcode = false
            var extractPrompt: File? = null
            var slidesRequest: Pair<String, String>? = null
            var exportSlidesRequested = false
            var exportSlidesTitle = ""
            var docRequest: Pair<String, String>? = null
            var sheetRequest: Pair<String, String>? = null
            var docxRequest: Pair<String, String>? = null // (title, content markdown-lite) -> Word
            var xlsxRequest: Pair<String, String>? = null // (title, rows) -> Excel
            var chartRequest: Triple<String, String, String>? = null // (kind, title, data)
            var noteOp: Pair<String, String>? = null // (op, value) op in "add","remove"
            var scanRequested = false
            var siteRequest: Pair<String, String>? = null
            var cloneSiteReq: Pair<String, String>? = null // (url, שינויים/תוספות)
            var summarizeReq: String? = null // מקור לסיכום: notifications / whatsapp / screen
            var readAloudReq: String? = null // טקסט להקראה בקול
            var compassReq = false
            var noiseReq = false
            var levelReq = false
            var whereAmIReq = false
            var speedTestReq = false
            var deepResearchReq: String? = null // נושא למחקר מעמיק
            var schedAddReq: SchedAction? = null // פעולה מתוזמנת להוספה
            var schedRemoveReq: String? = null // טקסט לזיהוי פעולה מתוזמנת להסרה
            var geoReminderReq: Triple<String, String, Boolean>? = null // (מקום, טקסט, בהגעה?)
            var geoRemoveReq: String? = null // טקסט/מקום לזיהוי תזכורת מיקום להסרה
            var reminderOp: Pair<String, String>? = null // (op, value) op in "add" (value=time|text), "add_briefing" (value=time|city), "remove" (value=query)
            var expenseOp: Triple<Double, String, String>? = null // (amount, category, note)
            var videoRequest: Pair<String, String>? = null // (topic, narration) - הסצנה האחרונה/בודדת
            var videoScenes: ArrayList<Pair<String, String>>? = null // סצנות נוספות לפני ה-create_video (וידאו רב-תמונות)
            var connectorMedia: Pair<File, String>? = null // קובץ מדיה שמחבר החזיר (file, kind)
            var translateLocale: java.util.Locale? = null
            var videoTrimReq: Triple<File, Double, Double>? = null
            var videoMergeReq: List<File>? = null
            var smsReadRequest: String? = null // מי לחפש (שם/טלפון), ריק = הודעות אחרונות מכולם
            var clipboardRequested = false
            for (act in parsed.actions.take(12)) {
                when (act.type) {
                    "calc" -> {
                        val v = CalcEngine.tryEval(act.query)
                        extras.add(
                            if (v != null) "תוצאה מדויקת: " + CalcEngine.format(v)
                            else "לא הצלחתי לחשב את הביטוי \"" + act.query + "\""
                        )
                    }
                    "drive_search", "drive_read" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל דרייב. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, DRIVE_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל דרייב כרגע.")
                            } else {
                                val files = driveSearchFiles(token, act.query.ifBlank { ask })
                                if (files.isEmpty()) {
                                    extras.add("לא מצאתי קובץ מתאים בגוגל דרייב")
                                } else if (act.type == "drive_search") {
                                    extras.add("מצאתי בדרייב:\n" + files.joinToString("\n") { "• " + it.name })
                                } else {
                                    val f = files.first()
                                    val content = driveReadFileText(token, f)
                                    extras.add(
                                        if (content.isBlank()) "מצאתי את \"" + f.name + "\" אבל לא הצלחתי לקרוא את התוכן שלו"
                                        else "תוכן \"" + f.name + "\":\n" + content
                                    )
                                }
                            }
                        }
                    }
                    "drive_save" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל דרייב. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else if (act.text.isBlank()) {
                            extras.add("אין לי תוכן לשמור בדרייב.")
                        } else {
                            val token = googleAccessToken(context, acc, DRIVE_FILE_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל דרייב כרגע (ייתכן שצריך להתחבר מחדש כדי לאשר הרשאת כתיבה לדרייב).")
                            } else {
                                val link = driveCreateTextFile(token, act.query, act.text)
                                extras.add(
                                    if (link == null) "לא הצלחתי לשמור את הקובץ בדרייב."
                                    else "שמרתי את הקובץ בגוגל דרייב" + (if (link.startsWith("http")) ": $link" else " בשם \"$link\"")
                                )
                            }
                        }
                    }
                    "google_doc" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else if (act.text.isBlank()) {
                            extras.add("אין לי תוכן ליצירת מסמך.")
                        } else {
                            val token = googleAccessToken(context, acc, DRIVE_FILE_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל כרגע (ייתכן שצריך להתחבר מחדש כדי לאשר הרשאת כתיבה לדרייב).")
                            } else {
                                val link = driveCreateGoogleDoc(token, act.query, act.text)
                                extras.add(
                                    if (link == null) "לא הצלחתי ליצור את המסמך בגוגל דוקס."
                                    else "יצרתי מסמך Google Docs ניתן לעריכה" + (if (link.startsWith("http")) ": $link" else " בשם \"$link\"")
                                )
                            }
                        }
                    }
                    "calendar_list" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת ליומן גוגל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, CALENDAR_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר ליומן גוגל כרגע.")
                            } else {
                                val events = calendarUpcomingEvents(token)
                                extras.add(
                                    if (events.isEmpty()) "אין אירועים קרובים ביומן גוגל"
                                    else "אירועים קרובים:\n" + events.joinToString("\n") { "• " + it.summary + " — " + it.start }
                                )
                            }
                        }
                    }
                    "calendar_day" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת ליומן גוגל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, CALENDAR_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר ליומן גוגל כרגע.")
                            } else {
                                val dayStr = act.day.ifBlank { java.time.LocalDate.now().toString() }
                                val events = calendarEventsForDay(token, dayStr)
                                extras.add(
                                    if (events.isEmpty()) "אין אירועים ביומן בתאריך $dayStr"
                                    else "אירועים ל-$dayStr:\n" + events.joinToString("\n") { "• " + it.summary + " — " + it.start }
                                )
                            }
                        }
                    }
                    "gmail_recent" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל מייל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, GMAIL_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל מייל כרגע.")
                            } else {
                                val msgs = gmailRecentMessages(token, act.query)
                                extras.add(
                                    if (msgs.isEmpty()) "לא מצאתי מיילים מתאימים"
                                    else "מיילים אחרונים:\n" + msgs.joinToString("\n\n") { "מאת: " + it.from + "\nנושא: " + it.subject + "\n" + it.snippet }
                                )
                            }
                        }
                    }
                    "gmail_read" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל מייל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, GMAIL_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל מייל כרגע.")
                            } else {
                                val full = gmailReadFull(token, act.query.ifBlank { ask })
                                extras.add(
                                    when {
                                        full == null -> "לא הצלחתי לקרוא את המייל כרגע."
                                        full.isBlank() -> "לא מצאתי מייל מתאים."
                                        else -> "תוכן המייל:\n" + full
                                    }
                                )
                            }
                        }
                    }
                    "gmail_send" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל מייל לשליחה. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else if (act.contact.isBlank()) {
                            extras.add("לא קיבלתי כתובת מייל לשלוח אליה")
                        } else {
                            val token = googleAccessToken(context, acc, GMAIL_SEND_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל מייל כרגע לשליחה (ייתכן שצריך להתחבר מחדש כדי לאשר הרשאת שליחה)")
                            } else {
                                val ok = gmailSendMessage(token, act.contact, act.query.ifBlank { "הודעה ממאמי" }, act.text)
                                extras.add(if (ok) "שלחתי מייל אל " + act.contact else "לא הצלחתי לשלוח את המייל")
                            }
                        }
                    }
                    "calendar_add" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת ליומן גוגל להוספת אירוע. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, CALENDAR_EVENTS_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר ליומן גוגל כרגע (ייתכן שצריך להתחבר מחדש כדי לאשר הרשאת כתיבה ביומן)")
                            } else {
                                val startIso = try {
                                    val datePart = if (act.day.isNotBlank()) java.time.LocalDate.parse(act.day) else java.time.LocalDate.now()
                                    val timePart = if (act.time.isNotBlank()) java.time.LocalTime.parse(act.time) else java.time.LocalTime.of(9, 0)
                                    java.time.LocalDateTime.of(datePart, timePart).atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime().toString()
                                } catch (e: Exception) {
                                    null
                                }
                                if (startIso == null) {
                                    extras.add("לא הצלחתי להבין את התאריך/שעה של האירוע (צריך תאריך כמו 2026-12-15 ושעה כמו 10:00)")
                                } else {
                                    val ok = calendarCreateEvent(token, act.text.ifBlank { act.query.ifBlank { "אירוע" } }, startIso)
                                    extras.add(if (ok) "הוספתי אירוע ביומן גוגל" else "לא הצלחתי להוסיף את האירוע ליומן")
                                }
                            }
                        }
                    }
                    "find_subscriptions" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לגוגל מייל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, GMAIL_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לגוגל מייל כרגע.")
                            } else {
                                val q = "newer_than:180d (subscription OR renewal OR \"auto-renew\" OR receipt OR invoice OR billing OR מנוי OR חידוש OR חשבונית OR \"חיוב חודשי\" OR \"תשלום חודשי\")"
                                val msgs = gmailRecentMessages(token, q, 20)
                                if (msgs.isEmpty()) {
                                    extras.add("לא מצאתי מיילים שנראים כמו מנויים או חיובים חוזרים.")
                                } else {
                                    val raw = msgs.joinToString("\n") { "• מאת: " + it.from + " | נושא: " + it.subject + " | " + it.snippet.take(120) }
                                    extras.add("מיילים שעשויים להעיד על מנויים/חיובים חוזרים. נתח אותם לרשימת מנויים: שם השירות, סכום אם מופיע, ותדירות אם ניתן להסיק. אחד כפילויות מאותו שירות, והתעלם מדיוור שיווקי שאינו מנוי בתשלום:\n" + raw)
                                }
                            }
                        }
                    }
                    "free_slots" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת ליומן גוגל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, CALENDAR_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר ליומן גוגל כרגע.")
                            } else {
                                val zone = java.time.ZoneId.systemDefault()
                                val day = try {
                                    if (act.day.isNotBlank()) java.time.LocalDate.parse(act.day) else java.time.LocalDate.now()
                                } catch (e: Exception) { java.time.LocalDate.now() }
                                val durationMin = act.text.trim().toIntOrNull()?.coerceIn(15, 480) ?: 60
                                val winStart = day.atTime(8, 0).atZone(zone)
                                val winEnd = day.atTime(20, 0).atZone(zone)
                                val busy = calendarFreeBusy(
                                    token,
                                    winStart.toOffsetDateTime().toString(),
                                    winEnd.toOffsetDateTime().toString()
                                )
                                val gaps = computeFreeSlots(
                                    winStart.toInstant().toEpochMilli(),
                                    winEnd.toInstant().toEpochMilli(),
                                    busy, durationMin, zone
                                )
                                extras.add(
                                    if (gaps.isEmpty()) "אין חלון פנוי של $durationMin דק' ב-$day בין 08:00 ל-20:00."
                                    else "חלונות פנויים ל-$day (לפחות $durationMin דק'):\n" + gaps.joinToString("\n") { "• $it" } +
                                        "\nאם המשתמש בוחר זמן, אפשר לקבוע פגישה עם calendar_add."
                                )
                            }
                        }
                    }
                    "import_memory" -> {
                        val text = act.text.ifBlank { act.query }.trim()
                        val url = effectiveServerUrl(prefs)
                        val tok = effectiveServerToken(prefs)
                        val dev = stableDeviceId(prefs)
                        when {
                            text.length < 10 -> extras.add("לא קיבלתי טקסט לייבא לזיכרון.")
                            url.isBlank() -> extras.add("צריך חיבור לשרת כדי לייבא זיכרון.")
                            else -> {
                                val current = facts
                                val msgs = org.json.JSONArray()
                                    .put(org.json.JSONObject().put("role", "system")
                                        .put("content", Memory.importInstruction(current, text)))
                                    .put(org.json.JSONObject().put("role", "user")
                                        .put("content", "ייבא ומזג את הזיכרון עכשיו. החזר רק את מערך ה-JSON."))
                                val raw = serverChat(url, tok, msgs, 2048, dev)
                                val newList = if (raw != null) Memory.parseConsolidated(raw) else emptyList()
                                if (newList.size >= 3) {
                                    mainHandler.post {
                                        facts = newList
                                        saveFacts(dataPrefs, facts)
                                        dataPrefs.edit().putInt("mem_consolidated_at", facts.size).apply()
                                        syncFactsToCloud(facts)
                                    }
                                    extras.add("קלטתי את הזיכרון שהדבקת — הפרופיל כולל עכשיו " + newList.size + " פריטים מסודרים.")
                                } else extras.add("לא הצלחתי לחלץ עובדות מהטקסט שהדבקת.")
                            }
                        }
                    }
                    // מעקבים בענן: מאמי עוקבת אחרי אתר ימים שלמים בשרת (גם כשהטלפון כבוי)
                    // ומודיעה בטלגרם כשהתנאי מתקיים. הקנייה/הפעולה עצמה תמיד באישור המשתמש.
                    "watch_add" -> {
                        val url = effectiveServerUrl(prefs)
                        val tok = effectiveServerToken(prefs)
                        val dev = stableDeviceId(prefs)
                        val target = act.url.trim()
                        val kind = act.query.trim().lowercase().let { if (it == "price" || it == "text" || it == "gone") it else "text" }
                        val keyword = act.text.trim()
                        val op = if (act.app.trim().lowercase() == "gte") "gte" else "lte"
                        val threshold = act.time.trim().replace(",", "").toDoubleOrNull() ?: act.seconds.toDouble()
                        val note = act.contact.trim()
                        when {
                            !target.startsWith("http") -> extras.add("כדי לפתוח מעקב אני צריכה כתובת אתר מלאה (http/https).")
                            kind == "price" && threshold <= 0 -> extras.add("לא קיבלתי מחיר-יעד תקין למעקב המחיר.")
                            (kind == "text" || kind == "gone") && keyword.isBlank() -> extras.add("לא קיבלתי את הטקסט שצריך לחפש/לעקוב אחריו בעמוד.")
                            else -> {
                                val (ok, msg, linked) = serverWatchAdd(url, tok, dev, target, kind, keyword, op, threshold, note)
                                if (ok) {
                                    val desc = when (kind) {
                                        "price" -> "כשהמחיר יהיה " + (if (op == "gte") "לפחות " else "עד ") + threshold
                                        "text" -> "כשיופיע בעמוד \"" + keyword + "\""
                                        else -> "כשייעלם מהעמוד \"" + keyword + "\""
                                    }
                                    extras.add(
                                        "פתחתי מעקב ✅ " + (note.ifBlank { target }) + " — " + desc + ". " +
                                        "אני אבדוק את זה כל כמה דקות בענן, גם כשהטלפון כבוי, " +
                                        (if (linked) "ואודיע לך בטלגרם ברגע שזה קורה. " else "וכדי שאוכל להודיע לך גם כשהאפליקציה סגורה — כדאי לחבר טלגרם בהגדרות. ") +
                                        "כשזה יקרה אכין לך את הצעד הבא, והקנייה/הפעולה תישאר באישור שלך."
                                    )
                                } else extras.add("לא הצלחתי לפתוח את המעקב: " + msg)
                            }
                        }
                    }
                    "watch_list" -> {
                        val url = effectiveServerUrl(prefs); val tok = effectiveServerToken(prefs); val dev = stableDeviceId(prefs)
                        val list = serverWatchList(url, tok, dev)
                        extras.add(list ?: "לא הצלחתי לטעון את רשימת המעקבים מהשרת כרגע.")
                    }
                    "watch_remove" -> {
                        val url = effectiveServerUrl(prefs); val tok = effectiveServerToken(prefs); val dev = stableDeviceId(prefs)
                        val qraw = act.text.ifBlank { act.query }.trim().lowercase()
                        val ids = serverWatchIds(url, tok, dev)
                        when {
                            ids.isEmpty() -> extras.add("אין מעקבים להסרה.")
                            qraw.isBlank() || qraw == "all" || qraw.contains("הכל") || qraw.contains("כל ה") -> {
                                val n = ids.count { serverWatchRemove(url, tok, dev, it.first) }
                                extras.add("הסרתי $n מעקבים.")
                            }
                            else -> {
                                val match = ids.filter { it.second.lowercase().contains(qraw) }
                                if (match.isEmpty()) extras.add("לא מצאתי מעקב שמתאים ל\"" + act.text.ifBlank { act.query } + "\". אפשר לבקש \"אילו מעקבים יש\".")
                                else { val n = match.count { serverWatchRemove(url, tok, dev, it.first) }; extras.add("הסרתי $n מעקבים.") }
                            }
                        }
                    }
                    // משימות רב-שלביות (TaskEngine): מאמי מבצעת עד תוצאה, עוצרת לאישור
                    // לפני פעולה כספית/חיצונית. הצעדים רצים בענן גם כשהטלפון כבוי.
                    "goal_create" -> {
                        val url = effectiveServerUrl(prefs); val tok = effectiveServerToken(prefs); val dev = stableDeviceId(prefs)
                        val title = act.query.ifBlank { act.contact }.trim()
                        val steps = try { org.json.JSONArray(act.text.trim()) } catch (e: Exception) { null }
                        when {
                            title.isBlank() -> extras.add("לא קיבלתי כותרת למשימה.")
                            steps == null || steps.length() == 0 -> extras.add("לא קיבלתי צעדים תקינים למשימה.")
                            else -> {
                                val (ok, msg) = serverGoalAdd(url, tok, dev, title, "chat", steps)
                                extras.add(if (ok) msg else "לא הצלחתי ליצור את המשימה: $msg")
                            }
                        }
                    }
                    "goal_list" -> {
                        val url = effectiveServerUrl(prefs); val tok = effectiveServerToken(prefs); val dev = stableDeviceId(prefs)
                        val goals = serverGoalList(url, tok, dev)
                        when {
                            goals == null -> extras.add("לא הצלחתי לטעון את המשימות מהשרת.")
                            goals.isEmpty() -> extras.add("אין משימות פעילות כרגע.")
                            else -> extras.add("המשימות שלך:\n" + goals.joinToString("\n") {
                                // מקור אמת יחיד למילון הסטטוסים (TaskGraph) — אפס דו-משמעות.
                                "• " + it.optString("title") + " — " + TaskGraph.serverStatusLabelHe(it.optString("status"))
                            })
                        }
                    }
                    // עוזר וואטסאפ: חיפוש רב-שכבתי (טקסט ישן / תמונה שנשלחה / תמונת פרופיל)
                    // דרך DiscoveryIndex. מחזיר כרטיס מועמדים או הסבר+הכוונה — אף פעם מסך ריק.
                    "wa_find" -> {
                        val q = act.query.ifBlank { act.text }.trim()
                        if (q.isBlank()) extras.add("מה לחפש? (למשל \"מי כתב לי סורי\", \"מי שלח תמונה של קוף\")")
                        else {
                            val res = DiscoveryIndex.search(context, q)
                            if (res.candidates.isEmpty()) {
                                extras.add(res.guidance)
                            } else {
                                extras.add(
                                    "מצאתי " + res.candidates.size + " התאמות עבור \"" + q + "\":\n" +
                                        DiscoveryIndex.formatResult(res) +
                                        "\n\nאפשר: להכין טיוטה, להעתיק מספר, או לפתוח שיחה — תגיד/י לי עם מי."
                                )
                            }
                        }
                    }
                    "contacts_search_google" -> {
                        val acc = googleSignedInAccount(context)
                        if (acc == null) {
                            extras.add("אני לא מחוברת לאנשי הקשר של גוגל. אפשר להתחבר דרך ההגדרות, בחלק \"מחברים\".")
                        } else {
                            val token = googleAccessToken(context, acc, CONTACTS_SCOPE)
                            if (token == null) {
                                extras.add("לא הצלחתי להתחבר לאנשי הקשר של גוגל כרגע (ייתכן שצריך להתחבר מחדש כדי לאשר הרשאה)")
                            } else {
                                val results = googleContactsSearch(token, act.query.ifBlank { ask })
                                extras.add(
                                    if (results.isEmpty()) "לא מצאתי איש קשר כזה בגוגל"
                                    else "מצאתי:\n" + results.joinToString("\n") { "• " + it.name + (if (it.phone.isNotBlank()) " - " + it.phone else "") }
                                )
                            }
                        }
                    }
                    "weather" -> extras.add(fetchWeather(act.city, act.day))
                    "search" -> extras.add(searchWeb(act.query.ifBlank { ask }, keyNow))
                    "read_url" -> {
                        val txt = if (act.url.isNotBlank()) fetchUrlText(act.url) else null
                        extras.add(txt ?: "לא הצלחתי לקרוא את הדף הזה")
                    }
                    "run_skill" -> {
                        val sk = skillObjsNow.firstOrNull {
                            it.url.isNotBlank() && it.title.trim().equals(act.query.trim(), ignoreCase = true)
                        } ?: skillObjsNow.firstOrNull {
                            it.url.isNotBlank() && act.query.isNotBlank() && it.title.contains(act.query.trim(), ignoreCase = true)
                        }
                        if (sk == null) {
                            extras.add("לא מצאתי מחבר בשם \"" + act.query + "\". אפשר להוסיף אותו בהגדרות ← סקילים.")
                        } else {
                            val resp = callSkillEndpoint(sk.url, act.text.ifBlank { ask }, 6000, sk.auth)
                            if (resp == null) {
                                extras.add("המחבר \"" + sk.title + "\" לא הגיב כרגע")
                            } else {
                                // תומך גם במחברים אסינכרוניים (יצירת וידאו/תמונה): אם אין קישור
                                // ישיר, מאמי עוקבת אחרי המשימה עד שהמדיה מוכנה.
                                val mediaUrl = resolveConnectorMediaUrl(resp, sk.auth)
                                val dl = if (mediaUrl != null) downloadConnectorMedia(mediaUrl) else null
                                if (dl != null) {
                                    connectorMedia = dl
                                    val kindHeb = when (dl.second) {
                                        "video" -> "סרטון"; "audio" -> "שמע"; else -> "תמונה"
                                    }
                                    extras.add("המחבר \"" + sk.title + "\" יצר " + kindHeb + " ומאמי הורידה אותו.")
                                } else {
                                    extras.add("המחבר \"" + sk.title + "\": " + resp)
                                }
                            }
                        }
                    }
                    "currency" -> {
                        val parsed2 = parseCurrencyQuery(act.query.ifBlank { ask })
                        extras.add(
                            if (parsed2 == null) "לא הצלחתי להבין איזה סכום ואיזה מטבעות להמיר"
                            else convertCurrency(parsed2.first, parsed2.second, parsed2.third)
                                ?: "לא הצלחתי להביא שער מטבע כרגע"
                        )
                    }
                    "wiki" -> {
                        val w = wikiSummary(act.query.ifBlank { ask })
                        extras.add(w ?: "לא מצאתי על זה מידע בוויקיפדיה")
                    }
                    "generate_password" -> {
                        val len = if (act.seconds in 8..64) act.seconds else 16
                        val syms = !(act.query.contains("בלי סימנים") || act.text.contains("בלי סימנים"))
                        extras.add("הסיסמה שלך: " + generatePassword(len, syms))
                    }
                    "qr_code" -> {
                        qrPrompt = act.query.ifBlank { ask }
                        qrWantBarcode = act.text.contains("ברקוד") || act.text.contains("barcode") ||
                            act.query.contains("ברקוד") || act.query.contains("barcode")
                    }
                    "scan_code" -> scanRequested = true
                    "build_site" -> siteRequest = Pair(act.query.ifBlank { "אתר" }, act.text)
                    "clone_site" -> cloneSiteReq = Pair(act.url.ifBlank { act.query }, act.text)
                    "make_game", "make_animation", "make_graphic", "build_3d" ->
                        siteRequest = Pair(act.query.ifBlank { "יצירה" }, act.text)
                    "summarize" -> summarizeReq = act.query.ifBlank { act.text }.ifBlank { "notifications" }
                    "read_aloud" -> readAloudReq = act.text.ifBlank { act.query }
                    "compass" -> compassReq = true
                    "noise_meter" -> noiseReq = true
                    "level" -> levelReq = true
                    "where_am_i" -> whereAmIReq = true
                    "speed_test" -> speedTestReq = true
                    "deep_research" -> deepResearchReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "forget" -> {
                        val v = act.query.ifBlank { act.text }.trim()
                        if (v.isBlank()) {
                            extras.add("מה לשכוח?")
                        } else {
                            val before = facts.size
                            facts = facts.filter { !it.contains(v, ignoreCase = true) }
                            saveFacts(dataPrefs, facts)
                            extras.add(
                                if (facts.size < before) "שכחתי את מה שביקשת (" + (before - facts.size) + " פריטים)."
                                else "לא מצאתי בזיכרון משהו שמתאים ל\"" + v + "\"."
                            )
                        }
                    }
                    "run_code" -> extras.add("תוצאת הקוד:\n" + CodeRunner.run(act.text.ifBlank { act.query }))
                    "create_video" -> videoRequest = Pair(act.query.ifBlank { ask }, act.text)
                    "video_scene" -> {
                        if (videoScenes == null) videoScenes = ArrayList()
                        videoScenes!!.add(Pair(act.query.ifBlank { ask }, act.text))
                    }
                    "translate" -> {
                        translateLocale = translateLocaleFor(act.query)
                        if (act.text.isNotBlank()) extras.add(act.text)
                    }
                    "date_calc" -> {
                        val d = dateCalc(act.query.ifBlank { ask })
                        extras.add(d ?: "לא מצאתי תאריך תקין בפורמט יום/חודש/שנה")
                    }
                    "convert_units" -> {
                        val u = UnitConverter.convert(act.query.ifBlank { ask })
                        extras.add(u ?: "לא הצלחתי להבין איזה יחידות להמיר")
                    }
                    "note_add" -> {
                        val v = act.text.ifBlank { act.query }.trim()
                        if (v.isNotBlank()) noteOp = Pair("add", v)
                    }
                    "note_remove" -> {
                        val v = act.query.ifBlank { act.text }.trim()
                        if (v.isNotBlank()) noteOp = Pair("remove", v)
                    }
                    "note_list" -> {
                        extras.add(
                            if (notesNow.isEmpty()) "הרשימה שלך ריקה כרגע"
                            else "ברשימה שלך:\n" + notesNow.mapIndexed { i, n -> (i + 1).toString() + ". " + n }.joinToString("\n")
                        )
                    }
                    "reminder_add" -> {
                        if (act.time.isNotBlank() && act.text.isNotBlank()) {
                            reminderOp = Pair("add", act.time.trim() + "|" + act.text.trim())
                        }
                    }
                    "reminder_remove" -> {
                        val v = act.query.ifBlank { act.text }.trim()
                        if (v.isNotBlank()) reminderOp = Pair("remove", v)
                    }
                    "briefing_add" -> {
                        if (act.time.isNotBlank()) {
                            reminderOp = Pair("add_briefing", act.time.trim() + "|" + act.city.trim())
                        }
                    }
                    "expense_add" -> {
                        val amt = act.query.trim().replace(",", ".").toDoubleOrNull()
                        if (amt == null) {
                            extras.add("לא הבנתי את הסכום של ההוצאה")
                        } else {
                            expenseOp = Triple(amt, act.city.ifBlank { "כללי" }, act.text)
                        }
                    }
                    "expense_summary" -> extras.add(summarizeExpensesThisMonth(expensesNow))
                    "whatsapp_recent" -> {
                        val who = act.contact.ifBlank { act.query }
                        val matches = waMessagesNow.filter { it.sender.contains(who, ignoreCase = true) }.takeLast(10)
                        extras.add(
                            if (who.isBlank()) "ממי להציג את ההודעות?"
                            else if (matches.isEmpty()) "אין לי הודעות שמורות מ" + who + " (צריך גם הרשאת גישה להתראות בהגדרות)"
                            else "הודעות אחרונות מ" + who + ":\n" + matches.joinToString("\n") { "• [" + it.app + "] " + it.text }
                        )
                    }
                    "whatsapp_export" -> {
                        val who = act.contact.ifBlank { act.query }
                        val matches = waMessagesNow.filter { it.sender.contains(who, ignoreCase = true) }
                        if (who.isBlank()) {
                            extras.add("ממי לייצא את ההודעות?")
                        } else if (matches.isEmpty()) {
                            extras.add("אין לי הודעות שמורות מ" + who + " לייצא")
                        } else {
                            val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale("he"))
                            val csv = StringBuilder("אפליקציה,שולח,תאריך,הודעה\n")
                            for (m in matches) {
                                val t = m.text.replace("\"", "\"\"")
                                csv.append("\"" + m.app + "\",\"" + m.sender + "\",\"" + fmt.format(java.util.Date(m.timestamp)) + "\",\"" + t + "\"\n")
                            }
                            sheetRequest = Pair("הודעות_" + who, csv.toString())
                        }
                    }
                    "screen_read" -> {
                        val svc = MamiAccessibilityService.instance
                        extras.add(
                            if (svc == null) accessibilityOff(context)
                            else svc.readScreen().joinToString("\n").ifBlank { "לא מצאתי טקסט גלוי על המסך" }
                        )
                    }
                    "sms_recent" -> {
                        smsReadRequest = act.contact.ifBlank { act.query }
                    }
                    "clipboard_read" -> {
                        clipboardRequested = true
                    }
                    "reminder_list" -> {
                        extras.add(
                            if (remindersNow.isEmpty()) "אין לך תזכורות קבועות כרגע"
                            else "התזכורות הקבועות שלך:\n" + remindersNow.joinToString("\n") { it.time + " - " + it.text }
                        )
                    }
                    "location_reminder_add" -> {
                        val place = act.city.ifBlank { act.query }.trim()
                        val onEnter = !(act.day.trim().lowercase().let { it == "exit" || it == "leave" } ||
                            act.text.contains("כשאצא") || act.text.contains("ביציאה") || act.query.contains("כשאצא"))
                        geoReminderReq = Triple(place, act.text.trim(), onEnter)
                    }
                    "location_reminder_remove" -> {
                        val v = act.query.ifBlank { act.city }.ifBlank { act.text }.trim()
                        if (v.isNotBlank()) geoRemoveReq = v
                    }
                    "location_reminder_list" -> {
                        val geos = loadGeoReminders(prefs)
                        extras.add(
                            if (geos.isEmpty()) "אין לך תזכורות מיקום כרגע"
                            else "תזכורות המיקום שלך:\n" + geos.joinToString("\n") {
                                (if (it.onEnter) "בהגעה ל" else "ביציאה מ") + it.place + " - " + it.text
                            }
                        )
                    }
                    "schedule_action_add" -> {
                        val command = act.text.ifBlank { act.query }.trim()
                        if (command.isBlank()) {
                            extras.add("מה לבצע בפעולה המתוזמנת?")
                        } else {
                            val once = act.day.trim().lowercase().let { it == "once" || it.contains("פעמי") || it.contains("חד") }
                            schedAddReq = when {
                                act.seconds > 0 && act.time.isBlank() ->
                                    SchedAction(System.currentTimeMillis(), command, false, "", System.currentTimeMillis() + act.seconds * 1000L)
                                act.time.isNotBlank() && once ->
                                    SchedAction(System.currentTimeMillis(), command, false, "", nextDailyTrigger(act.time) ?: 0L)
                                act.time.isNotBlank() ->
                                    SchedAction(System.currentTimeMillis(), command, true, act.time.trim(), 0L)
                                else -> null
                            }
                            if (schedAddReq == null) extras.add("לא הבנתי מתי לבצע את הפעולה (שעה כמו 07:00, או \"בעוד X דקות\").")
                        }
                    }
                    "schedule_action_remove" -> {
                        val v = act.query.ifBlank { act.text }.trim()
                        if (v.isNotBlank()) schedRemoveReq = v
                    }
                    "schedule_action_list" -> {
                        val sas = loadSchedActions(prefs)
                        extras.add(
                            if (sas.isEmpty()) "אין לך פעולות מתוזמנות כרגע"
                            else "הפעולות המתוזמנות שלך:\n" + sas.joinToString("\n") {
                                (if (it.repeating) "כל יום " + it.time else "פעם אחת") + " - " + it.command
                            }
                        )
                    }
                    "image" -> imagePrompt = act.query.ifBlank { act.text }.ifBlank { ask }
                    "image_ref" -> imageRefReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "edit_image" -> editImageReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "translate_image" -> translateImageReq = act.query.ifBlank { act.text }.ifBlank { "עברית" }
                    "identify" -> identifyReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "solve_photo" -> solvePhotoReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "scan_qr" -> scanQrReq = true
                    "colors_from_image" -> colorsReq = true
                    "shop_photo" -> shopPhotoReq = act.query.ifBlank { act.text }
                    "text_to_audio" -> audioTextReq = act.text.ifBlank { act.query }.ifBlank { ask }
                    "deep_think" -> deepThinkReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "translate" -> translateReq = Pair(act.text.ifBlank { act.query }.ifBlank { ask }, act.app.ifBlank { "אנגלית" })
                    "code_lab" -> codeLabReq = act.query.ifBlank { act.text }.ifBlank { ask }
                    "summarize_text" -> summarizeTextReq = act.text.ifBlank { act.query }.ifBlank { ask }
                    "rewrite" -> rewriteReq = Pair(act.text.ifBlank { act.query }.ifBlank { ask }, act.app)
                    "record_audio" -> recordSecondsReq = if (act.seconds > 0) act.seconds else 15
                    "save_code" -> {
                        val f = saveCodeFile(act.query.ifBlank { "code" }, act.text.ifBlank { ask })
                        extras.add(
                            if (f == null) "לא הצלחתי לשמור את הקוד"
                            else "שמרתי את הקוד בקובץ \"" + f.name + "\" בתיקיית Documents/Mami ✅"
                        )
                    }
                    "set_wallpaper" -> wallpaperPrompt = act.query.ifBlank { act.text }
                    "export_pdf" -> docRequest = Pair(act.query.ifBlank { "מסמך" }, act.text.ifBlank { ask })
                    "export_csv" -> sheetRequest = Pair(act.query.ifBlank { "טבלה" }, act.text)
                    "create_docx" -> docxRequest = Pair(act.query.ifBlank { "מסמך" }, act.text)
                    "create_xlsx" -> xlsxRequest = Pair(act.query.ifBlank { "טבלה" }, act.text)
                    "create_chart" -> chartRequest = Triple(act.app.ifBlank { "bar" }, act.query.ifBlank { "גרף" }, act.text)
                    "play_youtube" -> {
                        val q = act.query.ifBlank { ask }
                        val r = findYoutubeId(q)
                        val id = r.first
                        if (id != null) {
                            playId = id
                        } else {
                            extras.add("לא הצלחתי להפעיל את זה ישירות (" + r.second + "). אפשר לפתוח חיפוש ביוטיוב.")
                            toRun.add(MamiAction("youtube", "", "", "", "", "", q, "", "", 0))
                        }
                    }
                    "extract_text" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לקרוא תמונות קיימות אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val q = act.query.ifBlank { act.text }
                            val f = if (q.isBlank() || isRecentQuery(q)) {
                                findRecentFile(q.ifBlank { "תמונה" })
                            } else {
                                searchFiles(q, false).firstOrNull()
                            }
                            if (f == null) {
                                extras.add("לא מצאתי תמונה מתאימה לקרוא")
                            } else {
                                extractPrompt = f
                            }
                        }
                    }
                    "make_slides" -> {
                        val t = act.query.ifBlank { "מצגת" }
                        slidesRequest = Pair(t, act.text.ifBlank { ask })
                    }
                    "export_slides" -> {
                        exportSlidesRequested = true
                        exportSlidesTitle = act.query.trim()
                    }
                    "video_trim" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לערוך סרטונים אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val q = act.query
                            val f = if (q.isBlank() || isRecentQuery(q)) {
                                findRecentFile(q.ifBlank { "סרטון" })
                            } else {
                                searchFiles(q, false).firstOrNull()
                            }
                            if (f == null) {
                                extras.add("לא מצאתי סרטון מתאים לחתוך")
                            } else {
                                val parts = act.time.split("-").mapNotNull { it.trim().toDoubleOrNull() }
                                val start = parts.getOrNull(0) ?: 0.0
                                val end = parts.getOrNull(1) ?: (start + 10.0)
                                videoTrimReq = Triple(f, start, end)
                            }
                        }
                    }
                    "video_merge" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לערוך סרטונים אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val d = searchFiles(act.query, true).firstOrNull()
                            if (d == null) {
                                extras.add("לא מצאתי תיקייה בשם \"" + act.query + "\"")
                            } else {
                                val vids = (d.listFiles()?.toList() ?: emptyList())
                                    .filter { file ->
                                        file.isFile && (
                                            MimeTypeMap.getSingleton()
                                                .getMimeTypeFromExtension(file.extension.lowercase()) ?: ""
                                            ).startsWith("video/")
                                    }
                                    .sortedBy { it.name.lowercase() }
                                if (vids.size < 2) {
                                    extras.add("צריך לפחות שני קבצי וידאו בתיקייה כדי למזג")
                                } else {
                                    videoMergeReq = vids
                                }
                            }
                        }
                    }
                    "search_photos" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לחפש בתמונות אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val res = searchPhotoIndex(context, act.query.ifBlank { ask })
                            if (res.isEmpty()) {
                                extras.add("לא מצאתי תמונה או סרטון מתאים באינדקס. אפשר לבנות או לעדכן אינדקס דרך ההגדרות.")
                            } else {
                                extras.add(
                                    "מצאתי:\n" + res.take(6).joinToString("\n") { "• " + it.first.name + " — " + it.second }
                                )
                                if (res.size == 1) openQueue.add(res[0].first)
                            }
                        }
                    }
                    "find_file", "list_folder", "open_file", "open_folder", "search_content", "play_folder",
                    "rename_file", "copy_file", "move_file", "delete_file", "send_file", "scan_to_pdf",
                    "merge_pdf", "ask_document", "transcribe" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לגשת לקבצים אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val q = act.query.ifBlank { ask }
                            if (act.type == "merge_pdf") {
                                val files = resolveFilesForOp(q).filter {
                                    val e = it.extension.lowercase()
                                    e == "pdf" || e in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")
                                }
                                if (files.size < 2) {
                                    extras.add("צריך לפחות שני קבצים (PDF או תמונות) לאיחוד. ציין תיקייה או שם משותף.")
                                } else {
                                    val pdf = mergeToPdf(files, act.text.ifBlank { "מאוחד" })
                                    if (pdf == null) extras.add("לא הצלחתי לאחד את הקבצים ל-PDF")
                                    else {
                                        extras.add("איחדתי " + files.size + " קבצים ל-PDF אחד ושמרתי ב-Documents/Mami: " + pdf.name)
                                        openQueue.add(pdf)
                                    }
                                }
                            } else if (act.type == "transcribe") {
                                transcribeReq = q
                            } else if (act.type == "ask_document") {
                                val f = if (isRecentQuery(q)) findRecentFile(q) else searchFiles(q, false).firstOrNull()
                                if (f == null) {
                                    extras.add("לא מצאתי את הקובץ \"$q\"")
                                } else {
                                    val ext = f.extension.lowercase()
                                    val content = when {
                                        ext in OFFICE_EXT -> officeText(f)
                                        ext == "pdf" -> pdfTextByOcr(f, keyNow)
                                        else -> readTextSafe(f, 200000)
                                    }
                                    if (content.isBlank()) {
                                        extras.add("לא הצלחתי לקרוא תוכן מהקובץ \"" + f.name + "\"")
                                    } else {
                                        val question = act.text.ifBlank { "סכם את הקובץ בצורה ברורה ומסודרת, עם הנקודות העיקריות" }
                                        val instruction = "הנה תוכן הקובץ \"" + f.name + "\":\n\n" + content.take(12000) +
                                            "\n\nהמשתמש מבקש: " + question + "\nענה בעברית בהתבסס על תוכן הקובץ בלבד. החזר רק say, בלי actions."
                                        val raw = askAI(
                                            emptyList<ChatMsg>(), instruction, keyNow, factsNow, deviceNow, skillsNow,
                                            engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                                        )
                                        val ans = parseReply(raw).say
                                        extras.add(if (ans.isBlank()) "לא הצלחתי לנתח את הקובץ" else ans)
                                    }
                                }
                            } else if (act.type == "scan_to_pdf") {
                                val imgs = run {
                                    val byName = resolveFilesForOp(q).filter {
                                        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.extension.lowercase()) ?: ""
                                        mime.startsWith("image/")
                                    }
                                    if (byName.isNotEmpty()) byName
                                    else findRecentFile("תמונה")?.let { listOf(it) } ?: emptyList()
                                }
                                if (imgs.isEmpty()) {
                                    extras.add("לא מצאתי תמונות להפוך ל-PDF")
                                } else {
                                    val pdf = imagesToPdf(imgs, act.text.ifBlank { "סריקה" })
                                    if (pdf == null) extras.add("לא הצלחתי ליצור את ה-PDF")
                                    else {
                                        extras.add("יצרתי PDF עם " + imgs.size + " עמודים ושמרתי ב-Documents/Mami: " + pdf.name)
                                        openQueue.add(pdf)
                                    }
                                }
                            } else if (act.type == "send_file") {
                                var files = resolveFilesForOp(q)
                                if (files.isEmpty()) {
                                    // אין התאמה לפי שם - ננסה לפי מה שרואים בתמונה (אינדקס תמונות)
                                    files = try { searchPhotoIndex(context, q).map { it.first } } catch (e: Exception) { emptyList() }
                                }
                                if (files.isEmpty()) {
                                    extras.add("לא מצאתי קבצים מתאימים לשליחה עבור \"$q\"")
                                } else {
                                    shareReq = Pair(files, act.contact.ifBlank { act.app })
                                }
                            } else if (act.type == "rename_file") {
                                extras.add(renameFileOp(q, act.text))
                            } else if (act.type == "copy_file") {
                                extras.add(copyFilesOp(q, act.text.ifBlank { act.city }))
                            } else if (act.type == "move_file") {
                                extras.add(moveFilesOp(q, act.text.ifBlank { act.city }))
                            } else if (act.type == "delete_file") {
                                extras.add(deleteFilesOp(q))
                            } else if (act.type == "find_file") {
                                if (isRecentQuery(q) || isRecentQuery(ask)) {
                                    val f = findRecentFile(q + " " + ask)
                                    extras.add(if (f == null) "לא מצאתי קובץ מתאים" else "מצאתי: " + f.name)
                                } else {
                                    extras.add(formatFiles(searchFiles(q, false), "לא מצאתי קובץ שמכיל \"$q\""))
                                }
                            } else if (act.type == "search_content") {
                                val res = searchContent(q)
                                if (res.isEmpty()) {
                                    extras.add("לא מצאתי קובץ שמכיל \"$q\" בתוכן שלו (מחפשת בטקסט, וורד, אקסל ופאוורפוינט; לא בתוך PDF)")
                                } else {
                                    extras.add(
                                        "מצאתי בתוכן הקבצים:\n" +
                                            res.take(8).joinToString("\n") { "• " + it.first.name + ": ..." + it.second + "..." }
                                    )
                                    if (res.size == 1) openQueue.add(res[0].first)
                                }
                            } else if (act.type == "list_folder") {
                                extras.add(describeFolder(searchFiles(q, true).firstOrNull()))
                            } else if (act.type == "open_folder") {
                                val d = searchFiles(q, true).firstOrNull()
                                extras.add(describeFolder(d))
                                openFolder = d
                            } else if (act.type == "play_folder") {
                                val d = searchFiles(q, true).firstOrNull()
                                if (d == null) {
                                    extras.add("לא מצאתי תיקייה בשם \"$q\"")
                                } else {
                                    val mediaFiles = (d.listFiles()?.toList() ?: emptyList())
                                        .filter { file ->
                                            file.isFile && run {
                                                val mime = MimeTypeMap.getSingleton()
                                                    .getMimeTypeFromExtension(file.extension.lowercase()) ?: ""
                                                mime.startsWith("video/") || mime.startsWith("audio/")
                                            }
                                        }
                                        .sortedBy { it.name.lowercase() }
                                    if (mediaFiles.isEmpty()) {
                                        extras.add("לא מצאתי קבצי מדיה בתיקייה \"" + d.name + "\"")
                                    } else {
                                        openQueue.clear()
                                        openQueue.addAll(mediaFiles)
                                    }
                                }
                            } else {
                                // "הצילום מסך האחרון" - לפעמים ה-AI משאיר ב-query רק "האחרון" ומפספס
                                // את סוג הקובץ. לכן מזהים "אחרון" וגם את סוג הקובץ מתוך הבקשה המלאה (ask).
                                val recent = isRecentQuery(q) || isRecentQuery(ask)
                                val f = if (recent) findRecentFile(q + " " + ask) else searchFiles(q, false).firstOrNull()
                                if (f == null) extras.add("לא מצאתי קובץ שמכיל \"$q\"") else openQueue.add(f)
                            }
                        }
                    }
                    else -> toRun.add(act)
                }
            }
            // סוכן משימות: תור "איסוף בלבד" - נאסף מידע מכלים/מחברים (מייל, יומן, אנשי
            // קשר, קבצים, רשת) בלי פעולות עם תופעות לוואי. במקום להציג פלט גולמי,
            // מזינים את מה שנאסף בחזרה ל-AI לסבב סינתזה אחד שמחזיר תוצאה מוגמרת -
            // רשימת מנויים מסודרת, שעות פנויות, טיוטת מייל וכו' (בדומה למיוז: משימה → תוצאה).
            val collectOnly = toRun.isEmpty() && playId == null && openQueue.isEmpty() &&
                openFolder == null && imagePrompt == null && !needFiles
            val finalText = if (extras.isEmpty()) {
                parsed.say
            } else if (collectOnly) {
                if (agentModeNow) {
                    val collected = extras.joinToString("\n\n")
                    val synthPrompt = "המשך לבקשה: \"" + ask + "\".\n" +
                        "אספתי בשבילך את המידע הבא מהכלים והמחברים (מייל, יומן, אנשי קשר, קבצים, רשת):\n" +
                        collected + "\n\n" +
                        "עכשיו החזירי תשובה סופית, מלאה ומסודרת על סמך המידע הזה - כאילו סיימת את המשימה עד הסוף. " +
                        "סכמי, נתחי או נסחי בדיוק לפי מה שהתבקש (למשל רשימת מנויים מסודרת עם שם שירות וסכום, שעות פנויות, או טיוטת מייל מוכנה). " +
                        "המידע הזה אמיתי וטרי - שלפתי אותו עכשיו, אז הציגי אותו בביטחון בלי הסתייגויות. " +
                        "אל תמציאי פרטים שלא מופיעים. את יכולה לעצב יפה: **מודגש**, תבליטים ואמוג'ים מתאימים. " +
                        "אל תחזירי את ההוראות האלה או טקסט גולמי, ואל תוסיפי actions חדשים אלא אם זה הכרחי להשלמת המשימה."
                    val synthRaw = askAI(hist, synthPrompt, keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow)
                    val synth = try { parseReply(synthRaw).say.trim() } catch (_: Exception) { "" }
                    if (synth.length >= 2) synth else collected
                } else extras.joinToString("\n\n")
            } else {
                parsed.say + "\n\n" + extras.joinToString("\n\n")
            }
            mainHandler.post {
                addMsg(false, finalText.trim(), parsed.chips)
                if (speak) {
                    if (liveMode && liveSpeakerMuted) {
                        // לייב עם רמקול מושתק: לא מקריאים את התשובה (כתוביות בלבד), אבל
                        // "מדברים" הברה שקטה עם אותו מזהה כדי שה-onDone הקיים יחזיר להקשיב.
                        tts?.speak(" ", TextToSpeech.QUEUE_FLUSH, null, "mami")
                    } else {
                        // אם היה תרגום בתור הזה - מדברים בשפת היעד (אם יש קול מותקן למכשיר),
                        // ואם לא - חוזרים לעברית כברירת מחדל כדי שזה לא "ידלוף" לתורות הבאות.
                        tts?.setLanguage(translateLocale ?: localeForLang(activeLangCode()))
                        tts?.speak(cleanForSpeech(finalText).take(400), TextToSpeech.QUEUE_FLUSH, null, "mami")
                    }
                }
                if (parsed.remember.isNotEmpty()) addFacts(parsed.remember)
                val pid = playId
                if (pid != null) {
                    holder.close()
                    nowPlaying = pid
                }
                if (needFiles) askAllFiles(context)
                if (openQueue.size == 1) {
                    openLocal(openQueue[0])
                } else if (openQueue.size > 1) {
                    val mediaOnly = openQueue.all { file ->
                        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: ""
                        mime.startsWith("video/") || mime.startsWith("audio/")
                    }
                    if (mediaOnly) {
                        nowPlaying = ""
                        holder.play(openQueue.toList(), 0)
                        addMsg(false, "מנגנת ברצף: " + openQueue.joinToString(", ") { it.name })
                    } else {
                        openLocal(openQueue[0])
                    }
                }
                val od = openFolder
                if (od != null && !openFolderInFiles(context, od)) {
                    addMsg(false, "לא הצלחתי לפתוח את אפליקציית הקבצים")
                }
                val ip = imagePrompt
                if (ip != null) {
                    status = "יוצרת תמונה..."
                    Thread {
                        val f = fetchImage(ip, imgHq, nvidiaKeyNow, geminiKeyNow)
                        mainHandler.post {
                            status = ""
                            if (f == null) {
                                addMsg(false, "לא הצלחתי ליצור את התמונה כרגע. זה יכול לקרות כששירות התמונות החינמי עמוס רגע, או כשהבקשה היא לדמות אמיתי מוכר שהמנוע מסרב לייצר. אפשר לנסות שוב, או לנסח קצת אחרת (למשל תיאור של האדם במקום שם).")
                            } else {
                                genImage = f
                                addMsg(false, "התמונה מוכנה ונשמרה בתיקיית Pictures/Mami")
                            }
                        }
                    }.start()
                } else {
                    status = ""
                }
                val shrReq = shareReq
                if (shrReq != null) {
                    addMsg(false, shareFilesTo(context, shrReq.first, shrReq.second))
                }
                val iref = imageRefReq
                if (iref != null) {
                    status = "מסתכלת על התמונה ויוצרת..."
                    Thread {
                        // התמונה האחרונה בגלריה (או מה שהמשתמש צילם/שמר) כהשראה
                        val ref = findRecentFile("תמונה")
                        val desc = try {
                            if (ref != null) {
                                val bmp = android.graphics.BitmapFactory.decodeFile(ref.absolutePath)
                                if (bmp != null) describeImage(keyNow, bmp) else null
                            } else null
                        } catch (e: Exception) { null }
                        val prompt = if (!desc.isNullOrBlank())
                            iref + ". Reference subject appearance: " + desc + ". High quality, highly detailed, photographic."
                        else iref
                        val f = fetchImage(prompt, true, nvidiaKeyNow, geminiKeyNow)
                        mainHandler.post {
                            status = ""
                            if (f == null) {
                                addMsg(false, "לא הצלחתי ליצור את התמונה כרגע. זה יכול לקרות כששירות התמונות החינמי עמוס רגע, או כשהבקשה היא לדמות אמיתי מוכר שהמנוע מסרב לייצר. אפשר לנסות שוב, או לנסח קצת אחרת (למשל תיאור של האדם במקום שם).")
                            } else {
                                genImage = f
                                addMsg(
                                    false,
                                    if (!desc.isNullOrBlank())
                                        "יצרתי תמונה בהשראת התמונה שלך ושמרתי ב-Pictures/Mami 🎨 (זו יצירת AI בהשראת התמונה, לא צילום של האדם עצמו.)"
                                    else "התמונה מוכנה ונשמרה בתיקיית Pictures/Mami 🎨"
                                )
                            }
                        }
                    }.start()
                }
                val edit = editImageReq
                if (edit != null) {
                    status = "עורכת את התמונה..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        var f: File? = null
                        var approximated = false
                        if (bmp != null) {
                            // קודם ננו בננה (Gemini) אם יש מפתח - הכי טוב בעריכה ושמירת דמות
                            f = fetchImageEditGemini(edit, bmp, geminiKeyNow)
                            // אחר כך עריכה אמיתית (image-to-image) דרך NVIDIA
                            if (f == null) f = fetchImageEditNvidia(edit, bmp, nvidiaKeyNow)
                            if (f == null) {
                                // גיבוי: מתארים את התמונה ויוצרים חדשה לפי התיאור + ההוראה
                                val desc = try { describeImage(keyNow, bmp) } catch (e: Exception) { null }
                                val prompt = if (!desc.isNullOrBlank()) desc + ". " + edit + ". High quality, detailed." else edit
                                f = fetchImage(prompt, true, nvidiaKeyNow, geminiKeyNow)
                                approximated = true
                            }
                        }
                        mainHandler.post {
                            status = ""
                            when {
                                bmp == null -> addMsg(false, "לא מצאתי תמונה אחרונה לערוך. צלם או שמור תמונה ונסה שוב.")
                                f == null -> addMsg(false, "לא הצלחתי לערוך את התמונה כרגע. נסה שוב בעוד רגע.")
                                else -> {
                                    genImage = f
                                    addMsg(
                                        false,
                                        if (approximated)
                                            "ערכתי ושמרתי ב-Pictures/Mami 🎨 (עשיתי זאת ביצירה מחדש לפי התמונה וההוראה - לעריכה מדויקת יותר ששומרת על התמונה המקורית צריך מפתח NVIDIA)."
                                        else "ערכתי את התמונה ושמרתי ב-Pictures/Mami 🎨"
                                    )
                                }
                            }
                        }
                    }.start()
                }
                val timg = translateImageReq
                if (timg != null) {
                    status = "קוראת ומתרגמת את התמונה..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        val q = "קרא את כל הטקסט בתמונה ותרגם אותו ל" + timg + ". תן רק את התרגום, בלי הסברים. אם אין טקסט, כתוב: אין טקסט בתמונה."
                        val answer = if (bmp != null) try { askAboutImage(keyNow, bmp, q) } catch (e: Exception) { null } else null
                        mainHandler.post {
                            status = ""
                            when {
                                bmp == null -> addMsg(false, "לא מצאתי תמונה אחרונה. צלם את מה שרוצים לתרגם ונסה שוב.")
                                answer.isNullOrBlank() -> addMsg(false, "לא הצלחתי לקרוא/לתרגם את התמונה כרגע. נסה שוב.")
                                else -> addMsg(false, answer)
                            }
                        }
                    }.start()
                }
                val idq = identifyReq
                if (idq != null) {
                    status = "מזהה מה בתמונה..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        val answer = if (bmp != null) try { askAboutImage(keyNow, bmp, idq) } catch (e: Exception) { null } else null
                        mainHandler.post {
                            status = ""
                            when {
                                bmp == null -> addMsg(false, "לא מצאתי תמונה אחרונה. צלם את מה שרוצים לזהות ונסה שוב.")
                                answer.isNullOrBlank() -> addMsg(false, "לא הצלחתי לזהות כרגע. נסה שוב.")
                                else -> addMsg(false, answer)
                            }
                        }
                    }.start()
                }
                val solveq = solvePhotoReq
                if (solveq != null) {
                    status = "קוראת ופותרת..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        val q = "קרא את התרגיל/השאלה שבתמונה ופתור אותו צעד-אחר-צעד בעברית, הצג את דרך הפתרון ואת התשובה הסופית בבירור. " + solveq
                        val answer = if (bmp != null) try { askAboutImage(keyNow, bmp, q) } catch (e: Exception) { null } else null
                        mainHandler.post {
                            status = ""
                            when {
                                bmp == null -> addMsg(false, "לא מצאתי תמונה אחרונה. צלם את התרגיל ונסה שוב.")
                                answer.isNullOrBlank() -> addMsg(false, "לא הצלחתי לקרוא/לפתור כרגע. נסה שוב עם תמונה ברורה.")
                                else -> addMsg(false, answer)
                            }
                        }
                    }.start()
                }
                if (scanQrReq) {
                    status = "סורקת קוד..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        val code = if (bmp != null) decodeQrFromImage(bmp) else null
                        mainHandler.post {
                            status = ""
                            when {
                                bmp == null -> addMsg(false, "לא מצאתי תמונה אחרונה. צלם את הקוד ונסה שוב.")
                                code.isNullOrBlank() -> addMsg(false, "לא מצאתי קוד QR/ברקוד קריא בתמונה.")
                                else -> {
                                    val isUrl = code.startsWith("http://") || code.startsWith("https://")
                                    addMsg(false, "הקוד מכיל:\n" + code + (if (isUrl) "\n(אפשר לבקש ממני לפתוח את הקישור)" else ""))
                                }
                            }
                        }
                    }.start()
                }
                if (colorsReq) {
                    status = "מנתחת צבעים..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        val txt = if (bmp != null) dominantColorsText(bmp, 5) else null
                        mainHandler.post {
                            status = ""
                            if (bmp == null) addMsg(false, "לא מצאתי תמונה אחרונה. צלם או בחר תמונה ונסה שוב.")
                            else addMsg(false, txt ?: "לא הצלחתי לחלץ צבעים מהתמונה.")
                        }
                    }.start()
                }
                val trq = transcribeReq
                if (trq != null) {
                    status = "מתמללת את ההקלטה..."
                    Thread {
                        val f = if (trq.isBlank() || isRecentQuery(trq)) findRecentFile("הקלטה")
                            else searchFiles(trq, false).firstOrNull() ?: findRecentFile("הקלטה")
                        val text = if (f != null) transcribeAudio(f, keyNow) else null
                        mainHandler.post {
                            status = ""
                            when {
                                f == null -> addMsg(false, "לא מצאתי קובץ הקלטה/שמע. הקלט או ציין את שם הקובץ ונסה שוב.")
                                text.isNullOrBlank() -> addMsg(false, "לא הצלחתי לתמלל את \"" + f.name + "\". ודא שזה קובץ שמע תקין ונסה שוב.")
                                else -> addMsg(false, "תמלול (" + f.name + "):\n\n" + text)
                            }
                        }
                    }.start()
                }
                val shop = shopPhotoReq
                if (shop != null) {
                    status = "מזהה את המוצר ומחפשת..."
                    Thread {
                        val ref = findRecentFile("תמונה")
                        val bmp = try {
                            if (ref != null) android.graphics.BitmapFactory.decodeFile(ref.absolutePath) else null
                        } catch (e: Exception) { null }
                        val q = "זהה את המוצר המרכזי בתמונה ותן שם/מותג/דגם מדויק ככל האפשר, בשורה אחת קצרה באנגלית, בלי הסברים."
                        val product = if (bmp != null) try { askAboutImage(keyNow, bmp, q) } catch (e: Exception) { null } else null
                        val web = if (!product.isNullOrBlank())
                            try { searchWeb(product.take(80) + " price buy " + shop, keyNow) } catch (e: Exception) { null } else null
                        mainHandler.post {
                            status = ""
                            when {
                                bmp == null -> addMsg(false, "לא מצאתי תמונה אחרונה. צלם את המוצר ונסה שוב.")
                                product.isNullOrBlank() -> addMsg(false, "לא הצלחתי לזהות את המוצר בתמונה.")
                                web.isNullOrBlank() -> addMsg(false, "זיהיתי: " + product + "\nאבל לא הצלחתי לחפש אונליין כרגע.")
                                else -> addMsg(false, "זיהיתי: " + product + "\n\n" + web)
                            }
                        }
                    }.start()
                }
                val atext = audioTextReq
                if (atext != null) {
                    val ttsNow = tts
                    if (ttsNow == null) {
                        addMsg(false, "הקול עדיין לא מוכן, נסה שוב בעוד רגע.")
                    } else {
                        status = "מכינה קובץ קול..."
                        Thread {
                            val dir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "Mami")
                            dir.mkdirs()
                            val outF = File(dir, "voice_" + System.currentTimeMillis() + ".wav")
                            val ok = synthesizeSpeechToFile(ttsNow, atext, outF)
                            mainHandler.post {
                                status = ""
                                if (ok && outF.exists()) {
                                    addMsg(false, "הקראתי לקובץ קול ושמרתי ב-Music/Mami: " + outF.name)
                                    openLocal(outF)
                                } else {
                                    addMsg(false, "לא הצלחתי ליצור קובץ קול כרגע.")
                                }
                            }
                        }.start()
                    }
                }
                val dthink = deepThinkReq
                if (dthink != null) {
                    status = "חושבת לעומק..."
                    val eng = if (claudeKeyNow.isNotBlank()) "claude" else engineNow
                    Thread {
                        val instruction = "חשבי על השאלה הבאה לעומק, שלב-אחר-שלב, ותני תשובה יסודית, מנומקת ומלאה בעברית. " +
                            "שקלי זוויות שונות והסבירי את ההיגיון. החזירי רק say, בלי actions.\n\nהשאלה: " + dthink
                        val raw = askAI(
                            emptyList<ChatMsg>(), instruction, keyNow, factsNow, deviceNow, skillsNow,
                            eng, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                        )
                        val ans = parseReply(raw).say
                        mainHandler.post {
                            status = ""
                            addMsg(false, ans.ifBlank { "לא הצלחתי להפיק תשובה כרגע. נסה שוב." })
                        }
                    }.start()
                }
                val trans = translateReq
                if (trans != null) {
                    status = "מתרגמת..."
                    Thread {
                        val instruction = "תרגמי את הטקסט הבא ל" + trans.second + ". " +
                            "החזירי אך ורק את התרגום עצמו ב-say, בלי הסברים, בלי מרכאות ובלי actions.\n\nהטקסט: " + trans.first
                        val raw = askAI(
                            emptyList<ChatMsg>(), instruction, keyNow, factsNow, deviceNow, skillsNow,
                            engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                        )
                        val ans = parseReply(raw).say
                        mainHandler.post {
                            status = ""
                            addMsg(false, ans.ifBlank { "לא הצלחתי לתרגם כרגע. נסה שוב." })
                        }
                    }.start()
                }
                val clab = codeLabReq
                if (clab != null) {
                    status = "כותבת ומריצה קוד..."
                    Thread {
                        val instruction = "כתבי קוד JavaScript (בלי import/require, בלי גישה לרשת/קבצים) שפותר את המשימה הבאה. " +
                            "השתמשי ב-console.log כדי להדפיס את התוצאות. החזירי ב-say אך ורק את הקוד עצמו, בלי הסברים, בלי markdown ובלי actions.\n\nהמשימה: " + clab
                        val raw = askAI(
                            emptyList<ChatMsg>(), instruction, keyNow, factsNow, deviceNow, skillsNow,
                            engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                        )
                        var code = parseReply(raw).say.trim()
                        // ניקוי גדרות markdown אם המודל הוסיף
                        code = code.removePrefix("```javascript").removePrefix("```js").removePrefix("```").removeSuffix("```").trim()
                        val result = CodeRunner.run(code)
                        mainHandler.post {
                            status = ""
                            if (code.isBlank()) addMsg(false, "לא הצלחתי לכתוב קוד למשימה הזו.")
                            else addMsg(false, "הרצתי קוד לפתרון:\n\n```\n" + code.take(1200) + "\n```\n\nתוצאה:\n" + result)
                        }
                    }.start()
                }
                val sumTxt = summarizeTextReq
                if (sumTxt != null) {
                    status = "מסכמת..."
                    Thread {
                        val instruction = "סכמי בקצרה ובבהירות את הטקסט הבא בעברית, בנקודות אם מתאים. " +
                            "החזירי רק את הסיכום ב-say, בלי actions.\n\nהטקסט:\n" + sumTxt
                        val raw = askAI(
                            emptyList<ChatMsg>(), instruction, keyNow, factsNow, deviceNow, skillsNow,
                            engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                        )
                        val ans = parseReply(raw).say
                        mainHandler.post {
                            status = ""
                            addMsg(false, ans.ifBlank { "לא הצלחתי לסכם כרגע. נסה שוב." })
                        }
                    }.start()
                }
                val rew = rewriteReq
                if (rew != null) {
                    status = "משכתבת..."
                    Thread {
                        val style = rew.second.ifBlank { "בצורה ברורה, תקינה וזורמת" }
                        val instruction = "שכתבי את הטקסט הבא " + style + ". תקני שגיאות כתיב ודקדוק. " +
                            "שמרי על השפה המקורית של הטקסט. החזירי רק את הטקסט המשוכתב ב-say, בלי הסברים ובלי actions.\n\nהטקסט:\n" + rew.first
                        val raw = askAI(
                            emptyList<ChatMsg>(), instruction, keyNow, factsNow, deviceNow, skillsNow,
                            engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                        )
                        val ans = parseReply(raw).say
                        mainHandler.post {
                            status = ""
                            addMsg(false, ans.ifBlank { "לא הצלחתי לשכתב כרגע. נסה שוב." })
                        }
                    }.start()
                }
                if (recordSecondsReq > 0) {
                    val secs = recordSecondsReq
                    status = "מקליטה " + secs + " שניות..."
                    Thread {
                        val rec = recordAudio(context, secs)
                        val text = if (rec != null) transcribeAudio(rec, keyNow) else null
                        mainHandler.post {
                            status = ""
                            when {
                                rec == null -> addMsg(false, "לא הצלחתי להקליט (ייתכן שחסרה הרשאת מיקרופון).")
                                text.isNullOrBlank() -> addMsg(false, "הקלטתי ושמרתי ב-Music/Mami: " + rec.name + "\n(לא הצלחתי לתמלל - אפשר לבקש תמלול שוב)")
                                else -> addMsg(false, "הקלטתי (" + rec.name + ") ותמללתי:\n\n" + text)
                            }
                        }
                    }.start()
                }
                val wp = wallpaperPrompt
                if (wp != null) {
                    status = "מגדירה טפט..."
                    val useLast = wp.isBlank() || wp.contains("אחרונה") || wp.contains("האחרון")
                    val lastImg = genImage
                    Thread {
                        val f = if (useLast && lastImg != null) lastImg
                            else fetchImage(wp.ifBlank { "beautiful abstract wallpaper" }, true, nvidiaKeyNow, geminiKeyNow)
                        val ok = if (f != null) setWallpaperFromFile(context, f) else false
                        mainHandler.post {
                            status = ""
                            when {
                                f == null -> addMsg(false, "לא הצלחתי ליצור תמונה לטפט כרגע.")
                                ok -> { genImage = f; addMsg(false, "הגדרתי טפט חדש 🎨") }
                                else -> addMsg(false, "יצרתי את התמונה אבל לא הצלחתי להגדיר אותה כטפט.")
                            }
                        }
                    }.start()
                }
                val qp = qrPrompt
                if (qp != null) {
                    status = if (qrWantBarcode) "יוצרת ברקוד..." else "יוצרת קוד QR..."
                    val wantBarcodeNow = qrWantBarcode
                    Thread {
                        val f = generateQrCode(qp, wantBarcode = wantBarcodeNow)
                        mainHandler.post {
                            status = ""
                            if (f == null) {
                                addMsg(false, "לא הצלחתי ליצור את קוד ה-QR כרגע")
                            } else {
                                genImage = f
                                addMsg(false, "קוד ה-QR מוכן ונשמר בתיקיית Pictures/Mami")
                            }
                        }
                    }.start()
                }
                val ep = extractPrompt
                if (ep != null) {
                    status = "קוראת את התמונה..."
                    Thread {
                        val bmp = loadBitmap(ep, 1400)
                        val res = if (bmp != null) extractTextFromImage(keyNow, bmp) else null
                        mainHandler.post {
                            status = ""
                            if (res == null) {
                                addMsg(false, "לא הצלחתי לקרוא את התמונה כרגע. נסה שוב בעוד רגע.")
                            } else {
                                extractedText = res
                                addMsg(false, "זה מה שקראתי בתמונה:\n\n" + res)
                            }
                        }
                    }.start()
                }
                val sr = slidesRequest
                if (sr != null) {
                    val pres = parseSlidesText(sr.first, sr.second)
                    openPresentation = pres
                    val list = presentations + pres
                    presentations = list
                    savePresentations(dataPrefs, list)
                    addMsg(false, "המצגת \"" + pres.title + "\" מוכנה עם " + pres.slides.size + " שקפים. אפשר לחזור אליה דרך התפריט.")
                }
                if (exportSlidesRequested) {
                    // אם בדיוק נוצרה מצגת - מייצאים אותה; אחרת לפי שם, ואם אין שם - האחרונה.
                    val target = when {
                        sr != null -> presentations.lastOrNull()
                        exportSlidesTitle.isNotBlank() ->
                            presentations.lastOrNull { it.title.contains(exportSlidesTitle, ignoreCase = true) }
                                ?: presentations.lastOrNull()
                        else -> presentations.lastOrNull()
                    }
                    if (target == null) {
                        addMsg(false, "אין לי מצגת לייצא. אפשר קודם לבקש \"תכיני מצגת...\".")
                    } else {
                        val f = exportPresentationToPptx(context, target)
                        if (f == null) {
                            addMsg(false, "לא הצלחתי לייצא את המצגת לקובץ PowerPoint כרגע.")
                        } else {
                            genDoc = f
                            addMsg(false, "ייצאתי את \"" + target.title + "\" לקובץ PowerPoint (" + f.name + ") בתיקיית Documents/Mami.")
                            shareFile(context, f)
                        }
                    }
                }
                val dr = docRequest
                if (dr != null) {
                    val f = createTextPdf(dr.first, dr.second)
                    if (f == null) {
                        addMsg(false, "לא הצלחתי ליצור את המסמך כרגע")
                    } else {
                        genDoc = f
                        addMsg(false, "המסמך \"" + dr.first + "\" מוכן ונשמר בתיקיית Documents/Mami")
                    }
                }
                val dcx = docxRequest
                if (dcx != null) {
                    if (dcx.second.isBlank()) {
                        addMsg(false, "לא קיבלתי תוכן ליצירת מסמך ה-Word")
                    } else {
                        val f = createDocx(context, dcx.first, dcx.second)
                        if (f == null) {
                            addMsg(false, "לא הצלחתי ליצור את מסמך ה-Word כרגע")
                        } else {
                            genDoc = f
                            addMsg(false, "יצרתי מסמך Word: \"" + dcx.first + "\" (" + f.name + ") בתיקיית Documents/Mami.")
                            shareFile(context, f)
                        }
                    }
                }
                val xls = xlsxRequest
                if (xls != null) {
                    if (xls.second.isBlank()) {
                        addMsg(false, "לא קיבלתי נתונים ליצירת קובץ ה-Excel")
                    } else {
                        val f = createXlsx(context, xls.first, xls.second)
                        if (f == null) {
                            addMsg(false, "לא הצלחתי ליצור את קובץ ה-Excel כרגע (ודאי שיש שורות נתונים)")
                        } else {
                            genDoc = f
                            addMsg(false, "יצרתי קובץ Excel: \"" + xls.first + "\" (" + f.name + ") בתיקיית Documents/Mami.")
                            shareFile(context, f)
                        }
                    }
                }
                val ch = chartRequest
                if (ch != null) {
                    if (ch.third.isBlank()) {
                        addMsg(false, "לא קיבלתי נתונים ליצירת הגרף")
                    } else {
                        val f = createChart(context, ch.first, ch.second, ch.third)
                        if (f == null) {
                            addMsg(false, "לא הצלחתי ליצור את הגרף כרגע (צריך שורות של \"תווית: ערך\")")
                        } else {
                            genDoc = f
                            addMsg(false, "יצרתי גרף: \"" + ch.second + "\" (" + f.name + ") בתיקיית Documents/Mami.")
                            shareFile(context, f)
                        }
                    }
                }
                if (scanRequested) {
                    scanLauncher.launch(com.journeyapps.barcodescanner.ScanOptions().setBeepEnabled(true).setOrientationLocked(false))
                }
                val site = siteRequest
                if (site != null) {
                    if (site.second.isBlank()) {
                        addMsg(false, "לא קיבלתי תוכן לבניית האתר")
                    } else {
                        val f = createWebsiteFile(site.first, site.second)
                        if (f == null) {
                            addMsg(false, "לא הצלחתי לבנות את האתר כרגע")
                        } else {
                            genSite = f
                            browserUrl = "file://" + f.absolutePath
                            addMsg(false, "האתר \"" + site.first + "\" מוכן ונפתח בדפדפן של מאמי. הקובץ נשמר בתיקיית Documents/Mami/Websites")
                        }
                    }
                }
                val clone = cloneSiteReq
                if (clone != null) {
                    val cUrl = fixUrl(clone.first) ?: clone.first
                    if (cUrl.isBlank()) {
                        addMsg(false, "לא קיבלתי כתובת אתר לשכפל (אמרי לי \"תבני אתר כמו ...\" עם הקישור).")
                    } else {
                        status = "קוראת את האתר ובונה כמוהו..."
                        val extra = clone.second
                        Thread {
                            val content = fetchUrlText(cUrl, 12000)
                            if (content.isNullOrBlank()) {
                                mainHandler.post {
                                    status = ""
                                    addMsg(false, "לא הצלחתי לקרוא את האתר " + cUrl + " (ייתכן שהוא חוסם קריאה אוטומטית).")
                                }
                            } else {
                                val instruction = "קראתי אתר ייחוס (" + cUrl + "). זה התוכן שלו:\n\"\"\"\n" + content + "\n\"\"\"\n" +
                                    "בני עכשיו דף HTML אחד עצמאי ומלא (עם <!DOCTYPE html>, <meta charset=\"UTF-8\"> ו-viewport, CSS מוטמע ב-<style>, responsive, הכל בקובץ אחד בלי קבצים חיצוניים) שנראה ומרגיש דומה לאתר הזה: אותו מבנה, סקשנים, כותרות, טקסטים וסגנון כללי. " +
                                    (if (extra.isNotBlank()) "בנוסף, שינויים שהמשתמש ביקש: " + extra + ". " else "") +
                                    "החזירי JSON תקין עם action יחיד: {\"say\":\"בניתי אתר בהשראת האתר\",\"actions\":[{\"type\":\"build_site\",\"query\":\"כותרת האתר\",\"text\":\"כאן קוד ה-HTML המלא\"}]}"
                                val raw = askAI(hist, instruction, keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow)
                                val p = parseReply(raw)
                                val siteAct = p.actions.firstOrNull {
                                    it.type == "build_site" || it.type == "make_game" ||
                                        it.type == "make_animation" || it.type == "make_graphic"
                                }
                                val html = (siteAct?.text ?: "").ifBlank { p.say }
                                val f = createWebsiteFile((siteAct?.query ?: "").ifBlank { "אתר" }, html)
                                mainHandler.post {
                                    status = ""
                                    if (f == null) {
                                        addMsg(false, "קראתי את האתר אבל לא הצלחתי לבנות עותק כרגע. נסה שוב.")
                                    } else {
                                        genSite = f
                                        browserUrl = "file://" + f.absolutePath
                                        addMsg(false, "בניתי אתר בהשראת " + cUrl + " ופתחתי אותו בדפדפן. הקובץ נשמר בתיקיית Documents/Mami/Websites.")
                                    }
                                }
                            }
                        }.start()
                    }
                }
                val research = deepResearchReq
                if (research != null) {
                    val topic = research.trim()
                    status = "חוקרת לעומק..."
                    Thread {
                        try {
                            // שלב 1: חיפוש ראשוני רחב
                            val overview = searchWeb(topic, keyNow)
                            // שלב 2: מבקשת מה-AI שאלות-משנה ממוקדות
                            val subRaw = askAI(
                                hist,
                                "אני עורכת מחקר מעמיק על: \"" + topic + "\". הנה מידע ראשוני:\n" + overview.take(2500) +
                                    "\n\nתני לי 5 שאלות-משנה ספציפיות וחשובות שכדאי לחקור כדי לכסות את הנושא לעומק. " +
                                    "כל שאלה בשורה נפרדת, בלי מספור ובלי actions. רק 5 השורות.",
                                keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                            )
                            val subQs = parseReply(subRaw).say.split("\n")
                                .map { it.trim().trimStart('-', '•', '*', '.', ' ') }
                                .filter { it.length > 4 }.take(5)
                            // שלב 3: חיפוש לכל שאלת-משנה (כולל קריאת דף מעמיקה כשיש קישור)
                            val findings = StringBuilder("נושא: " + topic + "\n\nסקירה כללית:\n" + overview.take(2000) + "\n")
                            for (q in subQs) {
                                mainHandler.post { status = "חוקרת: " + q.take(30) + "..." }
                                val r = searchWeb(q, keyNow)
                                findings.append("\n### ").append(q).append("\n").append(r.take(1500)).append("\n")
                                // אם בתוצאות יש קישור, קוראים את הדף עצמו לעומק
                                val link = Regex("https?://[^\\s)\\]]+").find(r)?.value
                                if (link != null) {
                                    val page = try { fetchUrlText(link, 1500) } catch (e: Exception) { null }
                                    if (!page.isNullOrBlank()) findings.append(page).append("\n")
                                }
                            }
                            // שלב 4: סינתזה לדוח מסודר
                            mainHandler.post { status = "כותבת דוח..." }
                            val reportRaw = askAI(
                                hist,
                                "על סמך כל המחקר הבא, כתבי דוח מקיף, מסודר ומעמיק בעברית על \"" + topic + "\". " +
                                    "כלול כותרות משנה, נקודות עיקריות, עובדות חשובות, ולסיום מסקנה קצרה. היי יסודית ומדויקת, אל תמציאי. " +
                                    "החזירי say בלבד עם הדוח המלא, בלי actions.\n\nהמחקר:\n\"\"\"\n" + findings.toString().take(7000) + "\n\"\"\"",
                                keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow
                            )
                            val report = parseReply(reportRaw).say.ifBlank { overview }
                            // שמירת הדוח כקובץ טקסט שאפשר לשמור/לשתף
                            val saved = try { saveCodeFile("מחקר_" + topic.take(30), report) } catch (e: Exception) { null }
                            mainHandler.post {
                                status = ""
                                addMsg(false, report + (if (saved != null) "\n\n📄 שמרתי את הדוח בקובץ \"" + saved.name + "\" בתיקיית Documents/Mami" else ""))
                            }
                        } catch (e: Exception) {
                            mainHandler.post {
                                status = ""
                                addMsg(false, "לא הצלחתי להשלים את המחקר כרגע. נסה שוב.")
                            }
                        }
                    }.start()
                }
                val summ = summarizeReq
                if (summ != null) {
                    val src = summ.trim().lowercase()
                    // אילו מקורות לסכם. "הכל"/"all" או בקשה שמזכירה גם הודעות וגם מייל = הכל.
                    val wantMail = src.contains("mail") || src.contains("מייל") || src.contains("אימייל") ||
                        src.contains("ג'ימייל") || src.contains("גימייל") || src.contains("דואר")
                    val wantWa = src.contains("whatsapp") || src.contains("וואטסאפ") || src.contains("הודע") ||
                        src.contains("טלגרם") || src.contains("מסנג")
                    val wantScreen = src.contains("screen") || src.contains("מסך")
                    val wantAll = src.isBlank() || src.contains("all") || src.contains("הכל") ||
                        src.contains("everything") || (wantMail && wantWa)
                    // ברירת מחדל (לא צויין כלום מיוחד): התראות. "הכל" = הודעות + מייל + התראות.
                    val useWa = wantWa || wantAll
                    val useMail = wantMail || wantAll
                    val useNotifs = wantAll || (!wantWa && !wantScreen && !wantMail)
                    val useScreen = wantScreen

                    status = "אוספת ומסכמת..."
                    Thread {
                        val blocks = ArrayList<String>()

                        if (useWa) {
                            val msgs = waMessagesNow.takeLast(40)
                            if (msgs.isNotEmpty()) {
                                blocks.add("== הודעות (וואטסאפ/טלגרם/מסנג'ר) ==\n" +
                                    msgs.joinToString("\n") { "[" + it.app + "] " + it.sender + ": " + it.text })
                            }
                        }
                        if (useMail) {
                            val acc = googleSignedInAccount(context)
                            if (acc != null) {
                                val token = googleAccessToken(context, acc, GMAIL_SCOPE)
                                if (token != null) {
                                    val mails = gmailRecentMessages(token, "", 10)
                                    if (mails.isNotEmpty()) {
                                        blocks.add("== מיילים אחרונים ==\n" +
                                            mails.joinToString("\n") { "מאת " + it.from + " | " + it.subject + ": " + it.snippet })
                                    }
                                }
                            }
                        }
                        if (useNotifs) {
                            val notifs = loadAllNotifs(prefs).takeLast(40)
                            if (notifs.isNotEmpty()) {
                                blocks.add("== התראות ==\n" + notifs.joinToString("\n") {
                                    "[" + it.app + "] " + it.sender + (if (it.text.isNotBlank()) ": " + it.text else "")
                                })
                            }
                        }
                        if (useScreen) {
                            val svc = MamiAccessibilityService.instance
                            val sc = svc?.snapshotScreenText().orEmpty()
                            if (sc.isNotBlank()) blocks.add("== המסך הנוכחי ==\n" + sc)
                        }

                        if (blocks.isEmpty()) {
                            mainHandler.post {
                                status = ""
                                val hint = buildString {
                                    append("אין לי כרגע חומר לסכם. ")
                                    if (useMail) append("למייל צריך להתחבר לגוגל בהגדרות. ")
                                    if (useWa || useNotifs) append("להודעות/התראות צריך הרשאת גישה להתראות. ")
                                    if (useScreen) append("לסיכום מסך צריך הרשאת נגישות.")
                                }
                                addMsg(false, hint.trim())
                            }
                        } else {
                            val material = blocks.joinToString("\n\n").take(8000)
                            val instruction = "סכמי בעברית, בצורה ברורה ומאורגנת, את כל ההודעות וההתראות הבאות ממקורות שונים. " +
                                "תני סיכום חכם ומאוחד: מה הדברים החשובים, מה דחוף או דורש תגובה, וקבצי לפי מקור/נושא/שולח. " +
                                "אם יש כמה מקורות (הודעות, מייל, התראות) - ציני בקצרה מכל אחד. אל תמציאי. הנה החומר:\n\"\"\"\n" +
                                material + "\n\"\"\"\n" + "החזירי say בלבד עם הסיכום, בלי actions."
                            val raw2 = askAI(hist, instruction, keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow, serverUrlNow, serverTokenNow)
                            val say = parseReply(raw2).say.ifBlank { "לא הצלחתי לסכם כרגע." }
                            mainHandler.post {
                                status = ""
                                addMsg(false, say)
                            }
                        }
                    }.start()
                }
                if (compassReq) {
                    status = "בודקת כיוון..."
                    Thread {
                        val h = readCompassHeading(context)
                        mainHandler.post {
                            status = ""
                            if (h == null) addMsg(false, "אין במכשיר חיישן מצפן, או שלא הצלחתי לקרוא אותו.")
                            else addMsg(false, "אתה פונה ל" + compassDirectionHebrew(h) + " (" + h.toInt() + "°).")
                        }
                    }.start()
                }
                if (noiseReq) {
                    if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        addMsg(false, "כדי למדוד רעש אני צריכה הרשאת מיקרופון. לחץ על המיקרופון במאמי פעם אחת ואשר, ואז בקש שוב.")
                    } else {
                        status = "מודדת רעש..."
                        Thread {
                            val lvl = readNoiseLevel(context)
                            mainHandler.post {
                                status = ""
                                if (lvl == null) addMsg(false, "לא הצלחתי למדוד רעש כרגע.")
                                else addMsg(false, "רמת הרעש סביבך: " + lvl + "/100 - " + noiseDescriptionHebrew(lvl) + ".")
                            }
                        }.start()
                    }
                }
                if (levelReq) {
                    status = "בודקת פלס..."
                    Thread {
                        val t = readTilt(context)
                        mainHandler.post {
                            status = ""
                            if (t == null) addMsg(false, "אין במכשיר חיישן תאוצה, או שלא הצלחתי לקרוא אותו.")
                            else addMsg(false, tiltDescriptionHebrew(t.first, t.second))
                        }
                    }.start()
                }
                if (whereAmIReq) {
                    if (!hasLocationPermission(context)) {
                        pendingWhereAmI = true
                        geoPermLauncher.launch(
                            arrayOf(
                                android.Manifest.permission.ACCESS_FINE_LOCATION,
                                android.Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        runWhereAmI()
                    }
                }
                if (speedTestReq) {
                    status = "בודקת מהירות אינטרנט..."
                    Thread {
                        val r = runSpeedTest()
                        mainHandler.post {
                            status = ""
                            addMsg(false, r)
                        }
                    }.start()
                }
                val readAloud = readAloudReq
                if (readAloud != null) {
                    if (readAloud.isBlank()) {
                        addMsg(false, "מה להקריא?")
                    } else {
                        addMsg(false, readAloud)
                        tts?.setLanguage(localeForLang(activeLangCode()))
                        tts?.speak(cleanForSpeech(readAloud).take(2000), TextToSpeech.QUEUE_FLUSH, null, "mami_read")
                    }
                }
                val schedAdd = schedAddReq
                if (schedAdd != null) {
                    if (!schedAdd.repeating && schedAdd.fireAt <= System.currentTimeMillis()) {
                        addMsg(false, "לא הבנתי מתי לבצע את הפעולה.")
                    } else {
                        val list = loadSchedActions(prefs) + schedAdd
                        saveSchedActions(prefs, list)
                        scheduleSchedAction(context, schedAdd)
                        val whenTxt = if (schedAdd.repeating) "כל יום בשעה " + schedAdd.time
                        else {
                            val mins = ((schedAdd.fireAt - System.currentTimeMillis()) / 60000).toInt()
                            if (mins >= 60) "בעוד כ-" + (mins / 60) + " שעות" else "בעוד כ-" + maxOf(1, mins) + " דקות"
                        }
                        val lateNote = if (canScheduleExact(context)) "" else " (שים לב: אזעקות מדויקות כבויות — ייתכן איחור. להפעלה: הגדרות → אפליקציות → מאמי → אזעקות ותזכורות.)"
                        addMsg(false, "קבעתי פעולה מתוזמנת " + whenTxt + ": \"" + schedAdd.command + "\". אבצע אותה אוטומטית כשיגיע הזמן." + lateNote)
                    }
                }
                val schedRemove = schedRemoveReq
                if (schedRemove != null) {
                    val all = loadSchedActions(prefs)
                    val match = all.firstOrNull { it.command.contains(schedRemove, ignoreCase = true) }
                    if (match == null) {
                        addMsg(false, "לא מצאתי פעולה מתוזמנת שמתאימה ל\"" + schedRemove + "\".")
                    } else {
                        cancelSchedAction(context, match.id)
                        saveSchedActions(prefs, all.filter { it.id != match.id })
                        addMsg(false, "ביטלתי את הפעולה המתוזמנת: \"" + match.command + "\".")
                    }
                }
                val geoAdd = geoReminderReq
                if (geoAdd != null) {
                    if (geoAdd.first.isBlank()) {
                        addMsg(false, "לאיזה מקום לקשר את התזכורת? (למשל \"כשאגיע הביתה\", \"כשאצא מהעבודה\", או כתובת.)")
                    } else if (!hasLocationPermission(context)) {
                        pendingGeoReq = geoAdd
                        geoPermLauncher.launch(
                            arrayOf(
                                android.Manifest.permission.ACCESS_FINE_LOCATION,
                                android.Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        startGeoReminder(geoAdd.first, geoAdd.second, geoAdd.third)
                    }
                }
                val geoRemove = geoRemoveReq
                if (geoRemove != null) {
                    val all = loadGeoReminders(prefs)
                    val match = all.firstOrNull {
                        it.place.contains(geoRemove, ignoreCase = true) || it.text.contains(geoRemove, ignoreCase = true)
                    }
                    if (match == null) {
                        addMsg(false, "לא מצאתי תזכורת מיקום שמתאימה ל\"" + geoRemove + "\".")
                    } else {
                        unregisterGeoReminder(context, match.id)
                        saveGeoReminders(prefs, all.filter { it.id != match.id })
                        addMsg(false, "ביטלתי את תזכורת המיקום של " + match.place + ".")
                    }
                }
                val ro = reminderOp
                if (ro != null) {
                    if (ro.first == "add") {
                        val parts = ro.second.split("|", limit = 2)
                        val time = parts.getOrElse(0) { "" }
                        val text = parts.getOrElse(1) { "" }
                        val valid = nextDailyTrigger(time) != null
                        if (!valid) {
                            addMsg(false, "לא הבנתי את השעה לתזכורת - צריך פורמט כמו 08:00")
                        } else {
                            val item = ReminderItem(System.currentTimeMillis(), time, text)
                            val list = reminders + item
                            reminders = list
                            saveReminders(prefs, list)
                            scheduleReminder(context, item)
                            val lateNote2 = if (canScheduleExact(context)) "" else " (שים לב: אזעקות מדויקות כבויות — ייתכן איחור. להפעלה: הגדרות → אפליקציות → מאמי → אזעקות ותזכורות.)"
                            addMsg(false, "קבעתי תזכורת יומית בשעה " + time + ": " + text + lateNote2)
                        }
                    } else if (ro.first == "add_briefing") {
                        val parts = ro.second.split("|", limit = 2)
                        val time = parts.getOrElse(0) { "" }
                        val city = parts.getOrElse(1) { "" }
                        val valid = nextDailyTrigger(time) != null
                        if (!valid) {
                            addMsg(false, "לא הבנתי את השעה לתדרוך הבוקר - צריך פורמט כמו 07:00")
                        } else {
                            val item = ReminderItem(System.currentTimeMillis(), time, "תדרוך בוקר", true, city)
                            val list = reminders + item
                            reminders = list
                            saveReminders(prefs, list)
                            scheduleReminder(context, item)
                            addMsg(
                                false,
                                "קבעתי תדרוך בוקר יומי בשעה " + time +
                                    (if (city.isNotBlank()) " (כולל מזג אוויר ל" + city + ")" else "")
                            )
                        }
                    } else {
                        val match = reminders.firstOrNull { it.text.contains(ro.second, ignoreCase = true) }
                        if (match == null) {
                            addMsg(false, "לא מצאתי תזכורת שמתאימה ל-\"" + ro.second + "\"")
                        } else {
                            cancelReminder(context, match.id)
                            val list = reminders.toMutableList().also { it.remove(match) }
                            reminders = list
                            saveReminders(prefs, list)
                            addMsg(false, "ביטלתי את התזכורת: " + match.time + " - " + match.text)
                        }
                    }
                }
                val vreq = videoRequest
                if (vreq != null) {
                    status = "יוצרת וידאו (זה יכול לקחת כמה דקות)..."
                    val ttsNow = tts
                    val scenesNow = ArrayList<Pair<String, String>>()
                    videoScenes?.let { scenesNow.addAll(it) }
                    if (vreq.second.isNotBlank() || scenesNow.isEmpty()) scenesNow.add(vreq)
                    Thread {
                        val assets = if (ttsNow != null) prepareNarratedVideoScenes(ttsNow, scenesNow) else null
                        mainHandler.post {
                            if (assets == null) {
                                status = ""
                                addMsg(false, "לא הצלחתי להכין את חומרי הווידאו (תמונה או קריינות)")
                            } else {
                                composeNarratedVideoMulti(context, assets) { out ->
                                    mainHandler.post {
                                        status = ""
                                        if (out == null) {
                                            addMsg(false, "הכנתי את התמונות והקריינות אבל לא הצלחתי להרכיב אותן לווידאו")
                                        } else {
                                            holder.play(listOf(out), 0)
                                            val msg = if (assets.size > 1)
                                                "יצרתי סרטון עם " + assets.size + " תמונות ברצף + קריינות, ושמרתי בתיקיית Movies/Mami"
                                            else
                                                "יצרתי סרטון קצר (תמונה + קריינות) ושמרתי בתיקיית Movies/Mami"
                                            addMsg(false, msg)
                                        }
                                    }
                                }
                            }
                        }
                    }.start()
                }
                val cm = connectorMedia
                if (cm != null) {
                    when (cm.second) {
                        "video" -> {
                            holder.play(listOf(cm.first), 0)
                            addMsg(false, "הנה הסרטון מהמחבר (נשמר ב-Movies/Mami) ▶️")
                        }
                        "audio" -> {
                            addMsg(false, "המחבר יצר קובץ שמע ושמרתי אותו ב-Music/Mami: " + cm.first.name)
                        }
                        else -> {
                            genImage = cm.first
                            addMsg(false, "הנה התמונה מהמחבר (נשמרה ב-Pictures/Mami) 🖼️")
                        }
                    }
                }
                val no = noteOp
                if (no != null) {
                    if (no.first == "add") {
                        val list = notes + no.second
                        notes = list
                        saveNotes(dataPrefs, list)
                        addMsg(false, "הוספתי לרשימה: " + no.second)
                    } else {
                        val match = notes.firstOrNull { it.contains(no.second, ignoreCase = true) }
                        if (match == null) {
                            addMsg(false, "לא מצאתי ברשימה פריט שמתאים ל-\"" + no.second + "\"")
                        } else {
                            val list = notes.toMutableList().also { it.remove(match) }
                            notes = list
                            saveNotes(dataPrefs, list)
                            addMsg(false, "הסרתי מהרשימה: " + match)
                        }
                    }
                }
                val eo = expenseOp
                if (eo != null) {
                    val item = ExpenseItem(eo.first, eo.second, eo.third, System.currentTimeMillis())
                    val list = expenses + item
                    expenses = list
                    saveExpenses(dataPrefs, list)
                    addMsg(false, "רשמתי הוצאה: " + eo.first + " (" + eo.second + ")" + (if (eo.third.isNotBlank()) " - " + eo.third else ""))
                }
                val shr = sheetRequest
                if (shr != null) {
                    if (shr.second.isBlank()) {
                        addMsg(false, "לא קיבלתי תוכן ליצירת הטבלה")
                    } else {
                        val f = createCsvFile(shr.first, shr.second)
                        if (f == null) {
                            addMsg(false, "לא הצלחתי ליצור את הטבלה כרגע")
                        } else {
                            genSheet = f
                            addMsg(false, "הטבלה \"" + shr.first + "\" מוכנה ונשמרה בתיקיית Documents/Mami")
                        }
                    }
                }
                val vt = videoTrimReq
                if (vt != null) {
                    status = "חותכת סרטון..."
                    trimVideo(context, vt.first, vt.second, vt.third) { out ->
                        mainHandler.post {
                            status = ""
                            if (out == null) {
                                addMsg(false, "לא הצלחתי לחתוך את הסרטון")
                            } else {
                                holder.play(listOf(out), 0)
                                addMsg(false, "חתכתי את הסרטון ושמרתי בתיקיית Movies/Mami")
                            }
                        }
                    }
                }
                val vm = videoMergeReq
                if (vm != null) {
                    status = "ממזגת סרטונים (זה יכול לקחת קצת זמן)..."
                    mergeVideos(context, vm) { out ->
                        mainHandler.post {
                            status = ""
                            if (out == null) {
                                addMsg(false, "לא הצלחתי למזג את הסרטונים")
                            } else {
                                holder.play(listOf(out), 0)
                                addMsg(false, "מיזגתי את הסרטונים ושמרתי בתיקיית Movies/Mami")
                            }
                        }
                    }
                }
                val smsq = smsReadRequest
                if (smsq != null) {
                    if (context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                        val list = readRecentSms(context, smsq, 10)
                        val wantsCode = smsq.contains("קוד") || smsq.contains("אימות") ||
                            smsq.contains("otp", true) || smsq.contains("code", true)
                        val otp = if (wantsCode) extractOtpFrom(list) else null
                        addMsg(
                            false,
                            when {
                                list.isEmpty() -> "לא מצאתי הודעות SMS" + (if (smsq.isNotBlank()) " מ" + smsq else "") + " (אולי אין התאמה למספר/שם)"
                                otp != null -> "קוד האימות הוא: " + otp.first +
                                    (if (otp.second.address.isNotBlank()) "\n(מ-" + otp.second.address + ")" else "")
                                else -> "הודעות SMS אחרונות" + (if (smsq.isNotBlank()) " מ" + smsq else "") + ":\n" +
                                    list.joinToString("\n") { "• " + it.address + ": " + it.body }
                            }
                        )
                    } else {
                        pendingSmsQuery = smsq
                        smsLauncher.launch(Manifest.permission.READ_SMS)
                    }
                }
                if (clipboardRequested) {
                    val clip = readClipboard(context)
                    addMsg(false, if (clip.isNullOrBlank()) "אין כרגע כלום בלוח ההעתקה" else "זה מה שיש בלוח ההעתקה:\n" + clip)
                }
                if (toRun.isNotEmpty()) {
                    // האם המשתמש אישר מראש, בפקודה עצמה, לשנות הגדרות לא-רגישות בשקט.
                    val preAuth = SettingsPolicy.preAuthorizesSettings(text)
                    if (toRun.all { autoApproved(it, preAuth) }) {
                        execute(toRun.toList())
                    } else {
                        pending = toRun.toList()
                    }
                }
            }
        }.start()
    }

    var speechAttempt by remember { mutableStateOf(0) }
    val startListeningRef = remember { mutableStateOf<() -> Unit>({}) }
    fun startListening() {
        val r = recognizer
        if (r == null) {
            addMsg(false, "זיהוי קולי לא זמין בטלפון הזה")
            return
        }
        tts?.stop()
        heard = ""
        val wakeWasOn = MicGate.acquire("chat")
        val startedAt = System.currentTimeMillis()
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status = "מקשיבה..."
                listening = true
                voiceRms.clear()
                voiceStartMs = System.currentTimeMillis()
            }
            override fun onBeginningOfSpeech() {
                if (voiceStartMs == 0L) voiceStartMs = System.currentTimeMillis()
            }
            override fun onRmsChanged(rmsdB: Float) {
                if (!rmsdB.isNaN() && !rmsdB.isInfinite()) voiceRms.add(rmsdB)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                status = "מעבדת..."
            }
            override fun onError(error: Int) {
                listening = false
                if (liveMode) {
                    // בלייב: שקט/חוסר התאמה - פשוט ממשיכים להקשיב, בלי להפסיק את השיחה.
                    status = if (liveMicMuted) "המיקרופון מושתק" else "מקשיבה..."
                    mainHandler.postDelayed({ if (liveMode && !liveMicMuted) startListening() }, 700)
                } else if (speechNext(error, speechAttempt, System.currentTimeMillis() - startedAt).let {
                        it == SpeechNext.RETRY || it == SpeechNext.NEXT_ENGINE }) {
                    // תקלה טכנית ולא שקט (למשל המיקרופון עוד תפוס) - מנסים שוב בשקט.
                    speechAttempt++
                    status = "מקשיבה..."
                    try { r.cancel() } catch (e: Exception) {}
                    mainHandler.postDelayed({ startListeningRef.value() }, 300L * speechAttempt)
                } else {
                    MicGate.release("chat")
                    speechAttempt = 0
                    status = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) "לא נקלט דיבור"
                        else "זיהוי הדיבור לא זמין כרגע. אפשר להקליד."
                }
            }
            override fun onResults(results: Bundle?) {
                listening = false
                speechAttempt = 0
                if (!liveMode) MicGate.release("chat")
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = list?.firstOrNull() ?: ""
                heard = ""
                if (text.isBlank()) {
                    if (liveMode) {
                        status = if (liveMicMuted) "המיקרופון מושתק" else "מקשיבה..."
                        mainHandler.postDelayed({ if (liveMode && !liveMicMuted) startListening() }, 500)
                    } else {
                        status = "לא נקלט דיבור"
                    }
                    return
                }
                sendUserText(text, true, voiceMoodHint(voiceRms.toList(), System.currentTimeMillis() - voiceStartMs, text))
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                heard = list?.firstOrNull() ?: heard
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechTag(activeLangCode()))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        mainHandler.postDelayed({
            try { r.startListening(intent) } catch (e: Exception) { MicGate.release("chat"); status = "זיהוי הדיבור לא זמין כרגע. אפשר להקליד." }
        }, if (wakeWasOn) 350L else 0L)
    }
    startListeningRef.value = { startListening() }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            addMsg(false, "בלי הרשאת מיקרופון אני לא יכולה לשמוע")
        }
    }

    // מתג מילת ההפעלה: אם חסרה הרשאת מיקרופון, מבקשים אותה ישירות (במקום רק
    // להציג הודעה ולהשאיר את המתג כבוי - מה שנראה כאילו "לא נלחץ"). עם האישור,
    // מפעילים את מילת ההפעלה באותו רגע.
    val wakeMicLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            wakeEnabled = true
            prefs.edit().putBoolean("wake_enabled", true).apply()
            startWakeWord(context)
        } else {
            addMsg(false, "בלי הרשאת מיקרופון אי אפשר להפעיל את מילת ההפעלה")
        }
    }

    fun micStart() {
        focusManager.clearFocus()
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // מצב לייב: שיחה קולית רציפה (כמו Gemini Live). אחרי שמאמי מסיימת לדבר -
    // חוזרים אוטומטית להקשיב, בלי לגעת במסך. עוצרים עם כפתור הסיום.
    fun liveStop() {
        liveMode = false
        listening = false
        status = ""
        heard = ""
        try { recognizer?.cancel() } catch (e: Exception) {}
        MicGate.release("chat")
        tts?.stop()
    }
    fun liveStart() {
        liveMode = true
        liveMicMuted = false
        liveSpeakerMuted = false
        heard = ""
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // כשמאמי מסיימת לדבר במצב לייב - חוזרים להקשיב אוטומטית.
    DisposableEffect(Unit) {
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (liveMode) mainHandler.post { status = "מדברת..." }
            }
            override fun onDone(utteranceId: String?) {
                if (liveMode && (utteranceId == "mami")) {
                    mainHandler.postDelayed({ if (liveMode && !liveMicMuted) startListening() }, 350)
                }
            }
            @Deprecated("deprecated in API") override fun onError(utteranceId: String?) {
                if (liveMode && (utteranceId == "mami")) {
                    mainHandler.postDelayed({ if (liveMode && !liveMicMuted) startListening() }, 350)
                }
            }
        })
        onDispose { }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val attachLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            attachBusy = true
            Thread {
                val added = ArrayList<Attached>()
                for (uri in uris) {
                    val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "קובץ מצורף"
                    val f = copyUriToCache(context, uri, name)
                    if (f != null) added.add(Attached(f, name))
                }
                mainHandler.post {
                    attachBusy = false
                    if (added.isNotEmpty()) {
                        attachedItems = attachedItems + added
                    } else {
                        status = "לא הצלחתי לצרף את הקבצים"
                    }
                }
            }.start()
        }
    }

    val skillImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "סקיל"
            Thread {
                val f = copyUriToCache(context, uri, name)
                val content = if (f != null) extractSkillTextFromFile(f) else ""
                mainHandler.post {
                    if (content.isNotBlank()) {
                        skillTitle = name.substringBeforeLast(".").take(40)
                        skillText = content
                        status = "הקובץ נטען - אפשר לערוך ולשמור למטה"
                    } else {
                        status = "לא מצאתי טקסט קריא בקובץ הזה"
                    }
                }
            }.start()
        }
    }

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        if (r.resultCode == Activity.RESULT_OK) needAuth = false
    }

    // הודעות סיום ("לא נקלט דיבור") נעלמות לבד; רק עבודה בתהליך ("...") נשארת.
    LaunchedEffect(status, liveMode) {
        if (!liveMode && status.isNotBlank() && !status.endsWith("...")) { delay(5000); status = "" }
    }

    // בקשה שהגיעה מחלונית העוזרת.
    LaunchedEffect(MainActivity.pendingAsk) {
        val q = MainActivity.pendingAsk
        if (q.isNotBlank()) { MainActivity.pendingAsk = ""; showSettings = false; newChat(); sendUserText(q, false) }
    }

    LaunchedEffect(Unit) {
        // מעקבים שהופעלו ולא נמסרו בטלגרם - מציגים כאן פעם אחת, ומעדכנים את השרת.
        while (true) {
            val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
            val hits = withContext(Dispatchers.IO) { serverWatchHits(u, t, d) }
            for (h in hits) {
                addMsg(false, "מעקב הופעל: " + h.second + "\n" + h.third)
                withContext(Dispatchers.IO) { serverWatchAck(u, t, d, h.first) }
            }
            delay(300_000)
        }
    }

    // ההסבר במסך הפתיחה קודם, ורק אחריו בקשת ההרשאה.
    LaunchedEffect(showOnboarding) {
        if (!showOnboarding && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        if (SpeedyStore.load(context).isNotEmpty()) Speedy.start(context)
        if (prefs.getBoolean("wake_enabled", false) &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) {
            startWakeWord(context)
        }
        while (true) {
            speedyTasks = SpeedyStore.load(context)
            delay(3000)
        }
    }

    LaunchedEffect(needAuth, authTry) {
        if (needAuth) {
            val li = lockIntent(context)
            if (li == null) needAuth = false else authLauncher.launch(li)
        }
    }

    LaunchedEffect(MainActivity.relock) {
        if (MainActivity.relock > 0 && prefs.getBoolean("app_lock", false)) needAuth = true
    }

    LaunchedEffect(MainActivity.listenTick) {
        if (MainActivity.listenTick > 0) {
            delay(500)
            micStart()
        }
    }

    // תמונה ששותפה אל מאמי מאפליקציה אחרת: מצרפים אותה כקובץ (כמו בלחצן האטב),
    // כך שמאמי תראה את התוכן עצמו ולא רק את שם הקובץ.
    LaunchedEffect(MainActivity.sharedAttachTick) {
        if (MainActivity.sharedAttachTick > 0) {
            val paths = MainActivity.sharedAttachPaths
            val names = MainActivity.sharedAttachNames
            val added = ArrayList<Attached>()
            paths.forEachIndexed { i, p ->
                val f = File(p)
                if (f.exists()) added.add(Attached(f, names.getOrNull(i)?.ifBlank { f.name } ?: f.name))
            }
            if (added.isNotEmpty()) attachedItems = attachedItems + added
            MainActivity.sharedAttachPaths = emptyList()
            MainActivity.sharedAttachNames = emptyList()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            if (hasQueued(dataPrefs) && !isLocked(context)) {
                val q = takeQueued(dataPrefs)
                if (q.isNotEmpty()) {
                    addMsg(false, "הטלפון נפתח, מבצעת עכשיו את מה שביקשת.")
                    runSequence(q)
                }
            }
        }
    }

    LaunchedEffect(accountEmail) {
        if (convs.isEmpty() && facts.isEmpty() && hasAllFiles()) {
            val txt = readBackup(accountEmail)
            if (txt != null && importData(dataPrefs, txt)) {
                convs = loadConvs(dataPrefs)
                facts = loadFacts(dataPrefs)
            }
        }
    }

    // שחזור אוטומטי מהענן אחרי התקנה מחדש: אם אין שיחות וזיכרון מקומיים
    // אבל יש חשבון גוגל מחובר - מושכים לבד את הגיבוי האחרון מהדרייב.
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("cloud_auto_restore_done", false) &&
            convs.isEmpty() && facts.isEmpty()
        ) {
            val acc = googleSignedInAccount(context)
            if (acc != null) {
                val json = withContext(Dispatchers.IO) {
                    val token = googleAccessToken(context, acc, DRIVE_APPDATA_SCOPE)
                    if (token == null) null else driveAppDataLoad(token)
                }
                if (json != null) {
                    val email = withContext(Dispatchers.IO) {
                        restoreCloudBackupFull(context, prefs, json)
                    }
                    if (email != null) {
                        prefs.edit().putBoolean("cloud_auto_restore_done", true).apply()
                        if (email != accountEmail) {
                            accountEmail = email
                        } else {
                            convs = loadConvs(dataPrefs)
                            facts = loadFacts(dataPrefs)
                            buttons = loadButtons(dataPrefs)
                            skills = loadSkills(dataPrefs)
                        }
                        cloudSyncStatus = "שחזרתי את ההיסטוריה והזיכרון מהגיבוי בענן"
                    }
                }
            }
        }
    }

    // גיבוי אוטומטי לענן: אוסף שינויים ושומר לדרייב כל ~25 שניות, ברקע,
    // כדי שהכל יהיה שמור גם אם מוחקים ומתקינים מחדש את מאמי.
    LaunchedEffect(Unit) {
        while (true) {
            delay(25000)
            if (cloudDirty) {
                val acc = googleSignedInAccount(context)
                if (acc != null) {
                    cloudDirty = false
                    val snapshot = buildCloudBackup(prefs, dataPrefs)
                    withContext(Dispatchers.IO) {
                        val token = googleAccessToken(context, acc, DRIVE_APPDATA_SCOPE)
                        if (token != null) driveAppDataSave(token, snapshot)
                    }
                }
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, pending) {
        val last = messages.size - 1 + (if (pending.isNotEmpty()) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }

    // יצירת הצעות יזומות ברקע (עם קירור) כשהמשתמש הפעיל את התכונה.
    LaunchedEffect(proactiveSuggOn) {
        if (proactiveSuggOn && Proactive.shouldRefresh(prefs)) {
            val url = effectiveServerUrl(prefs)
            val token = effectiveServerToken(prefs)
            val dev = stableDeviceId(prefs)
            val profile = Memory.groupedProfile(facts)
            val hasGoogle = googleSignedInAccount(context) != null
            if (url.isNotBlank() && (profile.isNotBlank() || hasGoogle)) {
                Thread {
                    val cal = try {
                        val acc = googleSignedInAccount(context)
                        val t = if (acc != null) googleAccessToken(context, acc, CALENDAR_SCOPE) else null
                        if (t != null) calendarUpcomingEvents(t, 5).joinToString("\n") { "• " + it.summary + " — " + it.start } else ""
                    } catch (e: Exception) { "" }
                    val timeStr = java.text.SimpleDateFormat("EEEE HH:mm", java.util.Locale("he", "IL")).format(java.util.Date())
                    val msgs = org.json.JSONArray()
                        .put(org.json.JSONObject().put("role", "system").put("content", Proactive.instruction(profile, cal, timeStr)))
                        .put(org.json.JSONObject().put("role", "user").put("content", "הצע עכשיו. החזר רק את מערך ה-JSON."))
                    val raw = serverChat(url, token, msgs, 512, dev)
                    val list = if (raw != null) Proactive.parse(raw) else emptyList()
                    if (list.isNotEmpty()) {
                        Proactive.saveCache(prefs, list)
                        mainHandler.post { proactiveSuggestions = list }
                    }
                }.start()
            }
        }
    }

    // "חזור" כשהתפריט פתוח סוגר את התפריט, ולא יוצא מהאפליקציה.
    BackHandler(enabled = drawerState.isOpen && !showSettings) { scope.launch { drawerState.close() } }
    BackHandler(enabled = showSettings) { if (settingsCat != null) settingsCat = null else showSettings = false }
    BackHandler(enabled = showSocial) { showSocial = false }

    // מאגר דוגמאות מגוון שמראה את היכולות של מאמי. בכל כניסה למסך הבית נבחרות
    // כמה באקראי (כמו ההצעות ב-Gemini/Claude) כדי שתמיד יהיה רענן וללחיצה אחת.
    val suggestionPool = listOf(
        "מה החדשות היום?",
        "מה מזג האוויר מחר?",
        "תיצרי תמונה של חתול אסטרונאוט בחלל",
        "תכתבי לי מייל קצר שאאחר לפגישה מחר",
        "תכיני לי מצגת על מערכת השמש",
        "תסבירי לי בפשטות מה זה בינה מלאכותית",
        "תתרגמי לאנגלית: נעים מאוד להכיר",
        "כמה זמן ייקח לי להגיע לתל אביב?",
        "ספרי לי בדיחה טובה",
        "תזכירי לי מחר ב-8 בבוקר לקחת מפתחות",
        "תיצרי לי כפתור שמדליק פנס",
        "תחשבי לי 15% מ-240",
        "תמצאי בתי קפה בקרבת מקום",
        "תכתבי קוד שמחשב ממוצע של רשימת מספרים",
        "מה השעה עכשיו בניו יורק?",
        "תעשי לי משחק טריוויה קצר",
        "תסכמי לי את מה שמופיע על המסך",
        "תכתבי לי רשימת קניות לשבת"
    )
    // מסך פתיחה נקי כברירת מחדל. כשהמשתמש הפעיל "הצעות יזומות" - מציגים צ'יפים
    // אישיים שנוצרו מהפרופיל/היומן/השעה (לא הצעות כלליות).
    val suggestions = if (proactiveSuggOn) proactiveSuggestions else emptyList()

    val inPip = MainActivity.pip && holder.player != null

    Box(modifier = Modifier.fillMaxSize().background(BgColor)) {
        if (inPip) {
            PlayerPanel(holder = holder, pip = true, onClose = { holder.close() })
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = SurfaceColor) {
                        Column(modifier = Modifier.fillMaxHeight().padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OrbDot(30.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(mamiNameFor(activeLangCode()), color = TextColor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(BubbleColor)
                                    .clickable {
                                        newChat()
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlusIcon(TextColor)
                                Spacer(Modifier.width(12.dp))
                                Text("שיחה חדשה", color = TextColor, fontSize = 16.sp)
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
                                            .background(if (c.id == currentId) BubbleColor else Color.Transparent)
                                            .clickable {
                                                currentId = c.id
                                                messages = c.msgs
                                                pending = emptyList()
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
                                        CloseIcon(
                                            color = SubColor,
                                            modifier = Modifier
                                                .padding(start = 8.dp)
                                                .clickable {
                                                    convs = convs.filter { it.id != c.id }
                                                    saveConvs(dataPrefs, convs)
                                                    if (c.id == currentId) newChat()
                                                }
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSocial = true
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📱", fontSize = 18.sp)
                                Spacer(Modifier.width(10.dp))
                                Text("מנהל סושיאל", color = TextColor, fontSize = 16.sp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSettings = true
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsIcon(TextColor)
                                Spacer(Modifier.width(10.dp))
                                Text("הגדרות וזיכרון", color = TextColor, fontSize = 16.sp)
                            }
                        }
                    }
                }
            ) {
                Column(modifier = Modifier.fillMaxSize().background(mamiBackgroundBrush())) {
                    val orbMode = if (listening) 1 else if (status.endsWith("...")) 2 else 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .glassSurface(
                                SurfaceGlass,
                                alpha = if (MamiTheme.light) 0.78f else 0.68f,
                                shape = RoundedCornerShape(26.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(OrbViolet)
                                .springyTap("הגדרות") { showSettings = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                (accountEmail.ifBlank { "מאמי" }).trim().take(1).uppercase(),
                                color = contentOn(OrbViolet),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(mamiNameFor(activeLangCode()), color = TextColor, style = MamiType.title)
                                Text(" ▾", color = SubColor, fontSize = 12.sp)
                            }
                            if (accountEmail.isNotBlank()) {
                                Text(accountEmail, color = SubColor, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .springyTap("שיחה חדשה") { newChat() },
                            contentAlignment = Alignment.Center
                        ) { PlusIcon(TextColor) }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .springyTap("תפריט והיסטוריה") { scope.launch { drawerState.open() } },
                            contentAlignment = Alignment.Center
                        ) { MenuIcon(TextColor) }
                    }

                    // כרטיס אישור קופץ: משימות רקע (TaskEngine) שהגיעו ל"דרוש אישור".
                    // נבדק כל ~45 שניות כל עוד האפליקציה פתוחה; האישור הסופי שלך קורה כאן.
                    var pendingApprovals by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
                    var approvalRefresh by remember { mutableStateOf(0) }
                    LaunchedEffect(approvalRefresh) {
                        while (true) {
                            val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                            val goals = withContext(Dispatchers.IO) { serverGoalList(u, t, d) }
                            if (goals != null) pendingApprovals = goals.filter { it.optString("status") == "needs_approval" }
                            delay(45_000)
                        }
                    }
                    // לכל היותר שני כרטיסים, כדי שהצ'אט ושורת ההקלדה תמיד יישארו על המסך.
                    for (g in pendingApprovals.take(2)) {
                        val gid = g.optString("id")
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(SurfaceColor)
                                .border(1.dp, AccentColor.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Text("משימה ממתינה לאישורך", color = AccentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(g.optString("title"), color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            val ap = g.optString("approval")
                            if (ap.isNotBlank()) Text(ap, color = SubColor, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = {
                                        val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                        pendingApprovals = pendingApprovals.filter { it.optString("id") != gid }
                                        Thread {
                                            val ok = serverGoalApprove(u, t, d, gid)
                                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                addMsg(false, if (ok) "אישרת את המשימה \"" + g.optString("title") + "\". המצב המעודכן מופיע בהגדרות, תחת משימות."
                                                    else "האישור לא נשלח. כדאי לבדוק את החיבור ולנסות שוב.")
                                                approvalRefresh++
                                            }
                                        }.start()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentColor, contentColor = OnAccent)
                                ) { Text("אשר") }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = {
                                    val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                    pendingApprovals = pendingApprovals.filter { it.optString("id") != gid }
                                    Thread {
                                        val ok = serverGoalCancel(u, t, d, gid)
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            if (!ok) addMsg(false, "הביטול לא נשלח. המשימה עדיין ממתינה.")
                                            approvalRefresh++
                                        }
                                    }.start()
                                }) { Text("בטל", color = SubColor) }
                            }
                        }
                    }

                    if (pendingApprovals.size > 2) TextButton(onClick = { showSettings = true }) {
                        Text("ועוד " + (pendingApprovals.size - 2) + " משימות ממתינות בהגדרות", color = AccentColor, fontSize = 13.sp)
                    }

                    if (speedyTasks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, AccentColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                .clickable { showSpeedy = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(AccentColor))
                            Spacer(Modifier.width(8.dp))
                            Text("מאמי מחכה בשבילך (" + speedyTasks.size + ")", color = TextColor, fontSize = 14.sp)
                        }
                    }

                    if (nowPlaying.isNotBlank()) {
                        YouTubePlayer(
                            videoId = nowPlaying,
                            onClose = { nowPlaying = "" },
                            onOpenApp = {
                                launchIntent(
                                    context,
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + nowPlaying))
                                )
                            }
                        )
                    }

                    if (holder.player != null) {
                        PlayerPanel(holder = holder, pip = false, onClose = { holder.close() })
                    }

                    val gi = genImage
                    if (gi != null) {
                        val gb = remember(gi) { loadBitmap(gi, 1024) }
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, SubColor.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                .padding(12.dp)
                        ) {
                            if (gb != null) {
                                Image(
                                    bitmap = gb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                                )
                            }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton(onClick = { fileView = gi }) { Text("ערוך", color = AccentColor) }
                                TextButton(onClick = { shareFile(context, gi) }) { Text("שתף", color = AccentColor) }
                                TextButton(onClick = { genImage = null }) { Text("סגור", color = SubColor) }
                            }
                        }
                    }

                    val gd = genDoc
                    if (gd != null) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, SubColor.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                .padding(12.dp)
                        ) {
                            Text(gd.name, color = TextColor, fontSize = 14.sp)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton(onClick = { fileView = gd }) { Text("פתח", color = AccentColor) }
                                TextButton(onClick = { shareFile(context, gd) }) { Text("שתף", color = AccentColor) }
                                TextButton(onClick = { genDoc = null }) { Text("סגור", color = SubColor) }
                            }
                        }
                    }

                    val gsh = genSheet
                    if (gsh != null) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, SubColor.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                .padding(12.dp)
                        ) {
                            Text(gsh.name, color = TextColor, fontSize = 14.sp)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton(onClick = { fileView = gsh }) { Text("פתח", color = AccentColor) }
                                TextButton(onClick = { shareFile(context, gsh) }) { Text("שתף", color = AccentColor) }
                                TextButton(onClick = { genSheet = null }) { Text("סגור", color = SubColor) }
                            }
                        }
                    }

                    val gst = genSite
                    if (gst != null) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, SubColor.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                .padding(12.dp)
                        ) {
                            Text(gst.name, color = TextColor, fontSize = 14.sp)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton(onClick = { browserUrl = "file://" + gst.absolutePath }) { Text("פתח", color = AccentColor) }
                                TextButton(onClick = { shareFile(context, gst) }) { Text("שתף", color = AccentColor) }
                                TextButton(onClick = { genSite = null }) { Text("סגור", color = SubColor) }
                            }
                        }
                    }

                    val et = extractedText
                    if (et.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, SubColor.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                .padding(12.dp)
                        ) {
                            Text("טקסט מהתמונה:", color = SubColor, fontSize = 12.sp)
                            Text(et, color = TextColor, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("טקסט מתמונה", et))
                                    addMsg(false, "העתקתי ללוח")
                                }) { Text("העתק", color = AccentColor) }
                                TextButton(onClick = { extractedText = "" }) { Text("סגור", color = SubColor) }
                            }
                        }
                    }

                    if (messages.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MamiOrb(if (MamiTheme.compact) 120.dp else 170.dp, orbMode)
                            Spacer(Modifier.height(18.dp))
                            Text(
                                greetingText.ifBlank { greeting() },
                                color = TextColor,
                                style = TextStyle(
                                    fontSize = 44.sp,
                                    lineHeight = 48.sp,
                                    letterSpacing = (-1).sp,
                                    fontWeight = FontWeight.Light
                                )
                            )
                            Text(TextOverrides.get(prefs, "home_subtitle", "מה עושים עכשיו?"), color = SubColor, style = MamiType.body)
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
                        ) {
                            itemsIndexed(messages) { idx, m ->
                                if (m.fromUser) {
                                    UserBubble(m.text)
                                } else {
                                    val prevUser = messages.subList(0, idx).lastOrNull { it.fromUser }?.text
                                    if (m.mapQuery.isNotBlank()) MapCard(m.mapQuery)
                                    if (m.imageUrl == "local:error_robot") ErrorRobotCard()
                                    else if (m.imageUrl.isNotBlank()) NetworkImageCard(m.imageUrl) { browserUrl = it }
                                    if (m.weather.isNotBlank()) WeatherCard(m.weather)
                                    if (m.text.isNotBlank()) AssistantText(
                                        text = m.text,
                                        onSpeak = { s ->
                                            try {
                                                tts?.setLanguage(localeForLang(activeLangCode()))
                                                tts?.speak(cleanForSpeech(s).take(2000), TextToSpeech.QUEUE_FLUSH, null, "mami_btn")
                                            } catch (e: Exception) {
                                            }
                                        },
                                        onRegenerate = if (prevUser != null) ({ sendUserText(prevUser, false) }) else null,
                                        onExportDocs = { s ->
                                            val acc = googleSignedInAccount(context)
                                            if (acc == null) {
                                                addMsg(false, "כדי לייצא ל-Docs צריך להתחבר לגוגל קודם (הגדרות > מחברים).")
                                            } else {
                                                addMsg(false, "מייצאת ל-Google Docs...")
                                                Thread {
                                                    val link = try {
                                                        val token = googleAccessToken(context, acc, DRIVE_FILE_SCOPE)
                                                        if (token != null) driveCreateGoogleDoc(token, "מאמי - " + s.take(30), s) else null
                                                    } catch (e: Exception) { null }
                                                    mainHandler.post {
                                                        addMsg(false, if (link != null) "נוצר מסמך ב-Google Docs ✓\n" + link else "לא הצלחתי לייצא ל-Docs. ודא שחיבור גוגל פעיל ושה-Drive API מופעל.")
                                                    }
                                                }.start()
                                            }
                                        },
                                        onGmailDraft = { s ->
                                            try {
                                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                                    data = android.net.Uri.parse("mailto:")
                                                    putExtra(Intent.EXTRA_TEXT, s)
                                                    setPackage("com.google.android.gm")
                                                }
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                try {
                                                    val fallback = Intent(Intent.ACTION_SENDTO).apply {
                                                        data = android.net.Uri.parse("mailto:")
                                                        putExtra(Intent.EXTRA_TEXT, s)
                                                    }
                                                    context.startActivity(fallback)
                                                } catch (e2: Exception) {
                                                    addMsg(false, "לא מצאתי אפליקציית מייל לפתוח טיוטה.")
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            val p = pending
                            if (p.isNotEmpty()) {
                                item {
                                    ConfirmCard(
                                        text = planText(p),
                                        onYes = {
                                            val l = pending
                                            pending = emptyList()
                                            execute(l)
                                        },
                                        onNo = {
                                            pending = emptyList()
                                            addMsg(false, "בסדר, ביטלתי")
                                        }
                                    )
                                }
                            }
                        }
                    }

                    val showingHeard = listening && heard.isNotBlank()
                    val liveLine = if (showingHeard) heard else status
                    if (liveLine.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                        ) {
                            // עיגול מסתובב כשמאמי חושבת/עובדת (לא כשרק מציגים מה שנשמע)
                            if (!showingHeard && status.endsWith("...")) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = AccentColor
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                liveLine,
                                color = SubColor,
                                fontSize = 14.sp
                            )
                        }
                    }

                    ButtonsRow(
                        buttons = buttons,
                        onPress = { b -> sendUserText(b.command, false) },
                        onEdit = { b ->
                            editTarget = b
                            showEditor = true
                        },
                        onAdd = {
                            editTarget = null
                            showEditor = true
                        },
                        onReorder = { newList ->
                            buttons = newList
                            saveButtons(dataPrefs, newList)
                        }
                    )

                    if (attachBusy || attachedItems.isNotEmpty()) {
                        if (attachedItems.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${attachedItems.size} קבצים מצורפים",
                                    color = SubColor, fontSize = 12.sp, modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "נקה הכל",
                                    color = AccentColor, fontSize = 12.sp,
                                    modifier = Modifier.clickable { attachedItems = emptyList() }
                                )
                            }
                        }
                        for (item in attachedItems) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SurfaceColor)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AttachIcon(SubColor)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    item.name,
                                    color = TextColor,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                CloseIcon(
                                    color = SubColor,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .clickable { attachedItems = attachedItems.filter { it !== item } }
                                )
                            }
                        }
                        if (attachBusy) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SurfaceColor)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AttachIcon(SubColor)
                                Spacer(Modifier.width(8.dp))
                                Text("טוען קבצים...", color = TextColor, fontSize = 13.sp)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .glassSurface(SurfaceGlass, alpha = if (MamiTheme.light) 0.86f else 0.78f, shape = RoundedCornerShape(32.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .springyTap("צירוף קובץ") { attachLauncher.launch("*/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            PlusIcon(SubColor)
                        }
                        TextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            textStyle = MamiType.body.copy(color = TextColor),
                            placeholder = { Text("שאל את מאמי", color = SubColor, style = MamiType.body) },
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
                        if (input.isBlank() && attachedItems.isEmpty()) {
                            // כפתור לייב (שיחה קולית רציפה) + מיקרופון רגיל
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(OrbViolet)
                                    .springyTap("שיחה קולית רציפה") { liveStart() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("〜", fontSize = 20.sp, color = contentOn(OrbViolet), fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                            MicBox(listening = listening) { micStart() }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(OrbViolet)
                                    .springyTap("שליחה") {
                                        val t = input
                                        input = ""
                                        focusManager.clearFocus()
                                        sendUserText(t, false)
                                    },
                                contentAlignment = Alignment.Center
                            ) { SendIcon(contentOn(OrbViolet)) }
                        }
                    }
                }
            }
        }

        // זרימת פתיחה: קודם היכרות עם מאמי, ואז "יאללה בוא נתחיל" -> שער התחברות.
        if (showOnboarding && !inPip) {
            OnboardingFlow(onDone = {
                prefs.edit().putBoolean("onboarded", true).apply()
                showOnboarding = false
            })
        } else if (!loggedIn && !inPip) {
            // שער התחברות חובה. גוגל כאפשרות ראשית; אימייל כגיבוי קטן נגד נעילה.
            LoginGate(
                onGoogle = { loginGoogleLauncher.launch(googleLoginIntent(context)) },
                onEmailContinue = { em ->
                    prefs.edit().putBoolean("logged_in", true).putString("user_email", em).apply()
                    loggedIn = true
                }
            )
        }

        // מסך אישור ההתחברות (עיגול מסתובב -> ווי צהוב), מעל שער ההתחברות.
        if ((loginBusy || loginDone) && !loggedIn && !inPip) {
            LoginProgress(success = loginDone)
        }

        // מנהל סושיאל (שלב 1: מנוע תוכן) - כל פעולה שולחת בקשה מוכנה למאמי ומציגה בצ'אט.
        if (showSocial && !inPip) {
            SocialManagerScreen(
                onClose = { showSocial = false },
                onGenerate = { p ->
                    showSocial = false
                    sendUserText(p, false)
                }
            )
        }

        // מסך ההגדרות עטוף בפונקציית composable מקומית כדי שהוא יתקמפל למתודה נפרדת
        // ולא ינפח את MamiScreen (שחצתה את גבול אימות הבייטקוד של אנדרואיד וקרסה).
        // סגירה (closure) תופסת את כל משתני המצב, בלי צורך להעביר פרמטרים.
        @Composable
        fun settingsUi() {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgColor)
                    .clickable(enabled = false) { }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (settingsCat == null) {
                        CloseIcon(
                            color = TextColor,
                            modifier = Modifier.padding(12.dp).clickable { showSettings = false }
                        )
                        Text("הגדרות", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(
                            "›",
                            color = TextColor,
                            fontSize = 26.sp,
                            modifier = Modifier.clickable { settingsCat = null }.padding(12.dp)
                        )
                        Text(settingsCat ?: "", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp)
                ) {
                    if (settingsCat == null) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = settingsSearch,
                            onValueChange = { settingsSearch = it },
                            placeholder = { Text("חיפוש בהגדרות") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SettingsFolder("חשבון ובינה מלאכותית", settingsCat, { settingsCat = it }, subtitle = "חשבון, מפתחות AI ומחברים", icon = "👤", query = settingsSearch) {

                    SettingsGroup {
                    SectionTitle("חשבון")
                    if (accountEmail.isBlank()) {
                        Text("מחובר כאורח. כניסה עם מייל שומרת היסטוריה וזיכרון נפרדים וגיבוי אוטומטי.", color = TextColor, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("המייל שלך") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            val m = emailInput.trim().lowercase()
                            if (m.contains("@") && m.contains(".")) {
                                prefs.edit().putString("account_email", m).apply()
                                accountEmail = m
                                emailInput = ""
                                newChat()
                                if (!hasAllFiles()) askAllFiles(context)
                            }
                        }) { Text("כניסה") }
                        Text("אימות בקוד במייל והתחברות עם גוגל דורשים שרת, ויתווספו כשנחבר אותו.", fontSize = 12.sp, color = SubColor)
                    } else {
                        Text(accountEmail, color = TextColor, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            autoBackup()
                            prefs.edit().putString("account_email", "").apply()
                            accountEmail = ""
                            newChat()
                        }) { Text("התנתק") }
                    }

                    }
                    SettingsGroup {
                    SectionTitle("מצב סוכן")
                    SettingsSwitch("מצב סוכן רב-שלבי", agentMode) {
                        agentMode = it
                        prefs.edit().putBoolean("agent_mode", it).apply()
                    }
                    Spacer(Modifier.height(8.dp))

                    // ============ מעקבים בענן ============
                    }
                    SettingsGroup {
                    SectionTitle("מעקבים בענן")
                    Text(
                        "מאמי עוקבת אחרי אתרים בענן — ימים שלמים, גם כשהטלפון כבוי — ומודיעה בטלגרם " +
                        "כשמחיר יורד, מכירה נפתחת או מוצר חוזר למלאי. כדי לפתוח מעקב פשוט תגידי לי בצ'אט. " +
                        "הקנייה עצמה תמיד נשארת באישור שלך.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    var watchItems by remember { mutableStateOf<List<Triple<String, String, String>>?>(null) }
                    var watchFailed by remember { mutableStateOf(false) }
                    var watchesTick by remember { mutableStateOf(0) }
                    LaunchedEffect(watchesTick) {
                        val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                        Thread {
                            val items = serverWatchIdsOrNull(u, t, d)
                            android.os.Handler(android.os.Looper.getMainLooper()).post { watchItems = items; watchFailed = items == null }
                        }.start()
                    }
                    when (val wi = watchItems) {
                        null -> Text(if (watchFailed) "לא הצלחתי לטעון את המעקבים. כדאי לבדוק את החיבור." else "טוען מעקבים...", color = SubColor, fontSize = 12.sp)
                        else -> if (wi.isEmpty()) {
                            Text(
                                "אין מעקבים פעילים. תגידי לי למשל: \"תעקבי אחרי הדף הזה, וכשהמחיר יורד ל-200 תודיעי לי\".",
                                color = SubColor, fontSize = 12.sp
                            )
                        } else {
                            for (w in wi) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    val kindHeb = when (w.third) {
                                        "price" -> "מחיר"
                                        "gone" -> "חזרה למלאי"
                                        else -> "טקסט"
                                    }
                                    Text(
                                        w.second + "  ·  " + kindHeb,
                                        color = TextColor, fontSize = 13.sp,
                                        modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                                    )
                                    TextButton(onClick = {
                                        val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                        Thread {
                                            serverWatchRemove(u, t, d, w.first)
                                            android.os.Handler(android.os.Looper.getMainLooper()).post { watchesTick++ }
                                        }.start()
                                    }) { Text("הסר", color = AccentColor) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    TextButton(onClick = { watchItems = null; watchFailed = false; watchesTick++ }) { Text("רענון המעקבים") }

                    // ============ משימות (TaskEngine) ============
                    }
                    SettingsGroup {
                    SectionTitle("משימות")
                    Text(
                        "משימות רב-שלביות שמאמי מבצעת עד הסוף בענן. פעולה כספית/חיצונית עוצרת " +
                        "כאן לאישורך לפני שהיא קורית.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    var goalItems by remember { mutableStateOf<List<org.json.JSONObject>?>(null) }
                    var goalsFailed by remember { mutableStateOf(false) }
                    var goalsTick by remember { mutableStateOf(0) }
                    LaunchedEffect(goalsTick) {
                        val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                        Thread {
                            val items = serverGoalList(u, t, d)
                            android.os.Handler(android.os.Looper.getMainLooper()).post { goalItems = items; goalsFailed = items == null }
                        }.start()
                    }
                    when (val gi = goalItems) {
                        null -> Text(if (goalsFailed) "לא הצלחתי לטעון את המשימות. כדאי לבדוק את החיבור." else "טוען...", color = SubColor, fontSize = 12.sp)
                        else -> if (gi.isEmpty()) {
                            Text("אין משימות פעילות. תגידי לי משימה רב-שלבית ואני אתחיל.", color = SubColor, fontSize = 12.sp)
                        } else {
                            for (g in gi.take(30)) {
                                val id = g.optString("id")
                                val status = g.optString("status")
                                val statusHe = when (status) {
                                    "needs_approval" -> "ממתינה לאישורך"
                                    "running", "queued" -> "רצה"
                                    "waiting" -> "ממתינה"
                                    "handoff" -> "אושרה, נשאר לך להשלים"
                                    "completed" -> "הושלמה ✓"
                                    "failed" -> "נכשלה"
                                    "cancelled" -> "בוטלה"
                                    else -> status
                                }
                                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(g.optString("title"), color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text(statusHe, color = SubColor, fontSize = 11.sp)
                                    val approval = g.optString("approval")
                                    if ((status == "needs_approval" || status == "handoff") && approval.isNotBlank())
                                        Text(approval, color = AccentColor, fontSize = 12.sp)
                                    Row {
                                        if (status == "handoff") {
                                            TextButton(onClick = {
                                                val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                                Thread {
                                                    serverGoalDone(u, t, d, id)
                                                    android.os.Handler(android.os.Looper.getMainLooper()).post { goalItems = null; goalsTick++ }
                                                }.start()
                                            }) { Text("השלמתי", color = AccentColor, fontWeight = FontWeight.SemiBold) }
                                        }
                                        if (status == "needs_approval") {
                                            TextButton(onClick = {
                                                val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                                Thread {
                                                    serverGoalApprove(u, t, d, id)
                                                    android.os.Handler(android.os.Looper.getMainLooper()).post { goalItems = null; goalsTick++ }
                                                }.start()
                                            }) { Text("אשר", color = AccentColor, fontWeight = FontWeight.SemiBold) }
                                        }
                                        if (status != "completed" && status != "cancelled" && status != "failed") {
                                            TextButton(onClick = {
                                                val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                                Thread {
                                                    serverGoalCancel(u, t, d, id)
                                                    android.os.Handler(android.os.Looper.getMainLooper()).post { goalItems = null; goalsTick++ }
                                                }.start()
                                            }) { Text("בטל", color = SubColor) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    TextButton(onClick = { goalItems = null; goalsFailed = false; goalsTick++ }) { Text("רענון המשימות") }
                    Spacer(Modifier.height(8.dp))

                    // ============ שובל ביקורת: "מה מאמי עשתה בשבילי" ============
                    }
                    SettingsGroup {
                    SectionTitle("מה מאמי עשתה בשבילי")
                    Text(
                        "יומן שקוף של כל פעולה שמאמי ביצעה או ניסתה בענן (מעקבים, בדיקות ועוד) — " +
                        "בלי שום סוד. אפשר למחוק את ההיסטוריה בכל רגע.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    var auditItems by remember { mutableStateOf<List<org.json.JSONObject>?>(null) }
                    var auditFailed by remember { mutableStateOf(false) }
                    var auditTick by remember { mutableStateOf(0) }
                    LaunchedEffect(auditTick) {
                        val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                        Thread {
                            val items = serverAuditList(u, t, d, 50)
                            android.os.Handler(android.os.Looper.getMainLooper()).post { auditItems = items; auditFailed = items == null }
                        }.start()
                    }
                    when (val ai = auditItems) {
                        null -> Text(if (auditFailed) "לא הצלחתי לטעון את היומן. כדאי לבדוק את החיבור." else "טוען...", color = SubColor, fontSize = 12.sp)
                        else -> if (ai.isEmpty()) {
                            Text("אין עדיין פעולות ביומן.", color = SubColor, fontSize = 12.sp)
                        } else {
                            val fmt = remember { java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale("he")) }
                            for (e in ai.take(40)) {
                                val ts = e.optLong("ts", 0L)
                                val op = e.optString("op")
                                val opHe = when (op) {
                                    "watch.register" -> "פתחתי מעקב"
                                    "watch.hit" -> "מעקב הופעל"
                                    else -> op.ifBlank { e.optString("connector") }
                                }
                                val detail = e.optString("detail")
                                val status = e.optString("status")
                                val mark = when (status) {
                                    "success" -> "✓"
                                    "failed" -> "✗"
                                    "awaiting_approval", "handoff" -> "⏳"
                                    "denied" -> "⛔"
                                    else -> "•"
                                }
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text(mark + " ", color = AccentColor, fontSize = 13.sp)
                                    Column(Modifier.weight(1f)) {
                                        Text(opHe + (if (detail.isNotBlank()) " — " + detail else ""), color = TextColor, fontSize = 13.sp)
                                        if (ts > 0) Text(fmt.format(java.util.Date(ts)), color = SubColor, fontSize = 10.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row {
                                TextButton(onClick = {
                                    val u = effectiveServerUrl(prefs); val t = effectiveServerToken(prefs); val d = stableDeviceId(prefs)
                                    Thread {
                                        serverAuditClear(u, t, d)
                                        android.os.Handler(android.os.Looper.getMainLooper()).post { auditItems = null; auditTick++ }
                                    }.start()
                                }) { Text("נקה היסטוריה", color = AccentColor) }
                            }
                        }
                    }
                    TextButton(onClick = { auditItems = null; auditFailed = false; auditTick++ }) { Text("רענון היומן") }
                    Spacer(Modifier.height(8.dp))

                    }
                    SettingsGroup {
                    SectionTitle("מחברים")
                    Text(
                        "חברי את החשבונות שלך ומאמי תוכל לפעול בהם ממש כמו המחברים של Claude — בלחיצה אחת, בלי להזין כתובות. אחרי החיבור פשוט בקשי ממאמי בשפה חופשית (\"מה יש לי ביומן מחר?\", \"שלחי מייל ל...\", \"חפשי קובץ בדרייב\").",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("גוגל (דרייב · Gmail · יומן · אנשי קשר)", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    var googleAccount by remember { mutableStateOf(googleSignedInAccount(context)) }
                    val googleSignInLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        googleAccount = googleAccountFromResult(result.data) ?: googleAccount
                    }
                    if (googleAccount != null) {
                        Text("מחוברת עם: " + (googleAccount?.email ?: ""), color = TextColor, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            googleSignOut(context)
                            googleAccount = null
                        }) { Text("התנתקות") }

                        Spacer(Modifier.height(14.dp))
                        Text("גיבוי ושחזור בענן", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "ההגדרות, הכפתורים, מה שמאמי זוכרת והשיחות נשמרים בתיקייה פרטית ונסתרת בדרייב של חשבון הגוגל הזה - לא בשרת שלנו, ולא גלוי בדרייב הרגיל שלך. הגיבוי קורה אוטומטית ברקע, ואחרי התקנה מחדש (עם אותו חשבון גוגל מחובר) מאמי משחזרת לבד את ההיסטוריה והזיכרון. הכפתורים כאן הם לגיבוי/שחזור ידני מיידי.",
                            color = SubColor,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        if (cloudSyncBusy) {
                            Text("עובד...", color = SubColor, fontSize = 13.sp)
                        } else if (cloudSyncStatus.isNotBlank()) {
                            Text(cloudSyncStatus, color = SubColor, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = {
                                val acc = googleAccount
                                if (acc != null) {
                                    cloudSyncBusy = true
                                    cloudSyncStatus = ""
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            val token = googleAccessToken(context, acc, DRIVE_APPDATA_SCOPE)
                                            if (token == null) false
                                            else driveAppDataSave(token, buildCloudBackup(prefs, dataPrefs))
                                        }
                                        cloudSyncBusy = false
                                        cloudSyncStatus = if (ok) "הגיבוי נשמר בהצלחה" else "הגיבוי נכשל - בדקי חיבור לאינטרנט ונסי שוב"
                                    }
                                }
                            }) { Text("גיבוי לענן") }
                            OutlinedButton(onClick = {
                                val acc = googleAccount
                                if (acc != null) {
                                    cloudSyncBusy = true
                                    cloudSyncStatus = ""
                                    scope.launch {
                                        val json = withContext(Dispatchers.IO) {
                                            val token = googleAccessToken(context, acc, DRIVE_APPDATA_SCOPE)
                                            if (token == null) null else driveAppDataLoad(token)
                                        }
                                        val ok = json != null && restoreCloudBackup(prefs, dataPrefs, json)
                                        cloudSyncBusy = false
                                        cloudSyncStatus = if (ok) "השחזור הצליח - סגרי ופתחי מחדש את מאמי כדי לראות את הכל"
                                            else "לא נמצא גיבוי קודם, או שהשחזור נכשל"
                                    }
                                }
                            }) { Text("שחזור מהענן") }
                        }
                    } else {
                        Text(
                            "לחצי להתחבר עם חשבון הגוגל שלך. אחרי זה מאמי תוכל לקרוא ולכתוב ביומן, ב-Gmail, ב-Drive ובאנשי הקשר שלך — בדיוק כמו מחבר ב-Claude.",
                            color = SubColor,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            googleSignInLauncher.launch(googleSignInIntent(context))
                        }) { Text("התחברות לחשבון גוגל") }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text("GitHub", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "חברי את מאמי ל-GitHub והיא תוכל לנהל אותו כמו קלוד: לראות ריפוזיטוריז, לקרוא קבצים וקוד, קומיטים ו-issues, לחפש, לפתוח issue ולשמור/לעדכן קבצים (קומיט). צריך טוקן אישי: נכנסים ל-github.com/settings/tokens, יוצרים Personal Access Token עם הרשאת repo, ומדביקים כאן.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (savedGithubKey.isBlank()) "לא מחוברת ל-GitHub" else "מחוברת ✓ (טוקן שמור ומוצפן)",
                        color = if (savedGithubKey.isBlank()) SubColor else AccentColor, fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = githubKeyInput,
                        onValueChange = { githubKeyInput = it },
                        label = { Text("GitHub Personal Access Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            val cleaned = githubKeyInput.trim()
                            if (cleaned.isNotBlank()) {
                                saveApiKey(prefs, cleaned, "github_token")
                                savedGithubKey = cleaned
                                githubKeyInput = ""
                            }
                        }) { Text("חבר את GitHub") }
                        if (savedGithubKey.isNotBlank()) {
                            OutlinedButton(onClick = {
                                saveApiKey(prefs, "", "github_token")
                                savedGithubKey = ""
                            }) { Text("נתק") }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text("טלגרם", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "חברי את מאמי לטלגרם כדי לשלוח ולקרוא הודעות דרך בוט. איך: פותחים בטלגרם את @BotFather, שולחים /newbot, בוחרים שם, ומעתיקים את הטוקן שמתקבל - ומדביקים כאן. הערה: בוט יכול לשלוח רק למי שכבר כתב לו /start, או לערוצים/קבוצות שהוא חבר בהם.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (savedTelegramKey.isBlank()) "לא מחוברת לטלגרם" else "מחוברת ✓ (טוקן שמור ומוצפן)",
                        color = if (savedTelegramKey.isBlank()) SubColor else AccentColor, fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = telegramKeyInput,
                        onValueChange = { telegramKeyInput = it },
                        label = { Text("Telegram Bot Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            val cleaned = telegramKeyInput.trim()
                            if (cleaned.isNotBlank()) {
                                saveApiKey(prefs, cleaned, "telegram_token")
                                savedTelegramKey = cleaned
                                telegramKeyInput = ""
                            }
                        }) { Text("חבר את טלגרם") }
                        if (savedTelegramKey.isNotBlank()) {
                            OutlinedButton(onClick = {
                                saveApiKey(prefs, "", "telegram_token")
                                savedTelegramKey = ""
                            }) { Text("נתק") }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text("AI מובנה", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "מאמי מחוברת ל-AI מובנה מראש, בדיוק כמו Gemini — אין מה להגדיר. המפתחות שמורים ומוסתרים בשרת, והכול עובד אוטומטית מהרגע הראשון. אם השרת לא זמין לרגע, מאמי נופלת חזרה למנוע מקומי אם הגדרת מפתח משלך.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("AI מובנה פעיל ✓", color = AccentColor, fontSize = 12.sp)

                    }
                    }

                    SettingsFolder("שפה", settingsCat, { settingsCat = it }, subtitle = "שפת הדיבור והתצוגה", icon = "🌐", query = settingsSearch) {
                    SettingsGroup {

                    var langSel by remember { mutableStateOf((prefs.getString("mami_lang", null) ?: "he").trim()) }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MAMI_LANGS.forEach { opt ->
                            val selected = opt.code == langSel
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) AccentColor.copy(alpha = 0.22f) else BubbleColor)
                                    .clickable {
                                        langSel = opt.code
                                        prefs.edit().putString("mami_lang", opt.code).apply()
                                        applyLang(prefs)
                                        tts?.setLanguage(localeForLang(activeLangCode()))
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(opt.label, color = TextColor, fontSize = 13.sp)
                            }
                        }
                    }

                    }
                    }

                    SettingsFolder("פעולות ואבטחה", settingsCat, { settingsCat = it }, subtitle = "אילו פעולות מותרות, אבטחה", icon = "🛡️", query = settingsSearch) {

                    SettingsGroup {
                    SectionTitle("אילו פעולות יתבצעו בלי לשאול אותך")
                    for (k in approvalItems) {
                        SettingsSwitch(k.second, autoState[k.first] ?: false) {
                            autoState[k.first] = it
                            prefs.edit().putBoolean("auto_" + k.first, it).apply()
                        }
                    }
                    SettingsSwitch("התקשרות ישירה בלי מסך חיוג (דורש הרשאה)", directCall) {
                        directCall = it
                        Direct.call = it
                        prefs.edit().putBoolean("auto_call_direct", it).apply()
                    }
                    SettingsSwitch("שליחת SMS ישירה בלי ללחוץ שליחה (דורש הרשאה)", directSms) {
                        directSms = it
                        Direct.sms = it
                        prefs.edit().putBoolean("auto_sms_direct", it).apply()
                    }
                    SettingsSwitch("שליחת וואטסאפ אוטומטית בלי ללחוץ שליחה (דורש הרשאת נגישות)", directWhatsapp) {
                        directWhatsapp = it
                        Direct.whatsapp = it
                        prefs.edit().putBoolean("auto_whatsapp_direct", it).apply()
                    }

                    // ============ חיפוש ושליחה בוואטסאפ (בלחיצה אחת) ============
                    }
                    SettingsGroup {
                    SectionTitle("חיפוש ושליחה בוואטסאפ")
                    Text(
                        "תגידי לי \"תמצאי את הודיה ותכתבי לה שאני בדרך\" — מאמי פותחת וואטסאפ, " +
                        "מחפשת את איש הקשר לפי השם (גם אם לא שמור במספר), מכינה את ההודעה, " +
                        "ואם תרצי גם שולחת. הכל על המסך שלך, רק כשאת מבקשת.",
                        color = SubColor, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    var accTick by remember { mutableStateOf(0) }
                    var shizukuBusy by remember { mutableStateOf(false) }
                    val waSearchReady = run { accTick; PermHealth.accessibilityOk(context) }
                    if (waSearchReady) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✅", fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
                            Text("מוכן לשימוש — פשוט תבקשי", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        // אם Shizuku מאושר - מאמי מדליקה את שירות הנגישות לבד, בלי להיכנס
                        // להגדרות בכלל. זו ההפעלה "בלחיצה אחת" האמיתית (כמו מאחורי המסך אצל מיוז).
                        val shizukuReady = run { accTick; ShizukuManager.hasPermission() }
                        if (shizukuReady) {
                            Button(
                                onClick = {
                                    if (shizukuBusy) return@Button
                                    shizukuBusy = true
                                    Thread {
                                        val ok = try { ShizukuManager.enableAccessibility(context) } catch (_: Throwable) { false }
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            shizukuBusy = false
                                            accTick++
                                            if (!ok) PermHealth.openAccessibility(context)
                                        }
                                    }.start()
                                },
                                enabled = !shizukuBusy,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentColor, contentColor = OnAccent)
                            ) {
                                Text(if (shizukuBusy) "מפעילה..." else "הפעלה אוטומטית (ללא הגדרות)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Shizuku מאושר — אני מדליקה את שירות הנגישות של מאמי לבד, בלי שתיכנסי להגדרות. " +
                                "אם משהו לא יעבוד, הכפתור יפתח את ההגדרות כגיבוי.",
                                color = AccentColor, fontSize = 12.sp
                            )
                        } else {
                            Button(
                                onClick = { PermHealth.openAccessibility(context) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentColor, contentColor = OnAccent)
                            ) {
                                Text("הפעלה בלחיצה אחת", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "הכפתור פותח הגדרות → נגישות. הדליקי שם את \"מאמי\" פעם אחת — " +
                                "ומעכשיו החיפוש והשליחה עובדים בלחיצה/אמירה אחת, בכל פעם.",
                                color = SubColor, fontSize = 12.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "רוצה בלי להיכנס להגדרות בכלל? התקיני את האפליקציה Shizuku והפעילי אותה, " +
                                "ואז תגידי לי \"הפעל שיזוקו\" — מאז אני מדליקה את הנגישות לבד.",
                                color = SubColor, fontSize = 11.sp
                            )
                        }
                    }

                    // ============ סוכן וואטסאפ אוטונומי ============
                    }
                    SettingsGroup {
                    SectionTitle("סוכן וואטסאפ")
                    Text(
                        "מאמי עונה בשמך בוואטסאפ, לבד, כמו סוכן. כשמגיעה הודעה מאיש קשר " +
                        "שאישרת - מאמי מנסחת תשובה עם ה-AI שלה ושולחת אותה בשקט, בלי לפתוח " +
                        "את וואטסאפ. עובד דרך הרשאת \"גישה להתראות\", ורק כל עוד ההתראה פעילה.",
                        color = SubColor, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "הכי פשוט: פשוט תגידי לי בצ'אט! למשל \"מהיום תעני לדוד בוואטסאפ שאני בפגישה\", " +
                        "\"תעני לכולם\", \"רק תציעי לי תשובה\", או \"תכבי את סוכן הוואטסאפ\". " +
                        "המתגים כאן הם רק קיצור - אני אזכור כל הוראה שתיתני לי.",
                        color = AccentColor, fontSize = 12.sp
                    )
                    if (waRules.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("הוראות קבועות שנתת לי:", color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        for ((i, r) in waRules.withIndex()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    (if (r.contact.isNotBlank()) "(" + r.contact + ") " else "") + r.text,
                                    color = SubColor, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(vertical = 3.dp)
                                )
                                CloseIcon(
                                    color = SubColor,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .clickable { waRules = WaAgent.removeRule(prefs, i) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SettingsSwitch("הפעלת סוכן וואטסאפ", waAgentOn) {
                        waAgentOn = it
                        prefs.edit().putBoolean(WaAgent.PREF_ENABLED, it).apply()
                    }
                    if (waAgentOn) {
                        SettingsSwitch("לשלוח תשובות אוטומטית (כבוי = רק להציע לי)", waAgentAuto) {
                            waAgentAuto = it
                            prefs.edit().putBoolean(WaAgent.PREF_AUTOSEND, it).apply()
                        }
                        SettingsSwitch("לענות לכל איש קשר (לא רק לרשימה שאישרתי)", waAgentAll) {
                            waAgentAll = it
                            prefs.edit().putBoolean(WaAgent.PREF_ALL, it).apply()
                        }
                        if (waAgentAll) {
                            Text(
                                "⚠️ מצב \"כל איש קשר\" יענה בשמך לכל מי שכותב לך. השתמשי בזהירות.",
                                color = AccentColor, fontSize = 12.sp
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("איך מאמי תענה (הוראות לסוכן)", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = waAgentPersona,
                            onValueChange = {
                                waAgentPersona = it
                                prefs.edit().putString(WaAgent.PREF_PERSONA, it).apply()
                            },
                            label = { Text("סגנון והנחיות") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false
                        )

                        if (!waAgentAll) {
                            Spacer(Modifier.height(12.dp))
                            Text("אנשי קשר שהסוכן מורשה לענות להם", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            if (waAllow.isEmpty()) {
                                Text("עוד לא הוספת אף אחד. הוסיפי שם בדיוק כמו שהוא מופיע בהתראות וואטסאפ.", color = SubColor, fontSize = 12.sp)
                            }
                            for (name in waAllow) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(name, color = TextColor, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(vertical = 4.dp))
                                    CloseIcon(
                                        color = SubColor,
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .clickable {
                                                waAllow = waAllow.filter { it != name }
                                                WaAgent.setAllowlist(prefs, waAllow)
                                            }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = waAllowInput,
                                onValueChange = { waAllowInput = it },
                                label = { Text("שם איש קשר להוספה") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = {
                                val t = waAllowInput.trim()
                                if (t.isNotEmpty()) {
                                    waAllow = (waAllow + t).distinct()
                                    WaAgent.setAllowlist(prefs, waAllow)
                                    waAllowInput = ""
                                }
                            }) { Text("הוסף איש קשר") }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("יומן פעילות הסוכן", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { waAgentLog = WaAgent.log(prefs) }) { Text("רענן", color = AccentColor) }
                        }
                        if (waAgentLog.isEmpty()) {
                            Text("עוד אין פעילות.", color = SubColor, fontSize = 12.sp)
                        } else {
                            for (e in waAgentLog.asReversed().take(15)) {
                                Column(Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        (if (e.sent) "✅ " else "💬 ") + e.sender,
                                        color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium
                                    )
                                    Text("קיבלה: " + e.incoming, color = SubColor, fontSize = 12.sp)
                                    Text("ענתה: " + e.reply, color = AccentColor, fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            TextButton(onClick = { WaAgent.clearLog(prefs); waAgentLog = emptyList() }) {
                                Text("נקה יומן", color = SubColor)
                            }
                        }
                        Text(
                            "בטיחות: יש הגבלת-קצב ומניעת-לולאות מובנות. שליחה אוטומטית המונית " +
                            "עלולה לנגוד את תנאי וואטסאפ - זה לשימוש אישי שקול.",
                            color = SubColor, fontSize = 11.sp
                        )
                    }
                    // ============ סוף סוכן וואטסאפ ============

                    // ============ סוכן רשתות חברתיות ============
                    }
                    SettingsGroup {
                    SectionTitle("סוכן רשתות")
                    Text(
                        "מאמי עוזרת ברשתות (אינסטגרם/טיקטוק/פייסבוק/X) דרך הנגישות - לייק, " +
                        "תגובה (מנסחת לבד) ופתיחת פרסום, על המסך שאתה רואה ומאשר. אין ברשתות " +
                        "שליחה שקטה ברקע כמו בוואטסאפ (זה נגד התנאים שלהן).",
                        color = SubColor, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "הוראות קבועות נקבעות בצ'אט: למשל \"מהיום בטיקטוק תגיבי בסגנון שלי ותמיד " +
                        "תוסיפי אימוג'י\". אני אזכור ואחיל בכל תגובה/פעולה ברשת.",
                        color = AccentColor, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    SettingsSwitch("הפעלת הוראות קבועות לרשתות", socialOn) {
                        socialOn = it
                        SocialAgent.setEnabled(prefs, it)
                    }
                    if (socialRules.isNotEmpty()) {
                        Text("ההוראות שנתת לי לרשתות:", color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        for ((i, r) in socialRules.withIndex()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    (if (r.platform.isNotBlank()) "(" + r.platform + ") " else "") + r.text,
                                    color = SubColor, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(vertical = 3.dp)
                                )
                                CloseIcon(
                                    color = SubColor,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .clickable { socialRules = SocialAgent.removeRule(prefs, i) }
                                )
                            }
                        }
                    }
                    // ============ סוף סוכן רשתות ============

                    // ============ עדכון בוקר יזום (פרואקטיביות) ============
                    }
                    SettingsGroup {
                    SectionTitle("עדכון בוקר יזום")
                    Text(
                        "מאמי יוזמת: כל בוקר היא מכינה ושולחת לבד תדריך קצר - מזג האוויר להיום, " +
                        "מה יש לך ביומן, ומה שפספסת - הכל בהתראה אחת, מותאם אליך. אפשר גם להגיד " +
                        "לי בצ'אט \"מהיום כל בוקר ב-7 תעדכני אותי\".",
                        color = SubColor, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsSwitch("עדכון בוקר יזום", proactiveOn) {
                        proactiveOn = it
                        setProactiveBrief(context, prefs, it, proactiveTimeInput)
                    }
                    if (proactiveOn) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = proactiveTimeInput,
                            onValueChange = { proactiveTimeInput = it },
                            label = { Text("שעה (למשל 07:30)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            val t = proactiveTimeInput.trim()
                            if (Regex("^\\d{1,2}:\\d{2}$").matches(t)) {
                                setProactiveBrief(context, prefs, true, t)
                                addMsg(false, "עדכון הבוקר נקבע לשעה $t ✓")
                            } else {
                                addMsg(false, "שעה לא תקינה. נסה בפורמט 07:30.")
                            }
                        }) { Text("שמור שעה") }
                    }

                    Spacer(Modifier.height(12.dp))
                    SettingsSwitch("הצעות יזומות על מסך הפתיחה", proactiveSuggOn) {
                        proactiveSuggOn = it
                        Proactive.setOn(prefs, it)
                        if (!it) proactiveSuggestions = emptyList()
                    }
                    Text(
                        "כשמופעל, מאמי מנתחת את הפרופיל, היומן והשעה ומציעה 2-3 פעולות שאולי תרצה עכשיו — כצ'יפים ללחיצה אחת במסך הפתיחה. מתרעננות ברקע. כבוי = מסך פתיחה נקי.",
                        color = SubColor, fontSize = 11.sp
                    )
                    // ============ סוף עדכון בוקר יזום ============

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            for (k in approvalItems) {
                                autoState[k.first] = true
                                prefs.edit().putBoolean("auto_" + k.first, true).apply()
                            }
                        }) { Text("הכול בלי אישור") }
                        OutlinedButton(onClick = {
                            for (k in approvalItems) {
                                autoState[k.first] = false
                                prefs.edit().putBoolean("auto_" + k.first, false).apply()
                            }
                        }) { Text("לשאול על הכול") }
                    }
                    Text("מומלץ להשאיר שאלה לפני שליחת הודעות ושיחות: זיהוי קולי יכול לטעות.", color = SubColor, fontSize = 12.sp)

                    }
                    SettingsGroup {
                    SectionTitle("אבטחה")
                    SettingsSwitch("נעילת האפליקציה (קוד או טביעת אצבע של הטלפון)", appLock) {
                        if (it && lockIntent(context) == null) {
                            addMsg(false, "כדי לנעול את מאמי צריך קודם להגדיר קוד נעילה או טביעת אצבע לטלפון")
                        } else {
                            appLock = it
                            prefs.edit().putBoolean("app_lock", it).apply()
                        }
                    }
                    SettingsSwitch("מניעת צילומי מסך והצגה בתצוגת האפליקציות האחרונות", secureScreen) {
                        secureScreen = it
                        prefs.edit().putBoolean("secure_screen", it).apply()
                        val w = (context as? Activity)?.window
                        if (it) {
                            w?.setFlags(
                                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                                android.view.WindowManager.LayoutParams.FLAG_SECURE
                            )
                        } else {
                            w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }

                    }
                    SettingsGroup {
                    SectionTitle("הצפנת הגיבוי בענן")
                    Text("אם תגדיר סיסמת גיבוי, הזיכרון של מאמי יוצפן על הטלפון לפני שהוא עולה לענן - אף אחד לא יוכל לקרוא אותו בלי הסיסמה. שים לב: אותה סיסמה נדרשת במכשיר אחר כדי לשחזר, ואם תאבד אותה - אי אפשר לשחזר. (בזמן שההצפנה פעילה, סוכן הטלגרם לא יוכל לקרוא את הזיכרון.)", color = SubColor, fontSize = 12.sp)
                    var backupPwInput by remember { mutableStateOf("") }
                    val backupPwSet = remember { mutableStateOf(loadApiKey(prefs, "backup_password").isNotBlank()) }
                    Spacer(Modifier.height(6.dp))
                    Text(if (backupPwSet.value) "✅ הצפנת גיבוי פעילה" else "🔓 הגיבוי כרגע לא מוצפן", color = if (backupPwSet.value) AccentColor else SubColor, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = backupPwInput,
                        onValueChange = { backupPwInput = it },
                        label = { Text("סיסמת גיבוי חדשה") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            val pw = backupPwInput.trim()
                            if (pw.length < 4) { addMsg(false, "בחר סיסמת גיבוי של לפחות 4 תווים") }
                            else {
                                saveApiKey(prefs, pw, "backup_password")
                                backupPwSet.value = true
                                backupPwInput = ""
                                syncFactsToCloud(facts)
                                addMsg(false, "הצפנת הגיבוי הופעלה. זכור את הסיסמה - בלעדיה אי אפשר לשחזר.")
                            }
                        }) { Text("הפעל הצפנה") }
                        if (backupPwSet.value) {
                            OutlinedButton(onClick = {
                                prefs.edit().remove("backup_password").remove("backup_password_enc").apply()
                                backupPwSet.value = false
                                syncFactsToCloud(facts)
                                addMsg(false, "הצפנת הגיבוי כובתה. הגיבוי הבא יעלה ללא הצפנה.")
                            }) { Text("כבה") }
                        }
                    }

                    }
                    }

                    SettingsFolder("בדיקת הרשאות ואמינות", settingsCat, { settingsCat = it }, subtitle = "הרשאות ובדיקת מערכת", icon = "✅", query = settingsSearch) {
                    SettingsGroup {
                    SectionTitle("בדיקת הרשאות")
                    Text("✅ תקין · ⚠️ רשות · ⛔ חסר. לחיצה על \"תקן\" פותחת את המסך הנכון.", color = SubColor, fontSize = 12.sp)
                    var healthTick by remember { mutableStateOf(0) }
                    key(healthTick) {
                        PermRow(PermHealth.micOk(context), "מיקרופון", "בלי זה אי אפשר לדבר עם מאמי.", true) { PermHealth.openAppDetails(context) }
                        PermRow(PermHealth.batteryOk(context), "פטור מאופטימיזציית סוללה", "הכי חשוב לאמינות: בלי זה אנדרואיד \"הורג\" את מאמי ברקע ומילת ההפעלה מפסיקה.", true) { PermHealth.requestBatteryExemption(context) }
                        PermRow(PermHealth.notifOk(context), "התראות", "כדי שמאמי תוכל להציג התראות ותזכורות.", false) { PermHealth.openAppDetails(context) }
                        PermRow(PermHealth.accessibilityOk(context), "שירות נגישות", "נדרש כדי שמאמי תוכל \"לראות\" ולפעול במסך.", false) { PermHealth.openAccessibility(context) }
                        PermRow(PermHealth.notifListenerOk(context), "האזנה להתראות", "כדי לקרוא ולסכם התראות נכנסות.", false) { PermHealth.openNotifListener(context) }
                        PermRow(PermHealth.overlayOk(context), "חלון צף", "כדי להציג את מאמי מעל אפליקציות אחרות ולסמן על המסך.", false) { PermHealth.openOverlay(context) }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { healthTick++ }) { Text("רענן בדיקה") }
                    }
                    }

                    SettingsFolder("יומן ותקלות (לדיבאג)", settingsCat, { settingsCat = it }, subtitle = "לוג טכני לפתרון תקלות", icon = "🐞", query = settingsSearch) {
                    SettingsGroup {
                    SectionTitle("יומן תקלות")
                    Text("השגיאות האחרונות. נשמר רק על הטלפון שלך.", color = SubColor, fontSize = 12.sp)
                    val errLog = remember { mutableStateOf(MamiLog.recent(context)) }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { errLog.value = MamiLog.recent(context) }) { Text("רענן") }
                        OutlinedButton(onClick = {
                            val all = MamiLog.recent(context).joinToString("\n")
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("mami-log", all))
                            addMsg(false, "העתקתי את יומן התקלות")
                        }) { Text("העתק") }
                        OutlinedButton(onClick = { MamiLog.clear(context); errLog.value = emptyList() }) { Text("נקה") }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (errLog.value.isEmpty()) {
                        Text("אין תקלות ביומן 🎉", color = SubColor, fontSize = 13.sp)
                    } else {
                        errLog.value.forEach { line ->
                            Text(line, color = TextColor, fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                    }
                    }

                    SettingsFolder("קול ומילת הפעלה", settingsCat, { settingsCat = it }, subtitle = "מילת הפעלה, קול וזיהוי דיבור", icon = "🎙️", query = settingsSearch) {

                    SettingsGroup {
                    SectionTitle("עוזרת ברירת מחדל")
                    Text("כדי להפעיל את מאמי בלחיצה ארוכה על כפתור הבית (בדיוק כמו Gemini), צריך לבחור אותה כ\"עוזר דיגיטלי כברירת מחדל\".", color = TextColor, fontSize = 13.sp)
                    Text(
                        "איך: לוחצים על הכפתור למטה ← נפתח מסך \"עוזר דיגיטלי\" ← לוחצים על \"עוזר דיגיטלי כברירת מחדל\" ← בוחרים \"מאמי\". מרגע זה לחיצה ארוכה על כפתור הבית תפתח את מאמי, גם כשהטלפון נעול.",
                        color = SubColor, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        // קודם מנסים את מסך בחירת העוזר ישירות; אם אין כזה במכשיר, נופלים
                        // חזרה למסך הקלט הקולי/עוזר, ואם גם זה לא - להגדרות הכלליות. ככה
                        // המשתמש אף פעם לא נתקע בלי הסבר.
                        val tries = listOf(
                            "android.settings.VOICE_INPUT_SETTINGS",
                            "android.settings.MANAGE_DEFAULT_APPS_SETTINGS"
                        )
                        var opened = false
                        for (act in tries) {
                            try {
                                context.startActivity(Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                opened = true
                                break
                            } catch (e: Exception) {
                            }
                        }
                        if (!opened) {
                            try {
                                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                addMsg(false, "לא הצלחתי לפתוח ישירות את מסך העוזר. נכנס להגדרות ← אפליקציות ← אפליקציות ברירת מחדל ← עוזר דיגיטלי, ובחר שם \"מאמי\".")
                            } catch (e: Exception) {
                                addMsg(false, "המכשיר הזה לא נותן לפתוח את מסך בחירת העוזר מתוך אפליקציה. אפשר להגיע אליו ידנית: הגדרות ← אפליקציות ← אפליקציות ברירת מחדל ← עוזר דיגיטלי ← מאמי.")
                            }
                        }
                    }) { Text("בחירת מאמי כעוזרת") }

                    }
                    SettingsGroup {
                    SectionTitle("מילת הפעלה")
                    Text(
                        "ברירת המחדל היא \"היי מאמי\" (בעברית, אפשר לשנות למטה). כשהיא פעילה, מאמי מקשיבה ברקע כל הזמן, ומבצעת את הפקודה ישר בלי לפתוח את מסך הצ'אט. פעולות שדורשות אישור יופיעו כהתראה עם כפתור אישור. " +
                            "זה לא דורש שום חשבון או מפתח חיצוני - רק זיהוי הקול הרגיל של אנדרואיד שפועל כל הזמן ברקע, ולכן זה צורך קצת יותר סוללה.",
                        color = TextColor,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = wakePhraseInput,
                        onValueChange = { wakePhraseInput = it },
                        label = { Text("מילת ההפעלה") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        val p = wakePhraseInput.trim().ifBlank { DEFAULT_WAKE_PHRASE }
                        wakePhraseInput = p
                        prefs.edit().putString("wake_phrase", p).apply()
                        addMsg(false, "מילת ההפעלה עודכנה ל-\"" + p + "\"")
                    }) { Text("שמור מילת הפעלה") }
                    Spacer(Modifier.height(10.dp))
                    SettingsSwitch("מילת הפעלה פעילה", wakeEnabled) {
                        if (it) {
                            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                wakeEnabled = true
                                prefs.edit().putBoolean("wake_enabled", true).apply()
                                startWakeWord(context)
                            } else {
                                // מבקשים הרשאה ישירות; ההפעלה תתבצע ברגע שהמשתמש יאשר.
                                wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            wakeEnabled = false
                            prefs.edit().putBoolean("wake_enabled", false).apply()
                            stopWakeWord(context)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    }
                    SettingsGroup {
                    SectionTitle("מנוע מילת הפעלה אמין (Porcupine)")
                    Text(
                        "זיהוי הקול הרגיל של אנדרואיד לא בנוי להאזנה רציפה ולכן לא תמיד אמין. Porcupine הוא מנוע ייעודי שעובד לא-מקוון (אופליין), מדויק וחסכוני בסוללה. " +
                            "הוא מזהה מילת הפעלה אנגלית מובנית (חינם), ואחרי הזיהוי מאמי קולטת את הפקודה כרגיל. דרוש מפתח גישה חינמי מ-Picovoice.",
                        color = TextColor, fontSize = 13.sp
                    )
                    Text("איך משיגים מפתח: נכנסים ל-console.picovoice.ai, נרשמים בחינם, ומעתיקים את ה-AccessKey לכאן.", color = SubColor, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = picovoiceKey,
                        onValueChange = { picovoiceKey = it },
                        label = { Text("מפתח Picovoice (AccessKey)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("מילת הפעלה (אנגלית מובנית):", color = SubColor, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        for ((kw, label) in listOf("jarvis" to "Jarvis", "computer" to "Computer", "bumblebee" to "Bumblebee", "picovoice" to "Picovoice", "alexa" to "Alexa")) {
                            Text(
                                label,
                                color = if (wakeKeyword == kw) AccentColor else TextColor,
                                fontSize = 14.sp,
                                fontWeight = if (wakeKeyword == kw) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.clickable {
                                    wakeKeyword = kw
                                    prefs.edit().putString("wake_keyword", kw).apply()
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    SettingsSwitch("השתמש ב-Porcupine במקום המנוע הרגיל", porcupineOn) {
                        porcupineOn = it
                        prefs.edit().putBoolean("wake_engine_porcupine", it).apply()
                        if (it && picovoiceKey.isBlank()) {
                            addMsg(false, "הפעלת Porcupine, אבל עדיין חסר מפתח Picovoice. הדבק מפתח למעלה ולחץ \"שמור והפעל מחדש\", אחרת מאמי תשתמש במנוע הרגיל.")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        // מפתח Picovoice נשמר מוצפן (Android Keystore) כמו שאר המפתחות
                        saveApiKey(prefs, picovoiceKey.trim(), "picovoice_key")
                        prefs.edit()
                            .putString("wake_keyword", wakeKeyword)
                            .putBoolean("wake_engine_porcupine", porcupineOn)
                            .apply()
                        // מפעילים מחדש את שירות ההאזנה כדי שיקלוט את המנוע/המפתח החדש.
                        if (wakeEnabled && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            stopWakeWord(context)
                            startWakeWord(context)
                            addMsg(false, if (porcupineOn && picovoiceKey.isNotBlank()) "שמרתי והפעלתי מחדש עם Porcupine ומילת ההפעלה \"" + wakeKeyword + "\"." else "שמרתי. מאמי מקשיבה עם המנוע הרגיל.")
                        } else {
                            addMsg(false, "שמרתי. כדי שזה יתחיל לפעול, הפעל את \"מילת הפעלה פעילה\" למעלה.")
                        }
                    }) { Text("שמור והפעל מחדש") }

                    }
                    }

                    SettingsFolder("מדיה ותמונות", settingsCat, { settingsCat = it }, subtitle = "תמונות, וידאו ויצירה", icon = "🖼️", query = settingsSearch) {

                    SettingsGroup {
                    SectionTitle("זיהוי תמונות וסרטונים")
                    Text(
                        "סורקת תמונות וסרטונים חדשים ומתארת מה רואים בהם, כדי שתוכל לבקש אחר כך \"תמצאי תמונות של...\". כל ריצה מתארת עד 25 קבצים חדשים (כדי לא לבזבז מכסה).",
                        color = TextColor,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        indexMsg = "סורקת..."
                        val keyNow = savedKey
                        Thread {
                            val n = buildPhotoIndex(context, keyNow)
                            mainHandler.post { indexMsg = "תוארו $n קבצים חדשים" }
                        }.start()
                    }) { Text("בנה / עדכן אינדקס עכשיו") }
                    if (indexMsg.isNotBlank()) {
                        Text(indexMsg, color = SubColor, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }

                    }
                    SettingsGroup {
                    SectionTitle("יצירת תמונות")
                    SettingsSwitch("איכות גבוהה (לוקח יותר זמן ליצור)", imgHq) {
                        imgHq = it
                        prefs.edit().putBoolean("img_hq", it).apply()
                    }

                    }
                    SettingsGroup {
                    SectionTitle("וידאו ומצגות")
                    Text(
                        "אפשר לבקש ממאמי \"תחתכי את הסרטון האחרון מ-5 עד 20 שניות\" או \"תמזגי את כל הסרטונים בתיקייה X\" (חיתוך ומיזוג של סרטונים שכבר יש בטלפון). " +
                            "ואפשר לבקש \"תכיני מצגת בשם X עם השקפים...\" - מאמי תבנה מצגת שאפשר לדפדף בה, ולייצא אותה לקובץ PowerPoint (.pptx) אמיתי דרך הכפתור במצגת או בפקודה \"תייצאי את המצגת\". " +
                            "יצירת וידאו חדש מאפס עדיין לא נתמכת.",
                        color = TextColor,
                        fontSize = 13.sp
                    )
                    if (presentations.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        for (pr in presentations.asReversed().take(6)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openPresentation = pr }
                                    .padding(vertical = 4.dp)
                            ) {
                                Text("▸ " + pr.title + " (" + pr.slides.size + " שקפים)", color = AccentColor, fontSize = 13.sp)
                            }
                        }
                    }

                    }
                    }

                    SettingsFolder("מכשיר והתאמה אישית", settingsCat, { settingsCat = it }, subtitle = "מסך, כפתורים וסקילים", icon = "⚙️", query = settingsSearch) {

                    SettingsGroup {
                    SectionTitle("נא לא להפריע ונעילת מסך")
                    Text(
                        "אפשר לבקש ממאמי \"תפעילי נא לא להפריע\" או \"נעלי את המסך\". בפעם הראשונה יופיע מסך הרשאה של אנדרואיד - יש לאשר שם פעם אחת, ואז זה יעבוד ישירות.",
                        color = TextColor,
                        fontSize = 13.sp
                    )

                    }
                    SettingsGroup {
                    SectionTitle("כפתורים אישיים")
                    Text(buttons.size.toString() + " כפתורים. לחיצה ארוכה על כפתור במסך הראשי לעריכה, או תגיד: מאמי, תיצרי לי כפתור ש...", color = TextColor, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        buttons = defaultButtons()
                        saveButtons(dataPrefs, buttons)
                    }) { Text("אפס לכפתורי ברירת המחדל") }

                    }
                    SettingsGroup {
                    SectionTitle("סקילים (הוראות אישיות)")
                    Text("טקסט שמאמי תקרא רק כשהכותרת שלו קשורה לשאלה, כדי לחסוך מכסה.", color = SubColor, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { skillImportLauncher.launch("*/*") }) {
                        Text("ייבוא סקיל מקובץ (טקסט / Word / ZIP)")
                    }
                    Spacer(Modifier.height(10.dp))

                    // גלריית מחברים מובנים של מאמי - מוכנים לשימוש מיד (בלי URL ובלי מפתח), בלחיצה אחת.
                    Text("מחברים מובנים של מאמי", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("מוכנים לשימוש מיד - לחצי \"הוסף\" והם יופעלו לפי הצורך, בלי הגדרות.", color = SubColor, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    for (preset in MAMI_PRESET_SKILLS) {
                        val already = skills.any { it.title == preset.first }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(BubbleColor)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(preset.third, fontSize = 20.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.first, color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(preset.second.take(60) + (if (preset.second.length > 60) "..." else ""), color = SubColor, fontSize = 11.sp, maxLines = 2)
                            }
                            if (already) {
                                Text("✓ נוסף", color = AccentColor, fontSize = 12.sp)
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        skills = skills + Skill(System.currentTimeMillis(), preset.first, preset.second, "")
                                        saveSkills(dataPrefs, skills)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("הוסף", fontSize = 13.sp) }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("מחבר חי מהאינטרנט (מתקדם)", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("אפשר גם לחבר מחבר חי: הוסיפי כתובת (URL) ומפתח. מאמי תשלח אליו את הקלט ותשתמש בתשובה - כמו מחבר בקלוד.", color = SubColor, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    for (sk in skills) {
                        SettingsItem { Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sk.title, color = TextColor, fontSize = 14.sp)
                                if (sk.url.isNotBlank()) Text(sk.url, color = SubColor, fontSize = 11.sp, maxLines = 1)
                            }
                            CloseIcon(
                                color = SubColor,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .clickable {
                                        skills = skills.filter { it.id != sk.id }
                                        saveSkills(dataPrefs, skills)
                                    }
                            )
                        } }
                    }
                    OutlinedTextField(
                        value = skillTitle,
                        onValueChange = { skillTitle = it },
                        label = { Text("כותרת / שם המחבר (למשל: מתכונים, התרגום שלי)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = skillText,
                        onValueChange = { skillText = it },
                        label = { Text("הוראות, או תיאור קצר של המחבר") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = skillUrl,
                        onValueChange = { skillUrl = it },
                        label = { Text("כתובת מחבר (URL) - לא חובה") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        if (skillTitle.isNotBlank() && (skillText.isNotBlank() || skillUrl.isNotBlank())) {
                            skills = skills + Skill(System.currentTimeMillis(), skillTitle.trim(), skillText.trim(), skillUrl.trim())
                            saveSkills(dataPrefs, skills)
                            skillTitle = ""
                            skillText = ""
                            skillUrl = ""
                        }
                    }) { Text(if (skillUrl.isNotBlank()) "הוסף מחבר" else "הוסף סקיל") }

                    }
                    }


                    SettingsFolder("מידע ופרטיות", settingsCat, { settingsCat = it }, subtitle = "פרטיות, זיכרון וגיבוי", icon = "🔒", query = settingsSearch) {

                    SettingsGroup {
                    SectionTitle("על מאמי")
                    Text(TextOverrides.get(prefs, "about", "מאמי היא עוזרת AI חכמה בעברית: שולטת בטלפון, מתחברת לשירותים, בונה אפליקציות ומבצעת משימות - בשיחה חופשית."), color = TextColor, fontSize = 13.sp)
                    Text(
                        "גרסה: " + (try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }),
                        color = SubColor, fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            adminTaps++
                            if (adminTaps >= 7) { adminTaps = 0; showAdminPanel = true }
                        }
                    )
                    if (showAdminPanel) {
                        Spacer(Modifier.height(10.dp))
                        AdminTextPanel(prefs) { showAdminPanel = false }
                    }

                    }
                    SettingsGroup {
                    SectionTitle("מדיניות פרטיות")
                    Text("הנתונים שלך נשמרים על הטלפון ובגיבוי פרטי בדרייב שלך בלבד. מאמי לא מוכרת ולא משתפת את המידע. אפשר למחוק את כל הזיכרון בכל רגע, למטה.", color = TextColor, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))

                    }
                    SettingsGroup {
                    SectionTitle("יומן פעולות")
                    OutlinedButton(onClick = {
                        logLines = loadLog(dataPrefs)
                        showLog = !showLog
                    }) { Text(if (showLog) "הסתר" else "הצג מה מאמי עשתה") }
                    if (showLog) {
                        if (logLines.isEmpty()) Text("עוד לא בוצעו פעולות", color = SubColor, fontSize = 13.sp)
                        for (l in logLines) {
                            Text(l, color = TextColor, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }

                    }
                    SettingsGroup {
                    SectionTitle("הזיכרון של מאמי" + (if (facts.isNotEmpty()) " (" + facts.size + ")" else ""))
                    Text(
                        "כל מה שמאמי זוכרת עליך. אפשר לערוך, להוסיף או למחוק.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    if (facts.isEmpty()) {
                        Text("עוד כלום. ספרי לה על עצמך, או הוסף כאן.", color = TextColor, fontSize = 13.sp)
                    } else {
                        // חיפוש בזיכרון (כמו "חיפוש והפניה לצ'אטים" בקלוד)
                        OutlinedTextField(
                            value = factSearch,
                            onValueChange = { factSearch = it },
                            label = { Text("חיפוש בזיכרון") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    val shownFacts = if (factSearch.isBlank()) facts
                        else facts.filter { it.contains(factSearch.trim(), ignoreCase = true) }
                    if (facts.isNotEmpty() && shownFacts.isEmpty()) {
                        Text("אין פריט שמכיל \"" + factSearch.trim() + "\"", color = SubColor, fontSize = 12.sp)
                    }
                    for (f in shownFacts) {
                        SettingsItem {
                        if (editingFact == f) {
                            // מצב עריכה אמיתי: מעדכן את הפריט במקום
                            OutlinedTextField(
                                value = editFactDraft,
                                onValueChange = { editFactDraft = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = false
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val nv = editFactDraft.trim()
                                    if (nv.isNotEmpty()) {
                                        facts = facts.map { if (it == f) nv else it }
                                        saveFacts(dataPrefs, facts)
                                    }
                                    editingFact = null
                                }) { Text("שמור") }
                                TextButton(onClick = { editingFact = null }) { Text("ביטול", color = AccentColor) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    f, color = TextColor, fontSize = 13.sp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { editingFact = f; editFactDraft = f }
                                        .padding(vertical = 4.dp)
                                )
                                EditIcon(
                                    color = AccentColor,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .clickable { editingFact = f; editFactDraft = f }
                                )
                                CloseIcon(
                                    color = SubColor,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .clickable {
                                            facts = facts.filter { it != f }
                                            saveFacts(dataPrefs, facts)
                                        }
                                )
                            }
                        }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = factInput,
                        onValueChange = { factInput = it },
                        label = { Text("הוסף משהו שמאמי תזכור") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val t = factInput.trim()
                        if (t.isNotEmpty()) {
                            addFacts(listOf(t))
                            factInput = ""
                        }
                    }) { Text("הוסף לזיכרון") }

                    if (facts.size >= 3) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "זיכרון עמוק: מאמי תארגן את הכל לפרופיל נקי — תאחד כפילויות, תעדכן סתירות ותסדר לפי קטגוריות. זה קורה גם לבד כשהזיכרון גדל, ותמיד אפשר להריץ ידנית.",
                            color = SubColor, fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            memStatus = "מארגנת ולומדת את הזיכרון…"
                            consolidateMemory(true) { ok, n ->
                                memStatus = if (ok) "סידרתי את הזיכרון — עכשיו $n פריטים מסודרים לפי קטגוריות ✓"
                                    else "לא הצלחתי לארגן כרגע (צריך חיבור לשרת). הזיכרון לא שונה."
                            }
                        }) { Text("ארגן ולמד מחדש") }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("ייבוא זיכרון בפרומפט אחד", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "עברת מעוזר אחר? הדבק כאן פסקה שמתארת אותך (או ייצוא זיכרון מ-ChatGPT/מיוז) ומאמי תקלוט את הכל לפרופיל העמוק.",
                        color = SubColor, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = importDraft,
                        onValueChange = { importDraft = it },
                        label = { Text("הדבק כאן טקסט לייבוא") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        if (importDraft.trim().length >= 10) {
                            memStatus = "קולטת את הזיכרון שהדבקת…"
                            importMemory(importDraft) { ok, n ->
                                memStatus = if (ok) "קלטתי את הזיכרון — הפרופיל כולל עכשיו $n פריטים ✓"
                                    else "לא הצלחתי לייבא (צריך חיבור לשרת, או שלא נמצאו עובדות)."
                                if (ok) importDraft = ""
                            }
                        } else memStatus = "הדבק קצת יותר טקסט כדי שאוכל לקלוט ממנו."
                    }) { Text("ייבא לזיכרון") }

                    Spacer(Modifier.height(14.dp))
                    Text("גיבוי וייצוא של הזיכרון", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (memStatus.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(memStatus, color = AccentColor, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            val acc = googleSignedInAccount(context)
                            if (acc == null) {
                                memStatus = "כדי לגבות לדרייב צריך לחבר את גוגל קודם (למעלה במחברים)."
                            } else {
                                memStatus = "מגבה לדרייב..."
                                Thread {
                                    val ok = try {
                                        val token = googleAccessToken(context, acc, DRIVE_APPDATA_SCOPE)
                                        if (token != null) driveAppDataSave(token, buildCloudBackup(prefs, dataPrefs)) else false
                                    } catch (e: Exception) { false }
                                    mainHandler.post {
                                        memStatus = if (ok) "הזיכרון גובה לדרייב שלך ✓" else "הגיבוי נכשל. ודאי שחיבור גוגל פעיל."
                                    }
                                }.start()
                            }
                        }) { Text("גבה עכשיו") }
                        OutlinedButton(onClick = {
                            val acc = googleSignedInAccount(context)
                            if (acc == null) {
                                memStatus = "כדי לשחזר מהדרייב צריך לחבר את גוגל קודם."
                            } else {
                                memStatus = "משחזר מהדרייב..."
                                Thread {
                                    val email = try {
                                        val token = googleAccessToken(context, acc, DRIVE_APPDATA_SCOPE)
                                        val json = if (token != null) driveAppDataLoad(token) else null
                                        if (json != null) restoreCloudBackupFull(context, prefs, json) else null
                                    } catch (e: Exception) { null }
                                    mainHandler.post {
                                        if (email != null) {
                                            facts = loadFacts(dataPrefs)
                                            memStatus = "שוחזר מהגיבוי בדרייב ✓"
                                        } else {
                                            memStatus = "לא נמצא גיבוי בדרייב, או שהשחזור נכשל."
                                        }
                                    }
                                }.start()
                            }
                        }) { Text("שחזר") }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        if (facts.isEmpty()) {
                            memStatus = "אין עדיין זיכרון לייצא."
                        } else {
                            try {
                                val textOut = "הזיכרון של מאמי (" + facts.size + " פריטים):\n\n" +
                                    facts.joinToString("\n") { "• " + it }
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "הזיכרון של מאמי")
                                    putExtra(Intent.EXTRA_TEXT, textOut)
                                }
                                context.startActivity(Intent.createChooser(send, "ייצוא הזיכרון").apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                                memStatus = "נפתח שיתוף - אפשר לשמור את הזיכרון לדרייב/Keep/מייל."
                            } catch (e: Exception) {
                                memStatus = "לא הצלחתי לייצא את הזיכרון."
                            }
                        }
                    }) { Text("ייצוא / שיתוף הזיכרון") }

                    if (facts.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = {
                            facts = emptyList()
                            saveFacts(dataPrefs, facts)
                            memStatus = "נמחק כל הזיכרון."
                        }) { Text("מחק את כל הזיכרון", color = SubColor) }
                    }

                    Spacer(Modifier.height(18.dp))
                    AccountDeletePanel(onDelete = {
                        try { dataPrefs.edit().clear().apply() } catch (e: Exception) {}
                        try { prefs.edit().clear().apply() } catch (e: Exception) {}
                        facts = emptyList()
                        accountEmail = ""
                        showSettings = false
                        showOnboarding = true
                    })

                    Spacer(Modifier.height(40.dp))
                    }
                    }

                    SettingsFolder("תמיכה ומשוב", settingsCat, { settingsCat = it }, subtitle = "דיווח באגים והצעות", icon = "💬", query = settingsSearch) {
                    SettingsGroup {
                    SectionTitle("דיווח ומשוב")
                    Text(TextOverrides.get(prefs, "feedback_prompt", "מצאת באג או יש רעיון? כתוב/י כאן. אפשר לצרף תמונות וסרטונים."), color = SubColor, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((k, lbl) in listOf("bug" to "באג", "idea" to "הצעה", "comment" to "תגובה")) {
                            if (feedbackKind == k) {
                                Button(onClick = { feedbackKind = k }) { Text(lbl) }
                            } else {
                                OutlinedButton(onClick = { feedbackKind = k }) { Text(lbl) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = feedbackText,
                        onValueChange = { feedbackText = it },
                        label = { Text("מה תרצה לספר לנו?") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Spacer(Modifier.height(6.dp))
                    // כפתור צירוף קבצים כסימן + רגיל (במקום כפתור טקסט).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, SubColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .clickable { feedbackLauncher.launch("*/*") },
                            contentAlignment = Alignment.Center
                        ) { PlusIcon(AccentColor) }
                        if (feedbackUris.isNotEmpty()) {
                            Spacer(Modifier.width(10.dp))
                            Text(feedbackUris.size.toString() + " קבצים", color = SubColor, fontSize = 12.sp)
                        }
                    }
                    if (feedbackUris.isNotEmpty()) {
                        for (u in feedbackUris) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Text("📎 " + feedbackFileName(u, "קובץ"), color = TextColor, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("✕", color = SubColor, fontSize = 16.sp, modifier = Modifier.clickable { feedbackUris = feedbackUris.filter { it != u } })
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = { sendFeedbackNow() }, enabled = !feedbackBusy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (feedbackBusy) "שולח…" else "שלח דיווח")
                    }
                    Spacer(Modifier.height(40.dp))
                    }
                    }
                }
            }
        }
        if (showSettings && !inPip) { settingsUi() }

        val fv = fileView
        if (fv != null && !inPip) {
            FileViewer(file = fv, onClose = { fileView = null })
        }

        val bu = browserUrl
        if (bu != null && !inPip) {
            MamiBrowser(startUrl = bu, onClose = { browserUrl = null })
        }

        val op = openPresentation
        if (op != null && !inPip) {
            SlideViewer(pres = op, onClose = { openPresentation = null })
        }

        if (needAuth) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgColor)
                    .clickable { authTry++ },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MamiOrb(120.dp, 0)
                Spacer(Modifier.height(16.dp))
                Text("מאמי נעולה", color = TextColor, fontSize = 22.sp)
                Spacer(Modifier.height(6.dp))
                Text("הקש כדי לפתוח", color = SubColor, fontSize = 14.sp)
            }
        }

        // מסך "תודה על המשוב": מוצג 2 שניות אחרי שליחה מוצלחת, ואז חוזר לרשימת ההגדרות.
        if (showFeedbackThanks) {
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(2000)
                showFeedbackThanks = false
                settingsCat = null
            }
            FeedbackThanksOverlay()
        }
    }

    @Composable
    fun showEditorUi() {
        ButtonEditor(
            initial = editTarget,
            onSave = { nb ->
                val t = editTarget
                buttons = if (t == null) buttons + nb else buttons.map { if (it.id == t.id) nb.copy(id = t.id) else it }
                saveButtons(dataPrefs, buttons)
                showEditor = false
            },
            onDelete = if (editTarget != null) {
                {
                    val t = editTarget
                    if (t != null) {
                        buttons = buttons.filter { it.id != t.id }
                        saveButtons(dataPrefs, buttons)
                    }
                    showEditor = false
                }
            } else {
                null
            },
            onDismiss = { showEditor = false }
        )
    }
    if (showEditor) showEditorUi()

    @Composable
    fun showSpeedyUi() {
        AlertDialog(
            containerColor = SurfaceColor,
            titleContentColor = TextColor,
            textContentColor = TextColor,
            onDismissRequest = { showSpeedy = false },
            confirmButton = {
                TextButton(onClick = { showSpeedy = false }) { Text("סגור") }
            },
            title = { Text("מאמי מחכה בשבילך") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (speedyTasks.isEmpty()) {
                        Text("אין משימות פעילות", fontSize = 14.sp)
                    }
                    for (t in speedyTasks) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Speedy.title(t), fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(
                                "ביטול",
                                color = AccentColor,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clickable {
                                        SpeedyStore.remove(context, t.id)
                                        speedyTasks = SpeedyStore.load(context)
                                    }
                                    .padding(8.dp)
                            )
                        }
                    }
                }
            }
        )
    }
    if (showSpeedy) showSpeedyUi()

    // מצב לייב - שיחה קולית רציפה על מסך מלא, בדיוק בסגנון Gemini Live:
    // סרגל עליון (עוד / רמקול / כתוביות), מרכז עם אורב מונפש וכתוביות, וסרגל
    // תחתון (סיום / מיקרופון / אורב חי / הוספה) - כל הלחצנים עושים פעולה אמיתית.
    // מצב לייב עטוף בפונקציה מקומית (מתודה נפרדת) כדי לא לנפח את MamiScreen.
    @Composable
    fun liveModeUi() {
        val speaking = status.contains("מדבר")
        Dialog(
            onDismissRequest = { liveStop() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(BgColor, SurfaceColor, BgColor)))
            ) {
                // ===== סרגל עליון =====
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        // עוד (⋮)
                        Box {
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(SurfaceColor)
                                    .clickable { liveMoreOpen = true },
                                contentAlignment = Alignment.Center
                            ) { DotsIcon(TextColor) }
                            DropdownMenu(expanded = liveMoreOpen, onDismissRequest = { liveMoreOpen = false }) {
                                DropdownMenuItem(
                                    text = { MenuRow({ KeyboardIcon(it) }, "מעבר לצ'אט רגיל") },
                                    onClick = { liveMoreOpen = false; liveStop() }
                                )
                                DropdownMenuItem(
                                    text = { MenuRow({ if (liveSpeakerMuted) SpeakerIcon(it) else SpeakerOffIcon(it) }, if (liveSpeakerMuted) "הפעלת קול" else "השתקת קול") },
                                    onClick = { liveMoreOpen = false; liveSpeakerMuted = !liveSpeakerMuted; if (liveSpeakerMuted) tts?.stop() }
                                )
                            }
                        }
                        // רמקול (השתקה/הפעלה של הקול)
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(SurfaceColor)
                                .clickable { liveSpeakerMuted = !liveSpeakerMuted; if (liveSpeakerMuted) tts?.stop() },
                            contentAlignment = Alignment.Center
                        ) { if (liveSpeakerMuted) SpeakerOffIcon(TextColor) else SpeakerIcon(TextColor) }
                        // כתוביות (הצגה/הסתרה של הטקסט)
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape)
                                .background(if (liveCaptions) AccentColor.copy(alpha = 0.18f) else SurfaceColor)
                                .clickable { liveCaptions = !liveCaptions },
                            contentAlignment = Alignment.Center
                        ) { ChatIcon(if (liveCaptions) AccentColor else TextColor) }
                    }
                }

                // ===== מרכז: אורב מונפש + כותרת + כתוביות =====
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    MamiOrb(if (listening) 180.dp else 150.dp, if (speaking) 1 else if (listening) 2 else 0)
                    Text(
                        when {
                            speaking -> "מדברת..."
                            liveMicMuted -> "המיקרופון מושתק"
                            status.isNotBlank() -> status
                            else -> "מקשיבה..."
                        },
                        color = TextColor, fontSize = 22.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    if (liveCaptions && heard.isNotBlank()) {
                        Text(
                            heard,
                            color = SubColor, fontSize = 17.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                // ===== סרגל תחתון =====
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 46.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // סיום
                    Box(
                        modifier = Modifier.size(58.dp).clip(CircleShape).background(SurfaceColor)
                            .springyTap("סיום השיחה") { liveStop() },
                        contentAlignment = Alignment.Center
                    ) { CloseIcon(TextColor) }
                    // מיקרופון (השתקה/הפעלה)
                    Box(
                        modifier = Modifier.size(58.dp).clip(CircleShape)
                            .background(if (liveMicMuted) Color(0xFFE5484D) else SurfaceColor)
                            .springyTap(if (liveMicMuted) "הפעלת המיקרופון" else "השתקת המיקרופון") {
                                liveMicMuted = !liveMicMuted
                                if (liveMicMuted) {
                                    try { recognizer?.stopListening() } catch (e: Exception) {}
                                    listening = false
                                    status = "המיקרופון מושתק"
                                } else {
                                    status = "מקשיבה..."
                                    startListening()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { if (liveMicMuted) MicOffIcon(Color.White) else MicIcon(TextColor) }
                    // אורב חי במרכז (ממלא את הרוחב) - האורב הוא האלמנט הבהיר היחיד
                    Box(
                        modifier = Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(29.dp))
                            .background(AccentColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) { OrbDot(if (listening) 40.dp else 32.dp) }
                    // הוספה: תמונה/קובץ אמיתי
                    Box {
                        Box(
                            modifier = Modifier.size(58.dp).clip(CircleShape).background(SurfaceColor)
                                .springyTap("הוספת קובץ") { liveAddOpen = true },
                            contentAlignment = Alignment.Center
                        ) { PlusIcon(TextColor) }
                        DropdownMenu(expanded = liveAddOpen, onDismissRequest = { liveAddOpen = false }) {
                            DropdownMenuItem(
                                text = { MenuRow({ ImageIcon(it) }, "תמונה / קובץ") },
                                onClick = { liveAddOpen = false; liveStop(); attachLauncher.launch("*/*") }
                            )
                            DropdownMenuItem(
                                text = { MenuRow({ CameraIcon(it) }, "צילום / סריקה") },
                                onClick = { liveAddOpen = false; liveStop(); attachLauncher.launch("image/*") }
                            )
                        }
                    }
                }
            }
        }
    }
    if (liveMode) liveModeUi()
}

// פאנל ניהול הטקסטים המוסתר. הוצא מתוך MamiScreen לפונקציה נפרדת כדי להקטין את
// MamiScreen (פונקציה ענקית שחצתה את גבול אימות הבייטקוד של אנדרואיד וקרסה).
@Composable
fun AdminTextPanel(prefs: android.content.SharedPreferences, onClose: () -> Unit) {
    var adminAuthed by remember { mutableStateOf(false) }
    var adminPinInput by remember { mutableStateOf("") }
    SectionTitle("ניהול טקסטים (מוסתר)")
    if (!TextOverrides.hasPin(prefs)) {
        Text("קבע/י קוד PIN למסך הניהול (פעם ראשונה):", color = SubColor, fontSize = 12.sp)
        OutlinedTextField(value = adminPinInput, onValueChange = { adminPinInput = it }, label = { Text("PIN חדש") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (adminPinInput.trim().length >= 4) { TextOverrides.setPin(prefs, adminPinInput); adminAuthed = true; adminPinInput = "" } }) { Text("שמור קוד") }
            TextButton(onClick = onClose) { Text("סגור", color = AccentColor) }
        }
    } else if (!adminAuthed) {
        OutlinedTextField(value = adminPinInput, onValueChange = { adminPinInput = it }, label = { Text("הזן/י PIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (TextOverrides.checkPin(prefs, adminPinInput)) { adminAuthed = true; adminPinInput = "" } else adminPinInput = "" }) { Text("כניסה") }
            TextButton(onClick = onClose) { Text("סגור", color = AccentColor) }
        }
    } else {
        Text("ערוך/י טקסטים. ריק = חזרה לברירת מחדל. נשמר במכשיר הזה.", color = SubColor, fontSize = 11.sp)
        for ((id, label, def) in TextOverrides.EDITABLE) {
            var draft by remember(id) { mutableStateOf(TextOverrides.get(prefs, id, def)) }
            Spacer(Modifier.height(8.dp))
            Text(label, color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), minLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { TextOverrides.set(prefs, id, draft) }) { Text("שמור") }
                TextButton(onClick = { TextOverrides.set(prefs, id, ""); draft = def }) { Text("איפוס", color = SubColor) }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onClose) { Text("סגור ניהול", color = AccentColor) }
    }
}

// פאנל מחיקת חשבון. הוצא מ-MamiScreen להקטנת הפונקציה (ראו AdminTextPanel).
@Composable
fun AccountDeletePanel(onDelete: () -> Unit) {
    SectionTitle("מחיקת חשבון ונתונים")
    Text("מוחק לצמיתות מהמכשיר את כל הנתונים: שיחות, זיכרון, הגדרות, מפתחות וכפתורים. פעולה בלתי הפיכה.", color = SubColor, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    var confirmDelAcc by remember { mutableStateOf(false) }
    if (!confirmDelAcc) {
        OutlinedButton(onClick = { confirmDelAcc = true }) { Text("מחק חשבון ונתונים", color = SubColor) }
    } else {
        Text("בטוח/ה? אי אפשר לשחזר.", color = TextColor, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { confirmDelAcc = false; onDelete() }) { Text("כן, מחק הכל") }
            TextButton(onClick = { confirmDelAcc = false }) { Text("ביטול", color = AccentColor) }
        }
    }
}
