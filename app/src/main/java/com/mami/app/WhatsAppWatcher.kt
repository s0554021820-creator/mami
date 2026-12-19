package com.mami.app

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

// ============================================================
// "האזנה" להתראות וואטסאפ ברקע + יכולת להשיב להן בלי לפתוח את וואטסאפ בכלל -
// בדיוק כמו שביקשת: "היי ליאון, תשלח לו ככה" תוך כדי שאת רואה סרט, עם אישור קולי שלך
// (דרך אותו מנגנון אישור שכבר קיים ב-Lion - בין אם דרך המסך ובין אם דרך התראת אישור
// כש-Lion מופעלת ממילת ההשכמה ברקע).
//
// חששות שחשוב שתדעי (לפי בקשתך המפורשת לתעד אותם):
// 1. דורש אישור ידני חד-פעמי שלך ב-Settings → Notifications → Notification access -
//    אי אפשר ולא נכון לעקוף את זה, וזו בדיוק ההרשאה שמאפשרת את זה.
// 2. תוכן ההודעות נשמר במכשיר שלך (כדי שאפשר יהיה לנתח/לייצא לאקסל) - זה אומר ש-Lion
//    שומרת בפועל, במכשיר שלך, גם תוכן שאחרים שלחו לך. זה מידע שלהם, לא רק שלך - מוגבל
//    ל-200 ההודעות האחרונות, ואפשר למחוק עם "note_remove"-style ניקוי בעתיד אם תרצי.
// 3. השליחה בפועל (whatsapp_reply) עובדת רק כל עוד ההתראה המקורית של וואטסאפ עדיין
//    פעילה (לא נפתחה/נסגרה) - אם עברו כמה דקות וההתראה כבר "נבלעה", Lion לא תוכל להשיב
//    בשקט ותצטרך לפתוח את וואטסאפ הרגיל (אותה יכולת "whatsapp" הישנה).
// 4. זו הפעם הראשונה ש-Lion קוראת תוכן התראות של אפליקציה אחרת - אם וואטסאפ ישנה את
//    מבנה ההתראות שלה בעתיד, ייתכן שזה יפסיק לעבוד וידרוש עדכון קוד.
// 5. מורחב גם לטלגרם ומסנג'ר (לא רק וואטסאפ) - אותו מנגנון בדיוק, כל הודעה מתויגת
//    עם שם האפליקציה שממנה היא הגיעה כדי שלא יתבלבלו ביניהן.
// ============================================================

data class WaMessage(val sender: String, val text: String, val timestamp: Long, val app: String = "וואטסאפ")

private const val WA_PKG = "com.whatsapp"
private const val WA_BIZ_PKG = "com.whatsapp.w4b"
private const val TELEGRAM_PKG = "org.telegram.messenger"
private const val MESSENGER_PKG = "com.facebook.orca"

private fun appNameFor(pkg: String): String = when (pkg) {
    WA_PKG, WA_BIZ_PKG -> "וואטסאפ"
    TELEGRAM_PKG -> "טלגרם"
    MESSENGER_PKG -> "מסנג'ר"
    else -> pkg
}

fun loadWaMessages(p: android.content.SharedPreferences): List<WaMessage> {
    return try {
        val arr = JSONArray(p.getString("wa_messages", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            WaMessage(
                o.optString("sender", ""),
                o.optString("text", ""),
                o.optLong("timestamp"),
                o.optString("app", "וואטסאפ")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveWaMessages(p: android.content.SharedPreferences, list: List<WaMessage>) {
    val arr = JSONArray()
    for (m in list.takeLast(200)) {
        arr.put(
            JSONObject().put("sender", m.sender).put("text", m.text)
                .put("timestamp", m.timestamp).put("app", m.app)
        )
    }
    p.edit().putString("wa_messages", arr.toString()).apply()
}

// ============================================================
// פיד כללי של כל ההתראות מכל האפליקציות (לא רק הודעות) - כדי ש-Lion תוכל "לקרוא לי
// את ההתראות" ולסכם אותן, בדיוק כמו סירי. נשמר במכשיר, מוגבל ל-60 האחרונות.
// כל התראה: title=sender, text=text, app=שם האפליקציה הקריא.
// ============================================================
fun loadAllNotifs(p: android.content.SharedPreferences): List<WaMessage> {
    return try {
        val arr = JSONArray(p.getString("all_notifs", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            WaMessage(
                o.optString("sender", ""),
                o.optString("text", ""),
                o.optLong("timestamp"),
                o.optString("app", "")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveAllNotifs(p: android.content.SharedPreferences, list: List<WaMessage>) {
    val arr = JSONArray()
    for (m in list.takeLast(60)) {
        arr.put(
            JSONObject().put("sender", m.sender).put("text", m.text)
                .put("timestamp", m.timestamp).put("app", m.app)
        )
    }
    p.edit().putString("all_notifs", arr.toString()).apply()
}

class MamiNotificationListener : NotificationListenerService() {

    companion object {
        // פעולת ה"השב" (RemoteInput) האחרונה שנראתה, לפי שם שולח - בזיכרון בלבד (לא נשמר
        // בדיסק, כי PendingIntent לא ניתן לשמירה) - ולכן עובד רק כל עוד ההתראה חיה (חשש 3).
        @Volatile private var replyActions: Map<String, Pair<PendingIntent, Array<RemoteInput>>> = emptyMap()

        fun waReplyTo(sender: String, message: String): Boolean {
            val key = replyActions.keys.firstOrNull { it.equals(sender, ignoreCase = true) }
                ?: replyActions.keys.firstOrNull { it.contains(sender, ignoreCase = true) || sender.contains(it, ignoreCase = true) }
                ?: return false
            val (pi, inputs) = replyActions[key] ?: return false
            val bundle = Bundle()
            for (ri in inputs) bundle.putCharSequence(ri.resultKey, message)
            val intent = Intent()
            RemoteInput.addResultsToIntent(inputs, intent, bundle)
            return try {
                pi.send(null, message.hashCode(), intent)
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName

        // --- פיד התראות כללי (כל אפליקציה) לקריאה/סיכום, לא רק הודעות ---
        captureGeneral(sbn, pkg)

        if (pkg != WA_PKG && pkg != WA_BIZ_PKG && pkg != TELEGRAM_PKG && pkg != MESSENGER_PKG) return
        val extras = sbn.notification.extras
        val sender = extras.getString(Notification.EXTRA_TITLE) ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        // התעלמות מהתראות סיכום בלי תוכן אמיתי ("3 הודעות חדשות")
        if (Regex(".*\\d+ (new messages|הודעות חדשות).*").matches(text)) return

        // נשמר ברמת המכשיר (לא פר-חשבון) - כמו התזכורות - כי לשירות הזה אין דרך לדעת
        // איזה חשבון Lion פעיל כרגע; זה אותו "mami_prefs" הבסיסי שמשמש גם את התזכורות.
        val prefs = getSharedPreferences("mami_prefs", MODE_PRIVATE)
        val list = loadWaMessages(prefs) + WaMessage(sender, text, System.currentTimeMillis(), appNameFor(pkg))
        saveWaMessages(prefs, list)

        val actions = sbn.notification.actions
        if (actions != null) {
            for (action in actions) {
                val remoteInputs = action.remoteInputs
                if (remoteInputs != null && remoteInputs.isNotEmpty()) {
                    replyActions = replyActions + (sender to Pair(action.actionIntent, remoteInputs))
                    break
                }
            }
        }

        // סוכן וואטסאפ האוטונומי: אם מופעל ואיש הקשר מורשה, Lion מנסחת ושולחת תשובה
        // בשמך. פעולת ה"השב" כבר נרשמה למעלה, כך שהתשובה (שרצה על thread נפרד עם
        // קריאת AI) תוכל להישלח. בטוח לקרוא תמיד - הסוכן מסנן בעצמו.
        WaAgent.onIncoming(applicationContext, prefs, sender, text, appNameFor(pkg))
    }

    // לוכד כל התראה (מכל אפליקציה) לפיד הכללי. מסנן רעש: ההתראות של Lion עצמה,
    // התראות מתמשכות/קבועות (מוזיקה, התקדמות), וסיכומי קבוצה בלי תוכן.
    private fun captureGeneral(sbn: StatusBarNotification, pkg: String) {
        try {
            if (pkg == packageName) return
            if (sbn.isOngoing) return
            val n = sbn.notification ?: return
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
            val extras = n.extras
            val title = extras.getString(Notification.EXTRA_TITLE)?.trim().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (title.isBlank() && text.isBlank()) return
            if (Regex(".*\\d+ (new messages|הודעות חדשות|new notifications).*").matches(text)) return
            val appLabel = readableAppName(pkg)
            val prefs = getSharedPreferences("mami_prefs", MODE_PRIVATE)
            val list = loadAllNotifs(prefs) + WaMessage(title, text, System.currentTimeMillis(), appLabel)
            saveAllNotifs(prefs, list)
        } catch (e: Exception) {
            // התראה בודדת שנכשלה לא צריכה להפיל את השירות
        }
    }

    private fun readableAppName(pkg: String): String {
        val known = appNameFor(pkg)
        if (known != pkg) return known
        return try {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    override fun onListenerConnected() {
    }
}
