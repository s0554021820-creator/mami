package com.mami.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

// ============================================================
// סוכן וואטסאפ אוטונומי של מאמי - "סוכנים מלאים בתוך וואטסאפ".
//
// הרעיון: כשמגיעה הודעת וואטסאפ מאיש קשר שאישרת, מאמי מנסחת לבד תשובה (עם ה-AI
// המובנה שלה) ושולחת אותה בשקט דרך אותו מנגנון "השב מההתראה" שכבר קיים - בלי
// לפתוח את וואטסאפ. כך מאמי מנהלת שיחה בשמך, כמו סוכן.
//
// מה כן ומה לא (חשוב ואמיתי - בלי הבטחות שווא):
// 1. אין API אישי לוואטסאפ. הכל עובד דרך הרשאת "גישה להתראות" של אנדרואיד:
//    מאמי רואה ועונה רק להודעות שמגיעות כהתראה, ורק כל עוד ההתראה עדיין פעילה.
// 2. ברירת המחדל: הסוכן כבוי, ועובד רק לאנשי קשר שהוספת לרשימת-היתר (opt-in).
//    אפשר להפעיל "לכל איש קשר" ביודעין, אבל זו בחירה שלך.
// 3. יש הגבלת-קצב ומניעת-לולאות מובנות כדי שהסוכן לא יציף או ייתקע בלולאה.
// 4. בכל תשובה שהסוכן שולח, מאמי שולחת לך גם התראת שקיפות ("מאמי השיבה ל-X: ...")
//    כדי שתמיד תדעי מה נשלח בשמך. אפשר גם מצב "הצעה בלבד" (לא שולח, רק מציע).
// 5. שליחה אוטומטית של הודעות בשמך עלולה לנגוד את תנאי השימוש של וואטסאפ אם
//    משתמשים בה לספאם/בוט המוני. זה נועד לשימוש אישי שקול, לא להמונים.
// ============================================================

object WaAgent {
    const val PREF_ENABLED = "wa_agent_enabled"
    const val PREF_ALLOW = "wa_agent_allowlist"
    const val PREF_PERSONA = "wa_agent_persona"
    const val PREF_AUTOSEND = "wa_agent_autosend"
    const val PREF_ALL = "wa_agent_all_contacts"
    const val PREF_LOG = "wa_agent_log"
    const val PREF_RULES = "wa_agent_rules"
    private const val CH = "mami_wa_agent"

    const val DEFAULT_PERSONA =
        "עני קצר, מנומס וטבעי, כמו שבעל/ת הטלפון היה עונה. אם מבקשים משהו שדורש " +
        "החלטה אישית, פרט שאינך יודע, כסף או תיאום פגישה - אמרי בנימוס שתעבירי " +
        "לבעל/ת הטלפון והוא יחזור, בלי להתחייב בשמם."

    // הגבלות (בזיכרון בלבד - מתאפסות עם הפעלה מחדש של השירות, וזה בסדר)
    private const val MIN_INTERVAL_MS = 12_000L     // לפחות 12 שניות בין תשובות לאותו אדם
    private const val MAX_PER_SENDER_HOUR = 12       // עד 12 תשובות לאותו אדם בשעה
    private const val MAX_GLOBAL_HOUR = 60           // עד 60 תשובות בסך הכל בשעה
    private const val HOUR = 3_600_000L

    @Volatile private var lastReplyAt: MutableMap<String, Long> = HashMap()
    private val replyTimes: MutableMap<String, MutableList<Long>> = HashMap()
    @Volatile private var lastHandled: MutableMap<String, String> = HashMap()
    private val globalTimes = ArrayList<Long>()

    fun isEnabled(p: SharedPreferences) = p.getBoolean(PREF_ENABLED, false)
    // שליחה אוטומטית בלי אישור כבויה לצמיתות (Human-in-the-Loop): הסוכן רק מציע תשובה בהתראה.
    fun autoSend(p: SharedPreferences) = false
    fun replyAll(p: SharedPreferences) = p.getBoolean(PREF_ALL, false)
    fun persona(p: SharedPreferences): String =
        (p.getString(PREF_PERSONA, "") ?: "").trim().ifBlank { DEFAULT_PERSONA }

    fun allowlist(p: SharedPreferences): List<String> {
        return try {
            val arr = JSONArray(p.getString(PREF_ALLOW, "[]") ?: "[]")
            (0 until arr.length()).map { arr.getString(it) }.filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun setAllowlist(p: SharedPreferences, names: List<String>) {
        val arr = JSONArray()
        names.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { arr.put(it) }
        p.edit().putString(PREF_ALLOW, arr.toString()).apply()
    }

    // --- שליטה מהצ'אט (לא מההגדרות): מאמי מפעילה/מכבה ומוסיפה הוראות בדיבור ---
    fun setEnabled(p: SharedPreferences, on: Boolean) =
        p.edit().putBoolean(PREF_ENABLED, on).apply()

    fun setAutoSend(p: SharedPreferences, on: Boolean) =
        p.edit().putBoolean(PREF_AUTOSEND, on).apply()

    fun setReplyAll(p: SharedPreferences, on: Boolean) =
        p.edit().putBoolean(PREF_ALL, on).apply()

    fun addAllow(p: SharedPreferences, name: String): List<String> {
        val list = (allowlist(p) + name.trim()).filter { it.isNotBlank() }.distinct()
        setAllowlist(p, list)
        return list
    }

    fun removeAllow(p: SharedPreferences, name: String): List<String> {
        val n = name.trim()
        val list = allowlist(p).filter { !(it.equals(n, true) || it.contains(n, true) || n.contains(it, true)) }
        setAllowlist(p, list)
        return list
    }

    // הוראות קבועות שהמשתמש נתן בצ'אט ("מהיום תעני ל... ככה", "בשעה הזו", "אם הוא
    // עונה ככה תעני ככה"). נשמרות כטקסט חופשי בדיוק כפי שנאמרו, ומוזנות ל-AI בזמן
    // חיבור התשובה כדי שהוא יחיל אותן לפי הזמן ואיש הקשר.
    data class Rule(val text: String, val contact: String, val ts: Long)

    fun rules(p: SharedPreferences): List<Rule> {
        return try {
            val arr = JSONArray(p.getString(PREF_RULES, "[]") ?: "[]")
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Rule(o.optString("text"), o.optString("contact"), o.optLong("ts"))
            }.filter { it.text.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveRules(p: SharedPreferences, list: List<Rule>) {
        val arr = JSONArray()
        for (r in list.takeLast(40)) {
            arr.put(JSONObject().put("text", r.text).put("contact", r.contact).put("ts", r.ts))
        }
        p.edit().putString(PREF_RULES, arr.toString()).apply()
    }

    fun addRule(p: SharedPreferences, text: String, contact: String = ""): List<Rule> {
        val t = text.trim()
        if (t.isBlank()) return rules(p)
        val list = rules(p) + Rule(t, contact.trim(), System.currentTimeMillis())
        saveRules(p, list)
        return list
    }

    fun removeRule(p: SharedPreferences, index: Int): List<Rule> {
        val list = rules(p).toMutableList()
        if (index in list.indices) list.removeAt(index)
        saveRules(p, list)
        return list
    }

    fun clearRules(p: SharedPreferences) = p.edit().putString(PREF_RULES, "[]").apply()

    data class LogEntry(val sender: String, val incoming: String, val reply: String, val ts: Long, val sent: Boolean)

    fun log(p: SharedPreferences): List<LogEntry> {
        return try {
            val arr = JSONArray(p.getString(PREF_LOG, "[]") ?: "[]")
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                LogEntry(
                    o.optString("sender"), o.optString("incoming"), o.optString("reply"),
                    o.optLong("ts"), o.optBoolean("sent", false)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun addLog(p: SharedPreferences, e: LogEntry) {
        val list = log(p) + e
        val arr = JSONArray()
        for (x in list.takeLast(50)) {
            arr.put(
                JSONObject().put("sender", x.sender).put("incoming", x.incoming)
                    .put("reply", x.reply).put("ts", x.ts).put("sent", x.sent)
            )
        }
        p.edit().putString(PREF_LOG, arr.toString()).apply()
    }

    fun clearLog(p: SharedPreferences) {
        p.edit().putString(PREF_LOG, "[]").apply()
    }

    private fun senderAllowed(p: SharedPreferences, sender: String): Boolean {
        if (replyAll(p)) return true
        val s = sender.trim()
        return allowlist(p).any { a ->
            a.isNotBlank() && (s.contains(a, ignoreCase = true) || a.contains(s, ignoreCase = true))
        }
    }

    // נקודת הכניסה מה-NotificationListener. בטוחה לקריאה בכל הודעה נכנסת -
    // מסננת בעצמה ומריצה את קריאת ה-AI על thread נפרד כדי לא לחסום את השירות.
    fun onIncoming(ctx: Context, p: SharedPreferences, sender: String, text: String, app: String) {
        if (!isEnabled(p)) return
        if (app != "וואטסאפ") return            // כרגע רק וואטסאפ (לא טלגרם/מסנג'ר)
        if (sender.isBlank() || text.isBlank()) return
        if (!senderAllowed(p, sender)) return

        val key = sender.trim()
        // התעלמות מכפילות (וואטסאפ לפעמים מפרסמת מחדש את אותה התראה)
        if (lastHandled[key] == text) return

        val now = System.currentTimeMillis()
        if (now - (lastReplyAt[key] ?: 0L) < MIN_INTERVAL_MS) return

        synchronized(replyTimes) {
            val st = replyTimes.getOrPut(key) { ArrayList() }
            st.removeAll { now - it > HOUR }
            if (st.size >= MAX_PER_SENDER_HOUR) return
        }
        synchronized(globalTimes) {
            globalTimes.removeAll { now - it > HOUR }
            if (globalTimes.size >= MAX_GLOBAL_HOUR) return
        }

        lastHandled[key] = text

        Thread {
            try {
                val reply = generateReply(p, key, text) ?: return@Thread
                val clean = reply.trim()
                if (clean.isBlank() || clean.equals("[SKIP]", ignoreCase = true)) return@Thread

                if (autoSend(p)) {
                    val stamp = System.currentTimeMillis()
                    lastReplyAt[key] = stamp
                    synchronized(replyTimes) { replyTimes.getOrPut(key) { ArrayList() }.add(stamp) }
                    synchronized(globalTimes) { globalTimes.add(stamp) }
                    val ok = MamiNotificationListener.waReplyTo(key, clean)
                    addLog(p, LogEntry(key, text, clean, stamp, ok))
                    notifyUser(ctx, key, clean, sent = ok, suggestion = false)
                } else {
                    addLog(p, LogEntry(key, text, clean, System.currentTimeMillis(), false))
                    notifyUser(ctx, key, clean, sent = false, suggestion = true)
                }
            } catch (e: Exception) {
                // כשל בתשובה בודדת לא מפיל את השירות
            }
        }.start()
    }

    private fun generateReply(p: SharedPreferences, sender: String, text: String): String? {
        val url = effectiveServerUrl(p)
        val token = effectiveServerToken(p)
        if (url.isBlank()) return null

        // הקשר אחרון מההתכתבות עם אותו אדם (רק הודעות נכנסות שנלכדו)
        val history = loadWaMessages(p)
            .filter { it.app == "וואטסאפ" && (it.sender.contains(sender, true) || sender.contains(it.sender, true)) }
            .takeLast(6)
            .joinToString("\n") { "- " + it.text }

        // הוראות קבועות שרלוונטיות לאיש הקשר הזה (או כלליות)
        val activeRules = rules(p).filter {
            it.contact.isBlank() || sender.contains(it.contact, true) || it.contact.contains(sender, true)
        }
        val nowStr = try {
            val cal = java.util.Calendar.getInstance()
            val days = arrayOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")
            val d = days[(cal.get(java.util.Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            String.format("%02d:%02d, יום %s", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), d)
        } catch (e: Exception) { "" }

        val system = buildString {
            append("את הסוכן האוטומטי של מאמי שעונה בוואטסאפ בשם בעל/ת המכשיר, לאיש הקשר \"")
            append(sender)
            append("\". עני בעברית טבעית וקצרה, כמו הודעת וואטסאפ אמיתית - בלי חתימה, ")
            append("בלי לציין שאת בוט או AI. ")
            append("אם ההודעה עוסקת בנושאים אינטימיים או בנושאים הקשורים לנשיות - אל תנסחי תשובה כלל, החזירי בדיוק: [SKIP]. ")
            append("אם אינך יודעת פרט אישי או שההודעה דורשת החלטה אישית/כספית - אמרי בקצרה שתעבירי לבעל/ת הטלפון. ")
            if (nowStr.isNotBlank()) { append("השעה כעת: "); append(nowStr); append(". ") }
            if (activeRules.isNotEmpty()) {
                append("\n\nהנחיות קבועות שבעל/ת המכשיר נתן/ה לך בצ'אט - החילי אותן בדיוק, לפי השעה ולפי מי כותב. ")
                append("אם הנחיה אומרת לא לענות עכשיו, או לא לענות לאיש קשר הזה, או שהשעה לא מתאימה - החזירי בדיוק [SKIP] ותו לא:\n")
                activeRules.forEach { r ->
                    append("- ")
                    if (r.contact.isNotBlank()) { append("(ל"); append(r.contact); append(") ") }
                    append(r.text)
                    append("\n")
                }
            }
            append("\nהוראות סגנון כלליות: ")
            append(persona(p))
        }

        val userMsg = buildString {
            if (history.isNotBlank()) {
                append("הודעות אחרונות שהתקבלו מ")
                append(sender)
                append(":\n")
                append(history)
                append("\n\n")
            }
            append("ההודעה החדשה שצריך לענות עליה: \"")
            append(text)
            append("\"")
        }

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", userMsg))

        return serverChat(url, token, messages, maxTokens = 300)
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "סוכן וואטסאפ של מאמי", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun notifyUser(ctx: Context, sender: String, reply: String, sent: Boolean, suggestion: Boolean) {
        try {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val title = when {
                suggestion -> "💬 הצעת תשובה ל$sender"
                sent -> "✅ מאמי השיבה ל$sender"
                else -> "⚠️ מאמי ניסחה תשובה ל$sender (לא נשלחה - ההתראה כבר לא פעילה)"
            }
            val open = Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(
                ctx, sender.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(ctx, CH)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(reply)
                .setStyle(Notification.BigTextStyle().bigText(reply))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .apply {
                    // כפתור "שליחה" בהתראה הוא האישור המפורש: רק לחיצה שלך שולחת את ההצעה.
                    if (suggestion) {
                        val send = Intent(ctx, WaSendReceiver::class.java)
                            .putExtra("key", sender).putExtra("text", reply)
                        val spi = PendingIntent.getBroadcast(
                            ctx, 7000 + (sender.hashCode() and 0xffff), send,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        addAction(Notification.Action.Builder(null, "שליחה", spi).build())
                    }
                }
                .build()
            nm.notify(90000 + (sender.hashCode() and 0xffff), n)
        } catch (e: Exception) {
        }
    }
}

// לחיצה על "שליחה" בהתראת הצעה: שולח את התשובה דרך התראת הוואטסאפ ומסיר את ההתראה.
class WaSendReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        val text = intent.getStringExtra("text") ?: return
        val ok = try { MamiNotificationListener.waReplyTo(key, text) } catch (e: Exception) { false }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(90000 + (key.hashCode() and 0xffff))
        if (!ok) android.widget.Toast.makeText(ctx, "לא נשלח (wa_reply_unavailable): פתחי את הצ'אט ושלחי משם", android.widget.Toast.LENGTH_LONG).show()
    }
}
