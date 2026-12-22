package com.mami.app

// ============================================================================
// ProactiveEngine — שכבות א'-ב' של המנוע הפרואקטיבי (Miuze-style):
//   Signal Extractor → OpportunityCard (רמז שסונן ממקור מאושר)
//   Blueprint Composer → TaskBlueprint (תכנית עם שלבים, עלות, הסבר, כפתורי שינוי)
// ההרצה (שכבה ג') נעשית ב-TaskGraph; ההפרדה הבנה↔ביצוע (שכבה ד') ב-ExecutionRouter.
// מודלים טהורים (ללא Android) → ניתן לבדיקת יחידה. אפס עקיפה של חסימות/Root.
// ============================================================================

// רמז שחולץ. source+date+confidence כדי שלא יהיה "אולי"; לעולם לא מדילים/ספאם.
data class OpportunityCard(
    val id: String,
    val topicHe: String,
    val source: String,        // מאיפה נקלט (יומן / הודעה מאושרת / וכו')
    val dateIso: String,
    val confidence: Int,       // 0..100
    val suggestionHe: String
)

// שלב בתכנית. risk מכתיב עצירה לאישור (TaskGraph.mustPauseBefore).
data class BlueprintStep(
    val id: String,
    val titleHe: String,
    val risk: RiskLevel,
    val estimatedCost: Double = 0.0,
    val link: String = ""
)

// תכנית מלאה שמוצגת למשתמש לפני הרצה. explain = "למה בחרתי את זה?" (Explainability).
// quickEdits = כפתורי שינוי מהיר ("זול יותר", "החלף מלון"...).
data class TaskBlueprint(
    val id: String,
    val titleHe: String,
    val summaryHe: String,
    val steps: List<BlueprintStep>,
    val explainHe: String,
    val quickEdits: List<String> = emptyList(),
    val cancellationPolicyHe: String = ""
)

object ProactiveEngine {

    fun estimatedTotal(bp: TaskBlueprint): Double = bp.steps.sumOf { it.estimatedCost }

    // האם התכנית תיעצר לאישור בשלב כלשהו (כספי/חיצוני) — לתצוגה מראש.
    fun hasApprovalGate(bp: TaskBlueprint): Boolean = bp.steps.any { TaskGraph.mustPauseBefore(
        TaskStep(it.id, it.titleHe, it.risk)
    ) }

    // המרת תכנית למשימה ניתנת-להרצה (מתחילה כטיוטה; לעולם לא רצה לבד).
    fun toTask(bp: TaskBlueprint, createdAt: Long): Task = Task(
        id = bp.id,
        title = bp.titleHe,
        state = TaskState.DRAFT,
        steps = bp.steps.map { TaskStep(it.id, it.titleHe, it.risk) },
        createdAt = createdAt
    )

    // סינון רעש: מסנן הזדמנויות מתחת לסף ביטחון או ממקור שאינו מאושר.
    fun keep(cards: List<OpportunityCard>, minConfidence: Int = 60, approvedSources: Set<String>): List<OpportunityCard> =
        cards.filter { it.confidence >= minConfidence && approvedSources.contains(it.source) }
            .sortedByDescending { it.confidence }
}
