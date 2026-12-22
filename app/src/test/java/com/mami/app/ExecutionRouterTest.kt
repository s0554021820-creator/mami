package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// מגן על ליבת הניתוב (ללא Android): סדר המסלולים, הפרדת prod/dev, ומדיניות.
class ExecutionRouterTest {

    @Test
    fun system_toggle_prefers_clean_lanes_before_shizuku() {
        val plan = ExecutionRouter.planFor("system_toggle")
        // WRITE_SETTINGS ו-ACCESSIBILITY חייבים לבוא לפני SHIZUKU.
        assertTrue(plan.indexOf(Lane.WRITE_SETTINGS) < plan.indexOf(Lane.SHIZUKU))
        assertTrue(plan.indexOf(Lane.ACCESSIBILITY) < plan.indexOf(Lane.SHIZUKU))
        // ותמיד יש נפילה אחרונה לפתיחת מסך (INTENT).
        assertTrue(plan.contains(Lane.INTENT))
    }

    @Test
    fun chat_reply_uses_notification_first() {
        val plan = ExecutionRouter.planFor("chat_reply")
        assertEquals(Lane.NOTIFICATION, plan.first())
    }

    @Test
    fun background_work_goes_to_cloud_first() {
        assertEquals(Lane.CLOUD, ExecutionRouter.planFor("draft").first())
        assertEquals(Lane.CLOUD, ExecutionRouter.planFor("schedule").first())
    }

    @Test
    fun accessibility_and_shizuku_are_not_prod_lanes() {
        assertFalse(ExecutionRouter.isProdLane(Lane.ACCESSIBILITY))
        assertFalse(ExecutionRouter.isProdLane(Lane.SHIZUKU))
        assertTrue(ExecutionRouter.isProdLane(Lane.CLOUD))
        assertTrue(ExecutionRouter.isProdLane(Lane.INTENT))
        assertTrue(ExecutionRouter.isProdLane(Lane.WRITE_SETTINGS))
    }

    @Test
    fun unknown_capability_falls_back_to_intent() {
        assertEquals(listOf(Lane.INTENT), ExecutionRouter.planFor("something_new"))
    }

    @Test
    fun policy_blocks_forbidden_ops() {
        // חוק ברזל: עקיפת הגנות (captcha/ticket-bot) תמיד DENY.
        assertEquals(Decision.DENY, PolicyGate.evaluateAction("ticket_autobuy", PolicyContext()))
        assertEquals(Decision.DENY, PolicyGate.evaluateAction("captcha_solve", PolicyContext()))
    }

    @Test
    fun financial_always_asks_even_when_preapproved() {
        val ctx = PolicyContext(userPreApproved = true, autoToggleOn = true)
        assertEquals(Decision.ASK_USER, PolicyGate.evaluateAction("buy_ticket", ctx))
    }
}
