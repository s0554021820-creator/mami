package com.mami.app

// ============================================================================
// PersonaProfile — חלון פרסונה צף (PiP) עם Lip-Sync מבוסס TTS.
// שער אבטחה קשיח: אסור קול/דמות של אדם חי בלי consentVerified, ותמיד תגית
// ויזואלית קבועה שמדובר ב-AI (isSyntheticBadgeRequired). מופרד לחלוטין ממנגנוני
// אימות/אבטחה. readiness = PREVIEW_OR_COMING_SOON עד שמנוע ה-Lip-Sync מחובר.
// ============================================================================

data class PersonaProfile(
    val id: String,
    val displayName: String,
    val voiceAssetRef: String = "",
    val avatarVisualRef: String = "",
    val consentVerified: Boolean = false,
    val isSyntheticBadgeRequired: Boolean = true,
    val runsLocally: Boolean = false,   // מה רץ מקומית מול ענן (משקל/השהיה)
    val readiness: FeatureReadiness = FeatureReadiness.PREVIEW_OR_COMING_SOON
)

object Persona {
    // שער קשיח: מותר להפעיל פרסונה עם קול/דמות מיובאים רק בהסכמה מפורשת,
    // ורק עם תגית AI. מחזיר סיבת חסימה (ריק = מותר).
    fun blockReasonHe(p: PersonaProfile): String {
        val usesImported = p.voiceAssetRef.isNotBlank() || p.avatarVisualRef.isNotBlank()
        return when {
            usesImported && !p.consentVerified -> "חסום: קול/דמות מיובאים דורשים אישור הסכמה מפורש."
            !p.isSyntheticBadgeRequired -> "חסום: חובה תגית AI קבועה."
            else -> ""
        }
    }

    fun canActivate(p: PersonaProfile): Boolean = blockReasonHe(p).isBlank()
}
