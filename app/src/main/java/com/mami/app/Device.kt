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
import android.graphics.Bitmap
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

// האם המשתמש ביקש פענוח/המרה הפוכה (לעומת קידוד).
fun wantsDecode(a: MamiAction): Boolean {
    // בודקים את שדות ההנחיה (app/query), לא את ה-payload עצמו (text)
    val s = (a.app + " " + a.query).lowercase()
    return s.contains("decode") || s.contains("פענ")
}

fun isAuto(a: MamiAction): Boolean =
    a.type == "flashlight" || a.type == "volume" || a.type == "media" ||
        a.type == "clipboard" || a.type == "settings" || a.type == "speedy_cancel" ||
        a.type == "dnd" || a.type == "brightness" || a.type == "ringer_mode" || a.type == "rotation" ||
        a.type == "screen_timeout" || a.type == "font_scale" || a.type == "habit" ||
        a.type == "telegram_link" || a.type == "shizuku" || a.type == "diagnose" || a.type == "language" ||
        a.type == "appearance" ||
        // יכולות מידע/פתיחה מהירות בסגנון סירי - פועלות מיד בלי אישור נפרד
        a.type == "random" || a.type == "world_time" || a.type == "notifications_read" ||
        a.type == "camera" || a.type == "nearby" || a.type == "app_usage" ||
        a.type == "find_contact" ||
        a.type == "whatsapp_open" || a.type == "social_profile" ||
        a.type == "battery_status" || a.type == "storage_info" || a.type == "network_info" ||
        a.type == "password_gen" || a.type == "unit_convert" || a.type == "add_event" ||
        a.type == "gematria" || a.type == "hebrew_date" ||
        a.type == "text_stats" || a.type == "ring_phone" || a.type == "share_location" ||
        a.type == "loan_calc" || a.type == "percent" || a.type == "tip_calc" ||
        a.type == "roman" || a.type == "base_convert" || a.type == "morse" || a.type == "reverse_text" ||
        a.type == "base64" || a.type == "hash" || a.type == "url_encode" || a.type == "color_convert" ||
        a.type == "caesar" || a.type == "binary_text" || a.type == "uuid" ||
        a.type == "case_convert" || a.type == "sort_lines" || a.type == "json_pretty" ||
        a.type == "number_to_words" || a.type == "lorem" || a.type == "slugify" ||
        a.type == "stats" || a.type == "percent_change" || a.type == "gcd_lcm" ||
        a.type == "prime_check" || a.type == "factorial" || a.type == "word_frequency" ||
        a.type == "date_diff" || a.type == "age_calc" || a.type == "day_of_week" ||
        a.type == "timestamp" || a.type == "palindrome" || a.type == "count_occurrences" ||
        a.type == "id_check" || a.type == "random_color" || a.type == "shuffle" ||
        a.type == "leet" || a.type == "flip_text" || a.type == "extract_info" ||
        a.type == "fibonacci" || a.type == "luhn" || a.type == "phone_format" ||
        a.type == "acronym" || a.type == "scramble" || a.type == "magic8" ||
        a.type == "temp_convert" || a.type == "bmi" || a.type == "vat" ||
        a.type == "discount" || a.type == "compound_interest" || a.type == "dice" ||
        a.type == "random_number" || a.type == "pick_random" || a.type == "speed_calc" ||
        a.type == "zodiac" || a.type == "water_intake" || a.type == "bmr" ||
        a.type == "time_convert" || a.type == "split_bill" ||
        a.type == "quick_count" || a.type == "pet_age" || a.type == "tip_split" ||
        a.type == "password_strength" || a.type == "storage_convert" || a.type == "angle_convert" ||
        a.type == "fuel_cost" || a.type == "electricity_cost" || a.type == "days_until" ||
        a.type == "numerology" || a.type == "geometry" || a.type == "coord_distance" ||
        a.type == "cooking_convert" || a.type == "ohms_law" || a.type == "length_convert" ||
        a.type == "weight_convert" || a.type == "nato_spell" || a.type == "leap_year" ||
        a.type == "contrast_check" || a.type == "color_name" || a.type == "planet_weight" ||
        a.type == "pressure_convert" || a.type == "power_convert" || a.type == "energy_convert" ||
        a.type == "fuel_efficiency" || a.type == "resistor_color" || a.type == "wind_chill" ||
        a.type == "unit_price" || a.type == "grade_letter" || a.type == "wind_direction" || a.type == "typing_speed" ||
        a.type == "heat_index" || a.type == "dew_point" || a.type == "download_time" || a.type == "reading_time" ||
        a.type == "coin_flip" || a.type == "shoe_size" || a.type == "golden_ratio" || a.type == "ratio_simplify" ||
        a.type == "prime_factors" || a.type == "planet_age" ||
        a.type == "lottery" || a.type == "team_split" || a.type == "savings_goal" ||
        a.type == "sleep_calc" || a.type == "calories_burned" ||
        a.type == "scale_convert" || a.type == "concrete_calc" || a.type == "paint_calc" ||
        a.type == "tiles_calc" || a.type == "stairs_calc" || a.type == "cmyk_convert" ||
        a.type == "hsl_convert" || a.type == "color_complement" || a.type == "dpi_calc" ||
        a.type == "aspect_ratio" || a.type == "stock_profit" || a.type == "cagr" ||
        a.type == "risk_position" || a.type == "dividend_yield" || a.type == "gpa" ||
        a.type == "grade_needed" || a.type == "quadratic" || a.type == "score_calc" ||
        a.type == "study_time" || a.type == "roi" || a.type == "rule_of_72" ||
        a.type == "inflation_adjust" || a.type == "pe_ratio" || a.type == "break_even_avg" ||
        a.type == "portfolio_alloc" || a.type == "proportion" || a.type == "fraction_convert" ||
        a.type == "number_format" || a.type == "discount_chain" || a.type == "running_pace" ||
        a.type == "time_between" || a.type == "time_add" || a.type == "week_number" ||
        a.type == "area_unit" || a.type == "speed_unit" || a.type == "volume_unit" ||
        a.type == "remove_duplicates" || a.type == "add_line_numbers" || a.type == "trim_text" ||
        a.type == "email_valid" || a.type == "card_type" || a.type == "reverse_words" ||
        a.type == "action_items" || a.type == "extract_dates" || a.type == "extract_numbers" ||
        a.type == "checklist" || a.type == "csv_table" ||
        a.type == "heart_rate_zones" || a.type == "one_rep_max" || a.type == "macros" ||
        a.type == "ideal_weight" || a.type == "timezone_diff" || a.type == "word_to_pages"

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
    "notifications" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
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
                val mode = a.text.trim().lowercase()
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return "אין פלאש במכשיר הזה"
                when {
                    mode == "off" || mode.contains("כב") -> {
                        TorchFx.stop()
                        cm.setTorchMode(id, false)
                        "כיביתי את הפנס"
                    }
                    mode.contains("sos") -> {
                        TorchFx.blinkSos(cm, id)
                        "מהבהבת SOS בפנס (··· --- ···)"
                    }
                    mode.contains("strobe") || mode.contains("הבהוב") || mode.contains("סטרוב") -> {
                        TorchFx.strobe(cm, id)
                        "הפעלתי הבהוב פנס (אמרי \"כבי פנס\" כדי לעצור)"
                    }
                    else -> {
                        TorchFx.stop()
                        cm.setTorchMode(id, true)
                        "הדלקתי את הפנס"
                    }
                }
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
                val q = a.query.trim().lowercase()
                val want = (a.text + " " + a.query).trim().lowercase()
                val turnOn = want.contains("on") || want.contains("הדלק") || want.contains("הפעל") || want.contains("פתח")
                val turnOff = want.contains("off") || want.contains("כבה") || want.contains("סגור") || want.contains("נתק")
                // כיבוי/הדלקה *שקטים* דרך Shizuku (אם מאושר) - בלי לפתוח מסך.
                val isData = q == "data" || q.contains("סלולר") || q.contains("נתונים")
                if ((turnOn || turnOff) && ShizukuManager.hasPermission() &&
                    (q == "wifi" || q == "bluetooth" || q == "airplane" || isData)) {
                    val name: String
                    val ok: Boolean
                    when {
                        q == "wifi" -> { name = "Wi-Fi"; ok = ShizukuManager.setWifi(turnOn) }
                        q == "bluetooth" -> { name = "Bluetooth"; ok = ShizukuManager.setBluetooth(turnOn) }
                        q == "airplane" -> { name = "מצב טיסה"; ok = ShizukuManager.setAirplane(turnOn) }
                        else -> { name = "נתונים סלולריים"; ok = ShizukuManager.setData(turnOn) }
                    }
                    if (ok) return if (turnOn) "הדלקתי $name ✅ (בשקט, דרך Shizuku)" else "כיביתי $name ✅ (בשקט, דרך Shizuku)"
                    // אם נכשל - ממשיכים לדרכים בלי Shizuku למטה.
                }
                // בלי Shizuku: מאמי לוחצת על המתג לבד דרך שירות הנגישות (מאחורי הקלעים).
                if (turnOn || turnOff) {
                    val kind = when {
                        q == "wifi" -> "wifi"
                        q == "bluetooth" -> "bluetooth"
                        q == "airplane" -> "airplane"
                        isData -> "data"
                        else -> ""
                    }
                    if (kind.isNotEmpty()) AutoSys.tryToggle(kind, turnOn)?.let { return it }
                }
                launchIntent(context, Intent(settingsAction(a.query)))
                if (!AutoSys.accOn())
                    "פתחתי את ההגדרה. כדי שאעשה את זה לבד מאחורי הקלעים (בלי לפתוח כלום) - הפעל/י פעם אחת את שירות הנגישות של מאמי בהגדרות המכשיר, ואז אני אלחץ על המתג בעצמי."
                else if (q == "airplane")
                    "אנדרואיד לא מאפשר לאף אפליקציה לשנות מצב טיסה לבד, אז פתחתי לך את ההגדרה - לחץ/י על המתג"
                else
                    "פתחתי את ההגדרות (לא הצלחתי למצוא את המתג לבד במכשיר הזה)"
            }
            "device_setting" -> {
                // שינוי הגדרת מכשיר "מאחורי המסך". שכבת האישור (ב-MamiScreen) כבר
                // דאגה שפעולה רגישה לא תגיע לכאן בשקט - אבל כגבול קשיח נוסף אנחנו
                // חוסמים גם כאן כל ניסיון לגעת בכספים/אבטחה בשקט.
                val target = (a.query + " " + a.app).trim().lowercase()
                val valText = a.text.trim().lowercase()
                if (SettingsPolicy.isSensitiveSetting(target + " " + valText)) {
                    try { launchIntent(context, Intent(settingsAction(a.query))) } catch (e: Exception) {}
                    return "זו הגדרת אבטחה/כספים רגישה - אני לא נוגעת בה בשקט 🔒. פתחתי לך את המסך המתאים כדי שתשנה/י ידנית אם תרצה/י."
                }
                val on = valText.contains("on") || valText.contains("enable") || valText.contains("true") ||
                    valText.contains("הדלק") || valText.contains("הפעל") || valText.contains("פתח") ||
                    valText.contains("כן") || valText.contains("1")
                val off = valText.contains("off") || valText.contains("disable") || valText.contains("false") ||
                    valText.contains("כבה") || valText.contains("סגור") || valText.contains("בטל") ||
                    valText.contains("נתק") || valText.contains("0")
                val desired = if (off && !on) false else true
                if (ShizukuManager.hasPermission()) {
                    val res: Pair<String, Boolean>? = when {
                        target.contains("location") || target.contains("מיקום") || target.contains("gps") ->
                            "מיקום" to ShizukuManager.setLocation(desired)
                        target.contains("nfc") ->
                            "NFC" to ShizukuManager.setNfc(desired)
                        target.contains("dark") || target.contains("כהה") || target.contains("לילה") || target.contains("night") ->
                            "מצב כהה" to ShizukuManager.setDarkMode(desired)
                        target.contains("battery saver") || target.contains("חיסכון") || target.contains("חסכון") || target.contains("low power") ->
                            "חיסכון בסוללה" to ShizukuManager.setBatterySaver(desired)
                        target.contains("rotat") || target.contains("סיבוב") ->
                            "סיבוב אוטומטי" to ShizukuManager.setAutoRotate(desired)
                        target.contains("adaptive") || target.contains("בהירות אוטומט") ->
                            "בהירות אוטומטית" to ShizukuManager.setAdaptiveBrightness(desired)
                        target.contains("stay") || target.contains("ער בזמן טעינה") || target.contains("ער בטעינה") ->
                            "מסך ער בזמן טעינה" to ShizukuManager.setStayAwake(desired)
                        target.contains("wifi") || target.contains("וויפי") || target.contains("אלחוט") ->
                            "Wi-Fi" to ShizukuManager.setWifi(desired)
                        target.contains("bluetooth") || target.contains("בלוטות") ->
                            "Bluetooth" to ShizukuManager.setBluetooth(desired)
                        // צורה כללית מתקדמת: app=namespace (system/secure/global), query=key, text=value
                        // secure חסום: שם יושבות הפעלת נגישות, מקלדות ומקורות התקנה. AI לא משנה אותם.
                        a.app.trim().lowercase() in listOf("system", "global") &&
                            a.query.isNotBlank() && a.text.isNotBlank() ->
                            a.query.trim() to ShizukuManager.putSetting(a.app, a.query, a.text)
                        else -> null
                    }
                    if (res != null) {
                        if (res.second) {
                            return (if (desired) "הדלקתי" else "כיביתי") + " " + res.first + " ✅ (בשקט, דרך Shizuku)"
                        }
                        try { launchIntent(context, Intent(settingsAction(a.query))) } catch (e: Exception) {}
                        return "ניסיתי לשנות " + res.first + " אבל זה לא עבד במכשיר הזה, אז פתחתי את ההגדרות כדי שתשנה/י ידנית."
                    }
                }
                // בלי Shizuku: ננסה לבד - הגדרות system דרך הרשאת "שינוי הגדרות",
                // ומתגים דרך שירות הנגישות (מאמי לוחצת בעצמה).
                AutoSys.resolveDeviceSetting(context, target, desired)?.let { return it }
                // נפילה אחרונה: פתיחת מסך ההגדרות המתאים.
                try { launchIntent(context, Intent(settingsAction(a.query))) } catch (e: Exception) {}
                if (ShizukuManager.hasPermission())
                    "לא זיהיתי בדיוק איזו הגדרה - פתחתי את ההגדרות כדי שתשנה/י ידנית."
                else if (!AutoSys.accOn())
                    "פתחתי את ההגדרה. כדי שאעשה שינויים כאלה לבד מאחורי המסך - הפעל/י פעם אחת את שירות הנגישות של מאמי בהגדרות המכשיר."
                else
                    "פתחתי את מסך ההגדרות המתאים (לא הצלחתי לשנות את זה לבד במכשיר הזה)."
            }
            "appearance" -> {
                // שינוי המראה של האפליקציה דרך הצ'אט (צבעים/רקע/כהה-בהיר/גודל).
                // חי ונשמר מיד. בטוח והפיך לחלוטין ("איפוס מראה").
                applyAppearance(context, (a.query + " " + a.text).trim())
            }
            "brightness" -> {
                // בהירות מסך. דורש הרשאת "שינוי הגדרות מערכת" - אם אין, פותחים אותה.
                if (!Settings.System.canWrite(context)) {
                    try {
                        launchIntent(context, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName)))
                    } catch (e: Exception) {
                    }
                    return "כדי לשנות בהירות אני צריכה הרשאת \"שינוי הגדרות מערכת\". פתחתי את המסך - אשר/י למאמי ואז בקש/י שוב."
                }
                val q = a.query.trim().lowercase()
                val cur = try { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) } catch (e: Exception) { 128 }
                if (q.contains("auto") || q.contains("אוטומט")) {
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                    return "העברתי את הבהירות למצב אוטומטי"
                }
                val step = 48
                val target = when {
                    q == "up" || q.contains("הגבר") || q.contains("חזק") || q.contains("בהיר") -> minOf(255, cur + step)
                    q == "down" || q.contains("הנמך") || q.contains("עמעם") || q.contains("חלש") -> maxOf(10, cur - step)
                    q == "max" || q.contains("מקסימ") -> 255
                    q == "min" || q.contains("מינימ") -> 10
                    q.filter { it.isDigit() }.toIntOrNull() != null -> (q.filter { it.isDigit() }.toInt().coerceIn(1, 100) * 255 / 100)
                    else -> return "לא הבנתי לאיזו בהירות (אפשר: הגבר/הנמך/מקסימום/50%)"
                }
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, target)
                "בהירות המסך עכשיו " + (target * 100 / 255) + "%"
            }
            "ringer_mode" -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val q = a.query.trim().lowercase() + " " + a.text.trim().lowercase()
                val mode = when {
                    q.contains("silent") || q.contains("שקט") || q.contains("השתק") -> AudioManager.RINGER_MODE_SILENT
                    q.contains("vibrate") || q.contains("רטט") || q.contains("ויבר") -> AudioManager.RINGER_MODE_VIBRATE
                    q.contains("normal") || q.contains("רגיל") || q.contains("צליל") || q.contains("קול") -> AudioManager.RINGER_MODE_NORMAL
                    else -> return "לא הבנתי - אפשר: שקט, רטט, או רגיל"
                }
                // מצב שקט/רטט דורש הרשאת "גישה לנא לא להפריע" ב-Android M+.
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (mode != AudioManager.RINGER_MODE_NORMAL && !nm.isNotificationPolicyAccessGranted) {
                    try {
                        launchIntent(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    } catch (e: Exception) {
                    }
                    return "כדי לעבור לשקט/רטט אני צריכה הרשאת \"נא לא להפריע\". פתחתי את המסך - אשר/י למאמי ואז בקש/י שוב."
                }
                try {
                    am.ringerMode = mode
                } catch (e: SecurityException) {
                    return "אין לי כרגע הרשאה לשנות את מצב הצלצול."
                }
                when (mode) {
                    AudioManager.RINGER_MODE_SILENT -> "העברתי למצב שקט 🔇"
                    AudioManager.RINGER_MODE_VIBRATE -> "העברתי למצב רטט 📳"
                    else -> "העברתי למצב צלצול רגיל 🔔"
                }
            }
            "rotation" -> {
                if (!Settings.System.canWrite(context)) {
                    try {
                        launchIntent(context, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName)))
                    } catch (e: Exception) {
                    }
                    return "כדי לשלוט בסיבוב המסך אני צריכה הרשאת \"שינוי הגדרות מערכת\". פתחתי את המסך - אשר/י ואז בקש/י שוב."
                }
                val q = a.query.trim().lowercase() + " " + a.text.trim().lowercase()
                val auto = when {
                    q.contains("unlock") || q.contains("auto") || q.contains("שחרר") || q.contains("אוטומט") || q.contains("פתח") -> true
                    q.contains("lock") || q.contains("נעל") || q.contains("קבע") || q.contains("off") -> false
                    else -> return "לא הבנתי - אפשר: נעל סיבוב, או שחרר סיבוב"
                }
                Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (auto) 1 else 0)
                if (auto) "שחררתי את נעילת הסיבוב - המסך יסתובב אוטומטית 🔄" else "נעלתי את סיבוב המסך 🔒"
            }
            "screen_timeout" -> {
                if (!Settings.System.canWrite(context)) {
                    try { launchIntent(context, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))) } catch (e: Exception) {}
                    return "כדי לשנות את זמן כיבוי המסך אני צריכה הרשאת \"שינוי הגדרות מערכת\". פתחתי את המסך - אשר/י ואז בקש/י שוב."
                }
                val q = a.query.trim().lowercase() + " " + a.text.trim().lowercase()
                val secs = Regex("\\d+").find(q)?.value?.toIntOrNull()
                val ms = when {
                    q.contains("מקסימ") || q.contains("max") || q.contains("ארוך") -> 1800000     // 30 דק'
                    q.contains("דקות") && secs != null -> secs * 60000
                    q.contains("דקה") -> 60000
                    secs != null && secs <= 60 -> secs * 1000
                    secs != null -> secs * 1000
                    else -> return "לכמה זמן? (למשל: 30 שניות, 2 דקות, מקסימום)"
                }.coerceIn(15000, 1800000)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
                "המסך ייכבה אחרי " + (if (ms >= 60000) (ms / 60000).toString() + " דקות" else (ms / 1000).toString() + " שניות") + " של חוסר פעילות"
            }
            "font_scale" -> {
                if (!Settings.System.canWrite(context)) {
                    try { launchIntent(context, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))) } catch (e: Exception) {}
                    return "כדי לשנות את גודל הטקסט אני צריכה הרשאת \"שינוי הגדרות מערכת\". פתחתי את המסך - אשר/י ואז בקש/י שוב."
                }
                val q = a.query.trim().lowercase() + " " + a.text.trim().lowercase()
                val cur = try { Settings.System.getFloat(context.contentResolver, Settings.System.FONT_SCALE) } catch (e: Exception) { 1.0f }
                val target = when {
                    q.contains("גדול") || q.contains("הגדל") || q.contains("big") || q.contains("up") -> minOf(1.5f, cur + 0.15f)
                    q.contains("קטן") || q.contains("הקטן") || q.contains("small") || q.contains("down") -> maxOf(0.85f, cur - 0.15f)
                    q.contains("רגיל") || q.contains("normal") || q.contains("איפוס") || q.contains("reset") -> 1.0f
                    else -> return "לשנות גודל טקסט איך? (גדול יותר / קטן יותר / רגיל)"
                }
                Settings.System.putFloat(context.contentResolver, Settings.System.FONT_SCALE, target)
                "שיניתי את גודל הטקסט (פי " + String.format(Locale.US, "%.2f", target) + "). ייתכן שצריך לפתוח מחדש אפליקציות כדי לראות את השינוי."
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
            "random" -> randomResult(a)
            "world_time" -> worldTime(a.query.ifBlank { a.city })
            "camera" -> {
                val wantsVideo = a.query.trim().lowercase().let {
                    it.contains("video") || it.contains("וידאו") || it.contains("סרטון")
                }
                val act = if (wantsVideo) {
                    android.provider.MediaStore.INTENT_ACTION_VIDEO_CAMERA
                } else {
                    android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
                }
                launchIntent(context, Intent(act))
                if (wantsVideo) "פתחתי את המצלמה לצילום וידאו" else "פתחתי את המצלמה"
            }
            "nearby" -> {
                val q = a.query.ifBlank { a.text }
                if (q.isBlank()) return "מה לחפש בקרבת מקום?"
                // geo query פותח את אפליקציית המפות עם חיפוש סביב המיקום הנוכחי
                val uri = Uri.parse("geo:0,0?q=" + Uri.encode(q))
                val i = Intent(Intent.ACTION_VIEW, uri)
                try {
                    launchIntent(context, i)
                } catch (e: Exception) {
                    launchIntent(
                        context,
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/" + Uri.encode(q)))
                    )
                }
                "מחפשת $q בקרבת מקום ופותחת במפות"
            }
            "notifications_read" -> readNotifications(context, a.query)
            "app_usage" -> appUsageToday(context)
            "battery_status" -> batteryStatus(context)
            "storage_info" -> storageInfo(context)
            "network_info" -> networkInfo(context)
            "password_gen" -> generatePassword(a.query.ifBlank { a.text })
            "unit_convert" -> convertUnits(a.query.ifBlank { a.text })
                ?: "לא הצלחתי להבין את ההמרה. נסה לדוגמה: \"כמה 5 מייל בקילומטרים\"."
            "add_event" -> openCalendarEvent(
                context,
                a.text.ifBlank { a.query },
                a.time,
                a.city,
                a.seconds
            )
            "gematria" -> gematria(a.query.ifBlank { a.text })
            "hebrew_date" -> hebrewDateToday()
            "text_stats" -> textStats(a.text.ifBlank { a.query })
            "ring_phone" -> ringPhone(context, if (a.seconds > 0) a.seconds else 15)
            "share_location" -> shareLocation(context)
            "loan_calc" -> loanCalc(a.query.ifBlank { a.text })
            "percent" -> percentCalc(a.query.ifBlank { a.text })
            "tip_calc" -> tipCalc(a.query.ifBlank { a.text })
            "roman" -> romanConvert(a.query.ifBlank { a.text })
            "base_convert" -> baseConvert(a.query.ifBlank { a.text })
            "morse" -> morseConvert(a.text.ifBlank { a.query })
            "reverse_text" -> reverseText(a.text.ifBlank { a.query })
            "base64" -> base64Tool(a.text.ifBlank { a.query }, wantsDecode(a))
            "hash" -> hashTool(a.text.ifBlank { a.query }, a.app)
            "url_encode" -> urlTool(a.text.ifBlank { a.query }, wantsDecode(a))
            "color_convert" -> colorConvert(a.query.ifBlank { a.text })
            "caesar" -> caesarTool(a.text, a.query)
            "binary_text" -> binaryTextTool(a.text.ifBlank { a.query }, wantsDecode(a))
            "uuid" -> uuidTool()
            "case_convert" -> caseConvert(a.text.ifBlank { a.query }, a.query)
            "sort_lines" -> sortLines(a.text.ifBlank { a.query }, a.query)
            "json_pretty" -> jsonPretty(a.text.ifBlank { a.query })
            "number_to_words" -> numberToWordsHe(a.query.ifBlank { a.text })
            "lorem" -> loremIpsum(a.query.ifBlank { a.text })
            "slugify" -> slugify(a.text.ifBlank { a.query })
            "stats" -> statsTool(a.query.ifBlank { a.text })
            "percent_change" -> percentChange(a.query.ifBlank { a.text })
            "gcd_lcm" -> gcdLcm(a.query.ifBlank { a.text })
            "prime_check" -> primeCheck(a.query.ifBlank { a.text })
            "factorial" -> factorialTool(a.query.ifBlank { a.text })
            "word_frequency" -> wordFrequency(a.text.ifBlank { a.query })
            "date_diff" -> dateDiff(a.query.ifBlank { a.text })
            "age_calc" -> ageCalc(a.query.ifBlank { a.text })
            "day_of_week" -> dayOfWeekTool(a.query.ifBlank { a.text })
            "timestamp" -> timestampTool(a.query.ifBlank { a.text })
            "palindrome" -> palindromeTool(a.text.ifBlank { a.query })
            "count_occurrences" -> countOccurrences(a.query, a.text)
            "id_check" -> checkIsraeliId(a.query.ifBlank { a.text })
            "random_color" -> randomColor()
            "shuffle" -> shuffleList(a.text.ifBlank { a.query })
            "leet" -> leetSpeak(a.text.ifBlank { a.query })
            "flip_text" -> flipText(a.text.ifBlank { a.query })
            "extract_info" -> extractInfo(a.text.ifBlank { a.query })
            "fibonacci" -> fibonacci(a.query.ifBlank { a.text })
            "luhn" -> luhnCheck(a.query.ifBlank { a.text })
            "phone_format" -> phoneFormat(a.query.ifBlank { a.text })
            "acronym" -> acronym(a.text.ifBlank { a.query })
            "scramble" -> scramble(a.text.ifBlank { a.query })
            "magic8" -> magic8()
            "temp_convert" -> convertTemp(a.query.ifBlank { a.text })
            "bmi" -> calcBmi(a.query.ifBlank { a.text })
            "vat" -> calcVat(a.query.ifBlank { a.text })
            "discount" -> calcDiscount(a.query.ifBlank { a.text })
            "compound_interest" -> compoundInterest(a.query.ifBlank { a.text })
            "dice" -> rollDice(a.query.ifBlank { a.text })
            "random_number" -> randomNumber(a.query.ifBlank { a.text })
            "pick_random" -> pickRandom(a.text.ifBlank { a.query })
            "speed_calc" -> speedCalc(a.query.ifBlank { a.text })
            "zodiac" -> zodiacSign(a.query.ifBlank { a.text })
            "water_intake" -> waterIntake(a.query.ifBlank { a.text })
            "bmr" -> calcBmr(a.query.ifBlank { a.text })
            "time_convert" -> timeConvert(a.query.ifBlank { a.text })
            "split_bill" -> splitBill(a.query.ifBlank { a.text })
            "quick_count" -> quickCount(a.text.ifBlank { a.query })
            "pet_age" -> petAge(a.query.ifBlank { a.text })
            "tip_split" -> tipSplit(a.query.ifBlank { a.text })
            "password_strength" -> passwordStrength(a.text.ifBlank { a.query })
            "storage_convert" -> storageConvert(a.query.ifBlank { a.text })
            "angle_convert" -> angleConvert(a.query.ifBlank { a.text })
            "fuel_cost" -> fuelCost(a.query.ifBlank { a.text })
            "electricity_cost" -> electricityCost(a.query.ifBlank { a.text })
            "days_until" -> daysUntil(a.query.ifBlank { a.text })
            "numerology" -> numerology(a.text.ifBlank { a.query })
            "geometry" -> geometry(a.query.ifBlank { a.text })
            "coord_distance" -> coordDistance(a.query.ifBlank { a.text })
            "cooking_convert" -> cookingConvert(a.query.ifBlank { a.text })
            "ohms_law" -> ohmsLaw(a.query.ifBlank { a.text })
            "length_convert" -> lengthConvert(a.query.ifBlank { a.text })
            "weight_convert" -> weightConvert(a.query.ifBlank { a.text })
            "nato_spell" -> natoSpell(a.text.ifBlank { a.query })
            "leap_year" -> leapYear(a.query.ifBlank { a.text })
            "contrast_check" -> contrastCheck(a.query.ifBlank { a.text })
            "color_name" -> colorName(a.query.ifBlank { a.text })
            "planet_weight" -> planetWeight(a.query.ifBlank { a.text })
            "pressure_convert" -> pressureConvert(a.query.ifBlank { a.text })
            "power_convert" -> powerConvert(a.query.ifBlank { a.text })
            "energy_convert" -> energyConvert(a.query.ifBlank { a.text })
            "fuel_efficiency" -> fuelEfficiency(a.query.ifBlank { a.text })
            "resistor_color" -> resistorColor(a.query.ifBlank { a.text })
            "wind_chill" -> windChill(a.query.ifBlank { a.text })
            "unit_price" -> unitPrice(a.query.ifBlank { a.text })
            "grade_letter" -> gradeLetter(a.query.ifBlank { a.text })
            "wind_direction" -> windDirection(a.query.ifBlank { a.text })
            "typing_speed" -> typingSpeed(a.query.ifBlank { a.text })
            "heat_index" -> heatIndex(a.query.ifBlank { a.text })
            "dew_point" -> dewPoint(a.query.ifBlank { a.text })
            "download_time" -> downloadTime(a.query.ifBlank { a.text })
            "reading_time" -> readingTime(a.query.ifBlank { a.text })
            "coin_flip" -> coinFlip()
            "shoe_size" -> shoeSize(a.query.ifBlank { a.text })
            "golden_ratio" -> goldenRatio(a.query.ifBlank { a.text })
            "ratio_simplify" -> ratioSimplify(a.query.ifBlank { a.text })
            "prime_factors" -> primeFactors(a.query.ifBlank { a.text })
            "planet_age" -> planetAge(a.query.ifBlank { a.text })
            "github_create_issue" -> {
                val token = loadApiKey(context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE), "github_token")
                githubCreateIssue(token, a.app.ifBlank { a.query }, a.query, a.text)
            }
            "github_write" -> {
                val token = loadApiKey(context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE), "github_token")
                githubWriteFile(token, a.app, a.query, a.text, a.contact)
            }
            "telegram_send" -> {
                val token = loadApiKey(context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE), "telegram_token")
                telegramSend(token, a.contact.ifBlank { a.query }, a.text)
            }
            "lottery" -> lottery(a.query.ifBlank { a.text })
            "team_split" -> teamSplit(a.text.ifBlank { a.query })
            "savings_goal" -> savingsGoal(a.query.ifBlank { a.text })
            "sleep_calc" -> sleepCalc(a.query.ifBlank { a.text })
            "calories_burned" -> caloriesBurned(a.query.ifBlank { a.text })
            "scale_convert" -> scaleConvert(a.query.ifBlank { a.text })
            "concrete_calc" -> concreteCalc(a.query.ifBlank { a.text })
            "paint_calc" -> paintCalc(a.query.ifBlank { a.text })
            "tiles_calc" -> tilesCalc(a.query.ifBlank { a.text })
            "stairs_calc" -> stairsCalc(a.query.ifBlank { a.text })
            "cmyk_convert" -> cmykConvert(a.query.ifBlank { a.text })
            "hsl_convert" -> hslConvert(a.query.ifBlank { a.text })
            "color_complement" -> colorComplement(a.query.ifBlank { a.text })
            "dpi_calc" -> dpiCalc(a.query.ifBlank { a.text })
            "aspect_ratio" -> aspectRatio(a.query.ifBlank { a.text })
            "stock_profit" -> stockProfit(a.query.ifBlank { a.text })
            "cagr" -> cagrCalc(a.query.ifBlank { a.text })
            "risk_position" -> riskPosition(a.query.ifBlank { a.text })
            "dividend_yield" -> dividendYield(a.query.ifBlank { a.text })
            "gpa" -> gpaCalc(a.query.ifBlank { a.text })
            "grade_needed" -> gradeNeeded(a.query.ifBlank { a.text })
            "quadratic" -> quadratic(a.query.ifBlank { a.text })
            "score_calc" -> scoreCalc(a.query.ifBlank { a.text })
            "study_time" -> studyTime(a.query.ifBlank { a.text })
            "roi" -> roiCalc(a.query.ifBlank { a.text })
            "rule_of_72" -> ruleOf72(a.query.ifBlank { a.text })
            "inflation_adjust" -> inflationAdjust(a.query.ifBlank { a.text })
            "pe_ratio" -> peRatio(a.query.ifBlank { a.text })
            "break_even_avg" -> breakEvenAvg(a.query.ifBlank { a.text })
            "portfolio_alloc" -> portfolioAlloc(a.query.ifBlank { a.text })
            "proportion" -> proportion(a.query.ifBlank { a.text })
            "fraction_convert" -> fractionConvert(a.query.ifBlank { a.text })
            "number_format" -> numberFormat(a.query.ifBlank { a.text })
            "discount_chain" -> discountChain(a.query.ifBlank { a.text })
            "running_pace" -> runningPace(a.query.ifBlank { a.text })
            "time_between" -> timeBetween(a.query.ifBlank { a.text })
            "time_add" -> timeAdd(a.query.ifBlank { a.text })
            "week_number" -> weekNumber(a.query.ifBlank { a.text })
            "area_unit" -> areaUnit(a.query.ifBlank { a.text })
            "speed_unit" -> speedUnit(a.query.ifBlank { a.text })
            "volume_unit" -> volumeUnit(a.query.ifBlank { a.text })
            "remove_duplicates" -> removeDuplicates(a.text.ifBlank { a.query })
            "add_line_numbers" -> addLineNumbers(a.text.ifBlank { a.query })
            "trim_text" -> trimText(a.text.ifBlank { a.query })
            "email_valid" -> emailValid(a.query.ifBlank { a.text })
            "card_type" -> cardType(a.query.ifBlank { a.text })
            "reverse_words" -> reverseWords(a.text.ifBlank { a.query })
            "action_items" -> actionItems(a.text.ifBlank { a.query })
            "extract_dates" -> extractDates(a.text.ifBlank { a.query })
            "extract_numbers" -> extractNumbers(a.text.ifBlank { a.query })
            "checklist" -> checklist(a.text.ifBlank { a.query })
            "habit" -> handleHabit(context, a)
            "shizuku" -> handleShizuku(context, a)
            "diagnose" -> diagnoseDevice(context)
            "language" -> handleLanguage(context, a)
            "uninstall_app", "force_stop", "clear_app", "reboot" -> handleShizukuAppOp(context, a)
            "csv_table" -> csvTable(a.text.ifBlank { a.query })
            "heart_rate_zones" -> heartRateZones(a.query.ifBlank { a.text })
            "one_rep_max" -> oneRepMax(a.query.ifBlank { a.text })
            "macros" -> macros(a.query.ifBlank { a.text })
            "ideal_weight" -> idealWeight(a.query.ifBlank { a.text })
            "timezone_diff" -> timezoneDiff(a.query.ifBlank { a.text })
            "word_to_pages" -> wordToPages(a.query.ifBlank { a.text })
            else -> null
        }
    } catch (e: Exception) {
        "לא הצלחתי לבצע: " + e.javaClass.simpleName
    }
}

// קוראת דף אינטרנט אמיתי (לא חיפוש) ומחזירה טקסט נקי ממנו, בלי שרת משלנו -
// ישירות מהטלפון, בדיוק כמו שחיפוש האינטרנט כבר עובד.
// קריאת "מאמר" נקייה: מסירה תפריטים/כותרות/פוטר/סקריפטים ומעדיפה את גוף התוכן,
// כדי שמאמי תוכל לסכם עמוד אינטרנט בצורה טובה (קריאה+סיכום אוטומטי).
fun readArticle(url: String, maxChars: Int = 9000): String? {
    return try {
        val fixed = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
        val doc = org.jsoup.Jsoup.connect(fixed)
            .userAgent(BROWSER_UA)
            .timeout(15000)
            .followRedirects(true)
            .get()
        val title = doc.title()
        // מסירים אלמנטים שאינם תוכן
        doc.select("script, style, nav, header, footer, aside, form, noscript, " +
            ".nav, .menu, .sidebar, .ad, .ads, .advertisement, .cookie, .popup, .share, .comments")
            .remove()
        // מעדיפים <article> או main אם קיימים
        val main = doc.selectFirst("article") ?: doc.selectFirst("main") ?: doc.body()
        // אוספים פסקאות וכותרות משנה כדי לשמור מבנה
        val parts = ArrayList<String>()
        main?.select("h1, h2, h3, p, li")?.forEach { el ->
            val t = el.text().trim()
            if (t.length >= 25 || el.tagName().startsWith("h")) {
                val prefix = if (el.tagName().startsWith("h")) "\n## " else ""
                if (t.isNotBlank()) parts.add(prefix + t)
            }
        }
        var text = parts.joinToString("\n").trim()
        if (text.length < 200) text = main?.text()?.trim() ?: ""
        if (text.isBlank()) null
        else ((if (title.isNotBlank()) "כותרת: $title\n\n" else "") + text).take(maxChars) +
            "\n\nהנחיה: סכמי בעברית את עיקרי העמוד בכמה נקודות ברורות, וסיימי בשאלה אם להעמיק."
    } catch (e: Exception) {
        null
    }
}

fun fetchUrlText(url: String, maxChars: Int = 6000): String? {
    return try {
        val fixed = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
        val doc = org.jsoup.Jsoup.connect(fixed)
            .userAgent(BROWSER_UA)
            .timeout(15000)
            .followRedirects(true)
            .get()
        val title = doc.title()
        val text = doc.body()?.text() ?: ""
        if (text.isBlank()) null
        else ((if (title.isNotBlank()) "כותרת: $title\n\n" else "") + text).take(maxChars)
    } catch (e: Exception) {
        null
    }
}

// קורא למחבר/סקיל חיצוני: שולח את הקלט ב-POST (JSON) לכתובת שהמשתמש הגדיר,
// ומחזיר את גוף התשובה (טקסט או JSON) חתוך לאורך סביר. זה מה שמאפשר לחבר
// שירותים/סקילים מהאינטרנט למאמי - בדיוק כמו מחבר בקלוד.
fun callSkillEndpoint(url: String, input: String, maxChars: Int = 6000, auth: String = ""): String? {
    return try {
        val fixed = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
        val conn = java.net.URL(fixed).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "application/json, text/plain, */*")
        // אימות למחבר (כמו מחבר מאובטח בקלוד): אם יש "שם: ערך" נשלח ככותרת מותאמת,
        // אחרת נשלח כ-Authorization (למשל "Bearer sk-...").
        val a = auth.trim()
        if (a.isNotEmpty()) {
            val idx = a.indexOf(':')
            if (idx in 1 until a.length - 1 && !a.substring(0, idx).contains(' ')) {
                conn.setRequestProperty(a.substring(0, idx).trim(), a.substring(idx + 1).trim())
            } else {
                conn.setRequestProperty("Authorization", a)
            }
        }
        val body = org.json.JSONObject().put("input", input).put("query", input).toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        if (resp.isBlank()) return if (code in 200..299) "(המחבר החזיר תשובה ריקה)" else "המחבר החזיר שגיאה $code"
        // אם זה JSON עם שדה טקסט מוכר - מחזירים אותו, אחרת את הגוף כמו שהוא.
        val trimmed = resp.trim()
        val pretty = try {
            if (trimmed.startsWith("{")) {
                val o = org.json.JSONObject(trimmed)
                o.optString("output").ifBlank {
                    o.optString("result").ifBlank {
                        o.optString("text").ifBlank {
                            o.optString("say").ifBlank {
                                o.optString("message").ifBlank { trimmed }
                            }
                        }
                    }
                }
            } else trimmed
        } catch (e: Exception) {
            trimmed
        }
        pretty.take(maxChars)
    } catch (e: Exception) {
        null
    }
}

// מאתר כתובת של קובץ מדיה (וידאו/תמונה/שמע) בתוך תשובת מחבר (טקסט או JSON).
// מאפשר לחבר API אמיתי שמייצר וידאו/תמונה ומחזיר קישור - ומאמי תוריד ותציג אותו.
fun extractMediaUrl(resp: String): String? {
    val mediaExt = "(?:mp4|mov|webm|mkv|m4v|png|jpe?g|gif|webp|bmp|mp3|wav|m4a|ogg|aac)"
    // קודם: קישור ישיר לקובץ מדיה
    Regex("https?://[^\\s\"'<>]+?\\.$mediaExt(?:\\?[^\\s\"'<>]*)?", RegexOption.IGNORE_CASE)
        .find(resp)?.let { return it.value }
    // אחרת: שדה JSON נפוץ עם כתובת
    for (field in listOf("video_url", "videoUrl", "video", "image_url", "imageUrl", "image",
            "audio_url", "audio", "output", "result", "url", "file", "download")) {
        val m = Regex("\"" + field + "\"\\s*:\\s*\"(https?://[^\"]+)\"", RegexOption.IGNORE_CASE).find(resp)
        if (m != null) return m.groupValues[1]
    }
    return null
}

// מאתר כתובת "מעקב" (polling) בתוך תשובה של מחבר שמייצר וידאו/תמונה באופן אסינכרוני.
// רוב שירותי יצירת הווידאו (Replicate/fal/Runway וכו') לא מחזירים את הסרטון מיד -
// הם מחזירים מזהה משימה וכתובת לבדיקת סטטוס. כאן מאתרים את הכתובת הזו.
fun extractPollUrl(resp: String): String? {
    // Replicate: "urls":{"get":"https://..."}
    Regex("\"get\"\\s*:\\s*\"(https?://[^\"]+)\"", RegexOption.IGNORE_CASE).find(resp)?.let { return it.groupValues[1] }
    for (field in listOf("status_url", "statusUrl", "poll_url", "pollUrl", "status", "polling_url",
            "result_url", "resultUrl", "href", "self", "task_url", "job_url")) {
        val m = Regex("\"" + field + "\"\\s*:\\s*\"(https?://[^\"]+)\"", RegexOption.IGNORE_CASE).find(resp)
        if (m != null) return m.groupValues[1]
    }
    return null
}

// פותר מדיה מתשובת מחבר: אם יש קישור ישיר - מחזיר אותו; אם זו משימה אסינכרונית
// (יצירת וידאו וכו') - עוקב אחרי כתובת הסטטוס עד שהמדיה מוכנה (עד ~4 דקות), ואז
// מחזיר את הקישור. חייב לרוץ ברקע. onProgress מאפשר לעדכן את המשתמש בינתיים.
fun resolveConnectorMediaUrl(resp: String, auth: String, onProgress: ((String) -> Unit)? = null): String? {
    extractMediaUrl(resp)?.let { return it }
    var pollUrl = extractPollUrl(resp) ?: return null
    val maxTries = 40 // ~4 דקות (40 * 6 שניות)
    for (attempt in 1..maxTries) {
        try { Thread.sleep(6000) } catch (e: InterruptedException) { return null }
        if (attempt == 3 || attempt == 10 || attempt == 20) onProgress?.invoke("עדיין מעבד את הווידאו... (יצירת וידאו לוקחת בדרך כלל דקה-שתיים)")
        val polled = try {
            val fixed = if (!pollUrl.startsWith("http")) "https://$pollUrl" else pollUrl
            val conn = java.net.URL(fixed).openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Accept", "application/json, */*")
            val a = auth.trim()
            if (a.isNotEmpty()) {
                val idx = a.indexOf(':')
                if (idx in 1 until a.length - 1 && !a.substring(0, idx).contains(' ')) {
                    conn.setRequestProperty(a.substring(0, idx).trim(), a.substring(idx + 1).trim())
                } else conn.setRequestProperty("Authorization", a)
            }
            val code = conn.responseCode
            val s = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            conn.disconnect()
            s
        } catch (e: Exception) { "" }
        if (polled.isBlank()) continue
        // המדיה מוכנה?
        extractMediaUrl(polled)?.let { return it }
        // כישלון מפורש?
        val low = polled.lowercase()
        if (Regex("\"status\"\\s*:\\s*\"(failed|error|canceled|cancelled)\"").containsMatchIn(low)) return null
        // כתובת מעקב מעודכנת (למקרה שהשתנתה)
        extractPollUrl(polled)?.let { pollUrl = it }
    }
    return null
}

private fun mediaKindFor(url: String, contentType: String?): String {
    val u = url.lowercase()
    val ct = (contentType ?: "").lowercase()
    return when {
        ct.startsWith("video/") || Regex("\\.(mp4|mov|webm|mkv|m4v)(\\?|$)").containsMatchIn(u) -> "video"
        ct.startsWith("audio/") || Regex("\\.(mp3|wav|m4a|ogg|aac)(\\?|$)").containsMatchIn(u) -> "audio"
        ct.startsWith("image/") || Regex("\\.(png|jpe?g|gif|webp|bmp)(\\?|$)").containsMatchIn(u) -> "image"
        else -> "image"
    }
}

// מוריד קובץ מדיה מכתובת לתיקייה הציבורית המתאימה (Movies/Pictures/Music → Mami),
// ומחזיר את הקובץ ואת סוגו ("video"/"image"/"audio"), או null בכישלון.
fun downloadConnectorMedia(url: String): Pair<File, String>? {
    return try {
        val fixed = if (!url.startsWith("http")) "https://$url" else url
        val conn = java.net.URL(fixed).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        if (conn.responseCode !in 200..299) { conn.disconnect(); return null }
        val kind = mediaKindFor(fixed, conn.contentType)
        val ext = when (kind) {
            "video" -> "mp4"; "audio" -> "mp3"; else -> "jpg"
        }
        val dirType = when (kind) {
            "video" -> Environment.DIRECTORY_MOVIES
            "audio" -> Environment.DIRECTORY_MUSIC
            else -> Environment.DIRECTORY_PICTURES
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(dirType), "Mami").also { it.mkdirs() }
        val out = File(dir, "connector_" + System.currentTimeMillis() + "." + ext)
        conn.inputStream.use { input -> out.outputStream().use { o -> input.copyTo(o) } }
        conn.disconnect()
        if (out.length() <= 0L) null else Pair(out, kind)
    } catch (e: Exception) {
        null
    }
}

// כלי HTTP כללי - מאפשר למאמי לקרוא לכל API חיצוני באופן דינמי (GET/POST),
// בלי צורך להגדיר מחבר מראש. מחזיר את גוף התשובה חתוך. חלק מיכולת ה"סוכן":
// מאמי קוראת ל-API, מקבלת תוצאה וממשיכה.
// מוצא את מחרוזת האימות (auth) של מחבר מחובר לפי כתובת הבקשה, כדי ש-http_request
// יוכל באמת לפעול על שירות שהמשתמש חיבר (למשל Vercel) בלי שה-AI יצטרך להחזיק את הטוקן.
fun connectorAuthForUrl(url: String, skills: List<Skill>, prefs: android.content.SharedPreferences): String {
    fun hostOf(u: String): String = try {
        java.net.URL(if (u.startsWith("http")) u else "https://$u").host.lowercase()
    } catch (e: Exception) { "" }
    val host = hostOf(url)
    if (host.isBlank()) return ""
    // מחברים חיים שהמשתמש חיבר (Skill עם url + auth)
    skills.forEach { sk ->
        if (sk.url.isNotBlank() && sk.auth.isNotBlank()) {
            val h = hostOf(sk.url)
            if (h.isNotBlank() && (host == h || host.endsWith(".$h") || h.endsWith(".$host"))) return sk.auth
        }
    }
    // מחברים מובנים
    if (host == "api.github.com" || host.endsWith(".github.com")) {
        val t = loadApiKey(prefs, "github_token"); if (t.isNotBlank()) return "Bearer $t"
    }
    return ""
}

fun httpRequest(url: String, method: String, body: String, auth: String = "", maxChars: Int = 6000): String {
    return try {
        val fixed = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
        val m = method.trim().uppercase().ifBlank { if (body.isBlank()) "GET" else "POST" }
        val conn = java.net.URL(fixed).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = if (m in listOf("GET", "POST", "PUT", "DELETE", "PATCH")) m else "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", "MamiApp/0.2")
        conn.setRequestProperty("Accept", "application/json, text/plain, */*")
        // אימות אוטומטי של מחבר מחובר: "שם: ערך" -> כותרת מותאמת, אחרת Authorization.
        val av = auth.trim()
        if (av.isNotEmpty()) {
            val idx = av.indexOf(':')
            if (idx in 1 until av.length - 1 && !av.substring(0, idx).contains(' ')) {
                conn.setRequestProperty(av.substring(0, idx).trim(), av.substring(idx + 1).trim())
            } else {
                conn.setRequestProperty("Authorization", av)
            }
        }
        if (body.isNotBlank() && conn.requestMethod != "GET") {
            conn.doOutput = true
            val isJson = body.trim().startsWith("{") || body.trim().startsWith("[")
            conn.setRequestProperty("Content-Type", if (isJson) "application/json; charset=utf-8" else "text/plain; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        if (resp.isBlank()) "קוד תשובה $code (גוף ריק)" else "קוד $code:\n" + resp.trim().take(maxChars)
    } catch (e: Exception) {
        "הקריאה ל-API נכשלה: " + (e.message ?: "שגיאה")
    }
}

// שמירת קוד לקובץ אמיתי בתיקיית Documents/Mami, שאפשר לפתוח/לשתף/להמשיך לפתח.
fun saveCodeFile(name: String, code: String): File? {
    return try {
        if (code.isBlank()) return null
        val safe = name.trim().replace("/", "_").ifBlank { "code_" + System.currentTimeMillis() }
        val finalName = if (safe.contains(".")) safe else "$safe.txt"
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val f = File(dir, finalName)
        f.writeText(code, Charsets.UTF_8)
        if (f.length() < 1) null else f
    } catch (e: Exception) {
        null
    }
}

fun createWebsiteFile(title: String, htmlContent: String): File? {
    return try {
        if (htmlContent.isBlank()) return null
        val looksFull = htmlContent.contains("<html", ignoreCase = true)
        val finalHtml = if (looksFull) {
            htmlContent
        } else {
            "<!DOCTYPE html>\n<html lang=\"he\" dir=\"rtl\"><head><meta charset=\"UTF-8\">" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
                "<title>" + title.ifBlank { "האתר שלי" } + "</title></head><body>" +
                htmlContent + "</body></html>"
        }
        val safeTitle = title.ifBlank { "אתר" }
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
            .trim()
            .take(40)
            .ifBlank { "אתר" }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami/Websites")
        dir.mkdirs()
        val f = File(dir, safeTitle.replace(' ', '_') + "_" + System.currentTimeMillis() + ".html")
        f.writeText(finalHtml, Charsets.UTF_8)
        if (f.length() < 10) null else f
    } catch (e: Exception) {
        null
    }
}

fun createCsvFile(title: String, csvContent: String): File? {
    return try {
        val safeTitle = title.ifBlank { "טבלה" }
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
            .trim()
            .take(40)
            .ifBlank { "טבלה" }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val f = File(dir, safeTitle.replace(' ', '_') + "_" + System.currentTimeMillis() + ".csv")
        // תו BOM בתחילת הקובץ כדי שאקסל יזהה נכון UTF-8 (כולל עברית) וירינדר RTL תקין
        val normalized = csvContent.replace("\r\n", "\n").replace("\r", "\n")
        f.writeText("﻿" + normalized, Charsets.UTF_8)
        if (f.length() < 2) null else f
    } catch (e: Exception) {
        null
    }
}

private val CURRENCY_WORDS = mapOf(
    "דולר" to "USD", "דולרים" to "USD", "usd" to "USD",
    "שקל" to "ILS", "שקלים" to "ILS", "ils" to "ILS", "nis" to "ILS",
    "יורו" to "EUR", "אירו" to "EUR", "eur" to "EUR",
    "לירה" to "GBP", "פאונד" to "GBP", "gbp" to "GBP",
    "ין" to "JPY", "jpy" to "JPY",
    "פרנק" to "CHF", "chf" to "CHF",
    "דולר קנדי" to "CAD", "cad" to "CAD",
    "דולר אוסטרלי" to "AUD", "aud" to "AUD"
)

fun parseCurrencyQuery(query: String): Triple<Double, String, String>? {
    val q = query.trim()
    val amountMatch = Regex("[0-9]+([.,][0-9]+)?").find(q) ?: return null
    val amount = amountMatch.value.replace(",", ".").toDoubleOrNull() ?: return null
    val isoCodes = Regex("\\b[A-Za-z]{3}\\b").findAll(q).map { it.value.uppercase() }.toList()
    val found = ArrayList<String>()
    for (code in isoCodes) found.add(code)
    if (found.size < 2) {
        val lower = q.lowercase()
        for ((word, code) in CURRENCY_WORDS.entries.sortedByDescending { it.key.length }) {
            if (lower.contains(word.lowercase()) && code !in found) {
                found.add(code)
            }
        }
    }
    if (found.size < 2) return null
    return Triple(amount, found[0], found[1])
}

fun convertCurrency(amount: Double, from: String, to: String): String? {
    return try {
        val f = from.uppercase().trim()
        val t = to.uppercase().trim()
        val conn = java.net.URL("https://open.er-api.com/v6/latest/" + Uri.encode(f))
            .openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        conn.setRequestProperty("User-Agent", "MamiApp/0.2")
        try {
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(text)
            val rates = obj.optJSONObject("rates") ?: return null
            if (!rates.has(t)) return null
            val rate = rates.getDouble(t)
            val result = amount * rate
            String.format(Locale("he"), "%.2f %s = %.2f %s (שער: 1 %s = %.4f %s)", amount, f, result, t, f, rate, t)
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

fun wikiSummary(query: String): String? {
    return try {
        val enc = Uri.encode(query.trim().replace(' ', '_'))
        val conn = java.net.URL("https://he.wikipedia.org/api/rest_v1/page/summary/$enc")
            .openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "MamiApp/0.2")
        try {
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(text)
            val title = obj.optString("title", query)
            val extract = obj.optString("extract", "")
            if (extract.isBlank()) null else title + ":\n" + extract
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

fun dateCalc(query: String): String? {
    return try {
        val found = Regex("([0-9]{1,2})[./]([0-9]{1,2})[./]([0-9]{2,4})").findAll(query).mapNotNull {
            val d = it.groupValues[1].toInt()
            val m = it.groupValues[2].toInt()
            var y = it.groupValues[3].toInt()
            if (y < 100) y += 2000
            try {
                java.time.LocalDate.of(y, m, d)
            } catch (e: Exception) {
                null
            }
        }.toList()
        if (found.isEmpty()) return null
        val today = java.time.LocalDate.now()
        val hebrewDays = listOf("שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת", "ראשון")
        fun dayName(d: java.time.LocalDate) = hebrewDays[d.dayOfWeek.value - 1]
        fun fmt(d: java.time.LocalDate) = "" + d.dayOfMonth + "/" + d.monthValue + "/" + d.year
        if (found.size == 1) {
            val d = found[0]
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, d)
            val desc = when {
                days == 0L -> "היום"
                days > 0 -> "בעוד " + days + " ימים"
                else -> "לפני " + (-days) + " ימים"
            }
            fmt(d) + " הוא יום " + dayName(d) + ", " + desc
        } else {
            val a = found[0]
            val b = found[1]
            val days = kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(a, b))
            "ההפרש בין " + fmt(a) + " ל-" + fmt(b) + " הוא " + days + " ימים"
        }
    } catch (e: Exception) {
        null
    }
}

fun generatePassword(length: Int = 16, includeSymbols: Boolean = true): String {
    val lower = "abcdefghijklmnopqrstuvwxyz"
    val upper = lower.uppercase()
    val digits = "0123456789"
    val symbols = "!@#$%^&*-_=+?"
    var pool = lower + upper + digits
    if (includeSymbols) pool += symbols
    val rnd = java.security.SecureRandom()
    val len = length.coerceIn(8, 64)
    return (1..len).map { pool[rnd.nextInt(pool.length)] }.joinToString("")
}

fun generateQrCode(content: String, size: Int = 700, wantBarcode: Boolean = false): File? {
    return try {
        if (content.isBlank()) return null
        val format = if (wantBarcode) com.google.zxing.BarcodeFormat.CODE_128 else com.google.zxing.BarcodeFormat.QR_CODE
        val w = if (wantBarcode) size else size
        val h = if (wantBarcode) (size / 3).coerceAtLeast(150) else size
        val writer = com.google.zxing.MultiFormatWriter()
        val matrix = writer.encode(content, format, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        for (x in 0 until w) {
            for (y in 0 until h) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mami")
        dir.mkdirs()
        val prefix = if (wantBarcode) "barcode_" else "qr_"
        val f = File(dir, prefix + System.currentTimeMillis() + ".png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (f.length() < 50) null else f
    } catch (e: Exception) {
        null
    }
}

// יצירת תמונה דרך NVIDIA (מודל FLUX) - איכות גבוהה כשיש מפתח NVIDIA.
// מחזיר File או null (אז נופלים חזרה ל-pollinations).
fun fetchImageNvidia(prompt: String, key: String, highQuality: Boolean = false): File? {
    if (key.isBlank()) return null
    return try {
        val side = if (highQuality) 1024 else 768
        val body = org.json.JSONObject().apply {
            put("prompt", prompt)
            put("width", side)
            put("height", side)
            put("steps", if (highQuality) 50 else 30)
            put("seed", (0..999999).random())
        }.toString()
        val conn = java.net.URL("https://ai.api.nvidia.com/v1/genai/black-forest-labs/flux.1-dev")
            .openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 180000
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer " + key)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        conn.outputStream.use { it.write(body.toByteArray()) }
        try {
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            val arts = org.json.JSONObject(resp).optJSONArray("artifacts") ?: return null
            if (arts.length() == 0) return null
            var b64 = arts.getJSONObject(0).optString("base64", "")
            if (b64.isBlank()) return null
            val comma = b64.indexOf(",")
            if (b64.startsWith("data:") && comma > 0) b64 = b64.substring(comma + 1)
            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mami")
            dir.mkdirs()
            val f = File(dir, "mami_" + System.currentTimeMillis() + ".jpg")
            f.outputStream().use { it.write(bytes) }
            if (f.length() < 1000) null else f
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

// עריכת תמונה קיימת לפי הוראה (image-to-image) דרך NVIDIA FLUX Kontext.
// שומר על הדמות/ההרכב ומשנה לפי ההוראה (למשל "תחליף רקע", "תוסיף כובע").
// מחזיר File או null (אז נופלים חזרה לתיאור+יצירה מחדש).
fun fetchImageEditNvidia(instruction: String, bmp: android.graphics.Bitmap, key: String): File? {
    if (key.isBlank()) return null
    return try {
        val b64in = bitmapToBase64Jpeg(bmp, 85)
        val body = org.json.JSONObject().apply {
            put("prompt", instruction)
            put("image", "data:image/jpeg;base64,$b64in")
            put("steps", 50)
            put("seed", (0..999999).random())
        }.toString()
        val conn = java.net.URL("https://ai.api.nvidia.com/v1/genai/black-forest-labs/flux.1-kontext-dev")
            .openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 180000
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer " + key)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        conn.outputStream.use { it.write(body.toByteArray()) }
        try {
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            val arts = org.json.JSONObject(resp).optJSONArray("artifacts") ?: return null
            if (arts.length() == 0) return null
            var b64 = arts.getJSONObject(0).optString("base64", "")
            if (b64.isBlank()) return null
            val comma = b64.indexOf(",")
            if (b64.startsWith("data:") && comma > 0) b64 = b64.substring(comma + 1)
            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mami")
            dir.mkdirs()
            val f = File(dir, "mami_edit_" + System.currentTimeMillis() + ".jpg")
            f.outputStream().use { it.write(bytes) }
            if (f.length() < 1000) null else f
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

// יצירת תמונה עם המודל Gemini 2.5 Flash Image ("ננו בננה") של גוגל.
// דורש מפתח Gemini. איכות גבוהה במיוחד, במיוחד בעריכת תמונות ושמירת דמות.
fun fetchImageGemini(prompt: String, key: String): File? {
    if (key.isBlank()) return null
    return try {
        val body = org.json.JSONObject().apply {
            put("contents", org.json.JSONArray().put(
                org.json.JSONObject().put("parts", org.json.JSONArray().put(
                    org.json.JSONObject().put("text", prompt)
                ))
            ))
        }.toString()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-image:generateContent?key=" + key
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 180000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toByteArray()) }
        try {
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            saveGeminiImage(resp)
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

// עריכת תמונה קיימת עם Gemini ("ננו בננה") - שומר על הדמות ומשנה לפי ההוראה.
fun fetchImageEditGemini(instruction: String, bmp: android.graphics.Bitmap, key: String): File? {
    if (key.isBlank()) return null
    return try {
        val b64in = bitmapToBase64Jpeg(bmp, 90)
        val parts = org.json.JSONArray()
            .put(org.json.JSONObject().put("text", instruction))
            .put(org.json.JSONObject().put("inline_data", org.json.JSONObject()
                .put("mime_type", "image/jpeg").put("data", b64in)))
        val body = org.json.JSONObject().put("contents",
            org.json.JSONArray().put(org.json.JSONObject().put("parts", parts))).toString()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-image:generateContent?key=" + key
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 180000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toByteArray()) }
        try {
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            saveGeminiImage(resp)
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

// מחלץ את התמונה (base64) מתשובת Gemini ושומר לקובץ.
private fun saveGeminiImage(resp: String): File? {
    return try {
        val cands = org.json.JSONObject(resp).optJSONArray("candidates") ?: return null
        if (cands.length() == 0) return null
        val parts = cands.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return null
        var b64 = ""
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            val inline = p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data")
            if (inline != null) { b64 = inline.optString("data", ""); if (b64.isNotBlank()) break }
        }
        if (b64.isBlank()) return null
        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mami")
        dir.mkdirs()
        val f = File(dir, "mami_gemini_" + System.currentTimeMillis() + ".jpg")
        f.outputStream().use { it.write(bytes) }
        if (f.length() < 1000) null else f
    } catch (e: Exception) {
        null
    }
}

fun fetchImage(prompt: String, highQuality: Boolean = false, nvidiaKey: String = "", geminiKey: String = ""): File? {
    // קודם ננו בננה (Gemini) אם יש מפתח - האיכות הכי טובה.
    fetchImageGemini(prompt, geminiKey)?.let { return it }
    // אחר כך NVIDIA (איכות גבוהה) אם יש מפתח, אחרת / כגיבוי - pollinations החינמי.
    fetchImageNvidia(prompt, nvidiaKey, highQuality)?.let { return it }
    // גיבוי חינמי (בלי מפתח) - pollinations. מנסים כמה וריאנטים כי השירות לפעמים
    // לא זמין/חוסם עם מודל מסוים, כדי להגדיל את הסיכוי שתמיד תהיה תמונה.
    val enc = Uri.encode(prompt)
    val side = if (highQuality) 1536 else 1024
    val variants = listOf(
        "https://image.pollinations.ai/prompt/$enc?width=$side&height=$side&seed=${(0..999999).random()}&nologo=true&model=flux",
        "https://image.pollinations.ai/prompt/$enc?width=$side&height=$side&seed=${(0..999999).random()}&nologo=true",
        "https://image.pollinations.ai/prompt/$enc?seed=${(0..999999).random()}&nologo=true"
    )
    for (u in variants) {
        try {
            val conn = java.net.URL(u).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 20000
            conn.readTimeout = if (highQuality) 180000 else 120000
            conn.setRequestProperty("User-Agent", "MamiApp/0.2")
            try {
                if (conn.responseCode !in 200..299) continue
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Mami")
                dir.mkdirs()
                val f = File(dir, "mami_" + System.currentTimeMillis() + ".jpg")
                conn.inputStream.use { ins -> f.outputStream().use { o -> ins.copyTo(o) } }
                if (f.length() >= 1000) return f
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            // ממשיכים לווריאנט הבא
        }
    }
    return null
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
    val wantsAudio = listOf("הקלטה", "הקלטות", "שיחה", "אודיו", "קול", "קולי", "recording", "audio", "voice").any { h.contains(it) }
    val wantsDownload = listOf("הורדה", "הורדות", "download").any { h.contains(it) }
    if (wantsShot) {
        // המשתמש ביקש במפורש צילום מסך - מחפשים רק בתיקיות צילומי המסך, כדי שלא
        // ניקח בטעות תמונת מצלמה או הורדה חדשה יותר.
        dirs.add(File(base, "Pictures/Screenshots"))
        dirs.add(File(base, "DCIM/Screenshots"))
        dirs.add(File(base, "Pictures/Screenshot"))
    }
    if (wantsPhoto && !wantsShot) {
        dirs.add(File(base, "DCIM/Camera"))
        dirs.add(File(base, "Pictures"))
    }
    if (wantsVideo) {
        dirs.add(File(base, "DCIM/Camera"))
        dirs.add(File(base, "Movies"))
    }
    if (wantsAudio) {
        dirs.add(File(base, "Recordings"))
        dirs.add(File(base, "Music"))
        dirs.add(File(base, "Sounds"))
        dirs.add(File(base, "Music/Recordings"))
        dirs.add(File(base, "Download"))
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

// ממפה שם שפה (בעברית או באנגלית, כמו שהמשתמשת או ה-AI יכתבו) לקוד שפה שה-TTS של אנדרואיד
// מכיר, כדי שקריאה של תרגום תישמע במבטא/קול של שפת היעד ולא תמיד בעברית.
// אם המכשיר לא מתקין מראש את חבילת הקול של אותה שפה, Android עדיין ינסה (לפעמים בקול חלופי),
// וב-sendUserText יש חזרה אוטומטית לעברית בתור הבא כך שזה אף פעם לא "נתקע" בשפה אחרת.
private val TRANSLATE_LANG_WORDS: Map<String, java.util.Locale> = mapOf(
    "אנגלית" to java.util.Locale("en", "US"),
    "english" to java.util.Locale("en", "US"),
    "ערבית" to java.util.Locale("ar"),
    "arabic" to java.util.Locale("ar"),
    "רוסית" to java.util.Locale("ru"),
    "russian" to java.util.Locale("ru"),
    "צרפתית" to java.util.Locale("fr"),
    "french" to java.util.Locale("fr"),
    "ספרדית" to java.util.Locale("es"),
    "spanish" to java.util.Locale("es"),
    "גרמנית" to java.util.Locale("de"),
    "german" to java.util.Locale("de"),
    "איטלקית" to java.util.Locale("it"),
    "italian" to java.util.Locale("it"),
    "פורטוגזית" to java.util.Locale("pt"),
    "portuguese" to java.util.Locale("pt"),
    "סינית" to java.util.Locale("zh"),
    "chinese" to java.util.Locale("zh"),
    "יפנית" to java.util.Locale("ja"),
    "japanese" to java.util.Locale("ja"),
    "עברית" to java.util.Locale("he", "IL"),
    "hebrew" to java.util.Locale("he", "IL")
)

fun translateLocaleFor(targetLangName: String): java.util.Locale? {
    val q = targetLangName.trim().lowercase()
    if (q.isBlank()) return null
    for ((word, locale) in TRANSLATE_LANG_WORDS) {
        if (q.contains(word.lowercase())) return locale
    }
    return null
}

// קריאת תוכן לוח ההעתקה, לפי בקשה בלבד - בלי לפקוח/לנטר אותו ברקע
// (בכוונה "חד-פעמי" ולא ניטור מתמשך, כדי לא לסכן חשיפת סיסמאות/קודי אימות שמעתיקים אנשים)
fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    val item = clip.getItemAt(0)
    val text = item.coerceToText(context)?.toString()
    return if (text.isNullOrBlank()) null else text
}

// העתקת טקסט ללוח ההעתקה (כתיבה, לא רק קריאה).
fun copyToClipboard(context: Context, text: String): Boolean {
    return try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("מאמי", text))
        true
    } catch (e: Exception) {
        false
    }
}

// סטטוס מכשיר: סוללה, אחסון, רשת, דגם וגרסה.
fun deviceStatus(context: Context): String {
    val sb = StringBuilder()
    try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        if (level in 0..100) sb.append("🔋 סוללה: " + level + "%" + (if (charging) " (בטעינה)" else "") + "\n")
    } catch (e: Exception) {
    }
    try {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024 * 1024)
        val totalGb = stat.totalBytes / (1024.0 * 1024 * 1024)
        sb.append(String.format("💾 אחסון פנוי: %.1fGB מתוך %.1fGB\n", freeGb, totalGb))
    } catch (e: Exception) {
    }
    try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val type = when {
            caps == null -> "לא מחובר"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "נתונים סלולריים"
            else -> "מחובר"
        }
        sb.append("📶 רשת: " + type + "\n")
    } catch (e: Exception) {
    }
    sb.append("📱 " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL +
        " · אנדרואיד " + android.os.Build.VERSION.RELEASE)
    return sb.toString().trim()
}

// הגדרת טפט (מסך הבית) מתוך קובץ תמונה.
fun setWallpaperFromFile(context: Context, f: File): Boolean {
    return try {
        val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath) ?: return false
        android.app.WallpaperManager.getInstance(context).setBitmap(bmp)
        true
    } catch (e: Exception) {
        false
    }
}

data class SmsEntry(val address: String, val body: String, val timestamp: Long)

// קריאת SMS לפי בקשה (on-demand) דרך ה-ContentResolver, לא Receiver מתמיד -
// כדי לא לנטר כל הודעה נכנסת ברקע, אלא רק לענות כששואלים.
// דורש הרשאת android.permission.READ_SMS (מסוכנת, נשאלת בזמן ריצה).
fun readRecentSms(context: Context, who: String, maxResults: Int = 10): List<SmsEntry> {
    val result = ArrayList<SmsEntry>()
    try {
        val uri = android.provider.Telephony.Sms.CONTENT_URI
        val projection = arrayOf(
            android.provider.Telephony.Sms.ADDRESS,
            android.provider.Telephony.Sms.BODY,
            android.provider.Telephony.Sms.DATE
        )
        val phone = if (who.isNotBlank()) resolvePhone(context, who) else null
        val cursor = context.contentResolver.query(uri, projection, null, null, "date DESC")
        cursor?.use { c ->
            val addrIdx = c.getColumnIndex(android.provider.Telephony.Sms.ADDRESS)
            val bodyIdx = c.getColumnIndex(android.provider.Telephony.Sms.BODY)
            val dateIdx = c.getColumnIndex(android.provider.Telephony.Sms.DATE)
            while (c.moveToNext() && result.size < maxResults) {
                val addr = c.getString(addrIdx) ?: ""
                val body = c.getString(bodyIdx) ?: ""
                val date = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                val matches = who.isBlank() ||
                    addr.contains(who, ignoreCase = true) ||
                    (phone != null && addr.filter { it.isDigit() }.endsWith(phone.filter { it.isDigit() }.takeLast(7)))
                if (matches) result.add(SmsEntry(addr, body, date))
            }
        }
    } catch (_: Exception) {
    }
    return result
}

// חילוץ קוד אימות (OTP) מתוך רשימת הודעות אחרונות: רצף 4-8 ספרות, מעדיף 6.
fun extractOtpFrom(list: List<SmsEntry>): Pair<String, SmsEntry>? {
    for (e in list) {
        val matches = Regex("\\b(\\d{4,8})\\b").findAll(e.body).map { it.groupValues[1] }.toList()
        val code = matches.firstOrNull { it.length == 6 }
            ?: matches.firstOrNull { it.length == 4 || it.length == 5 }
            ?: matches.firstOrNull()
        if (code != null) return Pair(code, e)
    }
    return null
}

// ============================================================
// יכולות בסגנון סירי: הגרלה (מטבע/קוביה/מספר/בחירה), שעה בעולם, קריאת התראות.
// ============================================================

// הגרלה: מטבע, קוביה, מספר אקראי בטווח, או בחירת אחד מרשימה.
fun randomResult(a: MamiAction): String {
    val q = a.query.trim().lowercase()
    val text = a.text.trim()

    // בחירה מתוך רשימה: "פיצה, סושי, המבורגר" (ב-text או ב-query עם פסיקים)
    val listSource = when {
        text.contains(",") || text.contains("،") || text.contains("|") -> text
        q.contains("pick") || q.contains("בחר") || q.contains("choose") -> text
        else -> ""
    }
    if (listSource.isNotBlank()) {
        val opts = listSource.split(",", "،", "|", "\n").map { it.trim() }.filter { it.isNotBlank() }
        if (opts.size >= 2) return "בחרתי: " + opts.random()
    }

    // מטבע
    if (q.contains("coin") || q.contains("מטבע") || q.contains("עץ") || q.contains("פלי")) {
        return if (Math.random() < 0.5) "יצא: עץ 🪙" else "יצא: פלי 🪙"
    }

    // קוביה (אפשר כמה קוביות דרך seconds, ברירת מחדל 1)
    if (q.contains("dice") || q.contains("קוב")) {
        val n = if (a.seconds in 1..10) a.seconds else 1
        val rolls = (1..n).map { (1..6).random() }
        return if (n == 1) "יצא: ${rolls[0]} 🎲"
        else "יצא: " + rolls.joinToString(" + ") + " = " + rolls.sum() + " 🎲"
    }

    // מספר אקראי בטווח. טווח יכול להופיע ב-query או ב-text כ-"1-100" או "1 עד 100".
    val rangeSrc = (q + " " + text)
    val nums = Regex("-?\\d+").findAll(rangeSrc).map { it.value.toLong() }.toList()
    val (lo, hi) = when {
        nums.size >= 2 -> minOf(nums[0], nums[1]) to maxOf(nums[0], nums[1])
        nums.size == 1 -> 1L to maxOf(1L, nums[0])
        else -> 1L to 100L
    }
    val pick = (lo..hi).random()
    return "מספר אקראי בין $lo ל-$hi: $pick"
}

// מיפוי שם עיר/מדינה (עברית/אנגלית) לאזור זמן.
private val TIMEZONES: Map<String, String> = mapOf(
    "ישראל" to "Asia/Jerusalem", "תל אביב" to "Asia/Jerusalem", "ירושלים" to "Asia/Jerusalem",
    "israel" to "Asia/Jerusalem", "jerusalem" to "Asia/Jerusalem", "tel aviv" to "Asia/Jerusalem",
    "ניו יורק" to "America/New_York", "new york" to "America/New_York", "ארהב" to "America/New_York",
    "ארצות הברית" to "America/New_York", "usa" to "America/New_York", "washington" to "America/New_York",
    "לוס אנגלס" to "America/Los_Angeles", "los angeles" to "America/Los_Angeles", "קליפורניה" to "America/Los_Angeles",
    "שיקגו" to "America/Chicago", "chicago" to "America/Chicago",
    "לונדון" to "Europe/London", "london" to "Europe/London", "אנגליה" to "Europe/London", "בריטניה" to "Europe/London",
    "פריז" to "Europe/Paris", "paris" to "Europe/Paris", "צרפת" to "Europe/Paris",
    "ברלין" to "Europe/Berlin", "berlin" to "Europe/Berlin", "גרמניה" to "Europe/Berlin",
    "מוסקבה" to "Europe/Moscow", "moscow" to "Europe/Moscow", "רוסיה" to "Europe/Moscow",
    "רומא" to "Europe/Rome", "rome" to "Europe/Rome", "איטליה" to "Europe/Rome",
    "מדריד" to "Europe/Madrid", "madrid" to "Europe/Madrid", "ספרד" to "Europe/Madrid",
    "טוקיו" to "Asia/Tokyo", "tokyo" to "Asia/Tokyo", "יפן" to "Asia/Tokyo",
    "בייג'ינג" to "Asia/Shanghai", "beijing" to "Asia/Shanghai", "סין" to "Asia/Shanghai", "שנגחאי" to "Asia/Shanghai",
    "דובאי" to "Asia/Dubai", "dubai" to "Asia/Dubai", "איחוד האמירויות" to "Asia/Dubai",
    "הודו" to "Asia/Kolkata", "india" to "Asia/Kolkata", "דלהי" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata",
    "סידני" to "Australia/Sydney", "sydney" to "Australia/Sydney", "אוסטרליה" to "Australia/Sydney",
    "סאו פאולו" to "America/Sao_Paulo", "brazil" to "America/Sao_Paulo", "ברזיל" to "America/Sao_Paulo",
    "טורונטו" to "America/Toronto", "toronto" to "America/Toronto", "קנדה" to "America/Toronto",
    "איסטנבול" to "Europe/Istanbul", "istanbul" to "Europe/Istanbul", "טורקיה" to "Europe/Istanbul",
    "בנגקוק" to "Asia/Bangkok", "bangkok" to "Asia/Bangkok", "תאילנד" to "Asia/Bangkok"
)

fun worldTime(place: String): String {
    val p = place.trim()
    if (p.isBlank()) return "באיזו עיר לבדוק את השעה?"
    val key = p.lowercase()
    val zoneId = TIMEZONES[key]
        ?: TIMEZONES.entries.firstOrNull { key.contains(it.key) || it.key.contains(key) }?.value
        ?: return "לא מכירה את אזור הזמן של \"$p\". נסה עיר בירה גדולה או מדינה."
    return try {
        val zone = java.time.ZoneId.of(zoneId)
        val now = java.time.ZonedDateTime.now(zone)
        val timeStr = now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        val days = arrayOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")
        val dow = days[now.dayOfWeek.value % 7]
        "השעה ב$p עכשיו $timeStr (יום $dow)"
    } catch (e: Exception) {
        "לא הצלחתי לחשב את השעה ב$p"
    }
}

// קריאת ההתראות שנלכדו מכל האפליקציות (דורש הרשאת גישה להתראות).
fun readNotifications(context: Context, filter: String): String {
    val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
    var all = loadAllNotifs(prefs)
    if (all.isEmpty()) {
        return "אין לי התראות שמורות עדיין. כדי שאוכל לקרוא לך התראות צריך להפעיל הרשאת \"גישה להתראות\" " +
            "(הגדרות ← התראות ← גישה להתראות ← מאמי), ואז התראות חדשות שיגיעו יישמרו ואוכל להקריא אותן."
    }
    val f = filter.trim()
    if (f.isNotBlank()) {
        all = all.filter {
            it.app.contains(f, ignoreCase = true) ||
                it.sender.contains(f, ignoreCase = true) ||
                it.text.contains(f, ignoreCase = true)
        }
        if (all.isEmpty()) return "לא מצאתי התראות שמתאימות ל\"$f\"."
    }
    val recent = all.takeLast(15).reversed()
    val sb = StringBuilder("יש לך ${recent.size} התראות אחרונות:\n")
    for (m in recent) {
        val who = m.sender.ifBlank { m.app }
        val from = if (m.app.isNotBlank() && m.app != who) " (${m.app})" else ""
        val body = if (m.text.length > 120) m.text.take(120) + "…" else m.text
        sb.append("• ").append(who).append(from)
        if (body.isNotBlank()) sb.append(": ").append(body)
        sb.append("\n")
    }
    return sb.toString().trimEnd()
}

// זמן מסך היום - אילו אפליקציות היו הכי הרבה בשימוש (כמו "Screen Time" בסירי/אייפון).
// דורש הרשאת "גישה לנתוני שימוש" מיוחדת; אם אין - פותח את מסך ההגדרה המתאים.
fun appUsageToday(context: Context): String {
    return try {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        val now = System.currentTimeMillis()
        val stats = usm.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, start, now)
        // מאחדים לפי חבילה (לפעמים יש כמה רשומות לאותה אפליקציה)
        val byPkg = HashMap<String, Long>()
        if (stats != null) {
            for (s in stats) {
                if (s.totalTimeInForeground > 0) {
                    byPkg[s.packageName] = (byPkg[s.packageName] ?: 0L) + s.totalTimeInForeground
                }
            }
        }
        if (byPkg.isEmpty()) {
            // אין נתונים = כנראה חסרה ההרשאה. פותחים את מסך ההגדרה.
            launchIntent(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return "כדי שאוכל להציג זמן מסך צריך להפעיל \"גישה לנתוני שימוש\" למאמי. פתחתי את המסך: מצא שם את מאמי והדלק, ואז בקש שוב."
        }
        val pm = context.packageManager
        val top = byPkg.entries.sortedByDescending { it.value }.take(6)
        val sb = StringBuilder("זמן המסך שלך היום (האפליקציות המובילות):\n")
        var total = 0L
        for ((pkg, ms) in top) {
            total += ms
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
            sb.append("• ").append(label).append(": ").append(fmtDuration(ms)).append("\n")
        }
        val allTotal = byPkg.values.sum()
        sb.append("סה\"כ היום: ").append(fmtDuration(allTotal))
        sb.toString()
    } catch (e: Exception) {
        "לא הצלחתי לקרוא את נתוני זמן המסך כרגע."
    }
}

private fun fmtDuration(ms: Long): String {
    val totalMin = ms / 60000
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> h.toString() + " שעות ו-" + m + " דקות"
        h > 0 -> h.toString() + " שעות"
        else -> m.toString() + " דקות"
    }
}

// הבהוב פנס (SOS / סטרוב) ברקע, ללא חסימת ה-UI. ניתן לעצירה עם "כבי פנס".
object TorchFx {
    @Volatile private var running = false

    fun stop() {
        running = false
    }

    private fun run(cm: CameraManager, id: String, pattern: List<Long>, repeat: Boolean) {
        stop()
        Thread {
            running = true
            try {
                do {
                    var on = true
                    for (dur in pattern) {
                        if (!running) break
                        try {
                            cm.setTorchMode(id, on)
                        } catch (e: Exception) {
                        }
                        Thread.sleep(dur)
                        on = !on
                    }
                } while (repeat && running)
            } catch (e: Exception) {
            } finally {
                try {
                    cm.setTorchMode(id, false)
                } catch (e: Exception) {
                }
                running = false
            }
        }.start()
    }

    // SOS במורס: 3 קצרים, 3 ארוכים, 3 קצרים. רץ פעם אחת.
    fun blinkSos(cm: CameraManager, id: String) {
        val dot = 200L
        val dash = 600L
        val gap = 200L
        val pattern = ArrayList<Long>()
        fun add(sig: Long) { pattern.add(sig); pattern.add(gap) }
        repeat(3) { add(dot) }
        repeat(3) { add(dash) }
        repeat(3) { add(dot) }
        run(cm, id, pattern, false)
    }

    // הבהוב מהיר חוזר עד שעוצרים.
    fun strobe(cm: CameraManager, id: String) {
        run(cm, id, listOf(120L, 120L), true)
    }
}
