package com.mami.app

// ============================================================================
// UpdatePolicy — Zero Legacy Usage. בכל הפעלה/בקשה נשלח versionCode+פלטפורמה;
// אם הגרסה מתחת למינימום הנתמך או הושבתה → נעילה ומסך עדכון חובה.
// מגבלת אמת: אנדרואיד רגיל (בלי MDM/Root) לא מתקין APK לבד מאחורי הגב — לכן
// המנגנון כאן הוא *נעילה + הכוונה לעדכון*, לא התקנה שקטה.
// לוגיקה טהורה (ללא Android) → ניתן לבדיקת יחידה.
// ============================================================================

enum class UpdateVerdict { OK, UPGRADE_REQUIRED, VERSION_DISABLED }

// תשובת השרת על בדיקת גרסה. disabledVersionCodes = גרסאות שהושבתו נקודתית (kill-switch).
data class UpdatePolicyResponse(
    val minSupportedVersionCode: Int,
    val latestVersionCode: Int,
    val disabledVersionCodes: List<Int> = emptyList(),
    val updateUrl: String = "",
    val messageHe: String = ""
)

// OTA Config חתום — סקילים/כפתורים/תבניות/פרומפטים/רשימות בלי APK חדש.
// signatureOk נקבע ע"י מאמת החתימה (לא כאן); schemaVersion מגן מפני פורמט לא תואם.
data class OtaConfig(
    val schemaVersion: Int,
    val payloadJson: String,
    val signatureOk: Boolean,
    val appSchemaVersion: Int    // מה האפליקציה יודעת לקרוא
)

object UpdatePolicy {

    // הכרעה חד-משמעית לפי versionCode הנוכחי של האפליקציה.
    fun evaluate(currentVersionCode: Int, resp: UpdatePolicyResponse): UpdateVerdict = when {
        resp.disabledVersionCodes.contains(currentVersionCode) -> UpdateVerdict.VERSION_DISABLED
        currentVersionCode < resp.minSupportedVersionCode -> UpdateVerdict.UPGRADE_REQUIRED
        else -> UpdateVerdict.OK
    }

    fun isBlocking(v: UpdateVerdict): Boolean = v != UpdateVerdict.OK

    // האם מותר להחיל OTA Config: חתימה תקינה וגרסת סכימה שהאפליקציה יודעת לקרוא.
    fun canApply(cfg: OtaConfig): Boolean =
        cfg.signatureOk && cfg.schemaVersion <= cfg.appSchemaVersion && cfg.payloadJson.isNotBlank()

    fun blockingMessageHe(v: UpdateVerdict, resp: UpdatePolicyResponse): String = when (v) {
        UpdateVerdict.VERSION_DISABLED -> resp.messageHe.ifBlank { "הגרסה הזו הושבתה. יש לעדכן כדי להמשיך." }
        UpdateVerdict.UPGRADE_REQUIRED -> resp.messageHe.ifBlank { "נדרש עדכון למאמי כדי להמשיך." }
        UpdateVerdict.OK -> ""
    }
}
