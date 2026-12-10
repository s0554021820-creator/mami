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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

// ============================================================
// חלונית עוזר תחתונה (כמו Gemini Live): נפתחת מעל האפליקציה הנוכחית,
// שקופה, מקשיבה ברצף, עונה בקול, ולא פותחת את כל מסך מאמי. נסגרת בלחיצה
// על הרקע או על ✕. פעולות שדורשות מסך/אישור - נמסרות למסך מאמי המלא.
// ============================================================
class AssistActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var alive = true

    private val uiHeard = mutableStateOf("")
    private val uiAnswer = mutableStateOf("")
    private val uiState = mutableStateOf("מקשיבה…") // סטטוס קצר למשתמש

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                try { tts?.language = Locale("he") } catch (e: Exception) {}
            }
        }
        // התאמת בהיר/כהה למצב המערכת, כדי שהחלונית תיראה כמו שאר מאמי.
        val night = (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        MamiTheme.light = !night
        setContent {
            run {
                val heard by uiHeard
                val answer by uiAnswer
                val state by uiState
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(SurfaceColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* בולע לחיצות כדי לא לסגור */ }
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("מאמי", color = AccentColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("✕", color = SubColor, fontSize = 18.sp, modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { finish() }
                                .padding(6.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        if (heard.isNotBlank()) {
                            Text(heard, color = SubColor, fontSize = 14.sp)
                            Spacer(Modifier.height(6.dp))
                        }
                        Text(
                            answer.ifBlank { state },
                            color = TextColor,
                            fontSize = 17.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "🎤 דברי שוב",
                                color = OnAccent,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AccentColor)
                                    .clickable { startListening() }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                            Text(
                                "פתח את מאמי",
                                color = AccentColor,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BubbleColor)
                                    .clickable {
                                        startActivity(Intent(this@AssistActivity, MainActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                                        finish()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            )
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
        uiState.value = "מקשיבה…"
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            uiState.value = "זיהוי קולי לא זמין במכשיר הזה"
            return
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { uiState.value = "מקשיבה…" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { uiState.value = "חושבת…" }
            override fun onError(error: Int) {
                uiState.value = "לא שמעתי. אפשר ללחוץ \"דברי שוב\"."
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (text.isBlank()) {
                    uiState.value = "לא הבנתי. אפשר ללחוץ \"דברי שוב\"."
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try { r.startListening(intent) } catch (e: Exception) { uiState.value = "לא הצלחתי להפעיל את המיקרופון" }
    }

    private fun answer(text: String) {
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
        val engineOrder = prefs.getString("engine_order", "claude,nvidia,groq") ?: "claude,nvidia,groq"
        Thread {
            val raw = askAI(emptyList(), text, key, facts, device, "", engine, claudeKey, claudeModel, nvidiaKey, nvidiaModel, engineOrder)
            val parsed = parseReply(raw)
            handler.post {
                uiAnswer.value = parsed.say
                speak(parsed.say)
                routeActions(parsed.actions)
            }
        }.start()
    }

    // פעולות בטוחות/אוטומטיות רצות כאן ברקע; כל השאר נמסר למסך מאמי המלא.
    private fun routeActions(actions: List<MamiAction>) {
        if (actions.isEmpty()) return
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val safe = ArrayList<MamiAction>()
        val handoff = ArrayList<MamiAction>()
        for (a in actions.take(8)) {
            if (isBackground(a) && wakeAutoApproved(prefs, a)) safe.add(a) else handoff.add(a)
        }
        for (a in safe) {
            try {
                val r = runAction(this, a)
                logAction(prefs, describe(a) + " -> " + r)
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
        try { tts?.speak(s, TextToSpeech.QUEUE_FLUSH, null, "mami_assist") } catch (e: Exception) {}
    }

    override fun onDestroy() {
        alive = false
        try { recognizer?.destroy() } catch (e: Exception) {}
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) {}
        super.onDestroy()
    }
}
