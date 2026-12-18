package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// בדיקות יחידה לפונקציות הליבה הטהורות (בלי אנדרואיד): זיהוי שפה, תגיות קול/הקראה,
// וניקוי מפתח. רצות מהר ב-JVM ותופסות שבירות לפני שהן מגיעות לטלפון.
class CoreLogicTest {

    @Test fun langCodeFromText_hebrewWords() {
        assertEquals("en", langCodeFromText("תדברי איתי באנגלית"))
        assertEquals("ar", langCodeFromText("תעברי לערבית"))
        assertEquals("he", langCodeFromText("דבר עברית"))
    }

    @Test fun langCodeFromText_nativeAndEnglishNames() {
        assertEquals("en", langCodeFromText("switch to English please"))
        assertEquals("fr", langCodeFromText("français"))
        assertEquals("ru", langCodeFromText("русский"))
    }

    @Test fun langCodeFromText_autoAndUnknown() {
        assertEquals("", langCodeFromText("תחזרי לשפת המכשיר"))
        assertEquals("", langCodeFromText("auto"))
        assertNull(langCodeFromText("בלה בלה משהו לא שפה"))
        assertNull(langCodeFromText(""))
    }

    @Test fun speechTag_knownAndFallback() {
        assertEquals("he-IL", speechTag("he"))
        assertEquals("en-US", speechTag("en"))
        // קוד לא מוכר מוחזר כמו שהוא (נפילה-לאחור בטוחה).
        assertEquals("xx", speechTag("xx"))
    }

    @Test fun localeForLang_language() {
        // שים לב: ל-"he" ג'אווה מחזירה קוד-מורשת "iw", לכן בודקים קודים יציבים.
        assertEquals("en", localeForLang("en").language)
        assertEquals("fr", localeForLang("fr").language)
        assertEquals("US", localeForLang("en").country)
    }

    @Test fun languageEnglishName_known() {
        assertEquals("Hebrew", languageEnglishName("he"))
        assertEquals("Arabic", languageEnglishName("ar"))
    }

    @Test fun sanitizeKey_stripsInvisibleAndTrims() {
        // תווים בלתי-נראים (RTL/LTR/zero-width) שנדבקים בהעתקה - צריכים להיעלם.
        val dirty = "\u200Eabc123\u200F "
        assertEquals("abc123", sanitizeKey(dirty))
        assertEquals("plainkey", sanitizeKey("  plainkey  "))
        // מפתח רגיל לא משתנה.
        assertTrue(sanitizeKey("sk-test-XYZ_9").length == "sk-test-XYZ_9".length)
    }
}
