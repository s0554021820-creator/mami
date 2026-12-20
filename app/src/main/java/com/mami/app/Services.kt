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
//   "oauth-other"    - שירות שמתחבר רק דרך ההתחברות (OAuth) של עצמו, לא עם טוקן פשוט
//                      (Microsoft, Canva, QuickBooks וכו'). מאמי מסבירה - אי אפשר אוטומטית מהצ'ט.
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
    // === מובנים (פעולה מלאה) ===
    KnownService("google", listOf("google", "גוגל", "gmail", "ג'ימייל", "drive", "דרייב", "calendar", "יומן"),
        "גוגל", "oauth-google"),
    KnownService("github", listOf("github", "גיטהאב", "git hub", "גיט"),
        "GitHub", "builtin-github", tokenUrl = "github.com/settings/tokens", note = "צריך הרשאת repo"),
    KnownService("telegram", listOf("telegram", "טלגרם"),
        "טלגרם", "builtin-telegram", tokenUrl = "טלגרם @BotFather עם הפקודה /newbot"),

    // === AI / מודלים ===
    KnownService("openai", listOf("openai", "open ai", "אופן איי", "chatgpt", "צ'אט ג'יפיטי", "גיפיטי"),
        "OpenAI", "token", "https://api.openai.com/v1", "Bearer {token}", "platform.openai.com/api-keys"),
    KnownService("anthropic", listOf("anthropic", "אנתרופיק", "claude api", "קלוד"),
        "Anthropic (Claude)", "token", "https://api.anthropic.com/v1", "x-api-key: {token}",
        "console.anthropic.com/settings/keys", "דורש גם כותרת anthropic-version"),
    KnownService("groq", listOf("groq", "גרוק"),
        "Groq", "token", "https://api.groq.com/openai/v1", "Bearer {token}", "console.groq.com/keys"),
    KnownService("openrouter", listOf("openrouter", "open router", "אופן ראוטר"),
        "OpenRouter", "token", "https://openrouter.ai/api/v1", "Bearer {token}", "openrouter.ai/keys"),
    KnownService("mistral", listOf("mistral", "מיסטרל"),
        "Mistral", "token", "https://api.mistral.ai/v1", "Bearer {token}", "console.mistral.ai/api-keys"),
    KnownService("cohere", listOf("cohere", "קוהיר"),
        "Cohere", "token", "https://api.cohere.com/v1", "Bearer {token}", "dashboard.cohere.com/api-keys"),
    KnownService("perplexity", listOf("perplexity", "פרפלקסיטי", "פרפלקסטי"),
        "Perplexity", "token", "https://api.perplexity.ai", "Bearer {token}", "perplexity.ai/settings/api"),
    KnownService("together", listOf("together", "together ai", "טוגדר"),
        "Together AI", "token", "https://api.together.xyz/v1", "Bearer {token}", "api.together.xyz/settings/api-keys"),
    KnownService("deepseek", listOf("deepseek", "דיפסיק", "דיפ סיק"),
        "DeepSeek", "token", "https://api.deepseek.com", "Bearer {token}", "platform.deepseek.com/api_keys"),
    KnownService("xai", listOf("xai", "x ai", "grok", "גרוק אקס"),
        "xAI (Grok)", "token", "https://api.x.ai/v1", "Bearer {token}", "console.x.ai"),
    KnownService("huggingface", listOf("huggingface", "hugging face", "האגינג פייס"),
        "Hugging Face", "token", "https://api-inference.huggingface.co", "Bearer {token}", "huggingface.co/settings/tokens"),
    KnownService("replicate", listOf("replicate", "רפליקייט"),
        "Replicate", "token", "https://api.replicate.com/v1", "Token {token}", "replicate.com/account/api-tokens"),
    KnownService("stability", listOf("stability", "stability ai", "סטביליטי"),
        "Stability AI", "token", "https://api.stability.ai", "Bearer {token}", "platform.stability.ai/account/keys"),
    KnownService("falai", listOf("fal", "fal ai", "פאל"),
        "fal.ai", "token", "https://fal.run", "Key {token}", "fal.ai/dashboard/keys"),
    KnownService("elevenlabs", listOf("elevenlabs", "eleven labs", "אילבן לאבס", "אלבן לאבס"),
        "ElevenLabs", "token", "https://api.elevenlabs.io/v1", "xi-api-key: {token}", "elevenlabs.io/app/settings/api-keys"),
    KnownService("deepgram", listOf("deepgram", "דיפגרם"),
        "Deepgram", "token", "https://api.deepgram.com/v1", "Token {token}", "console.deepgram.com"),
    KnownService("assemblyai", listOf("assemblyai", "assembly ai", "אסמבלי"),
        "AssemblyAI", "token", "https://api.assemblyai.com/v2", "authorization: {token}", "assemblyai.com/app/account"),

    // === פיתוח / ענן / אחסון ===
    KnownService("vercel", listOf("vercel", "וורסל", "ורסל", "וורסאל"),
        "Vercel", "token", "https://api.vercel.com", "Bearer {token}", "vercel.com/account/tokens"),
    KnownService("netlify", listOf("netlify", "נטליפיי", "נטלייף"),
        "Netlify", "token", "https://api.netlify.com/api/v1", "Bearer {token}", "app.netlify.com/user/applications"),
    KnownService("cloudflare", listOf("cloudflare", "קלאודפלייר", "קלאודפלר"),
        "Cloudflare", "token", "https://api.cloudflare.com/client/v4", "Bearer {token}", "dash.cloudflare.com/profile/api-tokens"),
    KnownService("gitlab", listOf("gitlab", "git lab", "גיטלאב"),
        "GitLab", "token", "https://gitlab.com/api/v4", "Bearer {token}", "gitlab.com/-/profile/personal_access_tokens"),
    KnownService("render", listOf("render", "רנדר"),
        "Render", "token", "https://api.render.com/v1", "Bearer {token}", "dashboard.render.com/u/settings#api-keys"),
    KnownService("digitalocean", listOf("digitalocean", "digital ocean", "דיגיטל אושן"),
        "DigitalOcean", "token", "https://api.digitalocean.com/v2", "Bearer {token}", "cloud.digitalocean.com/account/api/tokens"),
    KnownService("supabase", listOf("supabase", "סופהבייס", "סופרבייס"),
        "Supabase", "token", "https://api.supabase.com/v1", "Bearer {token}", "supabase.com/dashboard/account/tokens"),
    KnownService("dropbox", listOf("dropbox", "דרופבוקס"),
        "Dropbox", "token", "https://api.dropboxapi.com/2", "Bearer {token}", "dropbox.com/developers/apps"),

    // === פרודוקטיביות ===
    KnownService("notion", listOf("notion", "נושן", "נוטשן"),
        "Notion", "token", "https://api.notion.com/v1", "Bearer {token}", "notion.so/my-integrations",
        "דורש גם כותרת Notion-Version"),
    KnownService("linear", listOf("linear", "לינאר"),
        "Linear", "token", "https://api.linear.app/graphql", "{token}", "linear.app/settings/api"),
    KnownService("airtable", listOf("airtable", "אייר טייבל", "אירטייבל"),
        "Airtable", "token", "https://api.airtable.com/v0", "Bearer {token}", "airtable.com/create/tokens"),
    KnownService("todoist", listOf("todoist", "טודואיסט"),
        "Todoist", "token", "https://api.todoist.com/rest/v2", "Bearer {token}", "todoist.com/app/settings/integrations/developer"),
    KnownService("asana", listOf("asana", "אסאנה"),
        "Asana", "token", "https://app.asana.com/api/1.0", "Bearer {token}", "app.asana.com/0/my-apps"),
    KnownService("clickup", listOf("clickup", "click up", "קליקאפ"),
        "ClickUp", "token", "https://api.clickup.com/api/v2", "{token}", "app.clickup.com settings/apps"),
    KnownService("monday", listOf("monday", "מאנדיי", "מונדיי"),
        "monday.com", "token", "https://api.monday.com/v2", "{token}", "monday.com Developers/My Access Tokens"),
    KnownService("webflow", listOf("webflow", "ובפלואו"),
        "Webflow", "token", "https://api.webflow.com/v2", "Bearer {token}", "webflow.com dashboard/account/integrations"),
    KnownService("contentful", listOf("contentful", "קונטנטפול"),
        "Contentful", "token", "https://api.contentful.com", "Bearer {token}", "app.contentful.com"),

    // === תקשורת / מייל ===
    KnownService("slack", listOf("slack", "סלאק"),
        "Slack", "token", "https://slack.com/api", "Bearer {token}", "api.slack.com/apps"),
    KnownService("discord", listOf("discord", "דיסקורד"),
        "Discord", "token", "https://discord.com/api/v10", "Bot {token}", "discord.com/developers/applications"),
    KnownService("sendgrid", listOf("sendgrid", "סנדגריד"),
        "SendGrid", "token", "https://api.sendgrid.com/v3", "Bearer {token}", "app.sendgrid.com/settings/api_keys"),
    KnownService("resend", listOf("resend", "ריסנד"),
        "Resend", "token", "https://api.resend.com", "Bearer {token}", "resend.com/api-keys"),
    KnownService("postmark", listOf("postmark", "פוסטמארק"),
        "Postmark", "token", "https://api.postmarkapp.com", "X-Postmark-Server-Token: {token}", "account.postmarkapp.com"),

    // === תשלומים ===
    KnownService("stripe", listOf("stripe", "סטרייפ"),
        "Stripe", "token", "https://api.stripe.com/v1", "Bearer {token}", "dashboard.stripe.com/apikeys",
        "מומלץ מפתח לקריאה בלבד לבטיחות"),
    KnownService("paddle", listOf("paddle", "פאדל"),
        "Paddle", "token", "https://api.paddle.com", "Bearer {token}", "vendors.paddle.com/authentication-v2"),
    KnownService("lemonsqueezy", listOf("lemonsqueezy", "lemon squeezy", "למון סקוויזי"),
        "Lemon Squeezy", "token", "https://api.lemonsqueezy.com/v1", "Bearer {token}", "app.lemonsqueezy.com/settings/api"),

    // === עיצוב / מדיה / וידאו ===
    KnownService("figma", listOf("figma", "פיגמה"),
        "Figma", "token", "https://api.figma.com/v1", "X-Figma-Token: {token}", "figma.com/developers/api#access-tokens"),
    KnownService("heygen", listOf("heygen", "hey gen", "הייגן"),
        "HeyGen", "token", "https://api.heygen.com", "X-Api-Key: {token}", "app.heygen.com/settings/api"),

    // === לוחות זמנים / טפסים / תמיכה ===
    KnownService("calendly", listOf("calendly", "קלנדלי"),
        "Calendly", "token", "https://api.calendly.com", "Bearer {token}", "calendly.com/integrations/api_webhooks"),
    KnownService("typeform", listOf("typeform", "טייפפורם"),
        "Typeform", "token", "https://api.typeform.com", "Bearer {token}", "admin.typeform.com/account#/section/tokens"),
    KnownService("intercom", listOf("intercom", "אינטרקום"),
        "Intercom", "token", "https://api.intercom.io", "Bearer {token}", "developers.intercom.com"),

    // === שירותים שמתחברים דרך ההתחברות של עצמם (OAuth) - לא עם טוקן פשוט ===
    KnownService("microsoft", listOf("microsoft", "מיקרוסופט", "office 365", "office365", "אופיס", "outlook", "אאוטלוק", "microsoft 365"),
        "Microsoft 365", "oauth-other", note = "מתחבר דרך חשבון Microsoft"),
    KnownService("canva", listOf("canva", "קנבה"),
        "Canva", "oauth-other", note = "מתחבר דרך חשבון Canva"),
    KnownService("quickbooks", listOf("quickbooks", "quick books", "intuit", "אינטואיט", "קוויקבוקס"),
        "QuickBooks (Intuit)", "oauth-other", note = "מתחבר דרך חשבון Intuit"),
    KnownService("atlassian", listOf("atlassian", "אטלסיאן", "jira", "ג'ירה", "confluence", "קונפלואנס"),
        "Atlassian (Jira/Confluence)", "oauth-other", note = "מתחבר דרך חשבון Atlassian"),
    KnownService("shopify", listOf("shopify", "שופיפיי", "שופיפי"),
        "Shopify", "oauth-other", note = "דורש את כתובת החנות שלך והתחברות לחנות"),
    KnownService("zoom", listOf("zoom", "זום"),
        "Zoom", "oauth-other", note = "מתחבר דרך חשבון Zoom"),

    // === נתונים / חיפוש ===
    KnownService("pinecone", listOf("pinecone", "פיינקון"),
        "Pinecone", "token", "https://api.pinecone.io", "Api-Key: {token}", "app.pinecone.io")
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
