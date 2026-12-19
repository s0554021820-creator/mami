package com.mami.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * בדיקות לגבול הקשיח: הגדרות כספים/אבטחה חייבות להיחסם משינוי שקט, והגדרות
 * רגילות חייבות להיות מותרות. זו ההבטחה המרכזית של הפיצ'ר.
 */
class SettingsPolicyTest {

    @Test
    fun security_settings_are_sensitive() {
        val secure = listOf(
            "מסך נעילה", "נעילת מסך", "סיסמה", "פינקוד", "טביעת אצבע", "זיהוי פנים",
            "מנהל התקן", "מקורות לא ידועים", "אפשרויות מפתח", "VPN", "הצפנה",
            "איפוס להגדרות יצרן", "נגישות", "usb debugging", "find my device", "play protect"
        )
        for (s in secure) assertTrue("expected sensitive: $s", SettingsPolicy.isSensitiveSetting(s))
    }

    @Test
    fun finance_settings_are_sensitive() {
        val money = listOf(
            "google pay", "ארנק", "תשלום ללא מגע", "nfc payment", "כרטיס אשראי",
            "חיוב דרך הספק", "carrier billing", "בנק", "מנוי בתשלום"
        )
        for (s in money) assertTrue("expected sensitive: $s", SettingsPolicy.isSensitiveSetting(s))
    }

    @Test
    fun ordinary_settings_are_not_sensitive() {
        val safe = listOf(
            "מיקום", "location", "מצב כהה", "dark mode", "חיסכון בסוללה", "battery saver",
            "סיבוב אוטומטי", "auto rotate", "NFC", "בהירות אוטומטית", "wifi", "bluetooth",
            "מסך ער בזמן טעינה", "עוצמת קול", "נתונים סלולריים"
        )
        for (s in safe) assertFalse("expected NOT sensitive: $s", SettingsPolicy.isSensitiveSetting(s))
    }

    @Test
    fun blank_is_not_sensitive() {
        assertFalse(SettingsPolicy.isSensitiveSetting(""))
        assertFalse(SettingsPolicy.isSensitiveSetting("   "))
    }

    @Test
    fun preauthorization_is_detected_in_command() {
        val yes = listOf(
            "תדליקי מיקום ואם צריך תשני בהגדרות",
            "תעשי את זה ואל תשאלי אותי",
            "סדרי את זה לבד, תעשי מה שצריך",
            "turn it on and change the setting if needed",
            "just fix it yourself"
        )
        for (c in yes) assertTrue("expected pre-auth: $c", SettingsPolicy.preAuthorizesSettings(c))
    }

    @Test
    fun plain_command_is_not_preauthorization() {
        val no = listOf(
            "תדליקי לי מיקום",
            "מה השעה",
            "תשלחי הודעה לאבא",
            "turn on dark mode"
        )
        for (c in no) assertFalse("expected NOT pre-auth: $c", SettingsPolicy.preAuthorizesSettings(c))
    }

    @Test
    fun blank_command_is_not_preauthorization() {
        assertFalse(SettingsPolicy.preAuthorizesSettings(""))
    }
}
