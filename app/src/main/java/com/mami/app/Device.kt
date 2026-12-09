package com.mami.app
 
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import org.json.JSONObject
import java.io.File
import java.util.Locale
 
fun deviceInfo(context: Context): String {
    val parts = ArrayList<String>()
    val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    parts.add("דגם: " + maker + " " + Build.MODEL + " (קוד פנימי " + Build.DEVICE + ")")
    parts.add("אנדרואיד " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
    try {
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        if (level >= 0 && scale > 0) {
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            parts.add("סוללה " + (level * 100 / scale) + "%" + (if (charging) " (בטעינה)" else ""))
        }
    } catch (e: Exception) {
    }
    try {
        val st = StatFs(Environment.getDataDirectory().path)
        val free = st.availableBytes / 1e9
        val total = st.totalBytes / 1e9
        parts.add(
            "אחסון פנוי " + String.format(Locale.US, "%.1f", free) +
                " ג'יגה מתוך " + String.format(Locale.US, "%.0f", total)
        )
    } catch (e: Exception) {
    }
    return parts.joinToString(", ")
}
 
fun askOverlay(context: Context) {
    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(i)
    } catch (e: Exception) {
    }
}
 
fun backupFile(name: String): File {
    val clean = name.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "guest" }
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
    return File(dir, "mami_" + clean + ".json")
}
 
fun exportData(p: SharedPreferences): String {
    return JSONObject()
        .put("convs", p.getString("convs", "[]"))
        .put("facts", p.getString("facts", "[]"))
        .toString()
}
 
fun importData(p: SharedPreferences, json: String): Boolean {
    return try {
        val o = JSONObject(json)
        p.edit()
            .putString("convs", o.optString("convs", "[]"))
            .putString("facts", o.optString("facts", "[]"))
            .apply()
        true
    } catch (e: Exception) {
        false
    }
}
 
fun writeBackup(name: String, json: String) {
    try {
        val f = backupFile(name)
        f.parentFile?.mkdirs()
        f.writeText(json)
    } catch (e: Exception) {
    }

Device · KT
package com.mami.app
 
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import org.json.JSONObject
import java.io.File
import java.util.Locale
 
fun deviceInfo(context: Context): String {
    val parts = ArrayList<String>()
    val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    parts.add("דגם: " + maker + " " + Build.MODEL + " (קוד פנימי " + Build.DEVICE + ")")
    parts.add("אנדרואיד " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
    try {
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        if (level >= 0 && scale > 0) {
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            parts.add("סוללה " + (level * 100 / scale) + "%" + (if (charging) " (בטעינה)" else ""))
        }
    } catch (e: Exception) {
    }
    try {
        val st = StatFs(Environment.getDataDirectory().path)
        val free = st.availableBytes / 1e9
        val total = st.totalBytes / 1e9
        parts.add(
            "אחסון פנוי " + String.format(Locale.US, "%.1f", free) +
                " ג'יגה מתוך " + String.format(Locale.US, "%.0f", total)
        )
    } catch (e: Exception) {
    }
    return parts.joinToString(", ")
}
 
fun askOverlay(context: Context) {
    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(i)
    } catch (e: Exception) {
    }
}
 
fun backupFile(name: String): File {
    val clean = name.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "guest" }
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
    return File(dir, "mami_" + clean + ".json")
}
 
fun exportData(p: SharedPreferences): String {
    return JSONObject()
        .put("convs", p.getString("convs", "[]"))
        .put("facts", p.getString("facts", "[]"))
        .toString()
}
 
fun importData(p: SharedPreferences, json: String): Boolean {
    return try {
        val o = JSONObject(json)
        p.edit()
            .putString("convs", o.optString("convs", "[]"))
            .putString("facts", o.optString("facts", "[]"))
            .apply()
        true
    } catch (e: Exception) {
        false
    }
}
 
fun writeBackup(name: String, json: String) {
    try {
        val f = backupFile(name)
        f.parentFile?.mkdirs()
        f.writeText(json)
    } catch (e: Exception) {
    }
}
 
fun readBackup(name: String): String? {
    return try {
        val f = backupFile(name)
        if (f.exists()) f.readText() else null
    } catch (e: Exception) {
        null
    }
}
 
fun isAuto(a: MamiAction): Boolean =
    a.type == "flashlight" || a.type == "volume" || a.type == "media" ||
        a.type == "clipboard" || a.type == "settings" || a.type == "speedy_cancel"
 
fun settingsAction(q: String): String = when (q.trim().lowercase()) {
    "wifi" -> Settings.ACTION_WIFI_SETTINGS
    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
    "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
    "display" -> Settings.ACTION_DISPLAY_SETTINGS
    "sound" -> Settings.ACTION_SOUND_SETTINGS
    "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
    "apps" -> Settings.ACTION_APPLICATION_SETTINGS
    "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
    "data" -> Settings.ACTION_WIRELESS_SETTINGS
    "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
    "date" -> Settings.ACTION_DATE_SETTINGS
    else -> Settings.ACTION_SETTINGS
}
 
fun runDeviceAction(context: Context, a: MamiAction): String? {
    return try {
        when (a.type) {
            "flashlight" -> {
                val on = a.text.trim().lowercase() != "off"
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return "אין פלאש במכשיר הזה"
                cm.setTorchMode(id, on)
                if (on) "הדלקתי את הפנס" else "כיביתי את הפנס"
            }
            "volume" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val q = a.query.trim().lowercase()
                val step = maxOf(1, max / 6)
                val target = when {
                    q == "up" -> minOf(max, cur + step)
                    q == "down" -> maxOf(0, cur - step)
                    q == "mute" -> 0
                    q == "max" -> max
                    q.toIntOrNull() != null -> (q.toInt().coerceIn(0, 100) * max) / 100
                    else -> return "לא הבנתי לאיזו עוצמה לשנות"
                }
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                "עוצמת הקול עכשיו " + (target * 100 / max) + "%"
            }
            "media" -> {
                val code = when (a.query.trim().lowercase()) {
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                    "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
                    "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                    "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                "שלחתי פקודה לנגן"
            }
            "clipboard" -> {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("מאמי", a.text))
                "העתקתי ללוח"
            }
            "share" -> {
                val i = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, a.text)
                launchIntent(context, Intent.createChooser(i, "שיתוף"))
                "פתחתי שיתוף"
            }
            "email" -> {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + a.contact))
                    .putExtra(Intent.EXTRA_SUBJECT, a.query)
                    .putExtra(Intent.EXTRA_TEXT, a.text)
                launchIntent(context, i)
                "פתחתי מייל. לחץ על שליחה"
            }
            "calendar" -> {
                val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val start = fmt.parse(a.time.trim())?.time ?: return "לא הבנתי מתי האירוע"
                val dur = if (a.seconds > 0) a.seconds * 1000L else 3600000L
                val i = Intent(Intent.ACTION_INSERT)
                    .setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, a.text.ifBlank { "אירוע" })
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + dur)
                launchIntent(context, i)
                "פתחתי את היומן. לחץ על שמירה"
            }
            "add_contact" -> {
                val i = Intent(ContactsContract.Intents.Insert.ACTION)
                    .setType(ContactsContract.RawContacts.CONTENT_TYPE)
                    .putExtra(ContactsContract.Intents.Insert.NAME, a.contact)
                    .putExtra(ContactsContract.Intents.Insert.PHONE, a.text)
                launchIntent(context, i)
                "פתחתי הוספת איש קשר. לחץ על שמירה"
            }
            "settings" -> {
                launchIntent(context, Intent(settingsAction(a.query)))
                "פתחתי את ההגדרות"
            }
            "speedy_wait" -> {
                val now = System.currentTimeMillis()
                var due = 0L
                if (a.seconds > 0) {
                    due = now + a.seconds * 1000L
                } else {
                    val p = a.time.split(":")
                    val h = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return "לא הבנתי מתי להתריע"
                    val m = p.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
                    val c = java.util.Calendar.getInstance()
                    c.set(java.util.Calendar.HOUR_OF_DAY, h)
                    c.set(java.util.Calendar.MINUTE, m)
                    c.set(java.util.Calendar.SECOND, 0)
                    c.set(java.util.Calendar.MILLISECOND, 0)
                    if (c.timeInMillis <= now) c.add(java.util.Calendar.DAY_OF_MONTH, 1)
                    due = c.timeInMillis
                }
                SpeedyStore.add(
                    context,
                    SpeedyTask(System.nanoTime(), "wait", a.text.ifBlank { "הגיע הזמן" }, "", "", "", due, 0)
                )
                Speedy.start(context)
                "ספידי ימתין ויתריע בשבילך. אפשר לעשות בינתיים כל דבר אחר"
            }
            "speedy_web" -> {
                val u = fixUrl(a.url) ?: return "לא הבנתי איזה אתר לעקוב אחריו"
                val mode = if (a.day == "appear" || a.day == "disappear" || a.day == "change") {
                    a.day
                } else if (a.text.isNotBlank()) {
                    "appear"
                } else {
                    "change"
                }
                val every = if (a.seconds >= 30) a.seconds else 60
                SpeedyStore.add(
                    context,
                    SpeedyTask(
                        System.nanoTime(), "web", a.query.ifBlank { u }, u, a.text, mode, 0L, every
                    )
                )
                Speedy.start(context)
                "ספידי עוקב אחרי האתר ברקע ויתריע כשזה יקרה"
            }
            "speedy_hold" -> {
                val hasMic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                val maxSec = if (a.seconds > 0) a.seconds else 3600
                SpeedyStore.add(
                    context,
                    SpeedyTask(
                        System.nanoTime(), "hold", a.text.ifBlank { "המוקד" }, "", "", "",
                        System.currentTimeMillis() + maxSec * 1000L, 0
                    )
                )
                Speedy.start(context)
                if (a.contact.isNotBlank()) {
                    val phone = resolvePhone(context, a.contact)
                    if (phone != null) {
                        launchIntent(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))
                    }
                }
                if (hasMic) {
                    "ספידי מאזין לקו. שים על רמקול, השאר את הטלפון קרוב, והמשך בענייניך. אתריע כשנציג יענה (ניסיוני)"
                } else {
                    "ספידי מוכן, אבל חסרה הרשאת מיקרופון. לחץ פעם אחת על המיקרופון במאמי ואשר, ואז בקש שוב"
                }
            }
            "speedy_cancel" -> {
                SpeedyStore.clear(context)
                "ביטלתי את כל המשימות של ספידי"
            }
            else -> null
        }
    } catch (e: Exception) {
        "לא הצלחתי לבצע: " + e.javaClass.simpleName
    }
}
 n readBackup(name: String): String? {
    return try {
        val f = backupFile(name)
        if (f.exists()) f.readText() else null
    } catch (e: Exception) {
        null
    }
}
 
fun isAuto(a: MamiAction): Boolean =
    a.type == "flashlight" || a.type == "volume" || a.type == "media" ||
        a.type == "clipboard" || a.type == "settings" || a.type == "speedy_cancel"
 
fun settingsAction(q: String): String = when (q.trim().lowercase()) {
    "wifi" -> Settings.ACTION_WIFI_SETTINGS
    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
    "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
    "display" -> Settings.ACTION_DISPLAY_SETTINGS
    "sound" -> Settings.ACTION_SOUND_SETTINGS
    "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
    "apps" -> Settings.ACTION_APPLICATION_SETTINGS
    "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
    "data" -> Settings.ACTION_WIRELESS_SETTINGS
    "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
    "date" -> Settings.ACTION_DATE_SETTINGS
    else -> Settings.ACTION_SETTINGS
}
 
fun runDeviceAction(context: Context, a: MamiAction): String? {
    return try {
        when (a.type) {
            "flashlight" -> {
                val on = a.text.trim().lowercase() != "off"
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return "אין פלאש במכשיר הזה"
                cm.setTorchMode(id, on)
                if (on) "הדלקתי את הפנס" else "כיביתי את הפנס"
            }
            "volume" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val q = a.query.trim().lowercase()
                val step = maxOf(1, max / 6)
                val target = when {
                    q == "up" -> minOf(max, cur + step)
                    q == "down" -> maxOf(0, cur - step)
                    q == "mute" -> 0
                    q == "max" -> max
                    q.toIntOrNull() != null -> (q.toInt().coerceIn(0, 100) * max) / 100
                    else -> return "לא הבנתי לאיזו עוצמה לשנות"
                }
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                "עוצמת הקול עכשיו " + (target * 100 / max) + "%"
            }
            "media" -> {
                val code = when (a.query.trim().lowercase()) {
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                    "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
                    "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                    "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                "שלחתי פקודה לנגן"
            }
            "clipboard" -> {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("מאמי", a.text))
                "העתקתי ללוח"
            }
            "share" -> {
                val i = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, a.text)
                launchIntent(context, Intent.createChooser(i, "שיתוף"))
                "פתחתי שיתוף"
            }
            "email" -> {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + a.contact))
                    .putExtra(Intent.EXTRA_SUBJECT, a.query)
                    .putExtra(Intent.EXTRA_TEXT, a.text)
                launchIntent(context, i)
                "פתחתי מייל. לחץ על שליחה"
            }
            "calendar" -> {
                val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val start = fmt.parse(a.time.trim())?.time ?: return "לא הבנתי מתי האירוע"
                val dur = if (a.seconds > 0) a.seconds * 1000L else 3600000L
                val i = Intent(Intent.ACTION_INSERT)
