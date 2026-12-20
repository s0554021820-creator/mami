package com.mami.app

// רישום שירותים מוכרים מראש ל"חיבור מודרך בצ'ט": המשתמש אומר "תחברי לי את וורסל",
// מאמי מזהה את השירות, יודעת כבר את כתובת ה-API ואיך מקבלים טוקן, ומבקשת רק את הטוקן.
// שום דבר כאן לא עוקף הרשאות: עדיין צריך טוקן אישי של המשתמש כדי לחבר שירות חיצוני.
//
// kind:
//   "token"          - שירות REST שמתחבר עם טוקן אישי בכותרת (authHeader).
//   "oauth-google"   - גוגל, מתחבר בהתחברות גוגל (לא מהצ'ט).
//   "builtin-github" - GitHub (נשמר כטוקן מובנה).
//   "builtin-telegram" - טלגרם (נשמר כטוקן מובנה).
data class KnownService(
    val id: String,
    val names: List<String>,     // שמות נרדפים (עברית+אנגלית), באותיות קטנות
    val display: String,
    val kind: String,
    val apiBase: String = "",
    // פורמט הכותרת לאימות: "Bearer {token}" או "x-api-key: {token}" וכו'. {token} מוחלף בטוקן.
    val authHeader: String = "",
    val tokenUrl: String = "",
    val note: String = ""
) {
    // בונה את מחרוזת ה-auth למחבר חי (Skill.auth) מתוך טוקן אמיתי.
    fun authWith(token: String): String = authHeader.replace("{token}", token.trim())

    // הסבר בעברית: מאיפה משיגים טוקן ואיך לסיים את החיבור.
    fun howto(): String {
        val base = "כדי לחבר את " + display + " צריך טוקן אישי שלך (אי אפשר בלי זה - גם מיוז לא ממציאה אותו)."
        val where = if (tokenUrl.isNotBlank()) " איך משיגים: נכנסים ל-" + tokenUrl + ", יוצרים טוקן/מפתח, ומעתיקים." else ""
        val finish = " אחר כך פשוט תגיד/י לי: \"תחברי " + display + " עם הטוקן ...\" ואחבר אותו מיד."
        val extra = if (note.isNotBlank()) " (" + note + ")" else ""
        return base + where + finish + extra
    }
}

val MAMI_KNOWN_SERVICES: List<KnownService> = listOf(
    KnownService("google", listOf("google", "גוגל", "gmail", "ג'ימייל", "drive", "דרייב", "calendar", "יומן"),
        "גוגל", "oauth-google"),
    KnownService("github", listOf("github", "גיטהאב", "git hub", "גיט"),
        "GitHub", "builtin-github", tokenUrl = "github.com/settings/tokens",
        note = "צריך הרשאת repo"),
    KnownService("telegram", listOf("telegram", "טלגרם"),
        "טלגרם", "builtin-telegram", tokenUrl = "טלגרם @BotFather עם הפקודה /newbot"),
    KnownService("vercel", listOf("vercel", "וורסל", "ורסל", "וורסאל"),
        "Vercel", "token", "https://api.vercel.com", "Bearer {token}",
        "vercel.com/account/tokens"),
    KnownService("openai", listOf("openai", "open ai", "אופן איי", "chatgpt", "צ'אט ג'יפיטי", "גיפיטי"),
        "OpenAI", "token", "https://api.openai.com/v1", "Bearer {token}",
        "platform.openai.com/api-keys"),
    KnownService("anthropic", listOf("anthropic", "אנתרופיק", "claude api", "קלוד"),
        "Anthropic (Claude)", "token", "https://api.anthropic.com/v1", "x-api-key: {token}",
        "console.anthropic.com/settings/keys"),
    KnownService("openrouter", listOf("openrouter", "open router", "אופן ראוטר"),
        "OpenRouter", "token", "https://openrouter.ai/api/v1", "Bearer {token}",
        "openrouter.ai/keys"),
    KnownService("groq", listOf("groq", "גרוק"),
        "Groq", "token", "https://api.groq.com/openai/v1", "Bearer {token}",
        "console.groq.com/keys"),
    KnownService("elevenlabs", listOf("elevenlabs", "eleven labs", "אילבן לאבס", "אלבן לאבס"),
        "ElevenLabs", "token", "https://api.elevenlabs.io/v1", "xi-api-key: {token}",
        "elevenlabs.io/app/settings/api-keys"),
    KnownService("huggingface", listOf("huggingface", "hugging face", "האגינג פייס"),
        "Hugging Face", "token", "https://api-inference.huggingface.co", "Bearer {token}",
        "huggingface.co/settings/tokens"),
    KnownService("notion", listOf("notion", "נושן", "נוטשן"),
        "Notion", "token", "https://api.notion.com/v1", "Bearer {token}",
        "notion.so/my-integrations",
        "יכול לדרוש גם כותרת Notion-Version - אם פעולה לא עובדת נוסיף אותה"),
    KnownService("netlify", listOf("netlify", "נטליפיי", "נטלייף"),
        "Netlify", "token", "https://api.netlify.com/api/v1", "Bearer {token}",
        "app.netlify.com/user/applications"),
    KnownService("cloudflare", listOf("cloudflare", "קלאודפלייר", "קלאודפלר"),
        "Cloudflare", "token", "https://api.cloudflare.com/client/v4", "Bearer {token}",
        "dash.cloudflare.com/profile/api-tokens"),
    KnownService("supabase", listOf("supabase", "סופהבייס", "סופרבייס"),
        "Supabase", "token", "https://api.supabase.com/v1", "Bearer {token}",
        "supabase.com/dashboard/account/tokens"),
    KnownService("linear", listOf("linear", "לינאר"),
        "Linear", "token", "https://api.linear.app/graphql", "{token}",
        "linear.app/settings/api"),
    KnownService("stripe", listOf("stripe", "סטרייפ"),
        "Stripe", "token", "https://api.stripe.com/v1", "Bearer {token}",
        "dashboard.stripe.com/apikeys",
        "מומלץ מפתח לקריאה בלבד לבטיחות")
)

// מוצא שירות מוכר לפי שם חופשי (עברית/אנגלית, גם בתוך משפט). מחזיר null אם לא מזוהה.
fun findKnownService(query: String): KnownService? {
    val q = query.trim().lowercase()
    if (q.isBlank()) return null
    // התאמה מדויקת לשם נרדף
    MAMI_KNOWN_SERVICES.forEach { s ->
        if (s.names.any { it == q }) return s
    }
    // התאמה חלקית: שם נרדף שמופיע כמילה בתוך הטקסט
    MAMI_KNOWN_SERVICES.forEach { s ->
        if (s.names.any { name -> q.contains(name) }) return s
    }
    return null
}
