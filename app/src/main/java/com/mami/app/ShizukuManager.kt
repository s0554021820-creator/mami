package com.mami.app

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

// ============================================================
// Shizuku = "הרשאת-של" (רמת ADB) בלי רוט. כשהמשתמש התקין את אפליקציית Shizuku
// והפעיל אותה (ניפוי-באגים אלחוטי באנדרואיד 11+, בלי מחשב), מאמי יכולה לבקש ממנו
// להריץ פקודות-מערכת "מאחורי הקלעים" - דברים שאפליקציה רגילה חסומה מלעשות:
// להדליק/לכבות Wi-Fi/Bluetooth בשקט, להתקין אפליקציות, ולתת לעצמה הרשאות-על.
//
// הכל אופציונלי ובטוח: אם Shizuku לא מותקן/כבוי/לא אושר - כל פונקציה פשוט מחזירה
// "לא זמין", ומאמי ממשיכה לעבוד כרגיל בדרכים הישנות. אין כאן רוט ואין עקיפה של
// הסכמת המשתמש - הוא זה שמתקין ומפעיל את Shizuku ומאשר למאמי להשתמש בו.
// ============================================================

const val SHIZUKU_REQ_CODE = 7788

object ShizukuManager {

    // האם שירות ה-Shizuku חי כרגע (מותקן + הופעל על ידי המשתמש).
    fun isAvailable(): Boolean = try {
        Shizuku.pingBinder()
    } catch (e: Throwable) {
        false
    }

    // האם המשתמש כבר אישר למאמי להשתמש ב-Shizuku.
    fun hasPermission(): Boolean = try {
        if (!isAvailable()) false
        else if (Shizuku.isPreV11()) false // גרסאות ישנות מאוד - לא נתמך כאן
        else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Throwable) {
        false
    }

    // האם המשתמש כבר דחה בעבר (כדי לא להציק שוב ושוב).
    fun deniedBefore(): Boolean = try {
        isAvailable() && !Shizuku.isPreV11() && Shizuku.shouldShowRequestPermissionRationale()
    } catch (e: Throwable) {
        false
    }

    // מבקש מהמשתמש אישור חד-פעמי (מוקפץ ע"י Shizuku). דורש שהמאזין נרשם מראש
    // (ב-MainActivity). מחזיר false אם אי אפשר לבקש כרגע.
    fun requestPermission(): Boolean = try {
        if (!isAvailable() || Shizuku.isPreV11()) false
        else { Shizuku.requestPermission(SHIZUKU_REQ_CODE); true }
    } catch (e: Throwable) {
        false
    }

    // יוצר תהליך shell ברמת Shizuku (ADB) דרך newProcess (API פנימי) ברפלקציה.
    private fun newProc(args: Array<String>): Process? {
        return try {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            m.isAccessible = true
            m.invoke(null, args, null, null) as Process
        } catch (e: Throwable) {
            null
        }
    }

    // מריץ פקודת shell דרך Shizuku. מחזיר (קוד-יציאה, פלט). קוד -1 = לא זמין/שגיאה.
    fun runShell(cmd: String): Pair<Int, String> {
        if (!hasPermission()) return -1 to "Shizuku לא זמין או לא מאושר"
        val proc = newProc(arrayOf("sh", "-c", cmd)) ?: return -1 to "שגיאת Shizuku"
        return try {
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val err = proc.errorStream.bufferedReader().use { it.readText() }
            val code = proc.waitFor()
            code to (out + err).trim()
        } catch (e: Throwable) {
            -1 to (e.message ?: "שגיאת Shizuku")
        }
    }

    // התקנה שקטה של APK ע"י הזרמת הבייטים ישירות ל-pm install (בלי בעיות הרשאות קבצים,
    // כי shell לא יכול לקרוא קבצים פרטיים של מאמי). מחזיר (קוד, הודעה).
    fun installApkBytes(bytes: ByteArray): Pair<Int, String> {
        if (!hasPermission()) return -1 to "Shizuku לא מאושר"
        if (bytes.isEmpty()) return -1 to "קובץ ההתקנה ריק"
        val proc = newProc(arrayOf("sh", "-c", "pm install -r -S ${bytes.size} -"))
            ?: return -1 to "שגיאת Shizuku"
        return try {
            proc.outputStream.use { it.write(bytes) }
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val err = proc.errorStream.bufferedReader().use { it.readText() }
            val code = proc.waitFor()
            code to (out + err).trim().ifBlank { if (code == 0) "Success" else "קוד $code" }
        } catch (e: Throwable) {
            -1 to (e.message ?: "שגיאת התקנה")
        }
    }

    // --- פעולות-מערכת שקטות (רק כש-Shizuku מאושר) ---

    fun setWifi(on: Boolean): Boolean =
        runShell("svc wifi " + if (on) "enable" else "disable").first == 0

    fun setBluetooth(on: Boolean): Boolean =
        runShell("svc bluetooth " + if (on) "enable" else "disable").first == 0

    // נתונים סלולריים - אי אפשר לכבות/להדליק בשקט בלי Shizuku.
    fun setData(on: Boolean): Boolean =
        runShell("svc data " + if (on) "enable" else "disable").first == 0

    // מצב טיסה - אסור לאפליקציות רגילות. עם Shizuku אפשר, כולל השידור שמרענן את המערכת.
    fun setAirplane(on: Boolean): Boolean {
        val v = if (on) 1 else 0
        val a = runShell("settings put global airplane_mode_on $v").first == 0
        val b = runShell("cmd connectivity airplane-mode " + if (on) "enable" else "disable").first == 0
        runShell("am broadcast -a android.intent.action.AIRPLANE_MODE --ez state $on")
        return a || b
    }

    // --- מתגים בטוחים נוספים דרך Shizuku (בלי לפתוח מסך, בלי לגעת בכספים/אבטחה) ---
    fun setLocation(on: Boolean): Boolean =
        runShell("settings put secure location_mode " + if (on) "3" else "0").first == 0 ||
            runShell("cmd location set-location-enabled " + if (on) "true" else "false").first == 0

    fun setNfc(on: Boolean): Boolean =
        runShell("svc nfc " + if (on) "enable" else "disable").first == 0

    fun setBatterySaver(on: Boolean): Boolean =
        runShell("settings put global low_power " + if (on) "1" else "0").first == 0 ||
            runShell("cmd power set-mode " + if (on) "1" else "0").first == 0

    fun setDarkMode(on: Boolean): Boolean =
        runShell("cmd uimode night " + if (on) "yes" else "no").first == 0

    fun setAutoRotate(on: Boolean): Boolean =
        runShell("settings put system accelerometer_rotation " + if (on) "1" else "0").first == 0

    fun setAdaptiveBrightness(on: Boolean): Boolean =
        runShell("settings put system screen_brightness_mode " + if (on) "1" else "0").first == 0

    fun setStayAwake(on: Boolean): Boolean =
        runShell("settings put global stay_on_while_plugged_in " + if (on) "3" else "0").first == 0

    // שינוי הגדרה כללי ומוגן: namespace חייב להיות system/secure/global, והמפתח/ערך
    // מנוקים לתווים בטוחים בלבד כדי שלא יוכלו להזריק פקודות shell.
    fun putSetting(namespace: String, key: String, value: String): Boolean {
        val ns = when (namespace.trim().lowercase()) {
            "secure" -> "secure"
            "global" -> "global"
            "system" -> "system"
            else -> return false
        }
        val safeKey = key.trim().filter { it.isLetterOrDigit() || it == '_' }
        val safeVal = value.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }
        if (safeKey.isBlank() || safeVal.isBlank()) return false
        return runShell("settings put $ns $safeKey $safeVal").first == 0
    }

    // הדלקת שירות הנגישות של מאמי אוטומטית - הצעד היחיד שאנדרואיד מחייב לעשות ידנית
    // בהגדרות. עם Shizuku (או אחרי grantSelfPower) ה-shell רשאי לכתוב ל-secure settings,
    // אז אפשר להוסיף את מאמי לרשימת שירותי הנגישות הפעילים בלי שהמשתמש ייכנס להגדרות.
    // מוסיף (לא דורס) כדי לא לכבות שירותי נגישות אחרים שכבר פעילים.
    fun enableAccessibility(context: Context): Boolean {
        if (!hasPermission()) return false
        val comp = context.packageName + "/" + context.packageName + ".MamiAccessibilityService"
        val (code, cur) = runShell("settings get secure enabled_accessibility_services")
        val existing = cur.trim().let { if (it == "null" || it.isBlank()) "" else it }
        val already = existing.split(":").any { it.trim() == comp }
        val newVal = when {
            already -> existing
            existing.isBlank() -> comp
            else -> "$existing:$comp"
        }
        val r1 = runShell("settings put secure enabled_accessibility_services '$newVal'")
        val r2 = runShell("settings put secure accessibility_enabled 1")
        return r1.first == 0 && r2.first == 0
    }

    // לחיצת מקש-מערכת (לשימוש כשירות הנגישות כבוי אבל Shizuku פעיל).
    fun key(code: Int): Boolean = runShell("input keyevent $code").first == 0
    fun back(): Boolean = key(4)
    fun home(): Boolean = key(3)
    fun recents(): Boolean = key(187)

    // --- ניהול אפליקציות ---
    fun uninstall(pkg: String): Boolean = runShell("pm uninstall $pkg").let { it.first == 0 || it.second.contains("Success", true) }
    fun forceStop(pkg: String): Boolean = runShell("am force-stop $pkg").first == 0
    fun clearApp(pkg: String): Boolean = runShell("pm clear $pkg").let { it.first == 0 || it.second.contains("Success", true) }

    // --- כיבוי/הפעלה-מחדש של המכשיר ---
    fun reboot(): Boolean = runShell("svc power reboot").first == 0 || runShell("reboot").first == 0
    fun shutdown(): Boolean = runShell("svc power shutdown").first == 0 || runShell("reboot -p").first == 0

    // מתן הרשאות-על למאמי עצמה דרך Shizuku. אחרי זה מאמי יכולה לשנות הגדרות-מערכת
    // רבות ישירות, גם כש-Shizuku כבוי - שדרוג חד-פעמי משמעותי.
    fun grantSelfPower(): String {
        if (!hasPermission()) return "Shizuku לא מאושר"
        val perms = listOf(
            "android.permission.WRITE_SECURE_SETTINGS",
            "android.permission.WRITE_SETTINGS"
        )
        val results = perms.map { p -> p to runShell("pm grant com.mami.app $p").first }
        val ok = results.count { it.second == 0 }
        return "ניתנו $ok מתוך ${perms.size} הרשאות-על."
    }
}

private const val SHIZUKU_SETUP_GUIDE =
    "כדי להפעיל פעולות-מערכת מאחורי הקלעים (בלי רוט):\n" +
    "1. התקן את האפליקציה \"Shizuku\" מחנות Google Play.\n" +
    "2. פתח אותה והפעל אותה לפי ההוראות שבה - באנדרואיד 11 ומעלה זה דרך \"ניפוי באגים אלחוטי\", בלי מחשב.\n" +
    "3. חזור אליי ואמור \"הפעל שיזוקו\" כדי שאבקש אישור.\n" +
    "שים לב: אחרי כל כיבוי של הטלפון צריך להפעיל את Shizuku מחדש."

// הורדת בייטים עם תקרת גודל (למניעת הורדות ענק). מחזיר null בכישלון.
fun downloadBytesCapped(url: String, maxBytes: Long): ByteArray? {
    return try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 120000
        conn.instanceFollowRedirects = true
        if (conn.responseCode !in 200..299) return null
        conn.inputStream.use { ins ->
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = ins.read(chunk)
                if (n < 0) break
                total += n
                if (total > maxBytes) return null
                buf.write(chunk, 0, n)
            }
            buf.toByteArray()
        }
    } catch (e: Exception) {
        null
    }
}

// פעולות Shizuku על אפליקציות ועל המכשיר (הסרה/עצירה/ניקוי/ריסטארט). כולן דורשות
// אישור (לא אוטומטיות) ו-Shizuku מאושר. a.type קובע את הפעולה; a.app/a.query = האפליקציה.
fun handleShizukuAppOp(context: Context, a: MamiAction): String {
    val hasShizuku = ShizukuManager.hasPermission()

    // ריסטארט/כיבוי - לא צריך אפליקציה.
    if (a.type == "reboot") {
        val q = (a.query + " " + a.text).lowercase()
        val off = q.contains("off") || q.contains("כיבוי") || q.contains("תכבה") || q.contains("shutdown") || q.contains("תכבי")
        if (hasShizuku) {
            return if (off) {
                if (ShizukuManager.shutdown()) "מכבה את הטלפון..." else "לא הצלחתי לכבות."
            } else {
                if (ShizukuManager.reboot()) "מפעיל מחדש את הטלפון..." else "לא הצלחתי להפעיל מחדש."
            }
        }
        // בלי Shizuku: מאמי פותחת את תפריט הכיבוי ולוחצת לבד.
        val svc = MamiAccessibilityService.instance
            ?: return "כדי להפעיל מחדש/לכבות לבד צריך להפעיל פעם אחת את שירות הנגישות של מאמי בהגדרות המכשיר."
        return if (svc.powerAction(restart = !off))
            (if (off) "מכבה את הטלפון..." else "מפעיל מחדש את הטלפון...")
        else "פתחתי את תפריט הכיבוי - לחץ/י על " + (if (off) "\"כיבוי\"" else "\"הפעלה מחדש\"") + " (לא הצלחתי ללחוץ לבד במכשיר הזה)."
    }

    // שאר הפעולות דורשות זיהוי חבילה.
    val raw = a.app.ifBlank { a.query }.trim()
    if (raw.isBlank()) return "איזו אפליקציה?"
    val pkg = if (raw.contains(".") && !raw.contains(" ")) raw else knownPackageFor(raw)
    if (pkg == null) return "לא זיהיתי את האפליקציה \"$raw\". נסה/י לתת את שם החבילה המדויק (למשל com.whatsapp)."

    if (hasShizuku) {
        return when (a.type) {
            "uninstall_app" -> if (ShizukuManager.uninstall(pkg)) "הסרתי את $raw ✅" else "לא הצלחתי להסיר את $raw (ייתכן שזו אפליקציית מערכת)."
            "force_stop" -> if (ShizukuManager.forceStop(pkg)) "עצרתי את $raw (force-stop) ✅" else "לא הצלחתי לעצור את $raw."
            "clear_app" -> if (ShizukuManager.clearApp(pkg)) "ניקיתי את הנתונים של $raw ✅ (האפליקציה תתחיל כמו חדשה)." else "לא הצלחתי לנקות את $raw."
            else -> "פעולה לא מוכרת."
        }
    }

    // בלי Shizuku:
    return when (a.type) {
        "uninstall_app" -> {
            try {
                val i = android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.parse("package:$pkg"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                "פתחתי את מסך ההסרה של $raw - אשר/י והיא תוסר ✅"
            } catch (e: Exception) { "לא הצלחתי לפתוח את מסך ההסרה של $raw." }
        }
        "force_stop" -> {
            try {
                val i = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$pkg"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
            } catch (e: Exception) { return "לא הצלחתי לפתוח את פרטי האפליקציה $raw." }
            val svc = MamiAccessibilityService.instance
            if (svc != null && svc.tapForceStop()) "עצרתי את $raw ✅ (לבד, מאחורי הקלעים)"
            else if (svc == null) "פתחתי את פרטי $raw. כדי שאלחץ \"עצור\" לבד - הפעל/י פעם אחת את שירות הנגישות של מאמי."
            else "פתחתי את פרטי $raw - לחץ/י על \"כפה עצירה\" (לא הצלחתי ללחוץ לבד במכשיר הזה)."
        }
        "clear_app" -> {
            try {
                val i = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$pkg"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                "פתחתי את פרטי $raw - כנס/י ל\"אחסון\" ואז \"נקה נתונים\" (פעולה הרסנית, לכן השארתי לך את האישור הסופי)."
            } catch (e: Exception) { "לא הצלחתי לפתוח את פרטי האפליקציה $raw." }
        }
        else -> "פעולה לא מוכרת."
    }
}

// פעולת הצ'אט "shizuku": בדיקת מצב, בקשת אישור, ומתן הרשאות-על.
// query: status (ברירת מחדל) | enable/on | power.
fun handleShizuku(context: Context, a: MamiAction): String {
    val cmd = a.query.trim().lowercase()
    return when {
        cmd == "enable" || cmd == "on" || cmd.contains("הפעל") || cmd.contains("אשר") -> {
            if (!ShizukuManager.isAvailable()) {
                "Shizuku עדיין לא פעיל במכשיר.\n\n$SHIZUKU_SETUP_GUIDE"
            } else if (ShizukuManager.hasPermission()) {
                "Shizuku כבר מאושר ✅ " + ShizukuManager.grantSelfPower()
            } else {
                val asked = ShizukuManager.requestPermission()
                if (asked) "שלחתי בקשת אישור ל-Shizuku - אשר/י בחלון שקופץ, ואז אוכל לבצע פעולות-מערכת בשקט."
                else "לא הצלחתי לבקש אישור כרגע. ודא/י ש-Shizuku פועל ונסה/י שוב."
            }
        }
        cmd == "power" || cmd.contains("הרשא") -> {
            if (!ShizukuManager.hasPermission()) "קודם צריך להפעיל ולאשר את Shizuku (אמור/י \"הפעל שיזוקו\")."
            else ShizukuManager.grantSelfPower()
        }
        else -> {
            if (!ShizukuManager.isAvailable()) "Shizuku לא פעיל כרגע.\n\n$SHIZUKU_SETUP_GUIDE"
            else if (ShizukuManager.hasPermission()) "Shizuku פעיל ומאושר ✅ אני יכולה לבצע פעולות-מערכת מאחורי הקלעים (כיבוי/הדלקת Wi-Fi ו-Bluetooth בשקט, התקנות, הרשאות)."
            else "Shizuku מותקן ופעיל, אבל עדיין לא אישרת לי להשתמש בו. אמור/י \"הפעל שיזוקו\" כדי לאשר."
        }
    }
}
