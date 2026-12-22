package com.mami.app

// ============================================================================
// TaskGraph — "משימה" = זרימה רב-שלבית עם מכונת מצבים חד-משמעית. מגדיר מה חוקי,
// עוצר אוטומטית לפני פעולה כספית/חיצונית, ומחזיק יומן שלבים. קריאה בלבד-לוגיקה
// (ללא Android) כדי שיהיה ניתן לבדיקת יחידה. ה-UI והשרת נשענים על החוזה הזה.
// ============================================================================

enum class TaskState { DRAFT, AWAITING_APPROVAL, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

enum class StepStatus { PENDING, RUNNING, DONE, FAILED, SKIPPED }

// שלב בודד במשימה. risk מגיע מ-PolicyGate (RiskLevel).
data class TaskStep(
    val id: String,
    val title: String,
    val risk: RiskLevel,
    val status: StepStatus = StepStatus.PENDING,
    val log: String = ""
)

data class Task(
    val id: String,
    val title: String,
    val state: TaskState = TaskState.DRAFT,
    val steps: List<TaskStep> = emptyList(),
    val createdAt: Long = 0L,
    val timeoutMs: Long = 10 * 60 * 1000L,  // עצירה אם שלב נתקע
    val lastError: String = ""
)

object TaskGraph {

    // טבלת מעברים חוקיים — כל מעבר אחר נדחה (ולא "אולי").
    private val allowedMap: Map<TaskState, Set<TaskState>> = mapOf(
        TaskState.DRAFT to setOf(TaskState.AWAITING_APPROVAL, TaskState.CANCELLED),
        TaskState.AWAITING_APPROVAL to setOf(TaskState.RUNNING, TaskState.CANCELLED),
        TaskState.RUNNING to setOf(TaskState.PAUSED, TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED),
        TaskState.PAUSED to setOf(TaskState.RUNNING, TaskState.AWAITING_APPROVAL, TaskState.CANCELLED),
        TaskState.COMPLETED to emptySet(),
        TaskState.FAILED to setOf(TaskState.DRAFT),      // אפשר לשחזר כטיוטה חדשה
        TaskState.CANCELLED to emptySet()
    )

    fun isTerminal(s: TaskState): Boolean = s == TaskState.COMPLETED || s == TaskState.FAILED || s == TaskState.CANCELLED

    fun allowed(from: TaskState, to: TaskState): Boolean = allowedMap[from]?.contains(to) == true

    // מבצע מעבר אם חוקי; אחרת מחזיר את המשימה כמות שהיא עם lastError ברור (בלי לזרוק).
    fun transition(task: Task, to: TaskState): Task =
        if (allowed(task.state, to)) task.copy(state = to, lastError = "")
        else task.copy(lastError = "מעבר לא חוקי: ${task.state} → $to")

    // האם חובה לעצור לאישור לפני השלב (פעולה חיצונית/כספית).
    fun mustPauseBefore(step: TaskStep): Boolean =
        step.risk == RiskLevel.EXTERNAL_WRITE || step.risk == RiskLevel.FINANCIAL

    val Task.currentStep: TaskStep?
        get() = steps.firstOrNull { it.status == StepStatus.PENDING || it.status == StepStatus.RUNNING }

    // מקדם את המשימה: אם השלב הבא דורש אישור → AWAITING_APPROVAL; אם אין שלבים → COMPLETED;
    // אחרת RUNNING. אף פעם לא "מריץ" לבד פעולה חיצונית בלי מעבר דרך אישור.
    fun advance(task: Task): Task {
        if (isTerminal(task.state)) return task
        val next = task.currentStep ?: return transition(task.copy(state = TaskState.RUNNING), TaskState.COMPLETED)
        return if (mustPauseBefore(next) && task.state == TaskState.RUNNING) {
            transition(task, TaskState.PAUSED).let { if (it.state == TaskState.PAUSED) transition(it, TaskState.AWAITING_APPROVAL) else it }
        } else if (task.state == TaskState.AWAITING_APPROVAL) {
            transition(task, TaskState.RUNNING)
        } else {
            task
        }
    }

    // תווית מצב חד-משמעית לתצוגה כ-chip. בצורת נקבה כי "משימה" נקבה.
    fun stateLabelHe(s: TaskState): String = when (s) {
        TaskState.DRAFT -> "טיוטה"
        TaskState.AWAITING_APPROVAL -> "ממתינה לאישור"
        TaskState.RUNNING -> "פועלת"
        TaskState.PAUSED -> "מושהית"
        TaskState.COMPLETED -> "הושלמה"
        TaskState.FAILED -> "נכשלה"
        TaskState.CANCELLED -> "בוטלה"
    }

    // מיפוי סטטוס גולמי מהשרת לתווית האחידה — מקור אמת יחיד למילון המונחים.
    // "handoff" (אושרה אך נשאר למשתמש להשלים) אין לו מצב בגרף, ולכן תווית משלו.
    fun serverStatusLabelHe(status: String): String = when (status.lowercase().trim()) {
        "needs_approval", "awaiting_approval" -> stateLabelHe(TaskState.AWAITING_APPROVAL)
        "running", "queued" -> stateLabelHe(TaskState.RUNNING)
        "waiting", "paused" -> stateLabelHe(TaskState.PAUSED)
        "handoff" -> "אושרה — נשאר לך להשלים"
        "completed", "done" -> stateLabelHe(TaskState.COMPLETED)
        "failed", "error" -> stateLabelHe(TaskState.FAILED)
        "cancelled", "canceled" -> stateLabelHe(TaskState.CANCELLED)
        "draft" -> stateLabelHe(TaskState.DRAFT)
        else -> status
    }
}
