package com.mami.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

const val CH_RUN = "speedy_run"
const val CH_ALERT = "speedy_alert"

data class SpeedyTask(
    val id: Long,
    val kind: String,
    val label: String,
    val url: String,
    val keyword: String,
    val mode: String,
    val dueAt: Long,
    val intervalSec: Int
)

object SpeedyStore {
    private fun prefs(c: Context) = c.getSharedPreferences("mami_speedy", Context.MODE_PRIVATE)

    @Synchronized
    fun load(c: Context): List<SpeedyTask> {
        val arr = try {
            JSONArray(prefs(c).getString("tasks", "[]") ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }
        val out = ArrayList<SpeedyTask>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                SpeedyTask(
                    o.optLong("id"),
                    o.optString("kind"),
                    o.optString("label"),
                    o.optString("url"),
                    o.optString("keyword"),
                    o.optString("mode"),
                    o.optLong("due"),
                    o.optInt("every", 60)
                )
            )
        }
        return out
    }

    @Synchronized
    fun save(c: Context, list: List<SpeedyTask>) {
        val arr = JSONArray()
        for (t in list) {
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("kind", t.kind)
                    .put("label", t.label)
                    .put("url", t.url)
                    .put("keyword", t.keyword)
                    .put("mode", t.mode)
                    .put("due", t.dueAt)
                    .put("every", t.intervalSec)
            )
        }
        prefs(c).edit().putString("tasks", arr.toString()).apply()
    }

    @Synchronized
    fun add(c: Context, t: SpeedyTask) {
        save(c, load(c) + t)
    }

    @Synchronized
    fun remove(c: Context, id: Long) {
        save(c, load(c).filter { it.id != id })
    }

    @Synchronized
    fun removeKind(c: Context, kind: String) {
        save(c, load(c).filter { it.kind != kind })
    }

    @Synchronized
    fun clear(c: Context) {
        save(c, emptyList())
    }
}

object Speedy {
    fun start(c: Context) {
        try {
            val i = Intent(c, SpeedyService::class.java)
            c.startForegroundService(i)
        } catch (e: Exception) {
        }
    }

    fun title(t: SpeedyTask): String = when (t.kind) {
        "wait" -> "ממתין: " + t.label
        "web" -> "עוקב אחרי אתר: " + t.label
        "hold" -> "ממתין לנציג: " + t.label
        else -> t.label
    }
}

fun ensureChannels(c: Context) {
    val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
        NotificationChannel(CH_RUN, "מאמי מחכה עובדת ברקע", NotificationManager.IMPORTANCE_LOW)
    )
    val alert = NotificationChannel(CH_ALERT, "התראות מאמי מחכה", NotificationManager.IMPORTANCE_HIGH)
    alert.enableVibration(true)
    alert.vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 800)
    alert.setSound(
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    )
    alert.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    nm.createNotificationChannel(alert)
}

class SpeedyService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var running = false
    private var holdOn = false
    private var wake: PowerManager.WakeLock? = null
    private val lastCheck = HashMap<Long, Long>()
    private val baseline = HashMap<Long, Int>()
    private val holdWords = listOf("אפשר לעזור", "מדבר", "מדברת", "שמי ", "how can i help", "speaking")

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale("he", "IL"))
                ttsReady = true
            }
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mami:speedy")
        wake?.acquire(2 * 60 * 60 * 1000L)
    }

    private fun openAppIntent(): PendingIntent {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun runNotification(n: Int): Notification {
        return Notification.Builder(this, CH_RUN)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("מאמי מחכה בשבילך")
            .setContentText(if (n == 1) "משימה אחת פעילה" else "$n משימות פעילות")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()
    }

    private fun goForeground(n: Int, wantMic: Boolean) {
        val notif = runNotification(n)
        if (Build.VERSION.SDK_INT >= 29) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            if (wantMic && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            try {
                startForeground(1, notif, type)
            } catch (e: Exception) {
                try {
                    startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } catch (e2: Exception) {
                    stopSelf()
                }
            }
        } else {
            startForeground(1, notif)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val tasks = SpeedyStore.load(this)
        goForeground(if (tasks.isEmpty()) 1 else tasks.size, tasks.any { it.kind == "hold" })
        if (tasks.isEmpty()) {
            finish()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            main.post { tick() }
        }
        return START_STICKY
    }

    private fun finish() {
        running = false
        stopHold()
        stopForeground(true)
        stopSelf()
    }

    private fun tick() {
        if (!running) return
        val now = System.currentTimeMillis()
        val tasks = SpeedyStore.load(this)
        if (tasks.isEmpty()) {
            finish()
            return
        }
        for (t in tasks) {
            if (t.kind == "wait") {
                if (now >= t.dueAt) {
                    SpeedyStore.remove(this, t.id)
                    alert("מאמי מחכה", t.label.ifBlank { "הגיע הזמן" })
                }
            } else if (t.kind == "web") {
                val last = lastCheck[t.id] ?: 0L
                if (now - last >= t.intervalSec * 1000L) {
                    lastCheck[t.id] = now
                    checkWeb(t)
                }
            } else if (t.kind == "hold") {
                if (t.dueAt > 0 && now > t.dueAt) {
                    SpeedyStore.remove(this, t.id)
                    alert("מאמי מחכה", "עבר הזמן שהגדרת ולא זיהיתי נציג: " + t.label)
                }
            }
        }
        val wantHold = SpeedyStore.load(this).any { it.kind == "hold" }
        if (wantHold) startHold() else stopHold()
        main.postDelayed({ tick() }, 3000)
    }

    private fun checkWeb(t: SpeedyTask) {
        Thread {
            val r = httpGetInfo(t.url)
            main.post {
                if (r.first in 200..299) {
                    val body = r.second
                    val has = t.keyword.isNotBlank() && body.contains(t.keyword, ignoreCase = true)
                    var hit = false
                    if (t.mode == "appear") {
                        hit = has
                    } else if (t.mode == "disappear") {
                        hit = t.keyword.isNotBlank() && !has
                    } else {
                        val clean = body
                            .replace(Regex("(?s)<script.*?</script>"), "")
                            .replace(Regex("(?s)<style.*?</style>"), "")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace(Regex("\\s+"), " ")
                        val h = clean.hashCode()
                        val old = baseline[t.id]
                        if (old == null) {
                            baseline[t.id] = h
                        } else if (old != h) {
                            hit = true
                        }
                    }
                    if (hit && SpeedyStore.load(this).any { it.id == t.id }) {
                        SpeedyStore.remove(this, t.id)
                        alert("מאמי מחכה", "זה קרה: " + t.label)
                    }
                }
            }
        }.start()
    }

    private fun alert(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pi = openAppIntent()
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt() + 10, n)
        if (ttsReady) {
            tts?.speak(cleanForSpeech(text), TextToSpeech.QUEUE_ADD, null, "speedy")
        }
    }

    private fun startHold() {
        if (holdOn) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        holdOn = true
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                main.postDelayed({ listenOnce() }, 800)
            }
            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.joinToString(" ") ?: ""
                if (!checkHold(t)) {
                    main.postDelayed({ listenOnce() }, 300)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.joinToString(" ") ?: ""
                checkHold(t)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        listenOnce()
    }

    private fun listenOnce() {
        if (!holdOn) return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            recognizer?.startListening(i)
        } catch (e: Exception) {
        }
    }

    private fun checkHold(text: String): Boolean {
        if (!holdOn || text.isBlank()) return false
        val low = text.lowercase()
        if (holdWords.none { low.contains(it) }) return false
        val holds = SpeedyStore.load(this).filter { it.kind == "hold" }
        if (holds.isEmpty()) return false
        SpeedyStore.removeKind(this, "hold")
        stopHold()
        alert("נציג על הקו", "נציג ענה: " + holds.first().label + ". חזור לשיחה עכשיו")
        return true
    }

    private fun stopHold() {
        holdOn = false
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (e: Exception) {
        }
        recognizer = null
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        stopHold()
        tts?.shutdown()
        try {
            wake?.release()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
