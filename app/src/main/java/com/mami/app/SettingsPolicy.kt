package com.mami.app

/**
 * מדיניות הגדרות המכשיר.
 *
 * Lion יכולה לשנות הגדרות "מאחורי המסך" (דרך Shizuku / WRITE_SECURE_SETTINGS),
 * אבל יש גבול אחד קשיח: הגדרות *רגישות* - כספים ואבטחה - לעולם לא משתנות בשקט.
 * הן תמיד דורשות אישור מפורש של המשתמש, גם אם הופעל "מצב עצמאי" וגם אם המשתמש
 * אמר "תעשי מה שצריך". זה הגבול שהמשתמש ביקש: "תחסום אותה רק מדברים רגישים
 * כמו כספים ואבטחה".
 *
 * כל הפונקציות כאן טהורות (בלי תלות ב-Android) כדי שאפשר לבדוק אותן ב-unit test.
 */
object SettingsPolicy {

    // מילות-מפתח לדברים רגישים (עברית + אנגלית). אם אחת מופיעה בתיאור ההגדרה -
    // ההגדרה נחשבת רגישה ולא תשתנה אוטומטית.
    private val SENSITIVE = listOf(
        // --- אבטחה: נעילת מסך וזיהוי ---
        "lock screen", "screen lock", "lockscreen", "מסך נעילה", "נעילת מסך", "נעילת המסך",
        "password", "סיסמה", "סיסמא", "סיסמת", "pin", "פינקוד", "קוד נעילה", "pattern", "תבנית נעילה",
        "fingerprint", "טביעת אצבע", "biometric", "ביומטרי", "face unlock", "זיהוי פנים",
        "smart lock",
        // --- אבטחה: ניהול, הרשאות-על, ניפוי ---
        "device admin", "מנהל התקן", "מנהל מכשיר", "device administrator",
        "unknown source", "מקורות לא ידועים", "מקור לא ידוע", "install unknown", "התקנת לא ידוע",
        "developer option", "אפשרויות מפתח", "מצב מפתח", "developer mode",
        "usb debug", "adb", "debugging", "ניפוי", "oem unlock", "נעילת oem",
        "vpn", "וי פי אן",
        "encrypt", "הצפנה", "decrypt", "פענוח מכשיר",
        "play protect", "find my device", "מצא את המכשיר", "מצא מכשיר", "find hub",
        "factory reset", "איפוס להגדרות", "איפוס יצרן", "מחיקת נתונים", "wipe",
        "accessibility", "נגישות",
        "root", "רוט",
        // --- כספים / תשלומים ---
        "payment", "תשלום", "לתשלום", "pay ", "google pay", "gpay", "wallet", "ארנק",
        "tap to pay", "nfc payment", "תשלום ללא מגע", "תשלומים",
        "carrier billing", "חיוב דרך הספק", "חיוב סלולרי", "google play billing",
        "bank", "בנק", "credit card", "כרטיס אשראי", "אשראי", "billing", "חיוב", "subscription", "מנוי בתשלום"
    )

    /**
     * האם תיאור ההגדרה נוגע בכספים/אבטחה. מקבל טקסט חופשי (שם ההגדרה + הערך
     * המבוקש, בעברית או אנגלית) ומחזיר true אם צריך לחסום שינוי שקט.
     */
    fun isSensitiveSetting(target: String): Boolean {
        if (target.isBlank()) return false
        val t = target.lowercase()
        return SENSITIVE.any { t.contains(it) }
    }

    // ביטויים בפקודת המשתמש שמשמעם: "אם תיתקלי בהגדרה - שני אותה בעצמך, בלי
    // לעצור לשאול אותי". כשאחד מופיע, Lion מורשית לשנות הגדרות *לא-רגישות* בשקט.
    private val PREAUTH = listOf(
        "אם את נתקלת", "אם תיתקלי", "אם את נתקלת בהגדר", "אם צריך תשני", "אם צריך שני",
        "תשני בהגדר", "שני בהגדר", "שני את ההגדר", "תשני את ההגדר", "תשני לבד", "שני לבד",
        "אל תשאלי", "בלי לשאול", "בלי לבקש אישור", "בלי לבקש רשות",
        "תעשי מה שצריך", "עשי מה שצריך", "תסתדרי לבד", "אני מאשר", "אני מאשרת",
        "change the setting", "change settings if", "don't ask", "do whatever it takes", "fix it yourself"
    )

    /**
     * האם המשתמש אישר מראש, בתוך הפקודה עצמה, ש-Lion תשנה הגדרות (לא-רגישות) בלי
     * לעצור לבקש אישור נפרד.
     */
    fun preAuthorizesSettings(command: String): Boolean {
        if (command.isBlank()) return false
        val c = command.lowercase()
        return PREAUTH.any { c.contains(it) }
    }
}
