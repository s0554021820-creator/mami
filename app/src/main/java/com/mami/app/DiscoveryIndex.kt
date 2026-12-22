package com.mami.app

import android.content.Context

// ============================================================================
// DiscoveryIndex — חזית חיפוש רב-שכבתית מעל האינדקסים הקיימים (Tier 1):
//   • טקסט ישן ("מי כתב לי סורי?")         → הודעות מקומיות (WaMessages)
//   • תמונה שנשלחה ("תמונה של קוף")         → WaSearch.bySentImage (SENT_MEDIA)
//   • תמונת פרופיל מאונדקסת ("עם אקדח")     → WaSearch.byProfileAvatar (עם Confidence)
//   • סינון לפי appSource (וואטסאפ/טלגרם/מסנג'ר)
//   • תגיות עשירות: טון/רגש, והבטחות פתוחות ("אחזור אליך", "מחר")
//
// קריאה בלבד — לא שולח כלום. בונה על WaSearch/WaIndex ולא משכתב אותם.
// ============================================================================

enum class AppSource { WHATSAPP, TELEGRAM, MESSENGER, ANY;
    companion object {
        fun fromHebrew(app: String): AppSource = when (app.trim()) {
            "וואטסאפ" -> WHATSAPP
            "טלגרם" -> TELEGRAM
            "מסנג'ר" -> MESSENGER
            else -> ANY
        }
        fun fromQuery(q: String): AppSource {
            val t = q.lowercase()
            return when {
                t.contains("וואטסאפ") || t.contains("whatsapp") -> WHATSAPP
                t.contains("טלגרם") || t.contains("telegram") -> TELEGRAM
                t.contains("מסנג") || t.contains("messenger") -> MESSENGER
                else -> ANY
            }
        }
    }
}

object DiscoveryIndex {

    private fun tokens(s: String) = s.lowercase().split(Regex("[\\s,.;:?!\"']+")).filter { it.length > 1 }

    // טון/רגש גס מתוך טקסט ההודעה (היוריסטיקה קלה, לא מודל).
    fun toneOf(text: String): String {
        val t = text.lowercase()
        return when {
            t.contains("!!!") || t.contains("דחוף") || t.contains("מיד") || t.contains("עכשיו!") -> "דחוף"
            t.contains("תודה") || t.contains("אוהב") || t.contains("מעולה") || t.contains("❤") || t.contains("😊") -> "חיובי"
            t.contains("סליחה") || t.contains("סורי") || t.contains("מצטער") -> "התנצלות"
            t.contains("לא יכול") || t.contains("אי אפשר") || t.contains("כועס") || t.contains("😡") -> "שלילי"
            t.endsWith("?") || t.contains("אפשר") || t.contains("האם") -> "שאלה"
            else -> "ניטרלי"
        }
    }

    // האם ההודעה מכילה הבטחה פתוחה (מעקב שמאמי יכולה להזכיר).
    fun isOpenPromise(text: String): Boolean {
        val t = text.lowercase()
        return listOf("אחזור אליך", "אחזור אלייך", "אשלח", "אעדכן", "נדבר", "מחר", "בהמשך", "אבדוק ואחזור")
            .any { t.contains(it) }
    }

    // הבטחות פתוחות שנקלטו (לרשימת מעקב), מסוננות לפי מקור אם צוין.
    fun openPromises(context: Context, appSource: AppSource = AppSource.ANY): List<WaCandidate> {
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        return loadWaMessages(prefs)
            .filter { appSource == AppSource.ANY || AppSource.fromHebrew(it.app) == appSource }
            .filter { isOpenPromise(it.text) }
            .sortedByDescending { it.timestamp }
            .map { m ->
                WaCandidate(
                    kind = CandidateKind.TEXT,
                    sender = m.sender,
                    normalizedPhone = if (WaPhone.looksLikeNumber(m.sender)) WaPhone.international(m.sender) else "",
                    timestamp = m.timestamp,
                    snippetOrTag = m.text.take(120),
                    confidence = 70,
                    note = "הבטחה פתוחה · טון: " + toneOf(m.text) + " · " + m.app
                )
            }
    }

    // חיפוש ראשי: מזהה את סוג הבקשה ומפנה לשכבה הנכונה, עם סינון appSource ותיוג טון.
    fun search(context: Context, query: String, appSource: AppSource = AppSource.fromQuery(query)): WaSearchResult {
        val q = query.lowercase()
        val wantsProfile = q.contains("פרופיל") || q.contains("profile") || q.contains("אווטאר")
        val wantsImage = wantsProfile || q.contains("תמונה") || q.contains("תמונת") || q.contains("picture") || q.contains("photo") || q.contains("שלח תמונה")
        return when {
            wantsProfile -> WaSearch.byProfileAvatar(context, query)
            wantsImage -> WaSearch.bySentImage(context, query)
            else -> textSearch(context, query, appSource)
        }
    }

    // חיפוש טקסט עם סינון appSource ותיוג טון (לא מסתמך על WaSearch כדי לסנן לפי אפליקציה).
    private fun textSearch(context: Context, query: String, appSource: AppSource): WaSearchResult {
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val msgs = loadWaMessages(prefs)
            .filter { appSource == AppSource.ANY || AppSource.fromHebrew(it.app) == appSource }
        if (msgs.isEmpty()) return WaSearchResult(
            emptyList(),
            "אין עדיין היסטוריית הודעות מאונדקסת" + (if (appSource != AppSource.ANY) " מהמקור הזה" else "") +
                ". אפשר להפעיל גישה להתראות כדי שאתחיל לאסוף, או לפתוח חיפוש ממוקד."
        )
        val qt = tokens(query)
        val hits = msgs.filter { m -> val t = m.text.lowercase(); qt.any { t.contains(it) } }
            .sortedByDescending { it.timestamp }
            .map { m ->
                WaCandidate(
                    kind = CandidateKind.TEXT,
                    sender = m.sender,
                    normalizedPhone = if (WaPhone.looksLikeNumber(m.sender)) WaPhone.international(m.sender) else "",
                    timestamp = m.timestamp,
                    snippetOrTag = m.text.take(120),
                    confidence = 90,
                    note = "טון: " + toneOf(m.text) + " · " + m.app
                )
            }
        return if (hits.isNotEmpty()) WaSearchResult(hits)
        else WaSearchResult(emptyList(), "לא מצאתי הודעה שמכילה \"$query\" באינדקס המקומי. אפשר לפתוח חיפוש ממוקד על המילה הזו.")
    }

    // ניסוח תוצאות לכרטיס/הודעה — אף פעם לא משאיר מסך ריק: מועמדים או הסבר+הכוונה.
    fun formatResult(result: WaSearchResult): String {
        if (result.candidates.isEmpty()) return result.guidance
        return result.candidates.take(8).joinToString("\n") { c ->
            val date = WhatsAppApprovalFlow.formatDate(c.timestamp)
            val who = c.sender + (if (c.normalizedPhone.isNotBlank()) " (" + WaPhone.display(c.normalizedPhone) + ")" else "")
            "• " + who + (if (date.isNotBlank()) " · " + date else "") +
                " · ביטחון " + c.confidence + "%\n  \"" + c.snippetOrTag + "\"" +
                (if (c.note.isNotBlank()) "\n  " + c.note else "")
        }
    }
}
