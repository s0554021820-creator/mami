package com.mami.app

// ============================================================
// זיהוי חכם של אפליקציות: מבין כינויים בעברית/אנגלית וגם טעויות כתיב
// (דרך מרחק עריכה - Levenshtein), כדי ש"תפתחי מייחל" יפתח את Gmail.
// ============================================================

fun normalizeApp(s: String): String =
    s.lowercase().trim().filter { it.isLetterOrDigit() }

// מרחק עריכה בין שתי מחרוזות (כמה שינויים צריך כדי להפוך אחת לשנייה).
fun levenshtein(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    val prev = IntArray(b.length + 1) { it }
    val cur = IntArray(b.length + 1)
    for (i in 1..a.length) {
        cur[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
        }
        System.arraycopy(cur, 0, prev, 0, cur.size)
    }
    return prev[b.length]
}

// מונח מנורמל של המשתמש -> מילות-מפתח שעשויות להופיע בשם האפליקציה המותקנת.
val APP_ALIASES: Map<String, List<String>> = mapOf(
    "מייל" to listOf("gmail", "mail", "דואר"),
    "גימייל" to listOf("gmail", "mail"),
    "גיימייל" to listOf("gmail", "mail"),
    "דואר" to listOf("gmail", "mail", "דואר"),
    "יוטיוב" to listOf("youtube", "יוטיוב"),
    "ווטסאפ" to listOf("whatsapp", "וואטסאפ"),
    "וואטסאפ" to listOf("whatsapp", "וואטסאפ"),
    "ווצאפ" to listOf("whatsapp", "וואטסאפ"),
    "פייסבוק" to listOf("facebook", "פייסבוק"),
    "אינסטגרם" to listOf("instagram", "אינסטגרם"),
    "אינסטה" to listOf("instagram", "אינסטגרם"),
    "טיקטוק" to listOf("tiktok", "טיקטוק"),
    "טלגרם" to listOf("telegram", "טלגרם"),
    "טוויטר" to listOf("twitter", "x"),
    "מפות" to listOf("maps", "מפות"),
    "ווייז" to listOf("waze", "וויז"),
    "וויז" to listOf("waze", "וויז"),
    "ספוטיפיי" to listOf("spotify", "ספוטיפיי"),
    "נטפליקס" to listOf("netflix", "נטפליקס"),
    "מצלמה" to listOf("camera", "מצלמה"),
    "גלריה" to listOf("gallery", "photos", "גלריה", "תמונות"),
    "תמונות" to listOf("photos", "gallery", "תמונות"),
    "מחשבון" to listOf("calculator", "מחשבון"),
    "שעון" to listOf("clock", "שעון"),
    "הגדרות" to listOf("settings", "הגדרות"),
    "לוחשנה" to listOf("calendar", "יומן"),
    "יומן" to listOf("calendar", "יומן"),
    "כרום" to listOf("chrome", "כרום"),
    "דפדפן" to listOf("chrome", "browser", "דפדפן"),
    "חנות" to listOf("play", "store", "חנות"),
    "פליי" to listOf("play", "store"),
    "בנק" to listOf("bank", "בנק"),
    "אמזון" to listOf("amazon", "אמזון"),
    "עלי" to listOf("aliexpress", "עלי"),
    "לינקדאין" to listOf("linkedin", "לינקדאין"),
    "זום" to listOf("zoom", "זום"),
    "גוגל" to listOf("google", "גוגל")
)

// חבילות מוכרות להתקנה ישירה (פתיחת דף האפליקציה ב-Play לפי package id).
val APP_PACKAGES: Map<String, String> = mapOf(
    "gmail" to "com.google.android.gm",
    "youtube" to "com.google.android.youtube",
    "whatsapp" to "com.whatsapp",
    "facebook" to "com.facebook.katana",
    "instagram" to "com.instagram.android",
    "tiktok" to "com.zhiliaoapp.musically",
    "telegram" to "org.telegram.messenger",
    "twitter" to "com.twitter.android",
    "maps" to "com.google.android.apps.maps",
    "waze" to "com.waze",
    "spotify" to "com.spotify.music",
    "netflix" to "com.netflix.mediaclient",
    "chrome" to "com.android.chrome",
    "zoom" to "us.zoom.videomeetings",
    "linkedin" to "com.linkedin.android",
    "amazon" to "com.amazon.mShop.android.shopping",
    "aliexpress" to "com.alibaba.aliexpresshd"
)

// מחזיר מילות-מפתח לחיפוש שם אפליקציה, תוך סבלנות לטעויות כתיב.
fun aliasKeywordsFor(name: String): List<String> {
    val q = normalizeApp(name)
    if (q.isBlank()) return emptyList()
    // התאמה מדויקת/הכלה
    for ((k, v) in APP_ALIASES) {
        val nk = normalizeApp(k)
        if (nk == q || q.contains(nk) || nk.contains(q)) return v
    }
    // התאמה מטושטשת (טעות כתיב): המונח הקרוב ביותר בטווח סביר.
    var best: Pair<String, Int>? = null
    for (k in APP_ALIASES.keys) {
        val d = levenshtein(q, normalizeApp(k))
        if (best == null || d < best!!.second) best = k to d
    }
    val b = best
    if (b != null && b.second <= maxOf(1, q.length / 3)) return APP_ALIASES[b.first] ?: emptyList()
    return emptyList()
}

// package id מוכר לפי שם (לשימוש בהתקנה ישירה מ-Play).
fun knownPackageFor(name: String): String? {
    val keys = aliasKeywordsFor(name) + normalizeApp(name)
    for (kw in keys) {
        val nkw = normalizeApp(kw)
        for ((k, pkg) in APP_PACKAGES) if (normalizeApp(k) == nkw || nkw.contains(k)) return pkg
    }
    return null
}
