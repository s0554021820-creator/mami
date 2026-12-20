package com.mami.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

// ============================================================
// AutoSys = ביצוע פעולות-מערכת "מאחורי הקלעים" בלי Shizuku ובלי רוט.
//
// למה זה קיים: אנדרואיד (מגרסה 10) חוסם מכל אפליקציה *חיצונית* להדליק/לכבות
// Wi-Fi/Bluetooth/טיסה/נתונים בשקט מוחלט - זו הגבלת אבטחה של המערכת, לא של מאמי.
// (סירי יכולה כי היא חלק ממערכת ההפעלה של אפל; מאמי היא אפליקציה נפרדת.)
//
// לכן מאמי משתמשת בשתי דרכים חוקיות שלא דורשות Shizuku:
// 1. הרשאת "שינוי הגדרות" (WRITE_SETTINGS) - אישור חד-פעמי במסך רגיל (בלי מחשב),
//    ואז מאמי משנה בעצמה הגדרות system כמו סיבוב-אוטומטי ובהירות אוטומטית - שקט לגמרי.
// 2. שירות הנגישות של מאמי - פותח את לוח ההגדרות המהירות ולוחץ על המתג *לבד*,
//    בלי שהמשתמש נוגע. זה אוטומטי (לא נגיעה שלך), אבל הלוח מהבהב לרגע על המסך.
//    זו הדרך הכי קרובה ל"מאחורי הקלעים" שאנדרואיד מאפשר לאפליקציה חיצונית לרדיו.
// ============================================================

object AutoSys {

    fun accOn(): Boolean = MamiAccessibilityService.instance != null

    fun canWriteSettings(context: Context): Boolean = try {
        Settings.System.canWrite(context)
    } catch (e: Exception) { false }

    fun askWriteSettings(context: Context) {
        try {
            val i = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + context.packageName)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {}
    }

    private fun putSystemInt(context: Context, key: String, value: Int): Boolean = try {
        if (!canWriteSettings(context)) false
        else Settings.System.putInt(context.contentResolver, key, value)
    } catch (e: Exception) { false }

    // תוויות מתגים בלוח המהיר (עברית + אנגלית) לכל סוג.
    fun tileLabels(kind: String): List<String> = when (kind) {
        "wifi" -> listOf("Wi-Fi", "Wi\u2011Fi", "wifi", "רשת אלחוטית", "אלחוטי", "אינטרנט")
        "bluetooth" -> listOf("Bluetooth", "בלוטות")
        "airplane" -> listOf("מצב טיסה", "טיסה", "Airplane", "Flight")
        "data" -> listOf("נתונים ניידים", "נתונים סלולריים", "חבילת גלישה", "Mobile data", "נתונים", "סלולר")
        "location" -> listOf("מיקום", "Location", "GPS")
        "nfc" -> listOf("NFC")
        "flashlight" -> listOf("פנס", "Flashlight", "Torch")
        "dark" -> listOf("מצב כהה", "ערכת נושא כהה", "Dark theme", "Dark mode", "כהה")
        "battery" -> listOf("חיסכון בסוללה", "חסכון בסוללה", "Battery Saver", "חיסכון")
        else -> emptyList()
    }

    private fun niceName(kind: String): String = when (kind) {
        "wifi" -> "Wi-Fi"
        "bluetooth" -> "Bluetooth"
        "airplane" -> "מצב טיסה"
        "data" -> "נתונים סלולריים"
        "location" -> "מיקום"
        "nfc" -> "NFC"
        "flashlight" -> "פנס"
        "dark" -> "מצב כהה"
        "battery" -> "חיסכון בסוללה"
        else -> kind
    }

    // מנסה להדליק/לכבות מתג רדיו לבד דרך שירות הנגישות.
    // מחזיר הודעה אם הצליח/כבר במצב, או null אם אי אפשר (אין נגישות/לא נמצא המתג).
    fun tryToggle(kind: String, on: Boolean): String? {
        val svc = MamiAccessibilityService.instance ?: return null
        val labels = tileLabels(kind)
        if (labels.isEmpty()) return null
        val nm = niceName(kind)
        return when (svc.autoToggleQuick(labels, on)) {
            2 -> if (on) "הדלקתי $nm ✅ (לבד, מאחורי הקלעים)" else "כיביתי $nm ✅ (לבד, מאחורי הקלעים)"
            1 -> "$nm כבר ${if (on) "מופעל" else "כבוי"} ✅"
            else -> null
        }
    }

    // טיפול מלא בשינוי הגדרת מכשיר בלי Shizuku. מחזיר הודעה אם טופל, אחרת null
    // (ואז מאמי פשוט תפתח את מסך ההגדרות המתאים).
    fun resolveDeviceSetting(context: Context, target: String, desired: Boolean): String? {
        val t = target.lowercase()

        // --- הגדרות system שאפשר לכתוב ישירות עם הרשאת "שינוי הגדרות" (שקט לגמרי) ---
        val sysKey: Pair<String, String>? = when {
            t.contains("rotat") || t.contains("סיבוב") -> Settings.System.ACCELEROMETER_ROTATION to "סיבוב אוטומטי"
            t.contains("adaptive") || t.contains("בהירות אוטומט") -> Settings.System.SCREEN_BRIGHTNESS_MODE to "בהירות אוטומטית"
            else -> null
        }
        if (sysKey != null) {
            val v = if (desired) 1 else 0
            if (putSystemInt(context, sysKey.first, v)) {
                return (if (desired) "הדלקתי" else "כיביתי") + " " + sysKey.second + " ✅ (מאחורי הקלעים)"
            }
            askWriteSettings(context)
            return "כדי שאשנה \"" + sysKey.second + "\" לבד מאחורי המסך, אשר/י לי פעם אחת \"שינוי הגדרות מערכת\" - פתחתי לך את המסך. אחרי האישור זה יעבוד לבד תמיד."
        }

        // --- מתגי רדיו/מערכת דרך לוח ההגדרות המהירות (מאמי לוחצת לבד) ---
        val kind = when {
            t.contains("wifi") || t.contains("וויפי") || t.contains("אלחוט") -> "wifi"
            t.contains("bluetooth") || t.contains("בלוטות") -> "bluetooth"
            t.contains("airplane") || t.contains("טיסה") -> "airplane"
            t.contains("location") || t.contains("מיקום") || t.contains("gps") -> "location"
            t.contains("nfc") -> "nfc"
            t.contains("dark") || t.contains("כהה") || t.contains("לילה") || t.contains("night") -> "dark"
            t.contains("battery saver") || t.contains("חיסכון") || t.contains("חסכון") || t.contains("low power") -> "battery"
            t.contains("data") || t.contains("נתונים") || t.contains("סלולר") -> "data"
            else -> ""
        }
        if (kind.isNotEmpty()) {
            tryToggle(kind, desired)?.let { return it }
            // אין שירות נגישות פעיל - נחזיר null כדי שמאמי תפתח את המסך ותנחה להפעיל נגישות.
        }
        return null
    }
}
