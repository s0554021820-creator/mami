package com.mami.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

// ============================================================================
// WhatsAppApprovalFlow — עוזר וואטסאפ באישור מלא, בלי עבודה שחורה והרשאות קצה.
//
// הפרדה קשיחה בשכבת הנתונים:
//   • קריאה / אינדוקס / חיפוש / הכנת-טיוטה  — בטוח, בלי תופעות לוואי (WaSearch, DraftPlan).
//   • שליחה בפועל                            — רק דרך כרטיס אישור (buildApprovalCard) +
//                                              מסלול מאושר (deep-link אחרי אישור / RemoteInput /
//                                              שרת-עסקי opt-in). שום שליחה אוטומטית כאן.
//
// נבנה על הרכיבים הקיימים ולא משכתב אותם:
//   loadWaMessages/WaMessage (WhatsAppWatcher), loadPhotoIndex/describeImage/decodeBitmapSafe
//   (ImageIndex/MamiScreen), waNumber (MainActivity), MamiNotificationListener.waReplyTo,
//   PolicyGate, SchedAction/scheduleSchedAction (ScheduledActions), MamiLog.
// ============================================================================

enum class WaImageSource { SENT_MEDIA, PROFILE_AVATAR_CACHE }

// מקור מועמד בחיפוש.
enum class CandidateKind { TEXT, SENT_IMAGE, PROFILE_IMAGE }

// רשומת מועמד שמוצגת למשתמש (אף פעם לא "שליחה" — רק מידע + אפשרויות).
data class WaCandidate(
    val kind: CandidateKind,
    val sender: String,            // שם כפי שנקלט (או מספר, אם אין שם שמור)
    val normalizedPhone: String,   // 9725x... אם ידוע, אחרת ריק
    val timestamp: Long,           // 0 אם לא ידוע
    val snippetOrTag: String,      // קטע טקסט / תגית תמונה שהתאימה
    val confidence: Int,           // 0..100 — אף פעם לא מומצא
    val note: String = ""          // הערה כנה (למשל: תמונת פרופיל לא במטמון)
)

// תוצאת חיפוש: מועמדים + הערת-הכוונה כשאין התאמה (בלי להשאיר את המשתמש בלי ניסוח).
data class WaSearchResult(
    val candidates: List<WaCandidate>,
    val guidance: String = ""      // כשריק candidates: מה להציע (כפתור חיפוש ממוקד וכו')
)

// טיוטה מוכנה — עדיין לא נשלחה.
data class WaDraftPlan(
    val targetDisplay: String,     // איך להציג את היעד
    val normalizedPhone: String,   // יעד מנורמל (9725x) או ריק אם לפי שם
    val isNewNumber: Boolean,      // מספר שלא מופיע באינדקס המקומי → אזהרה
    val message: String,
    val note: String = ""
)

// פעולות אפשריות בכרטיס אישור.
enum class WaCardAction { PREPARE_DRAFT, COPY_NUMBER, OPEN_CHAT, SEND_APPROVED, EDIT, CANCEL }

// כרטיס אישור — מה שה-UI מצייר. אין פה ביצוע.
data class WaApprovalCard(
    val title: String,
    val targetLine: String,
    val isNewNumber: Boolean,
    val summary: String,           // תקציר ההודעה/התמונה שמצאנו
    val actions: List<WaCardAction>,
    val decision: Decision         // ALLOW / ASK_USER / DENY מ-PolicyGate
)

// ----------------------------------------------------------------------------
// מספרי טלפון: נרמול 05x מול 9725x, זיהוי "מספר", ופורמט תצוגה.
// ----------------------------------------------------------------------------
object WaPhone {
    // 9725x... לשימוש ב-wa.me. משתמש בנורמלייזר הקיים של האפליקציה.
    fun international(raw: String): String = waNumber(raw)

    fun looksLikeNumber(s: String): Boolean {
        val digits = s.count { it.isDigit() }
        return digits >= 7 && s.none { it.isLetter() && it !in 'a'..'f' } // שם מכיל אותיות; מספר בעיקר ספרות/+/-
    }

    // תצוגה ידידותית: 054-123-4567 אם ישראלי, אחרת כמו שהגיע.
    fun display(raw: String): String {
        val intl = international(raw)
        return if (intl.startsWith("972") && intl.length >= 11) {
            val local = "0" + intl.drop(3)
            if (local.length == 10) "${local.substring(0,3)}-${local.substring(3,6)}-${local.substring(6)}" else local
        } else raw.trim()
    }
}

// ----------------------------------------------------------------------------
// אינדקס: הודעות (נגזר מ-WaMessages הקיים) + אינדקס תמונות מועשר (חדש, נפרד).
// ----------------------------------------------------------------------------
data class WaImageEntry(
    val path: String,
    val source: WaImageSource,
    val labels: List<String>,
    val senderName: String,
    val normalizedPhone: String,
    val confidence: Int,
    val mtime: Long
)

object WaIndex {
    private const val IMG_KEY = "wa_image_index" // נפרד מ-photo_index.json של הגלריה (לא נוגעים בו)

    fun loadImageIndex(context: Context): MutableList<WaImageEntry> {
        return try {
            val f = File(context.filesDir, IMG_KEY + ".json")
            if (!f.exists()) return mutableListOf()
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapTo(mutableListOf()) {
                val o = arr.getJSONObject(it)
                WaImageEntry(
                    o.optString("path", ""),
                    runCatching { WaImageSource.valueOf(o.optString("source")) }.getOrDefault(WaImageSource.SENT_MEDIA),
                    o.optJSONArray("labels")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList(),
                    o.optString("sender", ""),
                    o.optString("phone", ""),
                    o.optInt("confidence", 0),
                    o.optLong("mtime", 0L)
                )
            }
        } catch (e: Exception) { mutableListOf() }
    }

    fun saveImageIndex(context: Context, list: List<WaImageEntry>) {
        try {
            val arr = JSONArray()
            for (e in list.takeLast(500)) {
                arr.put(
                    JSONObject().put("path", e.path).put("source", e.source.name)
                        .put("labels", JSONArray(e.labels)).put("sender", e.senderName)
                        .put("phone", e.normalizedPhone).put("confidence", e.confidence)
                        .put("mtime", e.mtime)
                )
            }
            File(context.filesDir, IMG_KEY + ".json").writeText(arr.toString())
        } catch (e: Exception) {}
    }

    // אינדוקס תמונה שנקלטה/מאונדקסת: מפיק תגיות דרך describeImage הקיים, משייך לשולח/מספר,
    // ושומר את סוג המקור. מחזיר את הרשומה, או null אם לא ניתן היה לקרוא/לתאר (בלי להמציא).
    fun indexImage(
        context: Context, file: File, source: WaImageSource,
        senderName: String, rawPhone: String, visionKey: String
    ): WaImageEntry? {
        val bmp = decodeBitmapSafe(file) ?: return null
        val desc = describeImage(visionKey, bmp) ?: return null
        val labels = desc.split(Regex("[\\s,.;:]+")).map { it.trim() }.filter { it.length > 1 }
        val entry = WaImageEntry(
            path = file.absolutePath,
            source = source,
            labels = labels,
            senderName = senderName,
            normalizedPhone = if (rawPhone.isBlank()) "" else WaPhone.international(rawPhone),
            confidence = if (labels.isEmpty()) 0 else 80,
            mtime = file.lastModified()
        )
        val cur = loadImageIndex(context)
        cur.removeAll { it.path == entry.path }
        cur.add(entry)
        saveImageIndex(context, cur)
        return entry
    }
}

// ----------------------------------------------------------------------------
// מנוע חיפוש — קריאה בלבד, בלי המצאת התאמות.
// ----------------------------------------------------------------------------
object WaSearch {

    private fun tokens(s: String) = s.lowercase().split(Regex("[\\s,.;:?!\"']+")).filter { it.length > 1 }

    // "מי כתב לי סורי?" → מועמדים מתוך אינדקס ההודעות המקומי (נגזר מ-WaMessages).
    fun byText(context: Context, query: String): WaSearchResult {
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val msgs = loadWaMessages(prefs)
        if (msgs.isEmpty()) return WaSearchResult(emptyList(),
            "אין עדיין היסטוריית הודעות מאונדקסת. אפשר להפעיל גישה להתראות כדי שאתחיל לאסוף, או לפתוח חיפוש ממוקד בוואטסאפ.")
        val q = tokens(query)
        val hits = msgs.filter { m -> val t = m.text.lowercase(); q.any { t.contains(it) } }
            .sortedByDescending { it.timestamp }
            .map { m ->
                val isNum = WaPhone.looksLikeNumber(m.sender)
                WaCandidate(
                    kind = CandidateKind.TEXT,
                    sender = m.sender,
                    normalizedPhone = if (isNum) WaPhone.international(m.sender) else "",
                    timestamp = m.timestamp,
                    snippetOrTag = m.text.take(120),
                    confidence = 90
                )
            }
        return if (hits.isNotEmpty()) WaSearchResult(hits)
        else WaSearchResult(emptyList(), "לא מצאתי הודעה שמכילה \"$query\" באינדקס המקומי. אפשר לפתוח חיפוש ממוקד בוואטסאפ על המילה הזו.")
    }

    // "מי שלח לי תמונה של קוף?" → תמונות SENT_MEDIA שהתגיות שלהן תואמות.
    fun bySentImage(context: Context, query: String): WaSearchResult =
        byImage(context, query, WaImageSource.SENT_MEDIA,
            emptyNote = "אין עדיין תמונות שנשלחו מאונדקסות. אתחיל לאנדקס תמונות נכנסות — בינתיים אפשר חיפוש ממוקד בוואטסאפ.")

    // "מי שבתמונת הפרופיל שלו יש אקדח?" → תמונות PROFILE_AVATAR_CACHE.
    fun byProfileAvatar(context: Context, query: String): WaSearchResult =
        byImage(context, query, WaImageSource.PROFILE_AVATAR_CACHE,
            emptyNote = "אין מטמון תמונות פרופיל זמין. אנדרואיד לא תמיד חושף תמונות פרופיל של וואטסאפ, אז ייתכן שלא אוכל לחפש לפי זה — בלי לנחש התאמות.")

    private fun byImage(context: Context, query: String, source: WaImageSource, emptyNote: String): WaSearchResult {
        val idx = WaIndex.loadImageIndex(context).filter { it.source == source }
        if (idx.isEmpty()) return WaSearchResult(emptyList(), emptyNote)
        val q = tokens(query)
        val hits = idx.filter { e -> e.labels.any { lbl -> q.any { lbl.lowercase().contains(it) } } }
            .sortedByDescending { it.confidence }
            .map { e ->
                val stale = e.mtime > 0 && System.currentTimeMillis() - e.mtime > 1000L * 60 * 60 * 24 * 30
                WaCandidate(
                    kind = if (source == WaImageSource.PROFILE_AVATAR_CACHE) CandidateKind.PROFILE_IMAGE else CandidateKind.SENT_IMAGE,
                    sender = e.senderName.ifBlank { if (e.normalizedPhone.isNotBlank()) WaPhone.display(e.normalizedPhone) else "לא ידוע" },
                    normalizedPhone = e.normalizedPhone,
                    timestamp = e.mtime,
                    snippetOrTag = e.labels.take(6).joinToString(", "),
                    confidence = if (source == WaImageSource.PROFILE_AVATAR_CACHE) minOf(e.confidence, 70) else e.confidence,
                    note = if (stale) "שים לב: ייתכן שהתמונה לא מעודכנת (ישנה במטמון)." else ""
                )
            }
        return if (hits.isNotEmpty()) WaSearchResult(hits)
        else WaSearchResult(emptyList(), "לא מצאתי תמונה שמתאימה ל\"$query\" — לא אמציא התאמה. אפשר לפתוח חיפוש ממוקד.")
    }
}

// ----------------------------------------------------------------------------
// הזרימה: ניתוח כוונה → חיפוש/טיוטה → כרטיס אישור → ביצוע (רק אחרי אישור) → מעקב.
// ----------------------------------------------------------------------------
object WhatsAppApprovalFlow {

    // הכנת טיוטה לשליחה למספר (חדש או קיים) — בלי לשלוח.
    fun prepareDraft(context: Context, rawPhone: String, message: String): WaDraftPlan {
        val intl = WaPhone.international(rawPhone)
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val known = loadWaMessages(prefs).any {
            WaPhone.looksLikeNumber(it.sender) && WaPhone.international(it.sender) == intl
        }
        return WaDraftPlan(
            targetDisplay = WaPhone.display(rawPhone),
            normalizedPhone = intl,
            isNewNumber = !known,
            message = message.trim(),
            note = if (!known) "זה מספר שלא מופיע בהיסטוריה המקומית — ודא/י שהמספר נכון לפני שליחה." else ""
        )
    }

    // בונה כרטיס אישור מתוך טיוטה, עם PolicyGate. שליחה תמיד EXTERNAL_WRITE → ASK_USER
    // (אלא אם המשתמש אישר מראש מפורשות דרך ctx).
    fun buildApprovalCard(plan: WaDraftPlan, ctx: PolicyContext = PolicyContext()): WaApprovalCard {
        val decision = PolicyGate.evaluateAction("whatsapp", ctx)
        val actions = when (decision) {
            Decision.DENY -> listOf(WaCardAction.CANCEL)
            else -> listOf(
                WaCardAction.SEND_APPROVED, WaCardAction.EDIT,
                WaCardAction.OPEN_CHAT, WaCardAction.COPY_NUMBER, WaCardAction.CANCEL
            )
        }
        return WaApprovalCard(
            title = "שליחת וואטסאפ",
            targetLine = "אל: ${plan.targetDisplay}" + if (plan.isNewNumber) "  ⚠️ מספר חדש" else "",
            isNewNumber = plan.isNewNumber,
            summary = plan.message.take(300) + (if (plan.note.isNotBlank()) "\n\n(${plan.note})" else ""),
            actions = actions,
            decision = decision
        )
    }

    // ---- ביצוע: רק אחרי שהמשתמש אישר בכרטיס ----

    // 1) מענה מהיר אם יש התראה חיה (RemoteInput, מאחורי המסך, בלי UI).
    fun quickReplyIfLive(sender: String, message: String): Boolean =
        try { MamiNotificationListener.waReplyTo(sender, message) } catch (e: Throwable) { false }

    // 2) deep-link מאושר: בונה Intent ל-wa.me (ה-UI משגר אותו אחרי אישור). לא שולח לבד.
    fun deepLinkIntent(plan: WaDraftPlan): Intent {
        val url = "https://wa.me/" + plan.normalizedPhone + "?text=" + Uri.encode(plan.message)
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    // 3) מסלול עסקי/שרת מאושר (Opt-In). עדיין לא מוגדר — מחזיר כישלון כן, בלי להעמיד פנים.
    fun sendViaApprovedRoute(context: Context, plan: WaDraftPlan): RouteOutcome {
        // נקודת חיבור עתידית ל-WhatsApp Business API דרך server/. כרגע לא מופעל.
        MamiLog.e(context, "wa.approvedRoute", "not configured; use deep-link after approval")
        return RouteOutcome(false, "מסלול שליחה-מאחורי-המסך לא מוגדר. אשלח דרך וואטסאפ אחרי אישור.", Lane.NONE)
    }

    // 4) תזכורת מעקב חד-פעמית אחרי השליחה (ScheduledActions, fireAt מוחלט).
    fun scheduleFollowup(context: Context, afterMinutes: Int, text: String): Long {
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val id = System.currentTimeMillis()
        val item = SchedAction(
            id = id,
            command = "תזכורת מעקב: " + text,
            repeating = false,
            time = "",
            fireAt = System.currentTimeMillis() + afterMinutes * 60_000L
        )
        saveSchedActions(prefs, loadSchedActions(prefs) + item)
        scheduleSchedAction(context, item)
        return id
    }

    // עזר לפורמט תאריך למועמד (לתצוגה בכרטיס/רשימה).
    fun formatDate(ts: Long): String =
        if (ts <= 0) "" else SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale("he")).format(ts)
}
