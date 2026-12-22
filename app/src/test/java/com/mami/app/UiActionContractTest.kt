package com.mami.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiActionContractTest {

    @Test
    fun preview_must_be_disabled_and_tagged() {
        assertTrue(UiActionContract.isValid(UiActionContract.preview("p1", "יומן ענן")))
        // תצוגה מקדימה שנראית פעילה — הפרה.
        val bad = UiAction("p2", "משימה", UiStatus.MOCK_OR_PREVIEW, ButtonRole.PRIMARY, enabled = true, previewTag = "בפיתוח")
        assertFalse(UiActionContract.isValid(bad))
    }

    @Test
    fun error_requires_code_and_fix() {
        assertTrue(UiActionContract.isValid(UiActionContract.error("e1", "התחבר", "AUTH_401", "התחבר מחדש")))
        val bad = UiAction("e2", "שגיאה", UiStatus.ERROR_STATE, ButtonRole.SECONDARY, enabled = true)
        assertTrue(UiActionContract.verify(bad).any { it.contains("errorCode") })
    }

    @Test
    fun real_action_is_valid() {
        assertTrue(UiActionContract.isValid(UiActionContract.realAction("send", "שלח")))
        assertTrue(UiActionContract.isValid(UiActionContract.permissionGate("notif", "גישה להתראות", granted = false)))
    }
}
