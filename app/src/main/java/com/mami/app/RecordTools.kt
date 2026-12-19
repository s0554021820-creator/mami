package com.mami.app

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import java.io.File

// הקלטת שמע מהמיקרופון למשך מספר שניות, ושמירה לקובץ m4a ב-Music/Mami.
// רץ בת'רד רקע (יש Thread.sleep). דורש הרשאת מיקרופון (כבר מבוקשת ב-Lion).
// מחזיר את הקובץ או null.
fun recordAudio(context: Context, seconds: Int): File? {
    val secs = seconds.coerceIn(2, 300)
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Mami")
    dir.mkdirs()
    val outFile = File(dir, "recording_" + System.currentTimeMillis() + ".m4a")
    var recorder: MediaRecorder? = null
    return try {
        recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioEncodingBitRate(96000)
        recorder.setAudioSamplingRate(44100)
        recorder.setOutputFile(outFile.absolutePath)
        recorder.prepare()
        recorder.start()
        Thread.sleep(secs * 1000L)
        try {
            recorder.stop()
        } catch (e: Exception) {
            // stop עלול להיכשל אם ההקלטה קצרה מדי/ריקה
        }
        recorder.release()
        recorder = null
        if (outFile.exists() && outFile.length() > 200) outFile else null
    } catch (e: Exception) {
        try { recorder?.release() } catch (e2: Exception) {}
        null
    }
}
