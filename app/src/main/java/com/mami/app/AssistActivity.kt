package com.mami.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

// ============================================================
// חלונית עוזר תחתונה חיה (כמו Gemini Live): נפתחת מעל האפליקציה הנוכחית,
// מקשיבה ברצף, עונה בקול, מאפשרת גם הקלדה, ויכולה "לראות" את המסך שמתחתיה
// דרך שירות הנגישות. נסגרת בלחיצה על הרקע או על ✕. פעולות שדורשות מסך/אישור
// נמסרות למסך מאמי המלא.
// ============================================================
class AssistActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var alive = true

    private val uiHeard = mutableStateOf("")
    private val uiAnswer = mutableStateOf("")
    private val uiState = mutableStateOf("מקשיבה…")
    private val uiListening = mutableStateOf(false)
    private val uiThinking = mutableStateOf(false)
    private val uiScreenSeen = mutableStateOf(false)
    // כשמצלמים את המסך לראייה ויזואלית מסתירים לרגע את החלונית כדי שלא תופיע בצילום.
    private val uiHidden = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MamiLog.installCrashHandler(this)
        applyLang(getSharedPreferences("mami_prefs", Context.MODE_PRIVATE))
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                try { tts?.language = localeForLang(activeLangCode()) } catch (e: Exception) {}
            }
        }
        // עוקב אחרי ערכת הנושא השמורה של מאמי (ברירת מחדל: כהה), כמו במסך הראשי.
        MamiTheme.light = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
            .getBoolean("theme_light", false)

        setContent {
            val heard by uiHeard
            val answer by uiAnswer
            val state by uiState
            val listening by uiListening
            val thinking by uiThinking
            val screenSeen by uiScreenSeen
            val hidden by uiHidden
            var input by remember { mutableStateOf("") }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { finish() },
                contentAlignment = Alignment.BottomCenter
            ) {
                if (!hidden)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(SurfaceColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* בולע לחיצות */ }
                        .padding(20.dp)
                ) {
                    // כותרת: נקודת מאמי + שם, ו-✕
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MamiOrb(26.dp, 0)
                            Spacer(Modifier.width(8.dp))
                            Text("מאמי", color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                        CloseIcon(SubColor, modifier = Modifier
                            .clip(CircleShape)
                            .clickable { finish() }
                            .padding(8.dp))
                    }

                    Spacer(Modifier.height(14.dp))

                    // אזור השיחה
                    if (heard.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(BubbleColor)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) { Text(heard, color = SubColor, fontSize = 14.sp) }
                        Spacer(Modifier.height(10.dp))
                    }

                    when {
                        listening -> LiveDots("מקשיבה")
                        thinking -> LiveDots("חושבת")
                        else -> Text(
                            answer.ifBlank { state },
                            color = TextColor,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightInSafe()
                                .verticalScroll(rememberScrollState())
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    // שורת קלט (הקלדה) בסגנון Gemini: שדה + מיקרופון + שליחה
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(BubbleColor)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable { startListening() },
                            contentAlignment = Alignment.Center
                        ) { MicIcon(SubColor) }
                        Box(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            if (input.isBlank()) {
                                Text("כתבי או דברי אל מאמי…", color = SubColor, fontSize = 15.sp)
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = { input = it },
                                singleLine = true,
                                textStyle = TextStyle(color = TextColor, fontSize = 15.sp),
                                cursorBrush = Brush.linearGradient(listOf(AccentColor, AccentColor)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    val t = input.trim(); input = ""
                                    if (t.isNotBlank()) { uiHeard.value = t; answer(t) }
                                }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val canSend = input.isNotBlank()
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (canSend) AccentColor else lerpColor(AccentColor, SurfaceColor, 0.55f))
                                .clickable {
                                    val t = input.trim(); input = ""
                                    if (t.isNotBlank()) { uiHeard.value = t; answer(t) }
                                },
                            contentAlignment = Alignment.Center
                        ) { SendIcon(OnAccent) }
                    }

                    Spacer(Modifier.height(12.dp))

                    // צ'יפים: ראיית מסך + סיכום דף + תרגום דף + פתיחת מאמי (נגללים לרוחב)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Chip(if (screenSeen) "רואה את המסך" else "ראי מסך", screenSeen) { seeScreen() }
                        Chip("📸 ראייה", false) { seeScreenVisually(input) }
                        Chip("סכם דף", false) {
                            screenThen("סכמי בקצרה ובנקודות ברורות את תוכן הדף שמוצג במסך.", "👁 מסכמת את הדף")
                        }
                        Chip("תרגם דף", false) {
                            val lang = deviceLanguageName()
                            screenThen("תרגמי את תוכן הדף שמוצג במסך לשפה: " + lang + ". החזירי רק את התרגום, בצורה מסודרת.", "👁 מתרגמת את הדף ל" + lang)
                        }
                        Chip("פתח את מאמי", false) {
                            startActivity(Intent(this@AssistActivity, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                            finish()
                        }
                    }
                }
            }
        }
        startListening()
    }

    private fun startListening() {
        if (!alive) return
        uiAnswer.value = ""
        uiThinking.value = false
        uiState.value = "מקשיבה…"
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            uiListening.value = false
            uiState.value = "זיהוי קולי לא זמין כאן — אפשר להקליד למטה"
            return
        }
        uiListening.value = true
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { uiListening.value = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { uiListening.value = false; uiThinking.value = true }
            override fun onError(error: Int) {
                uiListening.value = false
                uiThinking.value = false
                uiState.value = "לא שמעתי — אפשר ללחוץ 🎤 או להקליד"
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (text.isBlank()) {
                    uiListening.value = false; uiThinking.value = false
                    uiState.value = "לא הבנתי — אפשר ללחוץ 🎤 או להקליד"
                    return
                }
                uiHeard.value = text
                answer(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!p.isNullOrBlank()) uiHeard.value = p
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechTag(activeLangCode()))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try { r.startListening(intent) } catch (e: Exception) {
            uiListening.value = false
            uiState.value = "לא הצלחתי להפעיל את המיקרופון — אפשר להקליד"
        }
    }

    // "ראי מסך": קולט את תוכן המסך שמתחת לחלונית דרך שירות הנגישות.
    private fun seeScreen() {
        val svc = MamiAccessibilityService.instance
        if (svc == null) {
            uiAnswer.value = "כדי שאוכל לראות את המסך צריך להפעיל את שירות הנגישות של מאמי (הגדרות → נגישות → מאמי)."
            return
        }
        val screen = svc.snapshotScreenText()
        if (screen.isBlank()) {
            uiAnswer.value = "לא הצלחתי לקרוא כלום מהמסך כרגע. נסי לפתוח את מאמי מעל מסך עם תוכן."
            return
        }
        uiScreenSeen.value = true
        uiHeard.value = "👁 קראתי את המסך"
        answer("עזרי לי לגבי מה שמוצג במסך", screen)
    }

    // קורא את המסך דרך שירות הנגישות ואז שולח בקשה כלשהי (סיכום/תרגום) על התוכן.
    private fun screenThen(request: String, heardLabel: String) {
        val svc = MamiAccessibilityService.instance
        if (svc == null) {
            uiAnswer.value = "כדי לקרוא את הדף צריך להפעיל את שירות הנגישות של מאמי (הגדרות → נגישות → מאמי)."
            return
        }
        val screen = svc.snapshotScreenText()
        if (screen.isBlank()) {
            uiAnswer.value = "לא הצלחתי לקרוא כלום מהדף כרגע. נסי מעל מסך עם תוכן."
            return
        }
        uiScreenSeen.value = true
        uiHeard.value = heardLabel
        answer(request, screen)
    }

    // ראייה ויזואלית אמיתית: מסתיר את החלונית, מצלם את המסך שמאחוריה, ושולח את
    // התמונה למודל ראייה כדי שמאמי ממש "תראה" (כפתורים, תמונות, פריסה), לא רק טקסט.
    private fun seeScreenVisually(question: String) {
        val svc = MamiAccessibilityService.instance
        if (svc == null) {
            uiAnswer.value = "כדי שאראה את המסך צריך להפעיל את שירות הנגישות של מאמי (הגדרות → נגישות → מאמי)."
            return
        }
        if (android.os.Build.VERSION.SDK_INT < 30) {
            uiAnswer.value = "ראייה ויזואלית של המסך דורשת אנדרואיד 11 ומעלה. אפשר להשתמש ב\"ראי מסך\" (קריאת טקסט)."
            return
        }
        uiListening.value = false
        uiThinking.value = false
        uiHidden.value = true   // מסתירים את החלונית כדי שלא תופיע בצילום
        handler.postDelayed({
            svc.captureScreenshotBase64 { b64 ->
                handler.post {
                    uiHidden.value = false
                    if (b64.isNullOrBlank()) {
                        uiAnswer.value = "לא הצלחתי לצלם את המסך. נסי שוב."
                        return@post
                    }
                    uiScreenSeen.value = true
                    uiHeard.value = "📸 צילמתי את המסך"
                    answerVision(question.ifBlank { "תארי מה רואים על המסך ועזרי לי לגביו." }, b64)
                }
            }
        }, 450)
    }

    private fun answerVision(text: String, imageB64: String) {
        uiThinking.value = true
        uiState.value = "חושבת…"
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val url = effectiveServerUrl(prefs)
        val token = effectiveServerToken(prefs)
        val dev = stableDeviceId(prefs)
        Thread {
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content",
                    "את מאמי, עוזרת אישית בעברית. קיבלת צילום מסך של המכשיר. תארי בקצרה וברור " +
                    "מה רואים ועני על בקשת המשתמש לגביו, בעברית טבעית. בלי JSON ובלי אימוג'ים."))
                .put(JSONObject().put("role", "user").put("content", text))
            val raw = serverChat(url, token, messages, maxTokens = 600, deviceId = dev, imageB64 = imageB64)
            handler.post {
                uiThinking.value = false
                if (raw.isNullOrBlank()) {
                    uiAnswer.value = "לא הצלחתי לנתח את המסך" +
                        (if (lastServerError.isNotBlank()) " (" + lastServerError + ")" else "") + "."
                    return@post
                }
                val say = raw.trim()
                uiAnswer.value = say
                speak(say)
            }
        }.start()
    }

    // שם השפה המוגדרת במכשיר (למשל "עברית", "אנגלית") לשימוש בבקשת התרגום.
    private fun deviceLanguageName(): String {
        return try {
            val loc = resources.configuration.locales[0]
            loc.getDisplayLanguage(Locale("he")).ifBlank { loc.getDisplayLanguage(loc) }
        } catch (e: Exception) { "עברית" }
    }

    private fun answer(text: String, screenContext: String = "") {
        uiListening.value = false
        uiThinking.value = true
        uiState.value = "חושבת…"
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val key = loadApiKey(prefs)
        val facts = loadFacts(prefs)
        val device = deviceInfo(this)
        val engine = prefs.getString("ai_engine", "claude") ?: "claude"
        val claudeKey = loadApiKey(prefs, "claude_api_key")
        val claudeModel = prefs.getString("claude_model", CLAUDE_HAIKU_MODEL) ?: CLAUDE_HAIKU_MODEL
        val nvidiaKey = loadApiKey(prefs, "nvidia_api_key")
        val nvidiaModel = prefs.getString("nvidia_model", NVIDIA_DEFAULT_MODEL) ?: NVIDIA_DEFAULT_MODEL
        val engineOrder = prefs.getString("engine_order", "groq,claude,nvidia") ?: "groq,claude,nvidia"
        val serverUrl = effectiveServerUrl(prefs)
        val serverToken = effectiveServerToken(prefs)
        val question = if (screenContext.isBlank()) text
            else "תוכן המסך שהמשתמש רואה כרגע:\n\"\"\"\n" + screenContext + "\n\"\"\"\n\nהבקשה: " + text
        Thread {
            val raw = askAI(emptyList(), question, key, facts, device, "", engine, claudeKey, claudeModel, nvidiaKey, nvidiaModel, engineOrder, serverUrl, serverToken)
            val parsed = parseReply(raw)
            handler.post {
                uiThinking.value = false
                uiAnswer.value = parsed.say
                speak(parsed.say)
                routeActions(parsed.actions)
            }
        }.start()
    }

    // פעולות מסך "בטוחות" שאפשר להריץ ישירות מחלונית העוזר, בלי לפתוח את מאמי המלאה:
    // קריאת מסך, סימון איפה ללחוץ, וניווט בסיסי. כך מאמי "רואה הכל" ומסמנת לך על המסך
    // האמיתי שמאחוריה, במקום להיפתח כל שנייה.
    private val overlayScreenActions = setOf(
        "screen_read", "highlight", "last_tap", "screen_wait",
        "screen_scroll", "screen_scroll_back", "screen_back", "screen_home", "screen_recents",
        "screen_tap", "screen_type", "screen_long_press"
    )

    private fun routeActions(actions: List<MamiAction>) {
        if (actions.isEmpty()) return
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val safe = ArrayList<MamiAction>()
        val handoff = ArrayList<MamiAction>()
        for (a in actions.take(12)) {
            when {
                // פעולות מסך - מריצים אותן כאן, מעל האפליקציה שמאחור, בלי לפתוח את מאמי
                a.type in overlayScreenActions -> safe.add(a)
                isBackground(a) && wakeAutoApproved(prefs, a) -> safe.add(a)
                else -> handoff.add(a)
            }
        }
        for (a in safe) {
            try {
                val r = runAction(this, a)
                logAction(prefs, describe(a) + " -> " + r)
                // פעולות מסך - מציגים את התוצאה בחלונית (למשל מה נקרא מהמסך, או שסומן)
                if (a.type in overlayScreenActions && r.isNotBlank()) {
                    uiAnswer.value = r
                    speak(r)
                }
            } catch (e: Exception) {
            }
        }
        if (handoff.isNotEmpty()) {
            val email = prefs.getString("account_email", "") ?: ""
            val dataPrefs = if (email.isBlank()) prefs
                else getSharedPreferences("mami_u_" + email.lowercase().filter { it.isLetterOrDigit() }, Context.MODE_PRIVATE)
            queueActions(dataPrefs, handoff)
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
        }
    }

    private fun speak(s: String) {
        if (!ttsReady || s.isBlank()) return
        try { tts?.speak(cleanForSpeech(s), TextToSpeech.QUEUE_FLUSH, null, "mami_assist") } catch (e: Exception) {}
    }

    override fun onDestroy() {
        alive = false
        try { recognizer?.destroy() } catch (e: Exception) {}
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) {}
        super.onDestroy()
    }
}

// נקודות "חי" מונפשות ליד סטטוס מקשיבה/חושבת
@androidx.compose.runtime.Composable
private fun LiveDots(label: String) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(10.dp))
        for (i in 0..2) {
            val a by transition.animateFloat(
                initialValue = 0.25f, targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = i * 180), repeatMode = RepeatMode.Reverse
                ), label = "dot$i"
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .alpha(a)
                    .background(AccentColor)
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (active) OnAccent else AccentColor,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) AccentColor else BubbleColor)
            .border(1.dp, if (active) AccentColor else lerpColor(AccentColor, SurfaceColor, 0.6f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

private fun lerpColor(a: Color, b: Color, t: Float): Color =
    androidx.compose.ui.graphics.lerp(a, b, t)

// מגביל גובה אזור התשובה כדי שהחלונית לא תתפוס את כל המסך.
private fun Modifier.heightInSafe(): Modifier = this.heightIn(min = 28.dp, max = 220.dp)
