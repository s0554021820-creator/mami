package com.mami.app

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

// ============================================================
// שפת מאמי. ברירת המחדל היא שפת המכשיר (מזוהה אוטומטית בפעם הראשונה), והמשתמש
// יכול לשנות בהגדרות או בצ'אט. השפה משפיעה על: שפת התשובות של ה-AI, שפת זיהוי
// הקול (מילת השכמה + דיבור), ושפת ההקראה (TTS).
//
// הערה כנה: ממשק האפליקציה והודעות-האישור של פעולות עדיין בעברית בשלב זה; מה
// שמתורגם כאן הוא *השיחה* (מה שמאמי אומרת ומבינה בקול). תרגום מלא של הממשק הוא
// שלב נפרד בהמשך.
// ============================================================

object MamiLang {
    // קוד ISO של השפה הפעילה ("he","en","ar"...). ריק = להשתמש בשפת המכשיר.
    @Volatile var code: String = ""
}

data class LangOption(val label: String, val code: String)

// השפות שמוצעות בבורר. אפשר להרחיב בקלות. "" = אוטומטי (שפת המכשיר).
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
    LangOption("Türkçe", "tr"),
    LangOption("हिन्दी", "hi"),
    LangOption("中文", "zh"),
    LangOption("日本語", "ja"),
    LangOption("한국어", "ko"),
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

// שם השפה באנגלית - בשביל ההנחיה ל-AI ("Respond in Hebrew").
fun languageEnglishName(code: String): String = when (code) {
    "he" -> "Hebrew"; "en" -> "English"; "ar" -> "Arabic"; "ru" -> "Russian"
    "es" -> "Spanish"; "fr" -> "French"; "de" -> "German"; "pt" -> "Portuguese"
    "it" -> "Italian"; "tr" -> "Turkish"; "hi" -> "Hindi"; "zh" -> "Chinese"
    "ja" -> "Japanese"; "ko" -> "Korean"
    else -> try { Locale(code).getDisplayLanguage(Locale.ENGLISH).ifBlank { "the user's language" } } catch (e: Exception) { "the user's language" }
}

// תגית BCP-47 לזיהוי קול (EXTRA_LANGUAGE), עם אזור נפוץ.
fun speechTag(code: String): String = when (code) {
    "he" -> "he-IL"; "en" -> "en-US"; "ar" -> "ar"; "ru" -> "ru-RU"
    "es" -> "es-ES"; "fr" -> "fr-FR"; "de" -> "de-DE"; "pt" -> "pt-BR"
    "it" -> "it-IT"; "tr" -> "tr-TR"; "hi" -> "hi-IN"; "zh" -> "zh-CN"
    "ja" -> "ja-JP"; "ko" -> "ko-KR"
    else -> code
}

// Locale להקראה (TTS).
fun localeForLang(code: String): Locale = when (code) {
    "he" -> Locale("he", "IL"); "en" -> Locale("en", "US"); "ar" -> Locale("ar")
    "ru" -> Locale("ru", "RU"); "es" -> Locale("es", "ES"); "fr" -> Locale("fr", "FR")
    "de" -> Locale("de", "DE"); "pt" -> Locale("pt", "BR"); "it" -> Locale("it", "IT")
    "tr" -> Locale("tr", "TR"); "hi" -> Locale("hi", "IN"); "zh" -> Locale("zh", "CN")
    "ja" -> Locale("ja", "JP"); "ko" -> Locale("ko", "KR")
    else -> Locale(code)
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
        "tr" to listOf("טורקית", "turkish", "türkçe"),
        "hi" to listOf("הינדי", "hindi", "हिन"),
        "zh" to listOf("סינית", "chinese", "中文", "mandarin"),
        "ja" to listOf("יפנית", "japanese", "日本"),
        "ko" to listOf("קוריאנית", "korean", "한국"),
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
