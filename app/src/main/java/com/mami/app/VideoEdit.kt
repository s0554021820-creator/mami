package com.mami.app

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File

fun videoOutputFile(prefix: String): File {
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Mami")
    dir.mkdirs()
    return File(dir, "mami_" + prefix + "_" + System.currentTimeMillis() + ".mp4")
}

// קודן עם סיביות גבוהות יותר, כדי שהפלט לא ייצא מטושטש/באיכות ירודה
// (ברירת המחדל של Transformer בוחרת סיביות נמוכות מדי להרבה מכשירים).
private fun hqEncoderFactory(context: Context): DefaultEncoderFactory =
    DefaultEncoderFactory.Builder(context)
        .setRequestedVideoEncoderSettings(
            VideoEncoderSettings.Builder()
                .setBitrate(12_000_000) // 12 Mbps - איכות גבוהה גם לווידאו Full HD
                .build()
        )
        .build()

// חותכת סרטון קיים לפי טווח שניות (startSec עד endSec). יש להריץ על ה-thread הראשי (יש לו Looper).
fun trimVideo(context: Context, input: File, startSec: Double, endSec: Double, onDone: (File?) -> Unit) {
    try {
        val startMs = (startSec * 1000).toLong().coerceAtLeast(0)
        val endMs = (endSec * 1000).toLong()
        val clipped = MediaItem.Builder()
            .setUri(Uri.fromFile(input))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(if (endMs > startMs) endMs else startMs + 10000L)
                    .build()
            )
            .build()
        val edited = EditedMediaItem.Builder(clipped).build()
        val out = videoOutputFile("trim")
        val transformer = Transformer.Builder(context)
            .setEncoderFactory(hqEncoderFactory(context))
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) {
                    onDone(out)
                }
                override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                    onDone(null)
                }
            })
            .build()
        transformer.start(edited, out.absolutePath)
    } catch (e: Exception) {
        onDone(null)
    }
}

// ממזגת כמה סרטונים לאחד, בסדר שבו הם מופיעים ברשימה. יש להריץ על ה-thread הראשי.
fun mergeVideos(context: Context, inputs: List<File>, onDone: (File?) -> Unit) {
    try {
        if (inputs.size < 2) {
            onDone(null)
            return
        }
        val items = inputs.map { EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(it))).build() }
        val sequence = EditedMediaItemSequence(items)
        val composition = Composition.Builder(sequence).build()
        val out = videoOutputFile("merge")
        val transformer = Transformer.Builder(context)
            .setEncoderFactory(hqEncoderFactory(context))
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
