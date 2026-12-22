package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskGraphTest {

    @Test
    fun legal_and_illegal_transitions() {
        assertTrue(TaskGraph.allowed(TaskState.DRAFT, TaskState.AWAITING_APPROVAL))
        assertTrue(TaskGraph.allowed(TaskState.AWAITING_APPROVAL, TaskState.RUNNING))
        assertTrue(TaskGraph.allowed(TaskState.RUNNING, TaskState.PAUSED))
        // קפיצה ישירה מטיוטה לריצה אסורה — חייב לעבור אישור.
        assertFalse(TaskGraph.allowed(TaskState.DRAFT, TaskState.RUNNING))
        // מצב סופי לא זז.
        assertFalse(TaskGraph.allowed(TaskState.COMPLETED, TaskState.RUNNING))
        assertFalse(TaskGraph.allowed(TaskState.CANCELLED, TaskState.DRAFT))
    }

    @Test
    fun transition_sets_error_on_illegal_and_keeps_state() {
        val t = Task(id = "1", title = "t", state = TaskState.DRAFT)
        val bad = TaskGraph.transition(t, TaskState.RUNNING)
        assertEquals(TaskState.DRAFT, bad.state)
        assertTrue(bad.lastError.isNotBlank())
        val ok = TaskGraph.transition(t, TaskState.AWAITING_APPROVAL)
        assertEquals(TaskState.AWAITING_APPROVAL, ok.state)
        assertTrue(ok.lastError.isBlank())
    }

    @Test
    fun external_and_financial_force_pause() {
        assertTrue(TaskGraph.mustPauseBefore(TaskStep("a", "pay", RiskLevel.FINANCIAL)))
        assertTrue(TaskGraph.mustPauseBefore(TaskStep("b", "send", RiskLevel.EXTERNAL_WRITE)))
        assertFalse(TaskGraph.mustPauseBefore(TaskStep("c", "read", RiskLevel.PUBLIC_READ)))
        assertFalse(TaskGraph.mustPauseBefore(TaskStep("d", "calc", RiskLevel.LOCAL)))
    }

    @Test
    fun advance_pauses_before_external_step() {
        val task = Task(
            id = "1", title = "buy", state = TaskState.RUNNING,
            steps = listOf(TaskStep("s1", "checkout", RiskLevel.FINANCIAL))
        )
        val after = TaskGraph.advance(task)
        assertEquals(TaskState.AWAITING_APPROVAL, after.state)
    }

    @Test
    fun advance_completes_when_no_steps() {
        val task = Task(id = "1", title = "x", state = TaskState.RUNNING, steps = emptyList())
        assertEquals(TaskState.COMPLETED, TaskGraph.advance(task).state)
    }

    @Test
    fun server_status_maps_to_unified_feminine_labels() {
        assertEquals("ממתינה לאישור", TaskGraph.serverStatusLabelHe("needs_approval"))
        assertEquals("פועלת", TaskGraph.serverStatusLabelHe("queued"))
        assertEquals("מושהית", TaskGraph.serverStatusLabelHe("waiting"))
        assertEquals("הושלמה", TaskGraph.serverStatusLabelHe("completed"))
        assertEquals("אושרה — נשאר לך להשלים", TaskGraph.serverStatusLabelHe("handoff"))
        // לא מוכר — מוחזר כמות שהוא (בלי להמציא).
        assertEquals("משהו", TaskGraph.serverStatusLabelHe("משהו"))
    }
}
