package com.mami.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

// ============================================================
// בחירת מנוע זיהוי הדיבור.
// כשמאמי היא העוזרת של המכשיר, אנדרואיד עלול להפוך את MamiRecognitionService (שירות
// ריק, שקיים רק כדי שמאמי תופיע ברשימת העוזרים) למנוע ברירת המחדל. ואז
// createSpeechRecognizer(context) מתחבר למאמי עצמה ומקבל שגיאה מיד - עוד לפני שדיברו.
// לכן תמיד בוחרים במפורש מנוע אמיתי של אפליקציה אחרת, ואם אחד נכשל עוברים לבא אחריו.
// ============================================================
object SpeechEngine {
    private val PREFERRED = listOf("com.google.android.googlequicksearchbox", "com.google.android.tts")
    private const val ON_DEVICE_ONLY = "com.google.android.as" // לא תומך בעברית - מוצא אחרון

    fun order(engines: List<Pair<String, String>>, own: String): List<Pair<String, String>> =
        engines.filter { it.first != own }.distinct().sortedBy {
            val i = PREFERRED.indexOf(it.first)
            when {
                i >= 0 -> i
                it.first == ON_DEVICE_ONLY -> 100
                else -> 50
            }
        }

    fun candidates(ctx: Context): List<ComponentName> = try {
        order(
            ctx.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .mapNotNull { it.serviceInfo }.filter { it.exported && it.enabled }
                .map { it.packageName to it.name },
            ctx.packageName
        ).map { ComponentName(it.first, it.second) }
    } catch (e: Exception) { emptyList() }

    fun available(ctx: Context): Boolean = candidates(ctx).isNotEmpty()

    fun create(ctx: Context, index: Int = 0): SpeechRecognizer? {
        val list = candidates(ctx)
        if (list.isEmpty()) return null
        return try { SpeechRecognizer.createSpeechRecognizer(ctx, list[index % list.size]) } catch (e: Exception) { null }
    }
}

// מה עושים אחרי שגיאת זיהוי. הפרדה בין "באמת היה שקט" לבין תקלה טכנית שצריך לנסות
// שוב בלי להטריד את המשתמש.
enum class SpeechNext { RETRY, NEXT_ENGINE, SILENCE, NO_NETWORK, NO_PERMISSION, UNAVAILABLE }

fun speechNext(error: Int, attempt: Int, elapsedMs: Long): SpeechNext {
    val canRetry = attempt < 4
    return when (error) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER -> SpeechNext.NO_NETWORK
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            if (attempt == 0) SpeechNext.NEXT_ENGINE else SpeechNext.NO_PERMISSION
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_AUDIO ->
            if (canRetry) SpeechNext.RETRY else SpeechNext.UNAVAILABLE
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            // "לא שמעתי" אחרי פחות משנייה אינו שקט אמיתי - המנוע עוד לא הספיק להקשיב.
            if (elapsedMs < 1200 && canRetry) SpeechNext.RETRY else SpeechNext.SILENCE
        // לקוח/ניתוק/שפה לא נתמכת במנוע הזה (5, 10-13) - מנסים מנוע אחר.
        else -> if (canRetry) SpeechNext.NEXT_ENGINE else SpeechNext.UNAVAILABLE
    }
}

// ============================================================
// מיקרופון אחד, מאזין אחד: כשחלונית העוזרת או הצ'אט מקשיבים, מילת ההפעלה ברקע
// משחררת את המיקרופון, וחוזרת להקשיב כשכולם סיימו.
// ============================================================
object MicGate {
    private val holders = HashSet<String>()
    @Volatile var wakeService: WakeWordService? = null

    val busy: Boolean get() = synchronized(holders) { holders.isNotEmpty() }

    // מחזיר true אם מילת ההפעלה הייתה פעילה (אז כדאי לחכות רגע לשחרור המיקרופון).
    fun acquire(who: String): Boolean {
        val first = synchronized(holders) { val f = holders.isEmpty(); holders.add(who); f }
        val s = wakeService ?: return false
        if (first) s.pauseForForeground()
        return true
    }

    fun release(who: String) {
        val last = synchronized(holders) { holders.remove(who) && holders.isEmpty() }
        if (last) wakeService?.resumeAfterForeground()
    }
}
