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
    "whatsapp" to "וואטסאפ (עדיין צריך ללחוץ שליחה)",
    "email" to "מייל (עדיין צריך ללחוץ שליחה)",
    "alarm" to "שעון מעורר וטיימר",
    "install" to "התקנה מגוגל פליי (עדיין צריך ללחוץ התקן)",
    "misc" to "יומן, אנשי קשר, שיתוף, כפתורים וסקילים",
    "wait" to "מאמי מחכה: המתנה ומעקב ברקע"
)

val autoDefaults = mapOf(
    "open" to true, "alarm" to true, "install" to true, "misc" to true, "wait" to true
)

fun autoKeyOf(a: MamiAction): String = when (a.type) {
    "call" -> "call"
    "sms" -> "sms"
    "whatsapp" -> "whatsapp"
    "email" -> "email"
    "alarm", "timer" -> "alarm"
    "install_app" -> "install"
    "calendar", "add_contact", "share", "create_button", "add_skill" -> "misc"
    "speedy_wait", "speedy_web", "speedy_hold", "speedy_cancel" -> "wait"
    "open_app", "open_url", "navigate", "youtube" -> "open"
    else -> ""
}

fun isBackground(a: MamiAction): Boolean =
    isSilent(a) || isAuto(a) || a.type == "create_button" || a.type == "add_skill"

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

// Builds Hebrew-language text describing the content of an attached file (image description/OCR
// for pictures, extracted text for documents), to be folded into the user's question before
// it's sent to askAI. Returns null if nothing useful could be read.
fun attachmentContext(context: Context, file: File, keyNow: String): String? {
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: ""
    return try {
        if (mime.startsWith("image/")) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return null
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
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SectionTitle(text: String) {
    Spacer(Modifier.height(22.dp))
    Text(text, color = AccentColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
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
    var aiEngine by remember { mutableStateOf(prefs.getString("ai_engine", "groq") ?: "groq") }
    var savedClaudeKey by remember { mutableStateOf(loadApiKey(prefs, "claude_api_key")) }
    var claudeKeyInput by remember { mutableStateOf("") }
    var claudeModelChoice by remember { mutableStateOf(prefs.getString("claude_model", CLAUDE_HAIKU_MODEL) ?: CLAUDE_HAIKU_MODEL) }
    var savedNvidiaKey by remember { mutableStateOf(loadApiKey(prefs, "nvidia_api_key")) }
    var nvidiaKeyInput by remember { mutableStateOf("") }
    var nvidiaModelInput by remember { mutableStateOf(prefs.getString("nvidia_model", NVIDIA_DEFAULT_MODEL) ?: NVIDIA_DEFAULT_MODEL) }
    var engineOrder by remember { mutableStateOf(prefs.getString("engine_order", "claude,nvidia,groq") ?: "claude,nvidia,groq") }
    var factInput by remember { mutableStateOf("") }
    var facts by remember(accountEmail) { mutableStateOf(loadFacts(dataPrefs)) }
    var buttons by remember(accountEmail) { mutableStateOf(loadButtons(dataPrefs)) }
    var skills by remember(accountEmail) { mutableStateOf(loadSkills(dataPrefs)) }
    var skillTitle by remember { mutableStateOf("") }
    var skillText by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var indexMsg by remember { mutableStateOf("") }
    var greetingText by remember { mutableStateOf(prefs.getString("greeting_override", "") ?: "") }
    var greetingInput by remember { mutableStateOf(greetingText) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var wakeEnabled by remember { mutableStateOf(prefs.getBoolean("wake_enabled", false)) }
    var wakePhraseInput by remember { mutableStateOf(prefs.getString("wake_phrase", DEFAULT_WAKE_PHRASE) ?: DEFAULT_WAKE_PHRASE) }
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
    var imgHq by remember { mutableStateOf(prefs.getBoolean("img_hq", false)) }
    var extractedText by remember { mutableStateOf("") }
    var presentations by remember(accountEmail) { mutableStateOf(loadPresentations(dataPrefs)) }
    var openPresentation by remember { mutableStateOf<Presentation?>(null) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var needAuth by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var authTry by remember { mutableStateOf(0) }
    var appLock by remember { mutableStateOf(prefs.getBoolean("app_lock", false)) }
    var secureScreen by remember { mutableStateOf(prefs.getBoolean("secure_screen", false)) }
    var directCall by remember { mutableStateOf(Direct.call) }
    var directSms by remember { mutableStateOf(Direct.sms) }
    var permQueue by remember { mutableStateOf(listOf<MamiAction>()) }
    var attachedFile by remember { mutableStateOf<File?>(null) }
    var attachedName by remember { mutableStateOf("") }
    var attachBusy by remember { mutableStateOf(false) }
    val autoState = remember {
        mutableStateMapOf<String, Boolean>().also { m ->
            for (k in approvalItems) m[k.first] = prefs.getBoolean("auto_" + k.first, autoDefaults[k.first] ?: false)
        }
    }

    fun autoBackup() {
        if (hasAllFiles()) writeBackup(accountEmail, exportData(dataPrefs))
    }

    fun persist() {
        if (messages.none { it.fromUser }) return
        val title = messages.first { it.fromUser }.text.take(40)
        val others = convs.filter { it.id != currentId }
        convs = (listOf(Conv(currentId, title, messages)) + others).take(60)
        saveConvs(dataPrefs, convs)
        autoBackup()
    }

    fun addMsg(fromUser: Boolean, text: String) {
        messages = messages + ChatMsg(fromUser, text)
        persist()
    }

    fun addFacts(newFacts: List<String>) {
        var list = facts
        for (f in newFacts) {
            if (list.none { it == f }) list = list + f
        }
        facts = list.takeLast(60)
        saveFacts(dataPrefs, facts)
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

    fun runOne(a: MamiAction) {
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
                if (a.query.isBlank() || a.text.isBlank()) {
                    "לא הבנתי איזה סקיל להוסיף"
                } else {
                    skills = skills + Skill(System.currentTimeMillis(), a.query, a.text)
                    saveSkills(dataPrefs, skills)
                    "הוספתי את הסקיל \"" + a.query + "\""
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
            else -> runAction(context, a)
        }
        addMsg(false, r)
        logAction(dataPrefs, describe(a) + " -> " + r)
    }

    fun runSequence(list: List<MamiAction>) {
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

    fun autoApproved(a: MamiAction): Boolean {
        if (isAuto(a)) return true
        val k = autoKeyOf(a)
        return k.isNotEmpty() && (autoState[k] ?: false)
    }

    fun sendUserText(text: String, speak: Boolean) {
        val clean = text.trim()
        val attFile = attachedFile
        val attName = attachedName
        if (clean.isEmpty() && attFile == null) return
        val macro = buttons.firstOrNull {
            it.trigger.isNotBlank() && clean.contains(it.trigger.trim(), ignoreCase = true)
        }
        val ask = macro?.command ?: clean.ifBlank { "מה יש בקובץ הזה?" }
        val displayText = if (attFile != null) {
            (if (clean.isBlank()) "📎 $attName" else "$clean\n📎 $attName")
        } else clean
        val hist = messages.takeLast(8)
        addMsg(true, displayText)
        attachedFile = null
        attachedName = ""
        pending = emptyList()
        status = if (attFile != null) "קוראת את הקובץ המצורף..." else "חושבת..."
        val keyNow = savedKey
        val factsNow = facts
        val skillsNow = skillsFor(skills, ask)
        val deviceNow = deviceInfo(context)
        val engineNow = aiEngine
        val claudeKeyNow = savedClaudeKey
        val claudeModelNow = claudeModelChoice
        val nvidiaKeyNow = savedNvidiaKey
        val nvidiaModelNow = nvidiaModelInput
        val engineOrderNow = engineOrder
        Thread {
            val askForAI = if (attFile != null) {
                val ctx = attachmentContext(context, attFile, keyNow)
                if (ctx != null) {
                    "המשתמש צירף קובץ בשם \"$attName\". זה תוכן הקובץ:\n$ctx\n\nבקשת המשתמש לגבי הקובץ: $ask"
                } else {
                    "$ask\n(לתשומת לבך: לא הצלחתי לקרוא את תוכן הקובץ המצורף \"$attName\")"
                }
            } else ask
            val raw = askAI(hist, askForAI, keyNow, factsNow, deviceNow, skillsNow, engineNow, claudeKeyNow, claudeModelNow, nvidiaKeyNow, nvidiaModelNow, engineOrderNow)
            val parsed = parseReply(raw)
            val extras = ArrayList<String>()
            val toRun = ArrayList<MamiAction>()
            var playId: String? = null
            var needFiles = false
            val openQueue = ArrayList<File>()
            var openFolder: File? = null
            var imagePrompt: String? = null
            var extractPrompt: File? = null
            var slidesRequest: Pair<String, String>? = null
            var videoTrimReq: Triple<File, Double, Double>? = null
            var videoMergeReq: List<File>? = null
            for (act in parsed.actions.take(8)) {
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
                    "weather" -> extras.add(fetchWeather(act.city, act.day))
                    "search" -> extras.add(searchWeb(act.query.ifBlank { ask }, keyNow))
                    "image" -> imagePrompt = act.query.ifBlank { act.text }.ifBlank { ask }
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
                            extras.add("כדי לקרוא תמונות קיימות אני צריכה את ההרשאה \"גישה לכל הקבצים\".")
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
                    "video_trim" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לערוך סרטונים אני צריכה את ההרשאה \"גישה לכל הקבצים\".")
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
                            extras.add("כדי לערוך סרטונים אני צריכה את ההרשאה \"גישה לכל הקבצים\".")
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
                            extras.add("כדי לחפש בתמונות אני צריכה את ההרשאה \"גישה לכל הקבצים\".")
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
                    "find_file", "list_folder", "open_file", "open_folder", "search_content", "play_folder" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לגשת לקבצים אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val q = act.query.ifBlank { ask }
                            if (act.type == "find_file") {
                                if (isRecentQuery(q)) {
                                    val f = findRecentFile(q)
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
                                val f = if (isRecentQuery(q)) findRecentFile(q) else searchFiles(q, false).firstOrNull()
                                if (f == null) extras.add("לא מצאתי קובץ שמכיל \"$q\"") else openQueue.add(f)
                            }
                        }
                    }
                    else -> toRun.add(act)
                }
            }
            val finalText = if (extras.isEmpty()) {
                parsed.say
            } else if (toRun.isEmpty() && playId == null && openQueue.isEmpty()) {
                extras.joinToString("\n\n")
            } else {
                parsed.say + "\n\n" + extras.joinToString("\n\n")
            }
            mainHandler.post {
                addMsg(false, finalText.trim())
                if (speak) {
                    tts?.speak(finalText.take(400), TextToSpeech.QUEUE_FLUSH, null, "mami")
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
                        val f = fetchImage(ip, imgHq)
                        mainHandler.post {
                            status = ""
                            if (f == null) {
                                addMsg(false, "לא הצלחתי ליצור את התמונה כרגע. נסה שוב בעוד רגע.")
                            } else {
                                genImage = f
                                addMsg(false, "התמונה מוכנה ונשמרה בתיקיית Pictures/Mami")
                            }
                        }
                    }.start()
                } else {
                    status = ""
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
                if (toRun.isNotEmpty()) {
                    if (toRun.all { autoApproved(it) }) {
                        execute(toRun.toList())
                    } else {
                        pending = toRun.toList()
                    }
                }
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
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

    fun micStart() {
        focusManager.clearFocus()
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val attachLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            attachBusy = true
            val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "קובץ מצורף"
            Thread {
                val f = copyUriToCache(context, uri, name)
                mainHandler.post {
                    attachBusy = false
                    if (f != null) {
                        attachedFile = f
                        attachedName = name
                    } else {
                        status = "לא הצלחתי לצרף את הקובץ"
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

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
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

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, pending) {
        val last = messages.size - 1 + (if (pending.isNotEmpty()) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }

    BackHandler(enabled = showSettings) { showSettings = false }

    val suggestions = listOf(
        "איזה מכשיר יש לי?",
        "תדליקי פנס ותנגני לי שיר שקט",
        "תיצרי לי כפתור שמדליק פנס",
        "מה מזג האוויר מחר?"
    )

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
                                Text("מאמי", color = TextColor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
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
                                        Text(
                                            "✕",
                                            color = SubColor,
                                            fontSize = 16.sp,
                                            modifier = Modifier
                                                .clickable {
                                                    convs = convs.filter { it.id != c.id }
                                                    saveConvs(dataPrefs, convs)
                                                    if (c.id == currentId) newChat()
                                                }
                                                .padding(start = 8.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                "⚙  הגדרות וזיכרון",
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
                Column(modifier = Modifier.fillMaxSize().background(mamiBackgroundBrush())) {
                    val orbMode = if (listening) 1 else if (status.isNotBlank()) 2 else 0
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
                                .background(Brush.linearGradient(listOf(OrbViolet, OrbRose)))
                                .springyTap { showSettings = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                (accountEmail.ifBlank { "מאמי" }).trim().take(1).uppercase(),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("מאמי", color = TextColor, style = MamiType.title)
                                Text(" ▾", color = SubColor, fontSize = 12.sp)
                            }
                            if (accountEmail.isNotBlank()) {
                                Text(accountEmail, color = SubColor, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .springyTap { newChat() },
                            contentAlignment = Alignment.Center
                        ) { PlusIcon(TextColor) }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .springyTap { scope.launch { drawerState.open() } },
                            contentAlignment = Alignment.Center
                        ) { MenuIcon(TextColor) }
                    }

                    if (speedyTasks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .border(1.dp, Brush.linearGradient(listOf(OrbViolet, OrbAqua)), RoundedCornerShape(20.dp))
                                .clickable { showSpeedy = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("⚡", fontSize = 14.sp)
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
                                .padding(10.dp)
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

                    val et = extractedText
                    if (et.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .padding(10.dp)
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
                                style = TextStyle(
                                    brush = Brush.linearGradient(listOf(OrbViolet, OrbRose, OrbAqua)),
                                    fontSize = 44.sp,
                                    lineHeight = 48.sp,
                                    letterSpacing = (-1).sp,
                                    fontWeight = FontWeight.Light
                                )
                            )
                            Text("מה עושים עכשיו?", color = SubColor, style = MamiType.body)
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .glassSurface(SurfaceGlass, alpha = 0.9f, shape = RoundedCornerShape(20.dp), elevated = false)
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text("שיחה", color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(1.dp, SubColor.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                                        .clickable { addMsg(false, "מצב \"משימה\" עדיין לא זמין במאמי") }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text("משימה", color = SubColor, fontSize = 13.sp)
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                            for (s2 in suggestions) {
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 5.dp)
                                        .glassSurface(SurfaceGlass, shape = RoundedCornerShape(20.dp))
                                        .clickable { sendUserText(s2, false) }
                                        .padding(horizontal = 18.dp, vertical = 12.dp)
                                ) {
                                    Text(s2, color = TextColor, style = MamiType.body)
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

                    val liveLine = if (listening && heard.isNotBlank()) heard else status
                    if (liveLine.isNotBlank()) {
                        Text(
                            liveLine,
                            color = SubColor,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                        )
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

                    if (attachBusy || attachedFile != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(SurfaceColor)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📎", fontSize = 16.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (attachBusy) "טוען קובץ..." else attachedName,
                                color = TextColor,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (!attachBusy) {
                                Text(
                                    "✕",
                                    color = SubColor,
                                    fontSize = 15.sp,
                                    modifier = Modifier
                                        .clickable {
                                            attachedFile = null
                                            attachedName = ""
                                        }
                                        .padding(6.dp)
                                )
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
                                .springyTap { attachLauncher.launch("*/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("📎", fontSize = 18.sp, color = SubColor)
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
                        if (input.isBlank() && attachedFile == null) {
                            MicBox(listening = listening) { micStart() }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(OrbViolet, OrbRose)))
                                    .springyTap {
                                        val t = input
                                        input = ""
                                        focusManager.clearFocus()
                                        sendUserText(t, false)
                                    },
                                contentAlignment = Alignment.Center
                            ) { SendIcon(Color.White) }
                        }
                    }
                }
            }
        }

        if (showSettings && !inPip) {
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
                    Text(
                        "✕",
                        color = TextColor,
                        fontSize = 22.sp,
                        modifier = Modifier.clickable { showSettings = false }.padding(12.dp)
                    )
                    Text("הגדרות", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp)
                ) {
                    SectionTitle("חשבון")
                    if (accountEmail.isBlank()) {
                        Text("מחובר כאורח. כניסה עם מייל שומרת היסטוריה, זיכרון, כפתורים וסקילים נפרדים לכל חשבון, וגיבוי אוטומטי לתיקיית Documents/Mami.", color = TextColor, fontSize = 13.sp)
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

                    SectionTitle("מפתח Groq")
                    Text(
                        if (savedKey.isBlank()) "אין מפתח שמור (משתמשת במפתח המובנה)" else "מפתח שמור ומוצפן: " + savedKey.take(4) + "...",
                        color = TextColor,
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
                            saveApiKey(prefs, cleaned)
                            savedKey = cleaned
                            keyInput = ""
                        }
                    }) { Text("שמור מפתח") }

                    SectionTitle("מנוע AI")
                    Text("בחרי איזה מנוע עונה על השאלות שלך, או \"אוטומטי\" כדי שמאמי תעבור בעצמה למנוע הבא אם הראשון נכשל.", color = SubColor, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        for ((eng, label) in listOf("groq" to "Groq", "claude" to "Claude", "nvidia" to "NVIDIA", "auto" to "אוטומטי")) {
                            Text(
                                label,
                                color = if (aiEngine == eng) AccentColor else TextColor,
                                fontSize = 14.sp,
                                fontWeight = if (aiEngine == eng) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.clickable {
                                    aiEngine = eng
                                    prefs.edit().putString("ai_engine", eng).apply()
                                }
                            )
                        }
                    }

                    if (aiEngine == "claude" || aiEngine == "auto") {
                        Spacer(Modifier.height(10.dp))
                        Text("מפתח Claude:", color = TextColor, fontSize = 14.sp)
                        Text(
                            if (savedClaudeKey.isBlank()) "אין מפתח שמור" else "מפתח שמור ומוצפן: " + savedClaudeKey.take(10) + "...",
                            color = SubColor,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = claudeKeyInput,
                            onValueChange = { claudeKeyInput = it },
                            label = { Text("הדבק כאן מפתח Claude (sk-ant-...)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            val cleaned = claudeKeyInput.filter { !it.isWhitespace() }
                            if (cleaned.isNotEmpty()) {
                                saveApiKey(prefs, cleaned, "claude_api_key")
                                savedClaudeKey = cleaned
                                claudeKeyInput = ""
                            }
                        }) { Text("שמור מפתח Claude") }
                        Spacer(Modifier.height(10.dp))
                        Text("מודל Claude:", color = TextColor, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Haiku (זול ומהיר)",
                                color = if (claudeModelChoice == CLAUDE_HAIKU_MODEL) AccentColor else TextColor,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .clickable {
                                        claudeModelChoice = CLAUDE_HAIKU_MODEL
                                        prefs.edit().putString("claude_model", CLAUDE_HAIKU_MODEL).apply()
                                    }
                            )
                            Text(
                                "Sonnet (חזק ויקר יותר)",
                                color = if (claudeModelChoice == CLAUDE_SONNET_MODEL) AccentColor else TextColor,
                                fontSize = 13.sp,
                                modifier = Modifier.clickable {
                                    claudeModelChoice = CLAUDE_SONNET_MODEL
                                    prefs.edit().putString("claude_model", CLAUDE_SONNET_MODEL).apply()
                                }
                            )
                        }
                    }

                    if (aiEngine == "nvidia" || aiEngine == "auto") {
                        Spacer(Modifier.height(14.dp))
                        Text("מפתח NVIDIA:", color = TextColor, fontSize = 14.sp)
                        Text(
                            if (savedNvidiaKey.isBlank()) "אין מפתח שמור" else "מפתח שמור ומוצפן: " + savedNvidiaKey.take(10) + "...",
                            color = SubColor,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = nvidiaKeyInput,
                            onValueChange = { nvidiaKeyInput = it },
                            label = { Text("הדבק כאן מפתח NVIDIA (nvapi-...)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            val cleaned = nvidiaKeyInput.filter { !it.isWhitespace() }
                            if (cleaned.isNotEmpty()) {
                                saveApiKey(prefs, cleaned, "nvidia_api_key")
                                savedNvidiaKey = cleaned
                                nvidiaKeyInput = ""
                            }
                        }) { Text("שמור מפתח NVIDIA") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = nvidiaModelInput,
                            onValueChange = {
                                nvidiaModelInput = it
                                prefs.edit().putString("nvidia_model", it.trim()).apply()
                            },
                            label = { Text("שם המודל ב-NVIDIA") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("ברירת מחדל: meta/llama-3.3-70b-instruct. אפשר להעתיק שם מודל אחר מהקטלוג שלהם.", color = SubColor, fontSize = 11.sp)
                    }

                    if (aiEngine == "auto") {
                        Spacer(Modifier.height(14.dp))
                        Text("סדר עדיפות (מופרד בפסיקים): claude,nvidia,groq", color = TextColor, fontSize = 14.sp)
                        OutlinedTextField(
                            value = engineOrder,
                            onValueChange = {
                                engineOrder = it
                                prefs.edit().putString("engine_order", it.trim()).apply()
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("מאמי תנסה לפי הסדר הזה, ותעבור הלאה בשקט אם מנוע נכשל.", color = SubColor, fontSize = 11.sp)
                    }

                    SectionTitle("מחברים (גוגל דרייב, מייל, יומן)")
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
                    } else {
                        Text(
                            "כדי שזה יעבוד, צריך קודם ליצור פרויקט ב-Google Cloud Console עם מזהה OAuth מסוג Android (שם חבילה com.mami.app). זה תהליך חד-פעמי מורכב קצת, מעבר למה שאפשר להסביר כאן בקצרה.",
                            color = SubColor,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            googleSignInLauncher.launch(googleSignInIntent(context))
                        }) { Text("התחברות לחשבון גוגל") }
                    }

                    SectionTitle("ברכה במסך הבית")
                    Text("ברירת מחדל: \"בוקר טוב\" / \"צהריים טובים\" וכו' לפי השעה. אפשר לקבוע טקסט קבוע משלך.", color = SubColor, fontSize = 12.sp)
                    OutlinedTextField(
                        value = greetingInput,
                        onValueChange = { greetingInput = it },
                        label = { Text("טקסט ברכה (ריק = ברירת מחדל)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        greetingText = greetingInput.trim()
                        prefs.edit().putString("greeting_override", greetingText).apply()
                    }) { Text("שמור ברכה") }

                    SectionTitle("מראה")
                    SettingsSwitch("מסך בהיר (בסגנון Gemini)", MamiTheme.light) {
                        MamiTheme.light = it
                        prefs.edit().putBoolean("theme_light", it).apply()
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("בחר ערכת צבעים מוכנה, או \"מותאם אישית\" כדי לבחור כל צבע שתרצה.", color = SubColor, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MamiTheme.presets.forEachIndexed { i, p ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (i == MamiTheme.preset) BubbleColor else SurfaceColor)
                                    .clickable {
                                        MamiTheme.preset = i
                                        prefs.edit().putInt("theme", i).apply()
                                    }
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(p.a, p.b, p.c)))
                                )
                                Text(p.name, color = TextColor, fontSize = 12.sp)
                            }
                        }
                        val customIdx = MamiTheme.presets.size
                        val cp = MamiTheme.customPreset()
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (customIdx == MamiTheme.preset) BubbleColor else SurfaceColor)
                                .clickable {
                                    MamiTheme.preset = customIdx
                                    prefs.edit().putInt("theme", customIdx).apply()
                                }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(cp.a, cp.b, cp.c)))
                            )
                            Text("מותאם אישית", color = TextColor, fontSize = 12.sp)
                        }
                    }
                    if (MamiTheme.preset == MamiTheme.presets.size) {
                        Spacer(Modifier.height(10.dp))
                        Text("גוון", color = SubColor, fontSize = 12.sp)
                        Slider(
                            value = MamiTheme.customHue,
                            onValueChange = {
                                MamiTheme.customHue = it
                                prefs.edit().putFloat("theme_hue", it).apply()
                            },
                            valueRange = 0f..360f
                        )
                        Text("עוצמת צבע", color = SubColor, fontSize = 12.sp)
                        Slider(
                            value = MamiTheme.customSat,
                            onValueChange = {
                                MamiTheme.customSat = it
                                prefs.edit().putFloat("theme_sat", it).apply()
                            },
                            valueRange = 0.15f..1f
                        )
                        Text("בהירות", color = SubColor, fontSize = 12.sp)
                        Slider(
                            value = MamiTheme.customLight,
                            onValueChange = {
                                MamiTheme.customLight = it
                                prefs.edit().putFloat("theme_light", it).apply()
                            },
                            valueRange = 0.25f..0.9f
                        )
                    }
                    SettingsSwitch("תצוגה קומפקטית (כפתורים ומסך קטנים יותר)", MamiTheme.compact) {
                        MamiTheme.compact = it
                        prefs.edit().putBoolean("compact", it).apply()
                    }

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

                    SectionTitle("עוזרת ברירת מחדל")
                    Text("אפשר להפעיל את מאמי בלחיצה ארוכה על כפתור הבית או במחוות העוזרת של הטלפון, גם כשהטלפון נעול.", color = TextColor, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        launchIntent(context, Intent("android.settings.VOICE_INPUT_SETTINGS"))
                    }) { Text("בחירת מאמי כעוזרת") }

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
                        if (it && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            addMsg(false, "צריך קודם הרשאת מיקרופון. לחץ על המיקרופון במסך הראשי ואשר, ואז הפעל כאן שוב.")
                        } else {
                            wakeEnabled = it
                            prefs.edit().putBoolean("wake_enabled", it).apply()
                            if (it) startWakeWord(context) else stopWakeWord(context)
                        }
                    }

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

                    SectionTitle("יצירת תמונות")
                    SettingsSwitch("איכות גבוהה (לוקח יותר זמן ליצור)", imgHq) {
                        imgHq = it
                        prefs.edit().putBoolean("img_hq", it).apply()
                    }

                    SectionTitle("וידאו ומצגות")
                    Text(
                        "אפשר לבקש ממאמי \"תחתכי את הסרטון האחרון מ-5 עד 20 שניות\" או \"תמזגי את כל הסרטונים בתיקייה X\" (חיתוך ומיזוג של סרטונים שכבר יש בטלפון). " +
                            "ואפשר לבקש \"תכיני מצגת בשם X עם השקפים...\" - מאמי תבנה מצגת פשוטה שאפשר לדפדף בה בתוך האפליקציה. " +
                            "יצירת וידאו חדש מאפס עדיין לא נתמכת, ויצוא מצגת לקובץ פאוורפוינט עדיין לא נתמך.",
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

                    SectionTitle("נא לא להפריע ונעילת מסך")
                    Text(
                        "אפשר לבקש ממאמי \"תפעילי נא לא להפריע\" או \"נעלי את המסך\". בפעם הראשונה יופיע מסך הרשאה של אנדרואיד - יש לאשר שם פעם אחת, ואז זה יעבוד ישירות.",
                        color = TextColor,
                        fontSize = 13.sp
                    )

                    SectionTitle("כפתורים אישיים")
                    Text(buttons.size.toString() + " כפתורים. לחיצה ארוכה על כפתור במסך הראשי לעריכה, או תגיד: מאמי, תיצרי לי כפתור ש...", color = TextColor, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        buttons = defaultButtons()
                        saveButtons(dataPrefs, buttons)
                    }) { Text("אפס לכפתורי ברירת המחדל") }

                    SectionTitle("סקילים (הוראות אישיות)")
                    Text("טקסט שמאמי תקרא רק כשהכותרת שלו קשורה לשאלה, כדי לחסוך מכסה.", color = SubColor, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { skillImportLauncher.launch("*/*") }) {
                        Text("ייבוא סקיל מקובץ (טקסט / Word / ZIP)")
                    }
                    Spacer(Modifier.height(6.dp))
                    for (sk in skills) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(sk.title, color = TextColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(
                                "✕",
                                color = SubColor,
                                fontSize = 16.sp,
                                modifier = Modifier
                                    .clickable {
                                        skills = skills.filter { it.id != sk.id }
                                        saveSkills(dataPrefs, skills)
                                    }
                                    .padding(8.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = skillTitle,
                        onValueChange = { skillTitle = it },
                        label = { Text("כותרת (למשל: מתכונים, עבודה)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = skillText,
                        onValueChange = { skillText = it },
                        label = { Text("ההוראות") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        if (skillTitle.isNotBlank() && skillText.isNotBlank()) {
                            skills = skills + Skill(System.currentTimeMillis(), skillTitle.trim(), skillText.trim())
                            saveSkills(dataPrefs, skills)
                            skillTitle = ""
                            skillText = ""
                        }
                    }) { Text("הוסף סקיל") }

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

                    SectionTitle("מה מאמי זוכרת עליך")
                    if (facts.isEmpty()) {
                        Text("עוד כלום. ספר לה על עצמך, או הוסף כאן.", color = TextColor, fontSize = 13.sp)
                    }
                    for (f in facts) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(f, color = TextColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(
                                "✕",
                                color = SubColor,
                                fontSize = 16.sp,
                                modifier = Modifier
                                    .clickable {
                                        facts = facts.filter { it != f }
                                        saveFacts(dataPrefs, facts)
                                    }
                                    .padding(8.dp)
                            )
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
                    }) { Text("הוסף") }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }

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
    }

    if (showEditor) {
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

    if (showSpeedy) {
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
}
