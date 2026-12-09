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
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import org.json.JSONArray

const val CH_WAKE = "mami_wake"
const val WAKE_PENDING_PREF = "wake_pending_actions"
const val DEFAULT_WAKE_PHRASE = "היי מאמי"

fun wakeAutoApproved(prefs: SharedPreferences, a: MamiAction): Boolean {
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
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
        startListenLoop()
    }

    private fun wakePhrase(): String {
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        return (prefs.getString("wake_phrase", DEFAULT_WAKE_PHRASE) ?: DEFAULT_WAKE_PHRASE)
            .trim().ifBlank { DEFAULT_WAKE_PHRASE }
    }

    private fun startListenLoop() {
        if (!running) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelfWithMessage("זיהוי קולי לא זמין במכשיר הזה")
            return
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                // שקט, טיימאאוט או "לא הובן" - חלק נורמלי מהלולאה, פשוט מקשיבים שוב
                if (running) mainHandler.postDelayed({ startListenLoop() }, 300)
            }
            override fun onResults(results: Bundle?) {
                val text = (results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: "").trim()
                val phrase = wakePhrase()
                val idx = text.indexOf(phrase, ignoreCase = true)
                if (idx < 0) {
                    if (running) startListenLoop()
                    return
                }
                val rest = text.substring(idx + phrase.length).trim(':', ',', ' ', '.', '،')
                if (rest.isNotBlank()) {
                    handleCommand(rest)
                    if (running) mainHandler.postDelayed({ startListenLoop() }, 800)
                } else {
                    listenForCommand()
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            if (running) mainHandler.postDelayed({ startListenLoop() }, 800)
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
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                if (running) mainHandler.postDelayed({ startListenLoop() }, 300)
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (text.isNotBlank()) handleCommand(text)
                if (running) mainHandler.postDelayed({ startListenLoop() }, 800)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            if (running) mainHandler.postDelayed({ startListenLoop() }, 800)
        }
    }

    private fun handleCommand(text: String) {
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val key = loadApiKey(prefs)
        val facts = loadFacts(prefs)
        val device = deviceInfo(this)
        Thread {
            val raw = askAI(emptyList(), text, key, facts, device)
            val parsed = parseReply(raw)
            mainHandler.post {
                val toRun = ArrayList<MamiAction>()
                for (act in parsed.actions.take(8)) {
                    if (act.type in setOf(
                            "weather", "search", "play_youtube", "find_file", "list_folder", "open_file",
                            "open_folder", "search_content", "play_folder", "search_photos", "image",
                            "extract_text", "make_slides", "video_trim", "video_merge"
                        )
                    ) {
                        continue
                    }
                    toRun.add(act)
                }
                if (toRun.all { wakeAutoApproved(prefs, it) }) {
                    for (a in toRun) {
                        val r = runAction(this, a)
                        logAction(prefs, describe(a) + " -> " + r)
                    }
                } else if (toRun.isNotEmpty()) {
                    showApprovalNotification(toRun)
                }
            }
        }.start()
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
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = Notification.Builder(this, CH_WAKE)
            .setContentTitle("מאמי צריכה אישור")
            .setContentText(text.take(100))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
            .addAction(0, "אשר", approvePi)
            .addAction(0, "ביטול", cancelPi)
            .build()
        nm.notify(notifId, n)
    }

    override fun onDestroy() {
        running = false
        try {
            recognizer?.destroy()
        } catch (e: Exception) {
        }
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
