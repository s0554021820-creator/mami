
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
import android.provider.ContactsContractimport android.provider.MediaStore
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
    var emailInput by remember { mutableStateOf("") }
    var showSpeedy by remember { mutableStateOf(false) }
    var speedyTasks by remember { mutableStateOf(SpeedyStore.load(context)) }
    var savedKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var autoOpen by remember { mutableStateOf(prefs.getBoolean("auto_open", false)) }
    var keyInput by remember { mutableStateOf("") }
    var factInput by remember { mutableStateOf("") }
    var facts by remember(accountEmail) { mutableStateOf(loadFacts(dataPrefs)) }
    var showSettings by remember { mutableStateOf(false) }
    var convs by remember(accountEmail) { mutableStateOf(loadConvs(dataPrefs)) }
    var currentId by remember { mutableStateOf(System.currentTimeMillis()) }
    var messages by remember { mutableStateOf(listOf<ChatMsg>()) }
    var pending by remember { mutableStateOf(listOf<MamiAction>()) }
    var nowPlaying by remember { mutableStateOf("") }
    var localMedia by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
 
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
            if (list.none { it == f }) {
                list = list + f
            }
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
            localMedia = Pair(Uri.fromFile(f), f.name)
            addMsg(false, "מנגנת בנגן של מאמי: " + f.name)
        } else {
            val uri = uriForFile(context, f) ?: Uri.fromFile(f)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                launchIntent(context, i)
                addMsg(false, "פתחתי: " + f.name)
            } catch (e: Exception) {
                addMsg(false, "אין אפליקציה שיכולה לפתוח את " + f.name)
            }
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
 
    fun sendUserText(text: String, speak: Boolean) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val hist = messages.takeLast(10)
        addMsg(true, clean)
        pending = emptyList()
        status = "חושבת..."
        val keyNow = savedKey
        val autoNow = autoOpen
        val factsNow = facts
        val deviceNow = deviceInfo(context)
        Thread {
            val raw = askAI(hist, clean, keyNow, factsNow, deviceNow)
            val parsed = parseReply(raw)
            val extras = ArrayList<String>()
            val toConfirm = ArrayList<MamiAction>()
            val autoRun = ArrayList<MamiAction>()
            var playId: String? = null
            var needFiles = false
            var openTarget: File? = null
            var openFolder: File? = null
            for (act in parsed.actions.take(8)) {
                when (act.type) {
                    "weather" -> extras.add(fetchWeather(act.city, act.day))
                    "search" -> extras.add(searchWeb(act.query.ifBlank { clean }, keyNow))
                    "play_youtube" -> {
                        val q = act.query.ifBlank { clean }
                        val r = findYoutubeId(q)
                        val id = r.first
                        if (id != null) {
                            playId = id
                        } else {
                            extras.add("לא הצלחתי להפעיל את זה ישירות (" + r.second + "). אפשר לפתוח חיפוש ביוטיוב.")
                            toConfirm.add(MamiAction("youtube", "", "", "", "", "", q, "", "", 0))
                        }
                    }
                    "find_file", "list_folder", "open_file", "open_folder" -> {
                        if (!hasAllFiles()) {
                            needFiles = true
                            extras.add("כדי לגשת לקבצים אני צריכה את ההרשאה \"גישה לכל הקבצים\". פתחתי את ההגדרות: הפעל את המתג של מאמי, חזור אליי ובקש שוב.")
                        } else {
                            val q = act.query.ifBlank { clean }
                            if (act.type == "find_file") {
                                extras.add(formatFiles(searchFiles(q, false), "לא מצאתי קובץ שמכיל \"$q\""))
                            } else if (act.type == "list_folder") {
                                extras.add(describeFolder(searchFiles(q, true).firstOrNull()))
                            } else if (act.type == "open_folder") {
                                val d = searchFiles(q, true).firstOrNull()
                                extras.add(describeFolder(d))
                                openFolder = d
                            } else {
                                val f = searchFiles(q, false).firstOrNull()
                                if (f == null) {
                                    extras.add("לא מצאתי קובץ שמכיל \"$q\"")
                                } else {
                                    openTarget = f
                                }
                            }
                        }
                    }
                    else -> if (isAuto(act)) autoRun.add(act) else toConfirm.add(act)
                }
            }
            val finalText = if (extras.isEmpty()) {
                parsed.say
            } else if (toConfirm.isEmpty() && playId == null && openTarget == null) {
                extras.joinToString("\n\n")
            } else {
                parsed.say + "\n\n" + extras.joinToString("\n\n")
            }
            mainHandler.post {
                addMsg(false, finalText.trim())
                for (au in autoRun) {
                    addMsg(false, runAction(context, au))
                }
                if (speak) {
                    tts?.speak(finalText.take(400), TextToSpeech.QUEUE_FLUSH, null, "mami")
                }
                if (parsed.remember.isNotEmpty()) {
                    addFacts(parsed.remember)
                }
                val pid = playId
                if (pid != null) {
                    localMedia = null
                    nowPlaying = pid
                }
                if (needFiles) {
                    askAllFiles(context)
                }
                val ot = openTarget
                if (ot != null) {
                    openLocal(ot)
                }
                val od = openFolder
                if (od != null) {
                    if (!openFolderInFiles(context, od)) {
                        addMsg(false, "לא הצלחתי לפתוח את אפליקציית הקבצים")
                    }
                }
                val allOpen = toConfirm.isNotEmpty() && toConfirm.all {
                    it.type == "open_app" || it.type == "open_url" || it.type == "navigate" || it.type == "youtube"
                }
                if (allOpen && autoNow) {
                    addMsg(false, runAction(context, toConfirm[0]))
                    pending = toConfirm.drop(1)
                } else {
                    pending = toConfirm.toList()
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
 
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
 
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (SpeedyStore.load(context).isNotEmpty()) Speedy.start(context)
        while (true) {
            speedyTasks = SpeedyStore.load(context)
            delay(3000)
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
 
    fun runPending() {
        val list = pending
        if (list.isEmpty()) return
        val silent = list.filter { isSilent(it) }
        val fg = list.filter { !isSilent(it) }
        if (fg.size > 1 && !Settings.canDrawOverlays(context)) {
            addMsg(
                false,
                "כדי לפתוח כמה אפליקציות ברצף, אנדרואיד דורש ממני הרשאה אחת: \"הצגה מעל אפליקציות אחרות\". פתחתי את ההגדרה: הפעל את המתג של מאמי, חזור ואשר שוב."
            )
            askOverlay(context)
            return
        }
        pending = emptyList()
        for (a in silent) {
            addMsg(false, runAction(context, a))
        }
        fg.forEachIndexed { idx, a ->
            mainHandler.postDelayed({ addMsg(false, runAction(context, a)) }, idx * 2500L)
        }
    }
 
    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runPending()
        } else {
            addMsg(false, "בלי גישה לאנשי הקשר אני לא יכולה להתקשר או לשלוח הודעות לפי שם")
            pending = emptyList()
        }
    }
 
    fun confirmPending() {
        val list = pending
        if (list.isEmpty()) return
        val needsContacts = list.any {
            (it.type == "call" || it.type == "sms" || it.type == "whatsapp" || it.type == "speedy_hold") &&
                it.contact.isNotBlank() && !isNumber(it.contact)
        }
        if (needsContacts &&
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        ) {
            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            return
        }
        runPending()
    }
 
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, pending) {
        val last = messages.size - 1 + (if (pending.isNotEmpty()) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }
 
    val suggestions = listOf(
        "איזה מכשיר יש לי?",
        "תדליקי פנס ותנגני לי שיר שקט",
        "תחכי בשבילי בהמתנה לבזק",
        "מה מזג האוויר מחר?"
    )
 
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = SurfaceColor) {
                Column(modifier = Modifier.fillMaxHeight().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OrbDot(30.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("מאמי", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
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
        Column(modifier = Modifier.fillMaxSize().background(BgColor)) {
            val orbMode = if (listening) 1 else if (status.isNotBlank()) 2 else 0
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
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "מאמי",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (accountEmail.isNotBlank()) {
                        Text(accountEmail, color = SubColor, fontSize = 11.sp, maxLines = 1)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { newChat() },
                    contentAlignment = Alignment.Center
                ) { PlusIcon(Color.White) }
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
                    Text(
                        "ספידי עובד בשבילך (" + speedyTasks.size + ")",
                        color = TextColor,
                        fontSize = 14.sp
                    )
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
 
            val lm = localMedia
            if (lm != null) {
                LocalPlayer(uri = lm.first, title = lm.second, onClose = { localMedia = null })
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
                    MamiOrb(170.dp, orbMode)
                    Spacer(Modifier.height(18.dp))
                    Text(
                        greeting(),
                        style = TextStyle(
                            brush = Brush.linearGradient(listOf(OrbViolet, OrbRose, OrbAqua)),
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Light
                        )
                    )
                    Text(
                        "מה עושים עכשיו?",
                        color = SubColor,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Normal
                    )
                    Spacer(Modifier.height(24.dp))
                    for (s2 in suggestions) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 5.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceColor)
                                .clickable { sendUserText(s2, false) }
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Text(s2, color = TextColor, fontSize = 16.sp)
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
                                onYes = { confirmPending() },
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
                            .background(Brush.linearGradient(listOf(OrbViolet, OrbRose)))
                            .clickable {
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
 
    if (showSettings) {
        AlertDialog(
            containerColor = SurfaceColor,
            titleContentColor = Color.White,
            textContentColor = TextColor,
            onDismissRequest = { showSettings = false },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("סגור") }
            },
            title = { Text("הגדרות וזיכרון") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("חשבון", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    if (accountEmail.isBlank()) {
                        Text("מחובר כאורח. כניסה עם מייל שומרת היסטוריה וזיכרון נפרדים לכל חשבון, וגיבוי אוטומטי לתיקיית Documents/Mami.", fontSize = 13.sp)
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
                        Text("אימות בקוד במייל והתחברות עם גוגל יתווספו בעדכון הבא, כשנחבר שרת.", fontSize = 12.sp, color = SubColor)
                    } else {
                        Text(accountEmail, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            autoBackup()
                            prefs.edit().putString("account_email", "").apply()
                            accountEmail = ""
                            newChat()
                        }) { Text("התנתק") }
                    }
                    Spacer(Modifier.height(18.dp))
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
                    Spacer(Modifier.height(20.dp))
                    Text("מה מאמי זוכרת עליך", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    if (facts.isEmpty()) {
                        Text("עוד כלום. ספר לה על עצמך, או הוסף כאן.", fontSize = 13.sp)
                    }
                    for (f in facts) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(f, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(
                                "✕",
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
                    }) {
                        Text("הוסף")
                    }
                }
            }
        )
    }
 
    if (showSpeedy) {
        AlertDialog(
            containerColor = SurfaceColor,
            titleContentColor = Color.White,
            textContentColor = TextColor,
            onDismissRequest = { showSpeedy = false },
            confirmButton = {
                TextButton(onClick = { showSpeedy = false }) { Text("סגור") }
            },
            title = { Text("ספידי עובד בשבילך") },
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
