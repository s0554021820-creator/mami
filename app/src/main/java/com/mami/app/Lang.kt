package com.mami.app

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

// ============================================================
// שפת מאמי. ברירת המחדל היא שפת המכשיר (מזוהה אוטומטית בפעם הראשונה), והמשתמש
// יכול לשנות בהגדרות או בצ'אט. השפה משפיעה על: שפת התשובות של ה-AI, שפת זיהוי
// הקול (מילת השכמה + דיבור), שפת ההקראה (TTS), והשם "מאמי" כפי שהוא מוצג.
//
// הערה כנה: ממשק האפליקציה והודעות-האישור של פעולות עדיין בעברית בשלב זה; מה
// שמתורגם כאן הוא *השיחה* (מה שמאמי אומרת ומבינה), בחירת השפות, והשם המוצג.
// תרגום מלא של מחרוזות הממשק (strings) הוא שלב נפרד בהמשך.
// ============================================================

object MamiLang {
    // קוד ISO של השפה הפעילה ("he","en","ar"...). ריק = להשתמש בשפת המכשיר.
    @Volatile var code: String = ""
}

data class LangOption(val label: String, val code: String)

// השפות שמוצעות בבורר. השם מוצג בשפת-המקור שלו (endonym). בזכות ה-fallback-ים
// למטה, כל שפה כאן עובדת גם לשיחה/קול/הקראה, ועם תגית/Locale ברירת-מחדל לפי הקוד.
val MAMI_LANGS: List<LangOption> = listOf(
    LangOption("אוטומטי (שפת המכשיר)", ""),
    LangOption("עברית", "he"),
    LangOption("English", "en"),
    LangOption("العربية", "ar"),
    LangOption("Русский", "ru"),
    LangOption("Español", "es"),
    LangOption("Français", "fr"),
    LangOption("Deutsch", "de"),
    LangOption("Português", "pt"),
    LangOption("Italiano", "it"),
    LangOption("Nederlands", "nl"),
    LangOption("Polski", "pl"),
    LangOption("Українська", "uk"),
    LangOption("Türkçe", "tr"),
    LangOption("فارسی", "fa"),
    LangOption("اردو", "ur"),
    LangOption("हिन्दी", "hi"),
    LangOption("বাংলা", "bn"),
    LangOption("தமிழ்", "ta"),
    LangOption("తెలుగు", "te"),
    LangOption("मराठी", "mr"),
    LangOption("ગુજરાતી", "gu"),
    LangOption("ಕನ್ನಡ", "kn"),
    LangOption("മലയാളം", "ml"),
    LangOption("ਪੰਜਾਬੀ", "pa"),
    LangOption("中文", "zh"),
    LangOption("日本語", "ja"),
    LangOption("한국어", "ko"),
    LangOption("ไทย", "th"),
    LangOption("Tiếng Việt", "vi"),
    LangOption("Bahasa Indonesia", "id"),
    LangOption("Bahasa Melayu", "ms"),
    LangOption("Filipino", "fil"),
    LangOption("Ελληνικά", "el"),
    LangOption("Čeština", "cs"),
    LangOption("Slovenčina", "sk"),
    LangOption("Magyar", "hu"),
    LangOption("Română", "ro"),
    LangOption("Български", "bg"),
    LangOption("Hrvatski", "hr"),
    LangOption("Srpski", "sr"),
    LangOption("Slovenščina", "sl"),
    LangOption("Svenska", "sv"),
    LangOption("Norsk", "no"),
    LangOption("Dansk", "da"),
    LangOption("Suomi", "fi"),
    LangOption("Íslenska", "is"),
    LangOption("Eesti", "et"),
    LangOption("Latviešu", "lv"),
    LangOption("Lietuvių", "lt"),
    LangOption("Català", "ca"),
    LangOption("Euskara", "eu"),
    LangOption("Galego", "gl"),
    LangOption("Afrikaans", "af"),
    LangOption("Kiswahili", "sw"),
    LangOption("Հայերեն", "hy"),
    LangOption("ქართული", "ka"),
    LangOption("Azərbaycan", "az"),
    LangOption("Қазақ", "kk"),
    LangOption("O‘zbek", "uz"),
    LangOption("አማርኛ", "am"),
    LangOption("नेपाली", "ne"),
    LangOption("සිංහල", "si"),
    LangOption("ខ្មែរ", "km"),
    LangOption("ລາວ", "lo"),
    LangOption("မြန်မာ", "my"),
)

// קוד השפה בפועל: ההגדרה של המשתמש, או שפת המכשיר אם לא נבחר דבר.
fun effectiveLangCode(prefs: SharedPreferences): String {
    // לא נבחרה שפה מעולם: עברית, כי מאמי עברית גם בטלפון שהממשק שלו באנגלית. אחרת
    // זיהוי הדיבור מחפש מילים באנגלית ולא מבין כלום. "אוטומטי" (ריק) נשאר שפת המכשיר.
    val saved = (prefs.getString("mami_lang", null) ?: "he").trim()
    if (saved.isNotBlank()) return saved
    return Locale.getDefault().language.ifBlank { "he" }
}

// מעדכן את השפה הגלובלית מההעדפות (נקרא בכניסה לאפליקציה ובשירותים).
fun applyLang(prefs: SharedPreferences) {
    MamiLang.code = effectiveLangCode(prefs)
}

// קוד השפה הפעיל כרגע (עם נפילה-לאחור לשפת המכשיר).
fun activeLangCode(): String =
    MamiLang.code.ifBlank { Locale.getDefault().language.ifBlank { "he" } }

// שם השפה באנגלית - בשביל ההנחיה ל-AI ("Respond in Hebrew"). לכל קוד שלא רשום
// במפורש, שם השפה נגזר אוטומטית מ-Locale, כך שכל שפה נתמכת.
fun languageEnglishName(code: String): String = when (code) {
    "he" -> "Hebrew"; "en" -> "English"; "ar" -> "Arabic"; "ru" -> "Russian"
    "es" -> "Spanish"; "fr" -> "French"; "de" -> "German"; "pt" -> "Portuguese"
    "it" -> "Italian"; "tr" -> "Turkish"; "hi" -> "Hindi"; "zh" -> "Chinese"
    "ja" -> "Japanese"; "ko" -> "Korean"; "fil" -> "Filipino"
    else -> try {
        Locale(code).getDisplayLanguage(Locale.ENGLISH).ifBlank { "the user's language" }
    } catch (e: Exception) { "the user's language" }
}

// תגית BCP-47 לזיהוי קול (EXTRA_LANGUAGE), עם אזור נפוץ. קוד שלא רשום → הקוד עצמו.
fun speechTag(code: String): String = when (code) {
    "he" -> "he-IL"; "en" -> "en-US"; "ar" -> "ar-SA"; "ru" -> "ru-RU"
    "es" -> "es-ES"; "fr" -> "fr-FR"; "de" -> "de-DE"; "pt" -> "pt-BR"
    "it" -> "it-IT"; "nl" -> "nl-NL"; "pl" -> "pl-PL"; "uk" -> "uk-UA"
    "tr" -> "tr-TR"; "fa" -> "fa-IR"; "ur" -> "ur-PK"; "hi" -> "hi-IN"
    "bn" -> "bn-IN"; "ta" -> "ta-IN"; "te" -> "te-IN"; "mr" -> "mr-IN"
    "gu" -> "gu-IN"; "kn" -> "kn-IN"; "ml" -> "ml-IN"; "pa" -> "pa-IN"
    "zh" -> "zh-CN"; "ja" -> "ja-JP"; "ko" -> "ko-KR"; "th" -> "th-TH"
    "vi" -> "vi-VN"; "id" -> "id-ID"; "ms" -> "ms-MY"; "fil" -> "fil-PH"
    "el" -> "el-GR"; "cs" -> "cs-CZ"; "sk" -> "sk-SK"; "hu" -> "hu-HU"
    "ro" -> "ro-RO"; "bg" -> "bg-BG"; "hr" -> "hr-HR"; "sr" -> "sr-RS"
    "sl" -> "sl-SI"; "sv" -> "sv-SE"; "no" -> "nb-NO"; "da" -> "da-DK"
    "fi" -> "fi-FI"; "is" -> "is-IS"; "et" -> "et-EE"; "lv" -> "lv-LV"
    "lt" -> "lt-LT"; "ca" -> "ca-ES"; "af" -> "af-ZA"; "sw" -> "sw-KE"
    "hy" -> "hy-AM"; "ka" -> "ka-GE"; "az" -> "az-AZ"; "kk" -> "kk-KZ"
    "am" -> "am-ET"; "ne" -> "ne-NP"; "si" -> "si-LK"; "km" -> "km-KH"
    "lo" -> "lo-LA"; "my" -> "my-MM"
    else -> code
}

// Locale להקראה (TTS). קוד שלא רשום → Locale(code) פשוט.
fun localeForLang(code: String): Locale = when (code) {
    "he" -> Locale("he", "IL"); "en" -> Locale("en", "US"); "ar" -> Locale("ar", "SA")
    "ru" -> Locale("ru", "RU"); "es" -> Locale("es", "ES"); "fr" -> Locale("fr", "FR")
    "de" -> Locale("de", "DE"); "pt" -> Locale("pt", "BR"); "it" -> Locale("it", "IT")
    "nl" -> Locale("nl", "NL"); "pl" -> Locale("pl", "PL"); "uk" -> Locale("uk", "UA")
    "tr" -> Locale("tr", "TR"); "hi" -> Locale("hi", "IN"); "zh" -> Locale("zh", "CN")
    "ja" -> Locale("ja", "JP"); "ko" -> Locale("ko", "KR"); "th" -> Locale("th", "TH")
    "vi" -> Locale("vi", "VN"); "id" -> Locale("id", "ID"); "el" -> Locale("el", "GR")
    "cs" -> Locale("cs", "CZ"); "hu" -> Locale("hu", "HU"); "ro" -> Locale("ro", "RO")
    "sv" -> Locale("sv", "SE"); "da" -> Locale("da", "DK"); "fi" -> Locale("fi", "FI")
    "no" -> Locale("nb", "NO")
    else -> try { Locale(code) } catch (e: Exception) { Locale.getDefault() }
}

// השם "מאמי" בכתב/שפת המשתמש (המותג נשאר Mami, רק נכתב בשפה שלו).
fun mamiNameFor(code: String): String = when (code) {
    "he" -> "מאמי"
    "ar", "fa" -> "مامي"
    "ur" -> "مامی"
    "ru", "uk", "bg", "kk" -> "Мами"
    "sr", "mk" -> "Мами"
    "el" -> "Μάμι"
    "hy" -> "Մամի"
    "ka" -> "მამი"
    "hi", "mr", "ne" -> "मामी"
    "bn" -> "মামি"
    "ta" -> "மாமி"
    "te" -> "మామి"
    "kn" -> "ಮಾಮಿ"
    "ml" -> "മാമി"
    "gu" -> "મામી"
    "pa" -> "ਮਾਮੀ"
    "th" -> "มามิ"
    "zh" -> "妈咪"      // "māmī" — גם משמעו "אמא" בסינית, מתאים למותג
    "ja" -> "マミ"
    "ko" -> "마미"
    "km" -> "ម៉ាមី"
    "my" -> "မာမီ"
    "am" -> "ማሚ"
    "si" -> "මාමි"
    else -> "Mami"       // כל השפות בכתב לטיני
}

// מוצא קוד שפה מתוך טקסט חופשי שהמשתמש אמר ("אנגלית", "english", "ערבית"...).
fun langCodeFromText(raw: String): String? {
    val q = raw.trim().lowercase()
    if (q.isBlank()) return null
    val map = mapOf(
        "he" to listOf("עברית", "hebrew", "ivrit"),
        "en" to listOf("אנגלית", "english", "אינגליש"),
        "ar" to listOf("ערבית", "arabic", "عربي"),
        "ru" to listOf("רוסית", "russian", "русск"),
        "es" to listOf("ספרדית", "spanish", "español", "espanol"),
        "fr" to listOf("צרפתית", "french", "français", "francais"),
        "de" to listOf("גרמנית", "german", "deutsch"),
        "pt" to listOf("פורטוגזית", "portuguese", "português"),
        "it" to listOf("איטלקית", "italian", "italiano"),
        "nl" to listOf("הולנדית", "dutch", "nederlands"),
        "pl" to listOf("פולנית", "polish", "polski"),
        "uk" to listOf("אוקראינית", "ukrainian", "україн"),
        "tr" to listOf("טורקית", "turkish", "türkçe"),
        "fa" to listOf("פרסית", "persian", "farsi", "فارسی"),
        "ur" to listOf("אורדו", "urdu", "اردو"),
        "hi" to listOf("הינדי", "hindi", "हिन"),
        "bn" to listOf("בנגלית", "bengali", "bangla"),
        "ta" to listOf("טמילית", "tamil"),
        "te" to listOf("טלוגו", "telugu"),
        "mr" to listOf("מראטהי", "marathi"),
        "zh" to listOf("סינית", "chinese", "中文", "mandarin"),
        "ja" to listOf("יפנית", "japanese", "日本"),
        "ko" to listOf("קוריאנית", "korean", "한국"),
        "th" to listOf("תאית", "thai"),
        "vi" to listOf("וייטנאמית", "vietnamese", "tiếng việt"),
        "id" to listOf("אינדונזית", "indonesian", "bahasa indonesia"),
        "ms" to listOf("מלאית", "malay", "bahasa melayu"),
        "fil" to listOf("פיליפינית", "filipino", "tagalog"),
        "el" to listOf("יוונית", "greek", "ελλην"),
        "cs" to listOf("צ'כית", "czech", "čeština"),
        "sk" to listOf("סלובקית", "slovak"),
        "hu" to listOf("הונגרית", "hungarian", "magyar"),
        "ro" to listOf("רומנית", "romanian", "română"),
        "bg" to listOf("בולגרית", "bulgarian"),
        "hr" to listOf("קרואטית", "croatian", "hrvatski"),
        "sr" to listOf("סרבית", "serbian"),
        "sv" to listOf("שוודית", "swedish", "svenska"),
        "no" to listOf("נורווגית", "norwegian", "norsk"),
        "da" to listOf("דנית", "danish", "dansk"),
        "fi" to listOf("פינית", "finnish", "suomi"),
        "sw" to listOf("סוואהילי", "swahili", "kiswahili"),
        "af" to listOf("אפריקאנס", "afrikaans"),
        "hy" to listOf("ארמנית", "armenian"),
        "ka" to listOf("גאורגית", "georgian"),
        "az" to listOf("אזרית", "azerbaijani", "azərbaycan"),
        "kk" to listOf("קזחית", "kazakh"),
        "am" to listOf("אמהרית", "amharic"),
        "ne" to listOf("נפאלית", "nepali"),
    )
    for ((code, words) in map) if (words.any { q.contains(it) }) return code
    if (q.contains("אוטומט") || q.contains("auto") || q.contains("מכשיר") || q.contains("device")) return ""
    return null
}

// פעולת הצ'אט "language": משנה את שפת מאמי (שיחה + קול + הקראה).
fun setLanguagePref(context: Context, code: String) {
    val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
    prefs.edit().putString("mami_lang", code).apply()
    applyLang(prefs)
}

fun handleLanguage(context: Context, a: MamiAction): String {
    val raw = a.query.ifBlank { a.text }
    val code = langCodeFromText(raw)
        ?: return "לא הבנתי לאיזו שפה לעבור. אפשר למשל: עברית, English, العربية, רוסית, ספרדית, צרפתית ועוד."
    setLanguagePref(context, code)
    return if (code.isBlank()) "עברתי לשפת המכשיר האוטומטית ✅"
    else "מעכשיו אדבר ב" + labelForCode(code) + " ✅ (שיחה, זיהוי קול והקראה)."
}

fun labelForCode(code: String): String =
    MAMI_LANGS.firstOrNull { it.code == code }?.label ?: languageEnglishName(code)
