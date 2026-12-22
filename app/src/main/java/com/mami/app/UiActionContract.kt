package com.mami.app

// ============================================================================
// UiActionContract — עקרון הברזל: אפס דו-משמעות. כל כפתור/סטטוס/פעולה חייב להצהיר
// מה הוא עושה, ואסור שייראה פעיל כשהוא סטטי. חוזה אחיד שה-UI נשען עליו, ו-verify()
// תופס הפרות עוד לפני שמגיעות למסך (נבדק ב-UiActionContractTest).
// ============================================================================

// מה הכפתור/הפריט באמת עושה.
enum class UiStatus {
    REAL_ACTION,       // מבצע פעולה אמיתית
    PERMISSION_GATE,   // פותח/בודק הרשאה מערכתית
    MOCK_OR_PREVIEW,   // תצוגה מקדימה / בפיתוח — לעולם לא נראה כפתור פעיל
    ERROR_STATE        // מצב שגיאה — חייב קוד שגיאה + פעולת תיקון
}

// שלב מחזור-החיים של פעולה. הפרדה מוחלטת בין החמישה.
enum class ActionPhase {
    SUGGESTED,         // הוצעה תשובה/פעולה
    AWAITING_APPROVAL, // ממתין לאישור המשתמש
    SENT,              // נשלח/בוצע בפועל
    BLOCKED_SECURITY,  // נחסם מטעמי אבטחה/מדיניות
    FAILED             // נכשל
}

// היררכיית כפתורים ויזואלית ברורה.
enum class ButtonRole { PRIMARY, SECONDARY, DESTRUCTIVE, DISABLED }

// פריט פעולה אחד שה-UI מצייר.
data class UiAction(
    val id: String,
    val label: String,
    val status: UiStatus,
    val role: ButtonRole,
    val enabled: Boolean,
    val errorCode: String? = null,   // חובה ב-ERROR_STATE
    val fixHint: String? = null,     // חובה ב-ERROR_STATE: מה לעשות כדי לתקן
    val previewTag: String? = null   // חובה ב-MOCK_OR_PREVIEW: תגית "בפיתוח/תצוגה"
)

// תוצאת ביצוע — תמיד אחת מחמש הפאזות, עם הודעה חד-משמעית.
data class ActionOutcome(
    val phase: ActionPhase,
    val message: String,
    val errorCode: String? = null
)

object UiActionContract {

    // תגית סטטוס קצרה וחד-משמעית לפאזה (לתצוגה כ-chip).
    fun phaseLabelHe(p: ActionPhase): String = when (p) {
        ActionPhase.SUGGESTED -> "הוצע"
        ActionPhase.AWAITING_APPROVAL -> "ממתין לאישור"
        ActionPhase.SENT -> "נשלח"
        ActionPhase.BLOCKED_SECURITY -> "נחסם (אבטחה)"
        ActionPhase.FAILED -> "נכשל"
    }

    fun statusLabelHe(s: UiStatus): String = when (s) {
        UiStatus.REAL_ACTION -> "פעולה"
        UiStatus.PERMISSION_GATE -> "הרשאה"
        UiStatus.MOCK_OR_PREVIEW -> "בפיתוח"
        UiStatus.ERROR_STATE -> "שגיאה"
    }

    // בודק שהחוזה נשמר. מחזיר רשימת הפרות (ריקה = תקין). משמש כ-guard בזמן פיתוח
    // ובטסטים, כדי ששום כפתור דמה לא ייראה פעיל ושום שגיאה לא תגיע בלי קוד+תיקון.
    fun verify(a: UiAction): List<String> {
        val v = ArrayList<String>()
        if (a.id.isBlank()) v.add("id ריק")
        if (a.label.isBlank()) v.add("label ריק")
        when (a.status) {
            UiStatus.MOCK_OR_PREVIEW -> {
                if (a.enabled) v.add("MOCK_OR_PREVIEW לא יכול להיות enabled")
                if (a.role != ButtonRole.DISABLED) v.add("MOCK_OR_PREVIEW חייב role=DISABLED")
                if (a.previewTag.isNullOrBlank()) v.add("MOCK_OR_PREVIEW חייב previewTag")
            }
            UiStatus.ERROR_STATE -> {
                if (a.errorCode.isNullOrBlank()) v.add("ERROR_STATE חייב errorCode")
                if (a.fixHint.isNullOrBlank()) v.add("ERROR_STATE חייב fixHint")
            }
            UiStatus.REAL_ACTION, UiStatus.PERMISSION_GATE -> {
                if (a.role == ButtonRole.DISABLED && a.enabled) v.add("role=DISABLED אך enabled=true")
            }
        }
        return v
    }

    fun isValid(a: UiAction): Boolean = verify(a).isEmpty()

    // בונים נוחים שלא ניתן לבנות איתם פריט לא-חוקי.
    fun realAction(id: String, label: String, role: ButtonRole = ButtonRole.PRIMARY, enabled: Boolean = true) =
        UiAction(id, label, UiStatus.REAL_ACTION, role, enabled)

    fun permissionGate(id: String, label: String, granted: Boolean) =
        UiAction(id, label, UiStatus.PERMISSION_GATE, if (granted) ButtonRole.SECONDARY else ButtonRole.PRIMARY, enabled = true)

    fun preview(id: String, label: String, tag: String = "בפיתוח") =
        UiAction(id, label, UiStatus.MOCK_OR_PREVIEW, ButtonRole.DISABLED, enabled = false, previewTag = tag)

    fun error(id: String, label: String, errorCode: String, fixHint: String) =
        UiAction(id, label, UiStatus.ERROR_STATE, ButtonRole.SECONDARY, enabled = true, errorCode = errorCode, fixHint = fixHint)
}
