package com.mami.app

// ============================================================================
// Meetings — סכימת הקלטה, הפרדת דוברים (Diarization) וסיכום פגישות.
// כנות: הפרדת דוברים אמיתית דורשת מנוע ML/ענן שעדיין לא מחובר — לכן הסכימה
// מסומנת readiness = PREVIEW_OR_COMING_SOON. הייצוא לקובץ והמודל מוכנים; החלק
// שחסר הוא מנוע ה-diarization עצמו. Voiceprint נשמר מוצפן *רק* בהסכמה מפורשת.
// מודלים טהורים (ללא Android) → ניתן לבדיקת יחידה.
// ============================================================================

enum class FeatureReadiness { REAL, PREVIEW_OR_COMING_SOON }

// תור דיבור בודד. speakerLabel מתחיל אנונימי ("דובר A") ועובר לתיוג ידני ("משה").
data class SpeakerTurn(
    val speakerId: String,
    val speakerLabel: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val confidence: Int,
    val linkedCalendarRef: String = "",
    val linkedMessageDraft: String = ""
)

data class MeetingDecision(val text: String, val ownerLabel: String = "")
data class MeetingActionItem(val text: String, val ownerLabel: String, val draftReply: String = "")

data class MeetingSummary(
    val id: String,
    val titleHe: String,
    val dateIso: String,
    val turns: List<SpeakerTurn>,
    val execSummaryHe: String,
    val decisions: List<MeetingDecision>,
    val actionItems: List<MeetingActionItem>,
    val readiness: FeatureReadiness = FeatureReadiness.PREVIEW_OR_COMING_SOON
)

object Meetings {

    // מפת דוברים: תווית → זמן דיבור כולל (ms). בסיס ל"מי דיבר כמה".
    fun speakerAirtime(summary: MeetingSummary): Map<String, Long> =
        summary.turns.groupBy { it.speakerLabel }
            .mapValues { (_, t) -> t.sumOf { (it.endMs - it.startMs).coerceAtLeast(0) } }

    // תיוג ידני מהיר: "זה משה" → מחליף את כל התוויות של אותו speakerId.
    fun relabel(summary: MeetingSummary, speakerId: String, newLabel: String): MeetingSummary =
        summary.copy(turns = summary.turns.map {
            if (it.speakerId == speakerId) it.copy(speakerLabel = newLabel) else it
        })

    // ייצוא Markdown מסודר: תקציר מנהלים, מפת דוברים, החלטות, משימות, טיוטות.
    fun toMarkdown(summary: MeetingSummary): String {
        val sb = StringBuilder()
        sb.append("# ").append(summary.titleHe).append("  (").append(summary.dateIso).append(")\n\n")
        if (summary.readiness != FeatureReadiness.REAL) sb.append("> תצוגה מקדימה — הפרדת הדוברים עדיין בפיתוח.\n\n")
        sb.append("## תקציר מנהלים\n").append(summary.execSummaryHe).append("\n\n")
        sb.append("## מפת דוברים\n")
        speakerAirtime(summary).forEach { (label, ms) -> sb.append("- ").append(label).append(": ").append(ms / 1000).append(" שניות\n") }
        sb.append("\n## החלטות\n")
        summary.decisions.forEach { sb.append("- ").append(it.text).append(if (it.ownerLabel.isNotBlank()) " (" + it.ownerLabel + ")" else "").append("\n") }
        sb.append("\n## משימות ואחראים\n")
        summary.actionItems.forEach { sb.append("- [").append(it.ownerLabel).append("] ").append(it.text).append("\n") }
        return sb.toString()
    }
}
