package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryModelTest {

    private fun fact(text: String, conf: FactConfidence = FactConfidence.HIGH, approved: Boolean = false, date: String = "2026-01-01") =
        ConfirmedFact(text, "המשתמש אמר", date, conf, approved)

    @Test
    fun stores_only_high_confidence_or_approved() {
        assertTrue(MemoryModel.shouldStore(fact("גר בחיפה", FactConfidence.HIGH)))
        assertTrue(MemoryModel.shouldStore(fact("אוהב קפה", FactConfidence.LOW, approved = true)))
        assertFalse(MemoryModel.shouldStore(fact("אולי טבעוני", FactConfidence.LOW, approved = false)))
        assertFalse(MemoryModel.shouldStore(fact("", FactConfidence.HIGH)))
    }

    @Test
    fun upsert_dedupes_and_keeps_stronger() {
        // base ביטחון גבוה (נשמר), ואז גרסה מאושרת מחליפה אותה בלי להוסיף שורה.
        val base = MemoryModel.upsert(emptyList(), fact("גר בחיפה", FactConfidence.HIGH))
        assertEquals(1, base.size)
        // כפילות (נרמול רווחים/אותיות) לא מוסיפה שורה; גרסה מאושרת מחליפה.
        val after = MemoryModel.upsert(base, fact("  גר   בחיפה ", FactConfidence.HIGH, approved = true))
        assertEquals(1, after.size)
        assertTrue(after[0].approved)
    }

    @Test
    fun upsert_ignores_non_storable() {
        val after = MemoryModel.upsert(emptyList(), fact("אולי משהו", FactConfidence.LOW, approved = false))
        assertTrue(after.isEmpty())
    }

    @Test
    fun learn_topic_moves_between_liked_and_disliked() {
        var p = StyleProfile()
        p = MemoryModel.learnTopic(p, "ספורט", liked = true)
        assertTrue(p.likedTopics.contains("ספורט"))
        p = MemoryModel.learnTopic(p, "ספורט", liked = false)
        assertFalse(p.likedTopics.contains("ספורט"))
        assertTrue(p.dislikedTopics.contains("ספורט"))
    }
}
