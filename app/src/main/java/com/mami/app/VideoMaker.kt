package com.mami.app

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.graphics.Matrix
import androidx.media3.common.MediaItem
import androidx.media3.effect.MatrixTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// "סרטון מצגת" פשוט: תמונה אחת (שנוצרת באותה שיטה שכבר יש ב-Lion) + קריינות (טקסט-לדיבור,
// נשמר לקובץ) + הרכבה לווידאו אחד בעזרת Media3 Transformer (אותה ספרייה שכבר משמשת
// לחיתוך/מיזוג סרטונים). זו לא יצירת וידיאו ב-AI אמיתי (כמו Runway) - זה שקופית אחת עם קול.
//
// חששות לגבי היכולת הזו (מתועד כמו שביקשת):
// 1. זו הפעם הראשונה שמשתמשים ב-TextToSpeech.synthesizeToFile (שמירת דיבור לקובץ, לא
//    השמעה ישירה) - זו פונקציה שלא נוסתה פה קודם.
// 2. זו גם הפעם הראשונה שמרכיבים ביחד שני "מסלולים" (תמונה בתור וידאו + קובץ שמע נפרד)
//    ב-Composition אחד של Media3 - גם זה שונה מחיתוך/מיזוג פשוטים שכבר עובדים.
// 3. כתבתי את זה לפי התיעוד הרשמי של גוגל, אבל בלי אפשרות להריץ ולבדוק בפועל - יש סיכוי
//    סביר שיהיה צריך תיקון קטן אחרי הבנייה הראשונה אם שם פונקציה/פרמטר לא יתאים בדיוק
//    לגרסת הספרייה שמותקנת.
// 4. יצירת התמונה והקריינות לוקחות זמן (כמה עשרות שניות) - זה לא מיידי.

fun synthesizeSpeechToFile(tts: TextToSpeech, text: String, outFile: File, timeoutSec: Long = 60): Boolean {
    return try {
        val latch = CountDownLatch(1)
        var success = false
        val utteranceId = "mami_video_" + System.currentTimeMillis()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId) {
                    success = true
                    latch.countDown()
                }
            }
            @Deprecated("deprecated in platform API, kept for older devices")
            override fun onError(id: String?) {
                if (id == utteranceId) latch.countDown()
            }
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId) latch.countDown()
            }
        })
        val clean = text.ifBlank { "." }.take(2000)
        val result = tts.synthesizeToFile(clean, android.os.Bundle(), outFile, utteranceId)
        if (result != TextToSpeech.SUCCESS) return false
        latch.await(timeoutSec, TimeUnit.SECONDS)
        success && outFile.exists() && outFile.length() > 200
    } catch (e: Exception) {
        false
    }
}

fun audioDurationMs(file: File): Long {
    return try {
        val mmr = android.media.MediaMetadataRetriever()
        mmr.setDataSource(file.absolutePath)
        val d = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        mmr.release()
        (d ?: 4000L).coerceAtLeast(1500L)
    } catch (e: Exception) {
        4000L
    }
}

// שלב א (לרקע): יוצרת תמונה וקובץ קריינות. לא דורש Looper, מותר להריץ ב-Thread רגיל.
fun prepareNarratedVideoAssets(tts: TextToSpeech, topic: String, narration: String): Triple<File, File, Long>? {
    return try {
        val image = fetchImage(topic, false) ?: return null
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Mami")
        dir.mkdirs()
        val audioFile = File(dir, "narration_" + System.currentTimeMillis() + ".wav")
        val ok = synthesizeSpeechToFile(tts, narration.ifBlank { topic }, audioFile)
        if (!ok) return null
        val dur = audioDurationMs(audioFile)
        Triple(image, audioFile, dur)
    } catch (e: Exception) {
        null
    }
}

// שלב ב (חובה על ה-thread הראשי - יש לו Looper): מרכיבה את התמונה והקריינות לווידאו אחד.
fun composeNarratedVideo(context: Context, image: File, audio: File, durationMs: Long, onDone: (File?) -> Unit) {
    composeNarratedVideoMulti(context, listOf(Triple(image, audio, durationMs)), onDone)
}

// גרסה עם כמה "סצנות" (כל אחת: תמונה משלה + קריינות משלה) שמתנגנות ברצף אחת אחרי השנייה
// באותו סרטון אחד - בדיוק כמו שכבר עובד mergeVideos לכמה סרטונים, רק כאן כל "חלק" הוא
// שילוב של תמונה+שמע במקום קובץ וידאו מוכן. חייב לרוץ בת'רד הראשי (Looper).
//
// חששות נוספים לגרסה המרובה (מעבר לאלו שכבר כתובים למעלה):
// 1. זו הרחבה חדשה של ההרכבה החד-תמונתית - לא נוסתה בפועל, יש סיכוי לתיקון קטן אחרי בנייה.
// 2. ככל שיש יותר תמונות/קריינות, הכנת הנכסים (תמונה+קול לכל סצנה) לוקחת יותר זמן, וגם
//    ההרכבה הסופית - סרטון עם 4-5 סצנות יכול לקחת דקה או יותר עד שהוא מוכן.
fun composeNarratedVideoMulti(context: Context, scenes: List<Triple<File, File, Long>>, onDone: (File?) -> Unit) {
    try {
        if (scenes.isEmpty()) {
            onDone(null)
            return
        }
        val videoItems = scenes.mapIndexed { idx, triple ->
            val (image, _, dur) = triple
            val item = MediaItem.Builder()
                .setUri(Uri.fromFile(image))
                .setImageDurationMs(dur)
                .build()
            // אפקט "קן ברנס": זום איטי פנימה/החוצה כדי שהתמונה לא תהיה סטטית.
            // מתחלף בכיוון בין סצנות כדי לתת תחושת תנועה. תמיד scale>=1 כדי שלא
            // ייווצרו שוליים שחורים. דורש Looper - רץ כאן על הת'רד הראשי.
            val zoomIn = idx % 2 == 0
            val durUs = (dur * 1000L).coerceAtLeast(1L)
            val kenBurns = MatrixTransformation { presentationTimeUs ->
                val p = (presentationTimeUs.toFloat() / durUs).coerceIn(0f, 1f)
                val scale = if (zoomIn) 1f + 0.12f * p else 1.12f - 0.12f * p
                Matrix().apply { postScale(scale, scale) }
            }
            EditedMediaItem.Builder(item)
                .setEffects(Effects(emptyList(), listOf(kenBurns)))
                .build()
        }
        val audioItems = scenes.map { (_, audio, _) ->
            val item = MediaItem.Builder()
                .setUri(Uri.fromFile(audio))
                .build()
            EditedMediaItem.Builder(item).build()
        }
        val videoSeq = EditedMediaItemSequence(videoItems)
        val audioSeq = EditedMediaItemSequence(audioItems)
        val composition = Composition.Builder(videoSeq, audioSeq).build()
        val out = videoOutputFile("narrated")
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) {
                    onDone(out)
                }
                override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                    onDone(null)
                }
            })
            .build()
        transformer.start(composition, out.absolutePath)
    } catch (e: Exception) {
        onDone(null)
    }
}

// מכינה כמה סצנות ברקע (אחת אחרי השנייה - כל תמונה/קריינות היא קריאת רשת/TTS בפני עצמה).
// מחזירה null רק אם אף סצנה לא הצליחה; סצנות בודדות שנכשלו פשוט מדולגות.
fun prepareNarratedVideoScenes(tts: TextToSpeech, scenes: List<Pair<String, String>>): List<Triple<File, File, Long>>? {
    val results = ArrayList<Triple<File, File, Long>>()
    for ((topic, narration) in scenes) {
        val asset = prepareNarratedVideoAssets(tts, topic, narration)
        if (asset != null) results.add(asset)
    }
    return if (results.isEmpty()) null else results
}
