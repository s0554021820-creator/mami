package com.mami.app

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

// ספירת מילים/תווים/משפטים של טקסט (אופליין).
fun textStats(text: String): String {
    val t = text.trim()
    if (t.isEmpty()) return "לא קיבלתי טקסט לספירה."
    val chars = t.length
    val charsNoSpace = t.count { !it.isWhitespace() }
    val words = t.split(Regex("\\s+")).filter { it.isNotBlank() }.size
    val sentences = t.split(Regex("[.!?׃]+")).count { it.isNotBlank() }
    val lines = t.split("\n").size
    return "ספירה:\n• מילים: $words\n• תווים: $chars (בלי רווחים: $charsNoSpace)\n• משפטים: $sentences\n• שורות: $lines"
}

// שיתוף המיקום הנוכחי כקישור Google Maps, דרך תפריט השיתוף של המכשיר.
fun shareLocation(context: Context): String {
    val ll = currentLatLng(context)
        ?: return "לא הצלחתי לאתר את המיקום (ודא שהמיקום/GPS דלוק ושנתת הרשאת מיקום, ונסה שוב)."
    val link = "https://maps.google.com/?q=" + ll.first + "," + ll.second
    return try {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "המיקום שלי: " + link)
        }
        launchIntent(context, Intent.createChooser(send, "שתף מיקום"))
        "פתחתי שיתוף של המיקום שלך 📍 (" + link + ")"
    } catch (e: Exception) {
        "המיקום שלך: " + link
    }
}

// משמיע צליל חזק ומרטיט את המכשיר כדי לאתר אותו ("מצא את הטלפון").
// מתנגן למשך כמה שניות ואז נעצר לבד.
fun ringPhone(context: Context, seconds: Int = 15): String {
    return try {
        val secs = seconds.coerceIn(3, 60)
        // הגברת ווליום ההתראה לרמה מקסימלית
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
        } catch (e: Exception) {
        }
        val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringtone = RingtoneManager.getRingtone(context, uri)

        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        Thread {
            try {
                ringtone?.play()
                val pattern = longArrayOf(0, 600, 300)
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, 0)
                }
                Thread.sleep(secs * 1000L)
            } catch (e: Exception) {
            } finally {
                try { ringtone?.stop() } catch (e: Exception) {}
                try { vibrator?.cancel() } catch (e: Exception) {}
            }
        }.start()

        "מצלצלת בקול רם ומרטיטה את המכשיר למשך $secs שניות 🔔"
    } catch (e: Exception) {
        "לא הצלחתי להשמיע צליל איתור."
    }
}
