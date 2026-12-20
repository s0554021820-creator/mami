package com.mami.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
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
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.Toast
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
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

// אייקוני השלד הישנים - עכשיו מתוך סט הקו האחיד (MamiIcons), 20dp וקו 1.5dp.
@Composable
fun MenuIcon(color: Color) = LineIcon(MamiIcons.Menu, tint = color)

@Composable
fun PlusIcon(color: Color) = LineIcon(MamiIcons.Plus, tint = color)

@Composable
fun MicIcon(color: Color) = LineIcon(MamiIcons.Mic, tint = color)

@Composable
fun SendIcon(color: Color) = LineIcon(MamiIcons.ArrowUp, tint = color)

@Composable
fun UserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                .background(BubbleColor)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(text, color = TextColor, style = MamiType.body)
        }
    }
}
// ממיר Markdown פשוט לטקסט מעוצב: **מודגש**, *נטוי*, כותרות (#), ותבליטים (-, *).
// כך שמאמי יכולה לכתוב עם הדגשות והמשתמש יראה עיצוב אמיתי, לא כוכביות.
fun mamiMarkdown(raw: String): AnnotatedString {
    // רשת ביטחון אחרונה: אם נשארו רצפי בריחה כטקסט, ממירים לשורות אמיתיות
    val text = raw.replace("\\n", "\n").replace("\\t", " ").replace("\\r", "")
    return buildAnnotatedString {
        val lines = text.split("\n")
        for ((idx, lineRaw) in lines.withIndex()) {
            var line = lineRaw
            var headerBold = false
            // כותרות ## / # -> שורה מודגשת (בלי הסימן)
            val hdr = Regex("^\\s{0,3}#{1,6}\\s+").find(line)
            if (hdr != null) { line = line.substring(hdr.range.last + 1); headerBold = true }
            // תבליטים בתחילת שורה: -, *, • -> •
            val bullet = Regex("^(\\s*)[-*•]\\s+").find(line)
            if (bullet != null) {
                append(bullet.groupValues[1])
                append("• ")
                line = line.substring(bullet.range.last + 1)
            }
            if (headerBold) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { appendInline(line) }
            } else {
                appendInline(line)
            }
            if (idx != lines.lastIndex) append("\n")
        }
    }
}

// מעבד הדגשות בתוך שורה: **מודגש** / __מודגש__ ו-*נטוי* / _נטוי_.
private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInline(line: String) {
    var i = 0
    val n = line.length
    while (i < n) {
        // קישור: http(s)://... -> לחיץ (באותו גוון accent, עם קו תחתון)
        if (line.startsWith("http://", i) || line.startsWith("https://", i)) {
            var j = i
            while (j < n && !line[j].isWhitespace()) j++
            var endUrl = j
            while (endUrl > i && line[endUrl - 1] in ".,;:!?)]־") endUrl--
            val url = line.substring(i, endUrl)
            withLink(
                LinkAnnotation.Url(
                    url,
                    TextLinkStyles(SpanStyle(color = AccentColor, textDecoration = TextDecoration.Underline))
                )
            ) { append(url) }
            i = endUrl
            continue
        }
        // מודגש: ** או __
        if (i + 1 < n && ((line[i] == '*' && line[i + 1] == '*') || (line[i] == '_' && line[i + 1] == '_'))) {
            val marker = line.substring(i, i + 2)
            val end = line.indexOf(marker, i + 2)
            if (end > i + 1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(line.substring(i + 2, end)) }
                i = end + 2
                continue
            }
        }
        // *בודד*: הדגשה עדינה במשקל 500 (בעברית אין נטוי אמיתי, ולכן לא מטים אותיות). לא _ כדי לא לשבור snake_case/קבצים/כתובות
        if (line[i] == '*') {
            val end = line.indexOf('*', i + 1)
            if (end > i && end - i > 1) {
                val inner = line.substring(i + 1, end)
                if (inner.isNotBlank() && (!inner.contains(' ') || inner.length < 40)) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(inner) }
                    i = end + 1
                    continue
                }
            }
        }
        append(line[i])
        i++
    }
}

// כפתור אייקון קטן בסוף הודעה: אייקון קו בלבד, בצבע מושתק, ובצבע הטקסט כשהוא פעיל.
@Composable
private fun IconAction(icon: MamiIcon, label: String, active: Boolean = false, onClick: () -> Unit) {
    IconTap(icon, label, tint = if (active) TextColor else MutedColor, touch = 40.dp, iconSize = 18.dp, onClick = onClick)
}

@Composable
fun AssistantText(
    text: String,
    onSpeak: ((String) -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onExportDocs: ((String) -> Unit)? = null,
    onGmailDraft: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.padding(top = 8.dp, end = 12.dp)) { VoiceMark(16.dp, color = AccentColor, label = "מאמי") }
        Column(modifier = Modifier.weight(1f)) {
            Text(mamiMarkdown(text), color = TextColor, style = MamiType.body)
            if (text.trim().length > 1) {
                Spacer(Modifier.height(4.dp))
                // משוב: 0 = ללא, 1 = לייק, -1 = דיסלייק
                var vote by remember(text) { mutableStateOf(0) }
                fun copyText() {
                    try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("מאמי", text))
                        Toast.makeText(context, "הועתק", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                    }
                }
                fun shareText() {
                    try {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(send, "שיתוף").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (e: Exception) {
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (onSpeak != null) {
                        IconAction(MamiIcons.Volume, "הקראה") { onSpeak(text) }
                    }
                    IconAction(MamiIcons.Copy, "העתקה") { copyText() }
                    IconAction(MamiIcons.ThumbUp, "תשובה טובה", active = vote == 1) {
                        vote = if (vote == 1) 0 else 1
                        if (vote == 1) Toast.makeText(context, "תודה על המשוב", Toast.LENGTH_SHORT).show()
                    }
                    IconAction(MamiIcons.ThumbDown, "תשובה לא טובה", active = vote == -1) {
                        vote = if (vote == -1) 0 else -1
                        if (vote == -1) Toast.makeText(context, "תודה, אשתדל להשתפר", Toast.LENGTH_SHORT).show()
                    }
                    // תפריט פעולות נוספות - נפתח כלפי מעלה
                    Box {
                        IconAction(MamiIcons.More, "עוד פעולות") { menuOpen = true }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            offset = DpOffset(0.dp, (-200).dp)
                        ) {
                            if (onRegenerate != null) {
                                DropdownMenuItem(
                                    text = { Text("תשובה חדשה") },
                                    leadingIcon = { LineIcon(MamiIcons.Refresh, size = 18.dp) },
                                    onClick = { menuOpen = false; onRegenerate() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("שיתוף") },
                                leadingIcon = { LineIcon(MamiIcons.Share, size = 18.dp) },
                                onClick = { menuOpen = false; shareText() }
                            )
                            if (onExportDocs != null) {
                                DropdownMenuItem(
                                    text = { Text("ייצוא ל-Google Docs") },
                                    leadingIcon = { LineIcon(MamiIcons.FileText, size = 18.dp) },
                                    onClick = { menuOpen = false; onExportDocs(text) }
                                )
                            }
                            if (onGmailDraft != null) {
                                DropdownMenuItem(
                                    text = { Text("טיוטה ב-Gmail") },
                                    leadingIcon = { LineIcon(MamiIcons.Mail, size = 18.dp) },
                                    onClick = { menuOpen = false; onGmailDraft(text) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmCard(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .quietSurface(SurfaceColor, CardShape)
            .padding(20.dp)
    ) {
        Text(text, color = TextColor, style = MamiType.body)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MamiPrimaryButton(onClick = onYes) { Text("אישור") }
            TextButton(onClick = onNo, shape = ControlShape) { Text("ביטול", color = SubColor) }
        }
    }
}

@Composable
fun YouTubePlayer(videoId: String, onClose: () -> Unit, onOpenApp: () -> Unit) {
    // נגן אמיתי דרך ה-IFrame API של יוטיוב (לא iframe "עיוור") כדי שנוכל לתפוס
    // שגיאות הטמעה (וידאו שבעליו חסם הטמעה, תוכן מוגבל גיל וכו') ולהציג הודעה
    // ברורה במקום מסך שחור סתום, במקום להישאר תקועים בלי שום הסבר.
    var playerError by remember(videoId) { mutableStateOf(false) }
    var playerStarted by remember(videoId) { mutableStateOf(false) }
    val uiHandler = remember { Handler(Looper.getMainLooper()) }
    // חלק מהכשלים (למשל חסימת עוגיות צד-שלישי שהודאטה של יוטיוב צריכה) לא מגיעים
    // כ"onError" מה-API בכלל - הנגן פשוט נשאר שחור בלי שום אירוע. לכן יש גם בדיקת
    // טיימאאוט: אם תוך כמה שניות הנגן לא דיווח שהוא באמת מתחיל לנגן, מציגים את
    // אותה הודעת שגיאה כדי שלא יישאר מסך שחור סתום בלי שום הסבר.
    LaunchedEffect(videoId) {
        delay(7000)
        if (!playerStarted && !playerError) playerError = true
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .quietSurface(SurfaceColor, CardShape)
    ) {
        if (playerError) {
            Box(
                modifier = Modifier.fillMaxWidth().height(210.dp).background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "הסרטון הזה חסום לצפייה מחוץ ליוטיוב. אפשר לפתוח אותו ביוטיוב.",
                    color = Color.White,
                    style = MamiType.small,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        // טעינה ישירה של נגן ההטמעה הרשמי של יוטיוב דרך youtube.com (https
                        // בלבד) - אמין יותר מ-IFrame API עם origin מזויף, וגם בלי גשר JS
                        // ובלי mixed-content, כך שאין משטח-תקיפה מיותר בתוך הנגן.
                        webChromeClient = WebChromeClient()
                        setBackgroundColor(android.graphics.Color.BLACK)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                playerStarted = true
                            }
                            @Deprecated("נתמך לגרסאות ישנות")
                            override fun onReceivedError(
                                view: WebView?, errorCode: Int, description: String?, failingUrl: String?
                            ) {
                                // רק כשל של עמוד הנגן עצמו (לא משאב משני) מציג הודעת נפילה.
                                if (failingUrl != null && failingUrl.contains("/embed/")) {
                                    uiHandler.post { playerError = true }
                                }
                            }
                        }
                    }
                },
                update = { wv ->
                    if (wv.tag != videoId) {
                        wv.tag = videoId
                        // מנקים את מזהה הסרטון לתווים חוקיים בלבד (אותיות/ספרות/_/-), כדי
                        // שטקסט מה-AI/חיפוש לא יוכל "להזריק" משהו לכתובת.
                        val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(16)
                        wv.loadUrl("https://www.youtube.com/embed/$safeId?autoplay=1&playsinline=1&rel=0&modestbranding=1")
                    }
                },
                onRelease = { wv -> wv.destroy() }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onOpenApp, shape = ControlShape) { Text("פתיחה ביוטיוב", color = TextColor) }
            TextButton(onClick = onClose, shape = ControlShape) { Text("סגירה", color = SubColor) }
        }
    }
}

@Composable
fun LocalPlayer(uri: Uri, title: String, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .quietSurface(SurfaceColor, CardShape)
    ) {
        Text(
            title,
            color = TextColor,
            style = MamiType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(220.dp),
            factory = { ctx ->
                VideoView(ctx).apply {
                    val mc = MediaController(ctx)
                    mc.setAnchorView(this)
                    setMediaController(mc)
                    setVideoURI(uri)
                    setOnPreparedListener { mp -> mp.start() }
                }
            },
            onRelease = { v -> v.stopPlayback() }
        )
        TextButton(onClick = onClose, shape = ControlShape, modifier = Modifier.padding(horizontal = 8.dp)) { Text("סגירה", color = SubColor) }
    }
}

@Composable
fun MicBox(listening: Boolean, onClick: () -> Unit) {
    // מיקרופון: עיגול שקט במנוחה. בזמן הקשבה - צבע ההדגשה וגל הקול זז (מצב חי אמיתי).
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (listening) AccentColor else RaisedColor)
            .springyTap(label = if (listening) "מקשיבה, לחיצה לעצירה" else "דיבור") { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (listening) VoiceMark(20.dp, mode = 1, color = OnAccent)
        else LineIcon(MamiIcons.Mic, tint = TextColor)
    }
}

fun greeting(): String {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when {
        h in 5..11 -> "בוקר טוב"
        h in 12..17 -> "צהריים טובים"
        h in 18..21 -> "ערב טוב"
        else -> "לילה טוב"
    }
}

// הסימן של מאמי: גל הקול (ראו VoiceMark ב-DesignSystem.kt). השמות הישנים נשארים
// לתאימות: OrbDot = סימן קטן וסטטי, MamiOrb = סימן גדול שזז רק במצב חי.
@Composable
fun OrbDot(dp: Dp) = VoiceMark(dp * 0.8f, mode = 0)

@Composable
fun MamiOrb(dp: Dp, mode: Int) = VoiceMark(dp * 0.42f, mode = mode)

// ============================================================
// כרטיס מפה בתוך הצ'אט: מפה מוטמעת (Google Maps embed) של מקום/חיפוש, בלי מפתח
// API. לחיצה על "פתח במפות" פותחת את אפליקציית המפות המלאה לניווט.
// ============================================================
@Composable
fun MapCard(query: String) {
    val ctx = LocalContext.current
    val q = query.trim()
    if (q.isBlank()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .quietSurface(SurfaceColor, CardShape)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(200.dp),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    loadUrl("https://maps.google.com/maps?q=" + Uri.encode(q) + "&z=14&output=embed")
                }
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    try {
                        val gmm = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)))
                            .setPackage("com.google.android.apps.maps")
                        ctx.startActivity(gmm)
                    } catch (e: Exception) {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/maps?q=" + Uri.encode(q))))
                        } catch (e2: Exception) {
                        }
                    }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LineIcon(MamiIcons.MapPin, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(q, color = TextColor, style = MamiType.small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text("פתיחה במפות", color = SubColor, style = MamiType.small)
            Spacer(Modifier.width(4.dp))
            LineIcon(MamiIcons.OpenExternal, size = 16.dp)
        }
    }
}

// ============================================================
// כרטיס תמונה מהרשת בתוך הצ'אט: מוריד את התמונה בת'רד נפרד ומציג אותה. לחיצה
// פותחת את המקור בדפדפן. נכשל בשקט (לא מציג כלום) אם ההורדה נכשלה.
// ============================================================
@Composable
fun NetworkImageCard(url: String, onOpen: (String) -> Unit) {
    val u = url.trim()
    if (u.isBlank()) return
    var bmp by remember(u) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(u) { mutableStateOf(false) }
    val h = remember { Handler(Looper.getMainLooper()) }
    LaunchedEffect(u) {
        Thread {
            val img = try {
                val conn = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 15000
                conn.setRequestProperty("User-Agent", "MamiApp/0.1")
                conn.instanceFollowRedirects = true
                if (conn.responseCode in 200..299) {
                    val b = conn.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
                    b?.asImageBitmap()
                } else null
            } catch (e: Exception) { null }
            h.post { if (img != null) bmp = img else failed = true }
        }.start()
    }
    val b = bmp
    if (b != null) {
        Image(
            bitmap = b,
            contentDescription = "תמונה מהרשת",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .padding(top = 8.dp)
                .clip(CardShape)
                .clickable { onOpen(u) }
        )
    } else if (!failed) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(top = 8.dp)
                .clip(CardShape)
                .background(RaisedColor),
            contentAlignment = Alignment.Center
        ) {
            Text("טוענת תמונה…", color = MutedColor, style = MamiType.caption)
        }
    }
}

// ============================================================
// כרטיס מזג אוויר בתוך הצ'אט: מפרק את משפט התחזית שמאמי מייצרת ומציג אותו
// כרטיס נקי: אייקון מצב, טמפרטורה נוכחית, טווח יומי וסיכוי לגשם. זה אחד
// ה"רגעים" של המסך, ולכן האייקון בצבע ההדגשה.
// ============================================================
private fun weatherIcon(desc: String): MamiIcon = when {
    desc.contains("סופת") || desc.contains("רעמים") -> MamiIcons.CloudLightning
    desc.contains("שלג") -> MamiIcons.Snow
    desc.contains("גשם") || desc.contains("ממטר") || desc.contains("טפטוף") -> MamiIcons.CloudRain
    desc.contains("ערפל") -> MamiIcons.CloudFog
    desc.contains("מעונן חלקית") || desc.contains("מעט עננים") -> MamiIcons.CloudSun
    desc.contains("מעונן") || desc.contains("עננ") -> MamiIcons.Cloud
    desc.contains("בהיר") || desc.contains("שמש") || desc.contains("נקי") -> MamiIcons.Sun
    else -> MamiIcons.Thermometer
}

@Composable
fun WeatherCard(raw: String) {
    val s = raw.trim()
    if (s.isBlank()) return
    val head = Regex("מזג האוויר ב(.+?):").find(s)?.groupValues?.getOrNull(1)?.trim() ?: ""
    val desc = Regex(":\\s*([^,]+),").find(s)?.groupValues?.getOrNull(1)?.trim() ?: ""
    val minT = Regex("בין\\s*(-?\\d+)").find(s)?.groupValues?.getOrNull(1)
    val maxT = Regex("ל-(-?\\d+)\\s*מעלות").find(s)?.groupValues?.getOrNull(1)
    val rain = Regex("לגשם\\s*(\\d+)%").find(s)?.groupValues?.getOrNull(1)
    val cur = Regex("כרגע\\s*(-?\\d+)").find(s)?.groupValues?.getOrNull(1)
    val figures = TextStyle(fontFeatureSettings = "tnum")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .quietSurface(SurfaceColor, CardShape)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineIcon(weatherIcon(desc), tint = AccentColor, size = 32.dp)
            Column(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                if (head.isNotBlank()) Text(head, color = TextColor, style = MamiType.body)
                if (desc.isNotBlank()) Text(desc, color = SubColor, style = MamiType.small)
            }
            if (cur != null) Text("$cur°", color = TextColor, style = MamiType.display.merge(figures))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (maxT != null) Row(verticalAlignment = Alignment.CenterVertically) {
                LineIcon(MamiIcons.ArrowUp, size = 16.dp, contentDescription = "מקסימום")
                Spacer(Modifier.width(4.dp))
                Text("$maxT°", color = TextColor, style = MamiType.small.merge(figures))
            }
            if (minT != null) Row(verticalAlignment = Alignment.CenterVertically) {
                LineIcon(MamiIcons.ArrowDown, size = 16.dp, contentDescription = "מינימום")
                Spacer(Modifier.width(4.dp))
                Text("$minT°", color = SubColor, style = MamiType.small.merge(figures))
            }
            if (rain != null) Row(verticalAlignment = Alignment.CenterVertically) {
                LineIcon(MamiIcons.Droplets, size = 16.dp, contentDescription = "סיכוי לגשם")
                Spacer(Modifier.width(4.dp))
                Text("$rain%", color = SubColor, style = MamiType.small.merge(figures))
            }
        }
    }
}

// ============================================================
// שורת צ'יפים (הצעות המשך) מתחת לתשובה: לחיצה שולחת את הטקסט כהודעה חדשה.
// נגללת לצדדים אם יש כמה. מאמי מחליטה מתי להציע אותם.
// ============================================================
@Composable
fun ChipsRow(chips: List<String>, onTap: (String) -> Unit) {
    if (chips.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 8.dp)
    ) {
        for (c in chips) {
            val label = c.trim()
            if (label.isBlank()) continue
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(ControlShape)
                    .background(RaisedColor)
                    .clickable { onTap(label) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(label, color = TextColor, style = MamiType.small)
            }
        }
    }
}
