package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LangTest {

    @Test
    fun many_languages_offered() {
        // הרשימה התרחבה משמעותית (עשרות שפות + אוטומטי).
        assertTrue(MAMI_LANGS.size >= 50)
        // אין קודים כפולים.
        val codes = MAMI_LANGS.map { it.code }
        assertEquals(codes.size, codes.distinct().size)
    }

    @Test
    fun mami_name_localized_per_script() {
        assertEquals("מאמי", mamiNameFor("he"))
        assertEquals("Mami", mamiNameFor("en"))
        assertEquals("مامي", mamiNameFor("ar"))
        assertEquals("Мами", mamiNameFor("ru"))
        assertEquals("マミ", mamiNameFor("ja"))
        assertEquals("마미", mamiNameFor("ko"))
        // שפה בכתב לטיני שלא מופתה במפורש → ברירת מחדל Mami.
        assertEquals("Mami", mamiNameFor("pl"))
    }

    @Test
    fun speech_tags_and_names_resolve_for_new_langs() {
        assertEquals("pl-PL", speechTag("pl"))
        assertEquals("vi-VN", speechTag("vi"))
        // קוד שלא מופה במפורש נופל לקוד עצמו, לא קורס.
        assertEquals("eu", speechTag("eu"))
        // שם אנגלי נגזר אוטומטית לשפות שלא רשומות.
        assertTrue(languageEnglishName("pl").isNotBlank())
    }

    @Test
    fun free_text_switch_detects_more_languages() {
        assertEquals("pl", langCodeFromText("תעברי לפולנית"))
        assertEquals("fa", langCodeFromText("switch to persian"))
        assertEquals("", langCodeFromText("אוטומטי"))
    }
}
