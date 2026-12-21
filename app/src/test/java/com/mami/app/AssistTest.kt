package com.mami.app

import android.speech.SpeechRecognizer
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistTest {
    // הבאג המקורי: מאמי כעוזרת ברירת מחדל התחברה לשירות הזיהוי הריק של עצמה.
    @Test fun never_picks_own_recognizer_and_prefers_google() {
        val o = SpeechEngine.order(listOf(
            "com.mami.app" to "MamiRecognitionService", "com.google.android.as" to "S",
            "com.samsung.x" to "R", "com.google.android.googlequicksearchbox" to "G"), "com.mami.app")
        assertEquals(listOf("com.google.android.googlequicksearchbox", "com.samsung.x", "com.google.android.as"), o.map { it.first })
        assertTrue(SpeechEngine.order(listOf("com.mami.app" to "M"), "com.mami.app").isEmpty())
    }

    @Test fun instant_no_match_is_retried_but_real_silence_is_not() {
        assertEquals(SpeechNext.RETRY, speechNext(SpeechRecognizer.ERROR_NO_MATCH, 0, 200))
        assertEquals(SpeechNext.SILENCE, speechNext(SpeechRecognizer.ERROR_NO_MATCH, 0, 5000))
        assertEquals(SpeechNext.SILENCE, speechNext(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, 4, 100))
        assertEquals(SpeechNext.NEXT_ENGINE, speechNext(SpeechRecognizer.ERROR_CLIENT, 0, 10))
        assertEquals(SpeechNext.RETRY, speechNext(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, 1, 10))
        assertEquals(SpeechNext.UNAVAILABLE, speechNext(SpeechRecognizer.ERROR_CLIENT, 4, 10))
        assertEquals(SpeechNext.NO_NETWORK, speechNext(SpeechRecognizer.ERROR_NETWORK, 0, 10))
    }

    @Test fun translate_target() {
        assertEquals("he", translateTarget("Hello world, this is a page", "he"))
        assertEquals("en", translateTarget("שלום, זה דף בעברית עם מילה אחת: API", "he"))
        assertEquals("he", translateTarget("Привет", "he"))
        assertEquals("he", translateTarget("Hello", "en"))
        assertEquals("he", translateTarget("123", "he"))
    }

    @Test fun text_colors_are_readable() {
        val light = Color(0xFFF2F2F7); val dark = Color(0xFF0A0A0C)
        for (p in MamiTheme.presets) {
            for (bg in listOf(light, dark)) assertTrue(p.name, contrast(readableOn(p.a, bg), bg) >= 4.5f)
            assertTrue(p.name, contrast(contentOn(p.a), p.a) >= 4.5f)
        }
    }
}
