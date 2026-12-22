package com.mami.app

import android.content.Context

// ============================================================================
// ApprovalCardModel — המודל (UI-agnostic) של כרטיס אישור ב-Tier 3.
// מחבר ל-PolicyGate, מוסיף אזהרת "מספר חדש", ראיה מהאינדקס, ותזכורת מעקב אופציונלית.
// לא מבצע כלום — רק מתאר מה להציג ואילו כפתורים. הביצוע בפועל נעשה בנפרד (Tier 2/3).
// ============================================================================

data class ApprovalCardModel(
    val title: String,
    val targetLine: String,        // יעד מנורמל, עם ⚠️ אם מספר חדש
    val isNewNumber: Boolean,
    val summary: String,           // ההודעה/הראיה שמצאנו
    val decision: Decision,        // ALLOW / ASK_USER / DENY מ-PolicyGate
    val actions: List<WaCardAction>,
    val followupMinutes: Int? = null  // אם מוגדר — להציע תזכורת מעקב אחרי השליחה
) {
    // תזכורת מעקב: להוסיף הצעה לתזכורת אחרי X דקות (לא מתזמן עד אישור).
    fun withFollowup(minutes: Int): ApprovalCardModel = copy(followupMinutes = minutes)

    companion object {
        // כרטיס אישור לשליחת וואטסאפ: נרמול מספר, זיהוי מספר חדש (לא מופיע באינדקס
        // המקומי), החלטת מדיניות (שליחה חיצונית → ASK_USER אלא אם אושר מראש), וכפתורים.
        fun forWhatsApp(
            context: Context,
            rawPhoneOrName: String,
            message: String,
            ctx: PolicyContext = PolicyContext()
        ): ApprovalCardModel {
            val isNumber = WaPhone.looksLikeNumber(rawPhoneOrName)
            val intl = if (isNumber) WaPhone.international(rawPhoneOrName) else ""
            val display = if (isNumber) WaPhone.display(rawPhoneOrName) else rawPhoneOrName
            val known = if (!isNumber) true else {
                val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
                loadWaMessages(prefs).any {
                    WaPhone.looksLikeNumber(it.sender) && WaPhone.international(it.sender) == intl
                }
            }
            val isNew = isNumber && !known
            val decision = PolicyGate.evaluateAction("whatsapp", ctx)
            val actions = if (decision == Decision.DENY) listOf(WaCardAction.CANCEL)
            else listOf(
                WaCardAction.SEND_APPROVED, WaCardAction.EDIT,
                WaCardAction.OPEN_CHAT, WaCardAction.COPY_NUMBER, WaCardAction.CANCEL
            )
            return ApprovalCardModel(
                title = "שליחת וואטסאפ",
                targetLine = "אל: $display" + if (isNew) "  ⚠️ מספר חדש — ודא/י שהוא נכון" else "",
                isNewNumber = isNew,
                summary = message.take(300),
                decision = decision,
                actions = actions
            )
        }
    }
}
