package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// מגן על הלוגיקה הטהורה של DiscoveryIndex (ללא Android).
class DiscoveryIndexTest {

    @Test
    fun tone_detects_apology_and_urgency() {
        assertEquals("התנצלות", DiscoveryIndex.toneOf("סורי, אבל לא."))
        assertEquals("דחוף", DiscoveryIndex.toneOf("דחוף! תתקשר אליי"))
        assertEquals("שאלה", DiscoveryIndex.toneOf("אפשר לדבר?"))
        assertEquals("ניטרלי", DiscoveryIndex.toneOf("אוקיי"))
    }

    @Test
    fun open_promise_detection() {
        assertTrue(DiscoveryIndex.isOpenPromise("אחזור אליך מחר"))
        assertTrue(DiscoveryIndex.isOpenPromise("אשלח לך את זה בהמשך"))
        assertFalse(DiscoveryIndex.isOpenPromise("תודה רבה"))
    }

    @Test
    fun app_source_from_hebrew_and_query() {
        assertEquals(AppSource.WHATSAPP, AppSource.fromHebrew("וואטסאפ"))
        assertEquals(AppSource.TELEGRAM, AppSource.fromHebrew("טלגרם"))
        assertEquals(AppSource.ANY, AppSource.fromHebrew("משהו אחר"))
        assertEquals(AppSource.TELEGRAM, AppSource.fromQuery("מי כתב לי בטלגרם סורי"))
        assertEquals(AppSource.ANY, AppSource.fromQuery("מי כתב לי סורי"))
    }
}
