package com.mami.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import ai.picovoice.porcupine.Porcupine
import ai.picovoice.porcupine.PorcupineManager
import org.json.JSONArray
import java.util.Locale

// ממפה שם מילת הפעלה שנשמר בהגדרות למילה המובנית של Porcupine.
fun builtInKeyword(name: String): Porcupine.BuiltInKeyword = when (name.trim().lowercase()) {
    "computer" -> Porcupine.BuiltInKeyword.COMPUTER
    "bumblebee" -> Porcupine.BuiltInKeyword.BUMBLEBEE
    "picovoice" -> Porcupine.BuiltInKeyword.PICOVOICE
    "alexa" -> Porcupine.BuiltInKeyword.ALEXA
    else -> Porcupine.BuiltInKeyword.JARVIS
}

const val CH_WAKE = "mami_wake"
const val WAKE_PENDING_PREF = "wake_pending_actions"
const val DEFAULT_WAKE_PHRASE = "היי מאמי"

// --- התאמה גמישה (fuzzy) למילת ההפעלה ---
// זיהוי הקול של אנדרואיד לא תמיד מתעתק "היי מאמי" מדויק (למשל "הי מאמי", "איי מאמי",
// "היי אמי"), אז בודקים גם קרבה בין מילים ולא רק התאמה מדויקת, ובודקים את כל
// החלופות שהמנוע מחזיר (EXTRA_MAX_RESULTS) ולא רק את הניחוש הראשון.
fun levenshtein(a: String, b: String): Int {
    val dp = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) dp[i][0] = i
    for (j in 0..b.length) dp[0][j] = j
    for (i in 1..a.length) {
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
        }
    }
    return dp[a.length][b.length]
}

fun normalizeHe(s: String): String {
    val noNiqqud = s.filter { it.code !in 0x0591..0x05C7 }
    return noNiqqud.replace(Regex("[^\\p{IsHebrew}\\s]"), " ").replace(Regex("\\s+"), " ").trim()
}

// מחפש את מילת ההפעלה בתוך הטקסט, בלי צורך בהתאמה מדויקת אות-באות.
// מחזיר את מספר התווים (בטקסט המנורמל) מיד אחרי המילים שהתאימו, או -1 אם לא נמצא.
fun findWakeMatch(text: String, phrase: String): Int {
    val words = normalizeHe(text).split(" ").filter { it.isNotBlank() }
    val phraseWords = normalizeHe(phrase).split(" ").filter { it.isNotBlank() }
    if (phraseWords.isEmpty() || words.isEmpty() || words.size < phraseWords.size) return -1
    for (start in 0..(words.size - phraseWords.size)) {
        var ok = true
        for (k in phraseWords.indices) {
            val w = words[start + k]
            val p = phraseWords[k]
            val maxDist = if (p.length <= 3) 1 else 2
            if (levenshtein(w, p) > maxDist) {
                ok = false
                break
            }
        }
        if (ok) return words.subList(0, start + phraseWords.size).joinToString(" ").length
    }
    // נפילה-לאחור: אם המשפט המלא לא התאים (למשל ה"היי" נבלע), מספיק שזוהה *השם*
    // (המילה האחרונה בביטוי, בד"כ "מאמי") כמעט במדויק. דורש התאמה הדוקה (מרחק 1)
    // כדי לא להיתפס סתם באמצע דיבור.
    if (phraseWords.size >= 2) {
        val name = phraseWords.last()
        if (name.length >= 3) {
            for (i in words.indices) {
                if (levenshtein(words[i], name) <= 1) {
                    return words.subList(0, i + 1).joinToString(" ").length
                }
            }
        }
    }
    return -1
}

fun wakeAutoApproved(prefs: SharedPreferences, a: MamiAction): Boolean {
    if (Hitl.mustApprove(a)) return false
    if (isAuto(a)) return true
    val k = autoKeyOf(a)
    return k.isNotEmpty() && prefs.getBoolean("auto_" + k, autoDefaults[k] ?: false)
}

fun wakeActionsToJson(list: List<MamiAction>): String {
    val arr = JSONArray()
    for (a in list) arr.put(actionToJson(a))
    return arr.toString()
}

fun wakeActionsFromJson(s: String): List<MamiAction> {
    val out = ArrayList<MamiAction>()
    try {
        val arr = JSONArray(s)
        for (i in 0 until arr.length()) {
            val a = toAction(arr.optJSONObject(i))
            if (a != null) out.add(a)
        }
    } catch (e: Exception) {
    }
    return out
}

class WakeApproveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(intent.getIntExtra("notif_id", 9100))
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        if (intent.getBooleanExtra("approve", false)) {
            val json = prefs.getString(WAKE_PENDING_PREF, "") ?: ""
            prefs.edit().remove(WAKE_PENDING_PREF).apply()
            val list = wakeActionsFromJson(json)
            for (a in list) {
                val r = runAction(context, a)
                logAction(prefs, describe(a) + " -> " + r)
            }
        } else {
            prefs.edit().remove(WAKE_PENDING_PREF).apply()
        }
    }
}

// מילת ההפעלה לא משתמשת בשירות חיצוני: מאמי מקשיבה ברקע עם זיהוי הקול הרגיל
// של אנדרואיד (בעברית), ובודקת אם מה שנאמר מתחיל (או מכיל) את מילת ההפעלה.
// ברגע שזיהתה אותה, היא ממשיכה לבצע את שאר המשפט כפקודה. אין צורך בחשבון
// או במפתח חיצוני כלשהו - המחיר הוא קצת יותר סוללה, כי ההאזנה פעילה כל הזמן.
class WakeWordService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var running = false

    // מנוע Porcupine (אם המשתמש הפעיל אותו ויש מפתח). כשהוא פעיל - הוא זה
    // שמקשיב כל הזמן למילת ההפעלה (אמין ואופליין), ורק אחרי זיהוי מריצים
    // את זיהוי הדיבור הרגיל לרגע כדי לקלוט את הפקודה עצמה.
    private var porcupine: PorcupineManager? = null
    private var usePorcupine = false

    // TTS: כדי שמאמי *תענה בקול* כשמדברים אליה דרך מילת ההשכמה (שיחה אמיתית בלי ידיים).
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    // "שיחה רציפה": אחרי שמאמי עונה, היא מקשיבה עוד רגע לשאלת המשך *בלי* מילת הפעלה.
    // תחום ל-2 סבבים כדי לא להיתקע בלולאה או לרסק סוללה; מתאפס בכל הפעלה חדשה.
    private var followupDepth = 0
    private var toneGen: ToneGenerator? = null

    // הגנות יציבות: 'listening' מונע הפעלה כפולה של ההאזנה (הסיבה המרכזית
    // ל-ERROR_RECOGNIZER_BUSY ולולאות שמרסקות סוללה); 'consecutiveErrors' מאט
    // בהדרגה (backoff) כשיש שגיאות רצופות; ו-watchdog מרענן בכוח אם המנוע נתקע
    // ומפסיק לדווח בלי להודיע - תקלה נפוצה בהאזנה-תמידית של אנדרואיד.
    private var listening = false
    private var consecutiveErrors = 0
    private var lastActivityAt = 0L
    private val restartRunnable = Runnable { startListenLoop() }
    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            if (MicGate.busy) { mainHandler.postDelayed(this, 8000L); return }
            if (System.currentTimeMillis() - lastActivityAt > 15000L) {
                listening = false
                try { recognizer?.cancel() } catch (e: Exception) {}
                scheduleRestart(200L)
            }
            mainHandler.postDelayed(this, 8000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // אם המערכת הורגת את השירות (למשל בלחץ זיכרון), שתחזיר אותו לחיים.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    // החלונית או הצ'אט מקשיבים עכשיו: משחררים להם את המיקרופון.
    fun pauseForForeground() {
        mainHandler.removeCallbacks(restartRunnable)
        listening = false
        try { recognizer?.cancel() } catch (e: Exception) {}
        try { porcupine?.stop() } catch (e: Exception) {}
        try { tts?.stop() } catch (e: Exception) {}
    }

    fun resumeAfterForeground() {
        consecutiveErrors = 0
        lastActivityAt = System.currentTimeMillis()
        resumeWake(700L)
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!running) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    // 400ms, 800ms, 1600ms... עד תקרה של 6 שניות, לפי מספר השגיאות הרצופות.
    private fun backoffDelay(): Long = minOf(400L * (1L shl minOf(consecutiveErrors, 4)), 6000L)

    override fun onCreate() {
        super.onCreate()
        MamiLog.installCrashHandler(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_WAKE, "מילת הפעלה של מאמי", NotificationManager.IMPORTANCE_LOW))
        val notif = Notification.Builder(this, CH_WAKE)
            .setContentTitle("מאמי מקשיבה למילת ההפעלה")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(9099, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(9099, notif)
        }
        running = true
        MicGate.wakeService = this
        lastActivityAt = System.currentTimeMillis()

        // מנוע הדיבור (תשובות בקול). נטען פעם אחת; אם נכשל - פשוט לא מדברים בקול.
        try {
            tts = TextToSpeech(applicationContext) { st ->
                if (st == TextToSpeech.SUCCESS) {
                    try { tts?.language = localeForLang(activeLangCode()) } catch (e: Exception) {}
                    ttsReady = true
                }
            }
        } catch (e: Exception) { ttsReady = false }
        try { toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 70) } catch (e: Exception) {}

        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        applyLang(prefs)
        val pvKey = loadApiKey(prefs, "picovoice_key").trim()
        usePorcupine = prefs.getBoolean("wake_engine_porcupine", false) && pvKey.isNotBlank()
        if (usePorcupine) {
            startPorcupine(prefs, pvKey)
        } else {
            startListenLoop()
            mainHandler.postDelayed(watchdogRunnable, 8000L)
        }
    }

    // מפעיל את מנוע Porcupine. אם משהו נכשל (מפתח שגוי וכו') - מסביר למה
    // בהתראה, ונופל חזרה למנוע הרגיל, במקום פשוט להשאיר את המשתמש בלי כלום.
    private fun startPorcupine(prefs: SharedPreferences, key: String) {
        val kw = builtInKeyword(prefs.getString("wake_keyword", "jarvis") ?: "jarvis")
        try {
            porcupine = PorcupineManager.Builder()
                .setAccessKey(key)
                .setKeyword(kw)
                .setSensitivity(0.6f)
                .build(applicationContext) { _ ->
                    mainHandler.post { onPorcupineWake() }
                }
            porcupine?.start()
        } catch (e: Exception) {
            usePorcupine = false
            try { porcupine?.delete() } catch (e2: Exception) {}
            porcupine = null
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(
                9097,
                Notification.Builder(this, CH_WAKE)
                    .setContentTitle("מנוע מילת ההפעלה האמין לא נטען")
                    .setContentText("בודק את המפתח של Picovoice. בינתיים חזרתי למנוע הרגיל. (" + (e.message ?: "שגיאה") + ")")
                    .setStyle(Notification.BigTextStyle().bigText("לא הצלחתי להפעיל את Porcupine: " + (e.message ?: "שגיאה לא ידועה") + ".\nבדוק שהמפתח של Picovoice נכון בהגדרות ← קול ומילת הפעלה. בינתיים מאמי חזרה למנוע הזיהוי הרגיל."))
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setAutoCancel(true)
                    .build()
            )
            startListenLoop()
            mainHandler.postDelayed(watchdogRunnable, 8000L)
        }
    }

    // זוהתה מילת ההפעלה ב-Porcupine: משחררים את המיקרופון ממנו, קולטים את
    // הפקודה עצמה עם הזיהוי הרגיל, ואז חוזרים להקשיב ב-Porcupine.
    private fun onPorcupineWake() {
        if (!running) return
        try { porcupine?.stop() } catch (e: Exception) {}
        onWakeDetected()
        listenForCommand()
    }

    // חוזר להקשיב למילת ההפעלה אחרי שקלטנו פקודה (או שהיא נכשלה).
    private fun resumeWake(delayMs: Long) {
        if (!running) return
        if (usePorcupine) {
            mainHandler.postDelayed({
                if (running && usePorcupine && !MicGate.busy) {
                    try { porcupine?.start() } catch (e: Exception) {}
                }
            }, maxOf(delayMs, 300L))
        } else {
            scheduleRestart(delayMs)
        }
    }

    private fun wakePhrase(): String {
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        return (prefs.getString("wake_phrase", DEFAULT_WAKE_PHRASE) ?: DEFAULT_WAKE_PHRASE)
            .trim().ifBlank { DEFAULT_WAKE_PHRASE }
    }

    private fun startListenLoop() {
        if (!running || listening || MicGate.busy) return
        mainHandler.removeCallbacks(restartRunnable)
        if (!SpeechEngine.available(this)) {
            stopSelfWithMessage("זיהוי קולי לא זמין במכשיר הזה")
            return
        }
        val r = recognizer ?: SpeechEngine.create(this)?.also { recognizer = it } ?: return
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { lastActivityAt = System.currentTimeMillis() }
            override fun onBeginningOfSpeech() { lastActivityAt = System.currentTimeMillis() }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { lastActivityAt = System.currentTimeMillis() }
            override fun onError(error: Int) {
                // שקט/טיימאאוט/"לא הובן" הם חלק נורמלי מהלולאה. מקשיבים שוב עם
                // השהיה הולכת וגדלה כדי לא לרסק סוללה, ו-BUSY מטופל בביטול מפורש.
                listening = false
                lastActivityAt = System.currentTimeMillis()
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    try { recognizer?.cancel() } catch (e: Exception) {}
                }
                consecutiveErrors++
                scheduleRestart(backoffDelay())
            }
            override fun onResults(results: Bundle?) {
                listening = false
                lastActivityAt = System.currentTimeMillis()
                consecutiveErrors = 0
                val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: ArrayList()
                val phrase = wakePhrase()
                var bestText: String? = null
                var bestIdx = -1
                for (c in candidates) {
                    val m = findWakeMatch(c, phrase)
                    if (m >= 0) {
                        bestText = normalizeHe(c)
                        bestIdx = m
                        break
                    }
                }
                if (bestText == null) {
                    scheduleRestart(250L)
                    return
                }
                onWakeDetected()
                val rest = bestText.substring(bestIdx).trim(':', ',', ' ', '.', '،')
                if (rest.isNotBlank()) {
                    handleCommand(rest)
                } else {
                    listenForCommand()
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechTag(activeLangCode()))
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
        }
        try {
            listening = true
            lastActivityAt = System.currentTimeMillis()
            r.startListening(intent)
        } catch (e: Exception) {
            listening = false
            consecutiveErrors++
            scheduleRestart(backoffDelay())
        }
    }

    private fun stopSelfWithMessage(reason: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(
            9098,
            Notification.Builder(this, CH_WAKE)
                .setContentTitle("מילת ההפעלה לא פעילה")
                .setContentText(reason)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .build()
        )
        stopSelf()
    }

    private fun listenForCommand() {
        if (!running || MicGate.busy) return
        listening = false
        val r = recognizer ?: SpeechEngine.create(this)?.also { recognizer = it } ?: return
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { lastActivityAt = System.currentTimeMillis() }
            override fun onBeginningOfSpeech() { lastActivityAt = System.currentTimeMillis() }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { lastActivityAt = System.currentTimeMillis() }
            override fun onError(error: Int) {
                listening = false
                lastActivityAt = System.currentTimeMillis()
                resumeWake(backoffDelay())
            }
            override fun onResults(results: Bundle?) {
                listening = false
                lastActivityAt = System.currentTimeMillis()
                consecutiveErrors = 0
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (text.isNotBlank()) handleCommand(text) else resumeWake(800L)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechTag(activeLangCode()))
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        try {
            listening = true
            lastActivityAt = System.currentTimeMillis()
            r.startListening(intent)
        } catch (e: Exception) {
            listening = false
            scheduleRestart(backoffDelay())
        }
    }

    // צליל קצר + רטט ברגע שמילת ההשכמה זוהתה, כדי שהמשתמש *ידע* שמאמי הקשיבה
    // ועכשיו הזמן לומר את הפקודה (כמו ה"דינג" של עוזר קולי). הכל על המכשיר, בחינם.
    private fun playWakeCue() {
        try { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 150) } catch (e: Exception) {}
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= 26) {
                    v?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION") v?.vibrate(60)
                }
            }
        } catch (e: Exception) {}
    }

    // כל פתיחת "שיחה" חדשה (זוהתה מילת השכמה) מאפסת את מונה ההמשך.
    private fun onWakeDetected() {
        followupDepth = 0
        playWakeCue()
    }

    // משמיעה בקול את תשובת מאמי, ואחרי שסיימה לדבר - עוברת לשיחת-המשך או חוזרת להקשיב.
    private fun speakAndThen(textToSay: String) {
        val t = tts
        if (t == null || !ttsReady || textToSay.isBlank()) { afterSpeak(); return }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { mainHandler.post { afterSpeak() } }
            @Deprecated("deprecated in API") override fun onError(utteranceId: String?) { mainHandler.post { afterSpeak() } }
            override fun onError(utteranceId: String?, errorCode: Int) { mainHandler.post { afterSpeak() } }
        })
        try {
            t.speak(cleanForSpeech(textToSay).take(400), TextToSpeech.QUEUE_FLUSH, null, "mami_wake")
        } catch (e: Exception) { afterSpeak() }
    }

    // אחרי שמאמי דיברה: אם "שיחה רציפה" פעילה ולא חרגנו - מקשיבים לשאלת המשך בלי
    // מילת הפעלה; אחרת חוזרים להקשין למילת ההשכמה.
    private fun afterSpeak() {
        if (!running) return
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val followup = prefs.getBoolean("wake_followup", true)
        if (followup && followupDepth < 2) {
            followupDepth++
            mainHandler.postDelayed({ if (running) { try { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 90) } catch (e: Exception) {}; listenForCommand() } }, 350L)
        } else {
            followupDepth = 0
            resumeWake(800L)
        }
    }

    private fun handleCommand(text: String) {
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val key = loadApiKey(prefs)
        val facts = loadFacts(prefs)
        val device = deviceInfo(this)
        val engine = prefs.getString("ai_engine", "groq") ?: "groq"
        val claudeKey = loadApiKey(prefs, "claude_api_key")
        val claudeModel = prefs.getString("claude_model", CLAUDE_HAIKU_MODEL) ?: CLAUDE_HAIKU_MODEL
        val nvidiaKey = loadApiKey(prefs, "nvidia_api_key")
        val nvidiaModel = prefs.getString("nvidia_model", NVIDIA_DEFAULT_MODEL) ?: NVIDIA_DEFAULT_MODEL
        val engineOrder = prefs.getString("engine_order", "groq,claude,nvidia") ?: "groq,claude,nvidia"
        // מעבירים את כתובת השרת והטוקן (כמו במסלול הרגיל), כדי שמילת ההפעלה תדבר עם
        // שרת מאמי. בלי זה היא דילגה על השרת וניסתה מנוע מקומי בלי מפתח ("חסר מפתח").
        val serverUrl = effectiveServerUrl(prefs)
        val serverToken = effectiveServerToken(prefs)
        val serverDeviceId = stableDeviceId(prefs)
        Thread {
            val raw = askAI(emptyList(), text, key, facts, device, "", engine, claudeKey, claudeModel, nvidiaKey, nvidiaModel, engineOrder, serverUrl, serverToken, serverDeviceId)
            val parsed = parseReply(raw)
            mainHandler.post {
                // פעולות שצריכות מסך (מזג אוויר, חיפוש, יוטיוב, צפייה בקבצים וכו')
                // לא רצות ברקע - הן נכנסות לתור ומאמי נפתחת ומבצעת+מציגה אותן.
                // כל השאר רץ ברקע: אוטומטי אם מאושר מראש, אחרת התראת אישור.
                val needScreen = setOf(
                    "weather", "search", "youtube_summary", "youtube_latest", "news", "tiktok", "whatsapp_open", "social_profile", "play_youtube", "find_file", "list_folder", "open_file",
                    "open_folder", "search_content", "play_folder", "search_photos", "image", "image_ref",
                    "edit_image", "translate_image", "identify", "solve_photo", "scan_qr", "colors_from_image", "scan_to_pdf",
                    "shop_photo", "ask_document", "transcribe", "deep_think", "text_to_audio", "merge_pdf",
                    "record_audio", "find_contact", "backup_contacts", "translate", "summarize_text", "rewrite", "code_lab",
                    "rename_file", "copy_file", "move_file", "delete_file", "send_file", "save_code",
                    "extract_text", "make_slides", "export_slides", "video_trim", "video_merge", "create_video", "calc",
                    "drive_search", "drive_read", "drive_save", "google_doc", "calendar_list", "calendar_day", "gmail_recent", "gmail_read",
                    "summarize", "forget", "read_aloud", "compass", "noise_meter", "deep_research", "stock_quote",
                    "market_news", "social_stocks", "crypto_quote",
                    "level", "where_am_i", "speed_test",
                    "clone_site", "build_site", "make_game", "make_animation",
                    "make_graphic", "build_3d", "location_reminder_add", "location_reminder_remove", "location_reminder_list",
                    "schedule_action_add", "schedule_action_remove", "schedule_action_list"
                )
                val toRun = ArrayList<MamiAction>()
                val toOpen = ArrayList<MamiAction>()
                for (act in parsed.actions.take(12)) {
                    if (act.type in needScreen) toOpen.add(act) else toRun.add(act)
                }
                val needsApproval = toRun.isNotEmpty() && !toRun.all { wakeAutoApproved(prefs, it) }
                if (toRun.isNotEmpty()) {
                    if (!needsApproval) {
                        for (a in toRun) {
                            val r = runAction(this, a)
                            logAction(prefs, describe(a) + " -> " + r)
                        }
                    } else {
                        showApprovalNotification(toRun)
                    }
                }
                if (toOpen.isNotEmpty()) openMamiWith(toOpen)

                // התשובה בקול: רק אם לא פתחנו מסך (שם מאמי כבר מדברת) ולא ממתינים לאישור.
                val sayText = parsed.say.trim()
                if (toOpen.isEmpty() && !needsApproval && sayText.isNotEmpty()) {
                    speakAndThen(sayText)
                } else {
                    followupDepth = 0
                    resumeWake(800L)
                }
            }
        }.start()
    }

    // מכניס פעולות שצריכות מסך לתור (באותו קובץ העדפות שמסך מאמי קורא ממנו -
    // per-account אם מחובר חשבון), ופותח את מאמי. הלולאה הפנימית של המסך
    // אוספת את התור ומריצה אותו עם תצוגה. אם אין הרשאת "הצגה מעל אפליקציות"
    // או שהטלפון נעול, התור פשוט ימתין עד שמאמי תיפתח - בדיוק כמו היום.
    private fun openMamiWith(actions: List<MamiAction>) {
        val base = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val email = base.getString("account_email", "") ?: ""
        val dataPrefs = if (email.isBlank()) base
            else getSharedPreferences("mami_u_" + email.lowercase().filter { it.isLetterOrDigit() }, Context.MODE_PRIVATE)
        queueActions(dataPrefs, actions)
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (e: Exception) {
        }
    }

    private fun showApprovalNotification(actions: List<MamiAction>) {
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString(WAKE_PENDING_PREF, wakeActionsToJson(actions)).apply()
        val notifId = 9100
        val approveIntent = Intent(this, WakeApproveReceiver::class.java).putExtra("approve", true).putExtra("notif_id", notifId)
        val cancelIntent = Intent(this, WakeApproveReceiver::class.java).putExtra("approve", false).putExtra("notif_id", notifId)
        val flags = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_UPDATE_CURRENT
        val approvePi = PendingIntent.getBroadcast(this, 1, approveIntent, flags)
        val cancelPi = PendingIntent.getBroadcast(this, 2, cancelIntent, flags)
        val text = planText(actions)
        // כוונת מסך-מלא כדי שהאישור יופיע גם כשהמסך נעול (heads-up מעל הנעילה).
        val fsIntent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("over_lock", true)
        val fsPi = PendingIntent.getActivity(this, 3, fsIntent, flags)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = Notification.Builder(this, CH_WAKE)
            .setContentTitle("מאמי צריכה אישור")
            .setContentText(text.take(100))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(fsPi, true)
            .addAction(0, "אשר", approvePi)
            .addAction(0, "ביטול", cancelPi)
            .build()
        nm.notify(notifId, n)
    }

    override fun onDestroy() {
        running = false
        if (MicGate.wakeService === this) MicGate.wakeService = null
        listening = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(watchdogRunnable)
        try {
            recognizer?.destroy()
        } catch (e: Exception) {
        }
        try {
            porcupine?.stop()
            porcupine?.delete()
        } catch (e: Exception) {
        }
        porcupine = null
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) {}
        tts = null
        ttsReady = false
        try { toneGen?.release() } catch (e: Exception) {}
        toneGen = null
        super.onDestroy()
    }
}

fun startWakeWord(context: Context) {
    val i = Intent(context, WakeWordService::class.java)
    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
}

fun stopWakeWord(context: Context) {
    context.stopService(Intent(context, WakeWordService::class.java))
}
