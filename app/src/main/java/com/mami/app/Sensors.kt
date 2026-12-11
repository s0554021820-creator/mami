package com.mami.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// ============================================================
// חיישני המכשיר: מצפן (כיוון) ומד-רעש (עוצמת רעש סביבתית).
// הקריאות חוסמות עד לתוצאה או timeout - לכן לקרוא אותן רק מ-thread רקע.
// ============================================================

// כיוון המצפן במעלות (0=צפון, 90=מזרח...), או null אם אין חיישן/לא התקבלה קריאה.
fun readCompassHeading(context: Context, timeoutMs: Long = 1800): Float? {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
    val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return null
    val latch = CountDownLatch(1)
    var heading: Float? = null
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            try {
                val rot = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(rot, event.values)
                val orient = FloatArray(3)
                SensorManager.getOrientation(rot, orient)
                var deg = Math.toDegrees(orient[0].toDouble()).toFloat()
                if (deg < 0) deg += 360f
                heading = deg
            } catch (e: Exception) {
            }
            latch.countDown()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }
    return try {
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        heading
    } catch (e: Exception) {
        null
    } finally {
        try { sm.unregisterListener(listener) } catch (e: Exception) {}
    }
}

fun compassDirectionHebrew(deg: Float): String {
    val dirs = arrayOf("צפון", "צפון-מזרח", "מזרח", "דרום-מזרח", "דרום", "דרום-מערב", "מערב", "צפון-מערב")
    val idx = (((deg + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
    return dirs[idx]
}

// עוצמת רעש סביבתית כ-0..100 (יחסי), או null אם אין הרשאת מיקרופון/כשל.
@Suppress("DEPRECATION")
fun readNoiseLevel(context: Context, sampleMs: Long = 900): Int? {
    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        return null
    }
    var recorder: MediaRecorder? = null
    val tmp = File(context.cacheDir, "noise_probe.3gp")
    return try {
        recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
        recorder.setOutputFile(tmp.absolutePath)
        recorder.prepare()
        recorder.start()
        // דגימת כמה קריאות של העוצמה המקסימלית ולוקחים את הגבוהה
        var peak = 0
        val until = System.currentTimeMillis() + sampleMs
        // קריאה ראשונה לרוב 0 (אתחול) - נתעלם ממנה
        recorder.maxAmplitude
        while (System.currentTimeMillis() < until) {
            Thread.sleep(120)
            val amp = recorder.maxAmplitude
            if (amp > peak) peak = amp
        }
        // 0..32767 → סולם יחסי 0..100 (לוגריתמי, כי שמיעה אנושית לוגריתמית)
        if (peak <= 0) 0
        else {
            val db = 20.0 * Math.log10(peak.toDouble())
            // ~20dB(שקט) .. ~90dB(רועש) → 0..100
            (((db - 20.0) / 70.0) * 100.0).coerceIn(0.0, 100.0).toInt()
        }
    } catch (e: Exception) {
        null
    } finally {
        try { recorder?.stop() } catch (e: Exception) {}
        try { recorder?.release() } catch (e: Exception) {}
        try { tmp.delete() } catch (e: Exception) {}
    }
}

// פלס: זוויות הטיה (pitch, roll) במעלות, או null אם אין חיישן תאוצה.
fun readTilt(context: Context, timeoutMs: Long = 1500): Pair<Float, Float>? {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
    val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
    val latch = CountDownLatch(1)
    var result: Pair<Float, Float>? = null
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            try {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val roll = Math.toDegrees(Math.atan2(ax.toDouble(), Math.sqrt((ay * ay + az * az).toDouble()))).toFloat()
                val pitch = Math.toDegrees(Math.atan2(ay.toDouble(), Math.sqrt((ax * ax + az * az).toDouble()))).toFloat()
                result = pitch to roll
            } catch (e: Exception) {
            }
            latch.countDown()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }
    return try {
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        result
    } catch (e: Exception) {
        null
    } finally {
        try { sm.unregisterListener(listener) } catch (e: Exception) {}
    }
}

fun tiltDescriptionHebrew(pitch: Float, roll: Float): String {
    val flat = Math.abs(pitch) < 4 && Math.abs(roll) < 4
    return if (flat) "המכשיר מאוזן (ישר) ✓"
    else "המכשיר נטוי: קדימה/אחורה " + Math.round(pitch) + "°, צד " + Math.round(roll) + "°"
}

fun noiseDescriptionHebrew(level: Int): String = when {
    level < 15 -> "שקט מאוד"
    level < 35 -> "שקט"
    level < 55 -> "רעש בינוני"
    level < 75 -> "רועש"
    else -> "רועש מאוד"
}
