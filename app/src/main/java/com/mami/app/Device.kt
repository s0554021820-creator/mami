package com.mami.app

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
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

fun deviceAdminComponent(context: Context): ComponentName =
    ComponentName(context, MamiDeviceAdminReceiver::class.java)

class MamiDeviceAdminReceiver : DeviceAdminReceiver()

fun normalizeOnOff(raw: String): String {
    val q = raw.trim().lowercase()
    if (q in setOf("on", "off")) return q
    val on = listOf("הפעל", "תפעיל", "הדלק", "תדליק", "כן", "on")
    val off = listOf("כבה", "תכבה", "בטל", "תבטל", "כיבוי", "לא", "off")
    if (on.any { q.contains(it) }) return "on"
    if (off.any { q.contains(it) }) return "off"
    return q
}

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
        a.type == "clipboard" || a.type == "settings" || a.type == "speedy_cancel" ||
        a.type == "dnd"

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
    "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
    else -> Settings.ACTION_SETTINGS
}

fun normalizeVolumeWord(raw: String): String {
    val q = raw.trim().lowercase()
    if (q in setOf("up", "down", "mute", "max")) return q
    if (q.toIntOrNull() != null) return q
    val up = listOf("תגביר", "הגבר", "הגביר", "חזק יותר", "יותר חזק", "תעלה", "העלה")
    val down = listOf("תנמיך", "הנמך", "הנמיך", "שקט יותר", "יותר שקט", "תוריד", "הוריד")
    val mute = listOf("השתק", "תשתיק", "בלי קול", "ללא קול", "שקט לגמרי")
    val max = listOf("מקסימום", "הכי חזק", "הכי גבוה", "למקסימום")
    if (up.any { q.contains(it) }) return "up"
    if (down.any { q.contains(it) }) return "down"
    if (mute.any { q.contains(it) }) return "mute"
    if (max.any { q.contains(it) }) return "max"
    return q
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
                val q = normalizeVolumeWord(a.query)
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
                if (a.query.trim().lowercase() == "airplane") {
                    "אין לאפליקציות גישה להפעיל מצב טיסה ישירות מטעמי אבטחה של אנדרואיד, אז פתחתי את ההגדרה בשבילך: לחץ על המתג שם"
                } else {
                    "פתחתי את ההגדרות"
                }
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
                "מאמי תחכה ותתריע בשבילך. אפשר לעשות בינתיים כל דבר אחר"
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
                "מאמי עוקבת אחרי האתר ברקע ותתריע כשזה יקרה"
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
                    "מאמי מאזינה לקו. שים על רמקול, השאר את הטלפון קרוב, והמשך בענייניך. אתריע כשנציג יענה (ניסיוני)"
                } else {
                    "מאמי מחכה מוכנה, אבל חסרה הרשאת מיקרופון. לחץ פעם אחת על המיקרופון במאמי ואשר, ואז בקש שוב"
                }
            }
            "speedy_cancel" -> {
                SpeedyStore.clear(context)
                "ביטלתי את כל ההמתנות של מאמי מחכה"
            }
            "dnd" -> {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.isNotificationPolicyAccessGranted) {
                    launchIntent(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    "כדי שאוכל להפעיל ולכבות \"נא לא להפריע\" אני צריכה הרשאה מיוחדת. פתחתי את המסך: מצא שם את מאמי והדלק את המתג, ואז בקש שוב"
                } else {
                    when (normalizeOnOff(a.query.ifBlank { a.text })) {
                        "on" -> {
                            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
                            "הפעלתי נא לא להפריע"
                        }
                        "off" -> {
                            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                            "כיביתי נא לא להפריע"
                        }
                        else -> "לא הבנתי אם להפעיל או לכבות נא לא להפריע"
                    }
                }
            }
            "lock_device" -> {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                val admin = deviceAdminComponent(context)
                if (!dpm.isAdminActive(admin)) {
                    val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                        .putExtra(
                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "כדי שמאמי תוכל לנעול את המסך כשתבקש ממנה"
                        )
                    launchIntent(context, i)
                    "כדי שאוכל לנעול את המסך אני צריכה הרשאת מנהל מכשיר. פתחתי את המסך: אשר שם, ואז בקש שוב"
                } else {
                    dpm.lockNow()
                    "נעלתי את המסך"
                }
            }
            else -> null
        }
    } catch (e: Exception) {
        "לא הצלחתי לבצע: " + e.javaClass.simpleName
    }
}

fun fetchImage(prompt: String, highQuality: Boolean = false): File? {
    return try {
        val enc = Uri.encode(prompt)
        val side = if (highQuality) 1536 else 1024
        val seed = (0..999999).random()
        val conn = java.net.URL(
            "https://image.pollinations.ai/prompt/" + enc + "?width=" + side + "&height=" + side +
                "&seed=" + seed + "&nologo=true"
        ).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = if (highQuality) 180000 else 120000
        conn.setRequestProperty("User-Agent", "MamiApp/0.2")
        try {
            if (conn.responseCode !in 200..299) return null
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mami")
            dir.mkdirs()
            val f = File(dir, "mami_" + System.currentTimeMillis() + ".jpg")
            conn.inputStream.use { ins -> f.outputStream().use { o -> ins.copyTo(o) } }
            if (f.length() < 1000) null else f
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

fun searchContent(query: String): List<Pair<File, String>> {
    val words = query.lowercase().split(" ").filter { it.length > 1 }
    if (words.isEmpty()) return emptyList()
    val out = ArrayList<Pair<File, String>>()
    var visited = 0
    val root = Environment.getExternalStorageDirectory()
    val allowed = TEXT_EXT + OFFICE_EXT
    try {
        root.walkTopDown()
            .onEnter { d -> !d.name.startsWith(".") && d.name != "Android" && d.name != "cache" }
            .forEach { f ->
                if (out.size >= 12 || visited > 4000) return@forEach
                if (!f.isFile || f.length() > 5_000_000L) return@forEach
                val ext = f.extension.lowercase()
                if (ext !in allowed) return@forEach
                visited++
                val text = if (ext in OFFICE_EXT) officeText(f) else readTextSafe(f, 400000)
                val low = text.lowercase()
                if (words.all { low.contains(it) }) {
                    val i = low.indexOf(words[0]).coerceAtLeast(0)
                    val snip = text.substring(maxOf(0, i - 30), minOf(text.length, i + 70)).replace("\n", " ")
                    out.add(Pair(f, snip))
                }
            }
    } catch (e: Exception) {
    }
    return out
}

fun isRecentQuery(q: String): Boolean {
    val low = q.trim().lowercase()
    return listOf("אחרון", "אחרונה", "האחרון", "האחרונה", "הכי חדש", "הכי חדשה", "last", "latest", "recent")
        .any { low.contains(it) }
}

fun findRecentFile(hint: String): File? {
    val h = hint.lowercase()
    val base = Environment.getExternalStorageDirectory()
    val dirs = ArrayList<File>()
    val wantsShot = listOf("צילום מסך", "צילומי מסך", "screenshot").any { h.contains(it) }
    val wantsPhoto = listOf("תמונה", "תמונות", "צילום", "photo", "image", "picture").any { h.contains(it) }
    val wantsVideo = listOf("סרטון", "סרטונים", "וידאו", "video").any { h.contains(it) }
    val wantsDownload = listOf("הורדה", "הורדות", "download").any { h.contains(it) }
    if (wantsShot) {
        dirs.add(File(base, "Pictures/Screenshots"))
        dirs.add(File(base, "DCIM/Screenshots"))
    }
    if (wantsPhoto) {
        dirs.add(File(base, "DCIM/Camera"))
        dirs.add(File(base, "Pictures"))
    }
    if (wantsVideo) {
        dirs.add(File(base, "DCIM/Camera"))
        dirs.add(File(base, "Movies"))
    }
    if (wantsDownload) dirs.add(File(base, "Download"))
    if (dirs.isEmpty()) {
        dirs.add(File(base, "DCIM/Camera"))
        dirs.add(File(base, "Pictures"))
        dirs.add(File(base, "Download"))
    }
    var best: File? = null
    for (d in dirs.distinct()) {
        val files = d.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: continue
        val newest = files.maxByOrNull { it.lastModified() } ?: continue
        if (best == null || newest.lastModified() > best!!.lastModified()) best = newest
    }
    return best
}
