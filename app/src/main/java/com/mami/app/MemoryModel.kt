package com.mami.app

// ============================================================================
// MemoryModel — סכימת זיכרון עמוק בשלוש שכבות (כמו שביקשת, בסגנון גוגל/ג'מיני):
//   1) WorkingMemory   — זיכרון עובד, זמני, חי לשיחה (לא נשמר לטווח ארוך).
//   2) ConfirmedFact   — עובדה מאושרת עם מקור, תאריך ורמת ביטחון. נשמרת רק בביטחון
//                        גבוה או באישור מפורש; מניעת כפילויות.
//   3) StyleProfile    — פרופיל סגנון והעדפות (אורך תשובה, טון, נושאים, ערכת צבעים).
// לוגיקה טהורה (ללא Android) → ניתן לבדיקת יחידה. בונה מעל Memory.kt הקיים כסכימה
// מסודרת; השמירה בפועל נשארת דרך Memory/SharedPreferences.
// ============================================================================

data class WorkingMemory(val items: List<String> = emptyList()) {
    fun remember(item: String, cap: Int = 20): WorkingMemory =
        WorkingMemory((items + item).takeLast(cap))
}

enum class FactConfidence { LOW, MEDIUM, HIGH }

data class ConfirmedFact(
    val text: String,
    val source: String,       // מאיפה: "המשתמש אמר", "וואטסאפ", "חישוב" וכו'
    val dateIso: String,      // תאריך מוחלט (לא "מחר")
    val confidence: FactConfidence,
    val approved: Boolean     // האם המשתמש אישר במפורש
)

// פרופיל זיכרון מצרפי — Dual Memory: "Fact" (facts, מאומת) מול "Vibe" (style, העדפות).
// שכבת working זמנית לשיחה. זו נקודת הכניסה האחת ל"מידע ופרטיות".
data class MemoryProfile(
    val working: WorkingMemory = WorkingMemory(),
    val facts: List<ConfirmedFact> = emptyList(),
    val style: StyleProfile = StyleProfile()
)

enum class AnswerLength { SHORT, MEDIUM, LONG }
enum class Tone { WARM, NEUTRAL, TECHNICAL }

data class StyleProfile(
    val answerLength: AnswerLength = AnswerLength.MEDIUM,
    val tone: Tone = Tone.WARM,
    val likedTopics: List<String> = emptyList(),
    val dislikedTopics: List<String> = emptyList(),
    val themeAccentArgb: Int? = null   // ערכת נושא אישית (אם המשתמש בחר)
)

object MemoryModel {

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    // חילוץ עובדה נשמר רק בביטחון גבוה או באישור מפורש — אחרת לא נכנס לזיכרון הקבוע.
    fun shouldStore(fact: ConfirmedFact): Boolean =
        fact.text.isNotBlank() && (fact.confidence == FactConfidence.HIGH || fact.approved)

    // מניעת כפילויות: אם כבר קיימת עובדה זהה (אחרי נרמול) — מעדכן את הגרסה החזקה
    // יותר (approved/ביטחון גבוה/תאריך חדש) במקום להוסיף שורה כפולה.
    fun upsert(existing: List<ConfirmedFact>, incoming: ConfirmedFact): List<ConfirmedFact> {
        if (!shouldStore(incoming)) return existing
        val key = norm(incoming.text)
        val idx = existing.indexOfFirst { norm(it.text) == key }
        if (idx < 0) return existing + incoming
        val cur = existing[idx]
        val keep = when {
            incoming.approved && !cur.approved -> incoming
            incoming.confidence.ordinal > cur.confidence.ordinal -> incoming
            incoming.dateIso > cur.dateIso -> incoming
            else -> cur
        }
        return existing.toMutableList().also { it[idx] = keep }
    }

    // למידת סגנון: עדכון עדין של הפרופיל לפי אות שנצפה (לא דריסה אגרסיבית).
    fun learnTopic(profile: StyleProfile, topic: String, liked: Boolean): StyleProfile {
        val t = topic.trim()
        if (t.isBlank()) return profile
        return if (liked) profile.copy(
            likedTopics = (profile.likedTopics + t).distinct().takeLast(12),
            dislikedTopics = profile.dislikedTopics.filterNot { it.equals(t, true) }
        ) else profile.copy(
            dislikedTopics = (profile.dislikedTopics + t).distinct().takeLast(12),
            likedTopics = profile.likedTopics.filterNot { it.equals(t, true) }
        )
    }

    // מחרוזת תמצית שקופה ל"מידע ופרטיות" — מה מאמי יודעת ומאיפה.
    fun summarize(facts: List<ConfirmedFact>): String {
        if (facts.isEmpty()) return "אין עדיין עובדות מאושרות שמורות."
        return facts.sortedByDescending { it.dateIso }.take(20).joinToString("\n") {
            "• ${it.text}  (מקור: ${it.source}, ${it.dateIso}" +
                (if (it.approved) ", אושר" else ", ביטחון ${it.confidence}") + ")"
        }
    }
}
