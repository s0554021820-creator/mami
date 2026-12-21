package com.mami.app

// ============================================================================
// PolicyGate: נקודת החלטה אחת מרוכזת לכל פעולה שמאמי עומדת לבצע.
// evaluate(...) מחזיר ALLOW / ASK_USER / DENY לפי רמת הסיכון וההקשר.
// זהו עטיפה מרוכזת סביב ההיגיון שכבר קיים (approvalItems/autoKeyOf/isSilent) -
// לא מחליף אותו, אלא נותן מקום אחד לבדוק "מותר / לשאול / אסור".
// ראו docs/ARCHITECTURE_MUSE.md (שכבה 3).
//
// חוקי הברזל:
//   • כל פעולה כספית            → ASK_USER (תמיד, גם אם יש מתג "בלי לשאול").
//   • כתיבה חיצונית/ציבורית      → ASK_USER (אלא אם המשתמש אישר מראש מפורשות).
//   • קריאה ציבורית / כלי מקומי  → ALLOW.
//   • לא חוקי / עוקף הגנות        → DENY (לא ניתן לעקוף, גם אם המשתמש מבקש).
// ============================================================================

enum class RiskLevel { LOCAL, PUBLIC_READ, EXTERNAL_WRITE, FINANCIAL }

enum class Decision { ALLOW, ASK_USER, DENY }

data class PolicyContext(
    val userPreApproved: Boolean = false,  // המשתמש אמר מראש "אם צריך, תעשי"
    val autoToggleOn: Boolean = false,     // מתג "בלי לשאול" לקטגוריה הזו
    val online: Boolean = true
)

object PolicyGate {

    // רמת הסיכון של פעולת מאמי (MamiAction.type). משמש גם ל-AuditTrail.
    fun riskOf(actionType: String): RiskLevel {
        val t = actionType.lowercase()
        return when {
            // כספי: קנייה/תשלום/מסחר. כרגע אין פעולות כאלה בקוד - מוכן לעתיד.
            t.contains("pay") || t.contains("buy") || t.contains("checkout") ||
                t.contains("purchase") || t.contains("trade") || t.contains("order") -> RiskLevel.FINANCIAL

            // כתיבה חיצונית: יוצא מהטלפון אל אדם/שירות אחר.
            t == "email" || t == "sms" || t == "call" ||
                t == "whatsapp" || t == "whatsapp_reply" ||
                t == "calendar" || t == "calendar_add" ||
                t == "share" || t == "reply_comment" ||
                t == "telegram_send" || t == "http_request" -> RiskLevel.EXTERNAL_WRITE

            // קריאה ציבורית: אוספת מידע, בלי תופעות לוואי.
            t == "search" || t == "read_url" || t == "read_article" || t == "wiki" ||
                t == "weather" || t == "news" || t.startsWith("github_") ||
                t == "stock_quote" || t == "crypto_quote" || t == "market_news" ||
                t.startsWith("watch_") || t == "find_subscriptions" || t == "free_slots" ||
                t.startsWith("gmail") || t.startsWith("drive") || t == "contacts_search_google" -> RiskLevel.PUBLIC_READ

            // כל השאר: כלים מקומיים בטוחים (קבצים, תזכורות, נגן, חישוב, זיכרון...).
            else -> RiskLevel.LOCAL
        }
    }

    // DENY קשיח: לא חוקי, עוקף הגנות, או מחוץ לארכיטקטורה הזו (נגישות/השתלטות).
    fun isForbidden(op: String): Boolean {
        val o = op.lowercase()
        return (o.contains("ticket") && (o.contains("autobuy") || o.contains("bot"))) ||
            o.contains("captcha") ||
            o.contains("credential") ||
            o.contains("password.read")
    }

    fun evaluate(risk: RiskLevel, op: String, ctx: PolicyContext): Decision = when {
        isForbidden(op) -> Decision.DENY
        risk == RiskLevel.FINANCIAL -> Decision.ASK_USER
        risk == RiskLevel.EXTERNAL_WRITE ->
            if (ctx.userPreApproved || ctx.autoToggleOn) Decision.ALLOW else Decision.ASK_USER
        risk == RiskLevel.PUBLIC_READ -> Decision.ALLOW
        risk == RiskLevel.LOCAL -> Decision.ALLOW
        else -> Decision.ASK_USER
    }

    // נוחות: הערכה ישירה לפי סוג פעולה.
    fun evaluateAction(actionType: String, ctx: PolicyContext): Decision =
        evaluate(riskOf(actionType), actionType, ctx)

    fun riskLabelHe(r: RiskLevel): String = when (r) {
        RiskLevel.LOCAL -> "מקומי"
        RiskLevel.PUBLIC_READ -> "קריאה ציבורית"
        RiskLevel.EXTERNAL_WRITE -> "פעולה חיצונית"
        RiskLevel.FINANCIAL -> "כספי"
    }
}
