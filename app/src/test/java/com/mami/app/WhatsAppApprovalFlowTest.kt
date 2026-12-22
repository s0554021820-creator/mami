package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// מגן על הלוגיקה הטהורה של זרימת וואטסאפ (ללא Android).
class WhatsAppApprovalFlowTest {

    @Test
    fun normalizes_local_and_international_numbers() {
        assertEquals("972541234567", WaPhone.international("054-123-4567"))
        assertEquals("972541234567", WaPhone.international("054 123 4567"))
        assertEquals("972584235079", WaPhone.international("+972 58-423-5079"))
    }

    @Test
    fun display_formats_israeli_number() {
        assertEquals("054-123-4567", WaPhone.display("0541234567"))
    }

    @Test
    fun distinguishes_number_from_name() {
        assertTrue(WaPhone.looksLikeNumber("054-123-4567"))
        assertFalse(WaPhone.looksLikeNumber("דני כהן"))
    }

    @Test
    fun sending_asks_by_default_and_allows_when_preapproved() {
        // ברירת מחדל: שליחה חיצונית → ASK_USER.
        val plan = WaDraftPlan("054-123-4567", "972541234567", true, "אני מאחר ב-10 דקות")
        assertEquals(Decision.ASK_USER, WhatsAppApprovalFlow.buildApprovalCard(plan).decision)
        // אישור מראש מפורש → ALLOW.
        val card = WhatsAppApprovalFlow.buildApprovalCard(plan, PolicyContext(userPreApproved = true))
        assertEquals(Decision.ALLOW, card.decision)
        // גם כשמאשרים, כפתור השליחה קיים והמספר מסומן כחדש.
        assertTrue(card.actions.contains(WaCardAction.SEND_APPROVED))
        assertTrue(card.isNewNumber)
    }
}
