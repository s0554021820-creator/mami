package com.mami.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// שליטה בטלגרם דרך ה-Bot API הרשמי (api.telegram.org), עם טוקן של בוט שהמשתמש יוצר
// אצל @BotFather. קריאה (הודעות נכנסות אחרונות) + כתיבה (שליחת הודעה - דורש אישור).
// הערה חשובה: בוט טלגרם יכול לשלוח הודעה רק למי שכבר פתח/כתב לבוט, או לערוץ/קבוצה
// שהבוט חבר בהם. זו מגבלה של טלגרם עצמה, לא של Lion.

private fun tgBase(token: String) = "https://api.telegram.org/bot$token"

private fun tgGet(url: String): String? {
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        conn.setRequestProperty("User-Agent", "MamiApp")
        val ok = conn.responseCode in 200..299
        val stream = if (ok) conn.inputStream else conn.errorStream
        stream?.bufferedReader()?.use { it.readText() }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

private fun tgNeedToken(token: String): String? =
    if (token.isBlank())
        "אין טוקן טלגרם שמור. פתחי את @BotFather בטלגרם, צרי בוט (/newbot), העתיקי את הטוקן והדביקי אותו בהגדרות > מחברים > טלגרם."
    else null

private fun tgErr(raw: String): String? {
    return try {
        val o = JSONObject(raw)
        if (!o.optBoolean("ok", false)) {
            val desc = o.optString("description", "")
            when {
                desc.contains("Unauthorized") -> "הטוקן של הבוט לא תקין. בדקי אותו בהגדרות."
                desc.contains("chat not found") -> "לא נמצא הצ'אט. הנמען צריך קודם לפתוח את הבוט ולשלוח לו /start, ואז להשתמש ב-chat id שמופיע ב-\"ההודעות האחרונות בטלגרם\"."
                desc.isNotBlank() -> "טלגרם החזירה שגיאה: $desc"
                else -> "טלגרם החזירה שגיאה."
            }
        } else null
    } catch (e: Exception) { null }
}

// בדיקת חיבור - שם הבוט
fun telegramCheck(token: String): String {
    tgNeedToken(token)?.let { return it }
    val raw = tgGet("${tgBase(token)}/getMe") ?: return "לא הצלחתי להתחבר לטלגרם."
    tgErr(raw)?.let { return it }
    return try {
        val r = JSONObject(raw).optJSONObject("result")
        "הבוט מחובר: @" + (r?.optString("username") ?: "")
    } catch (e: Exception) { "הבוט מחובר." }
}

// הודעות נכנסות אחרונות (כולל chat id של כל שולח, כדי שאפשר יהיה להשיב)
fun telegramUpdates(token: String): String {
    tgNeedToken(token)?.let { return it }
    val raw = tgGet("${tgBase(token)}/getUpdates?limit=20&timeout=0") ?: return "לא הצלחתי להתחבר לטלגרם."
    tgErr(raw)?.let { return it }
    return try {
        val arr = JSONObject(raw).optJSONArray("result") ?: JSONArray()
        if (arr.length() == 0) return "אין הודעות נכנסות חדשות בטלגרם. (כדי לקבל - מישהו צריך לכתוב לבוט קודם.)"
        val sb = StringBuilder("ההודעות האחרונות בטלגרם:\n")
        for (i in 0 until arr.length()) {
            val msg = arr.getJSONObject(i).optJSONObject("message") ?: continue
            val chat = msg.optJSONObject("chat")
            val from = msg.optJSONObject("from")
            val name = listOfNotNull(
                from?.optString("first_name", "")?.ifBlank { null },
                from?.optString("last_name", "")?.ifBlank { null }
            ).joinToString(" ").ifBlank { from?.optString("username", "") ?: "" }
            val chatId = chat?.optString("id", "") ?: ""
            val text = msg.optString("text", "").ifBlank { "[ללא טקסט]" }
            sb.append("• ").append(name).append(" (chat id: ").append(chatId).append("): ").append(text).append("\n")
        }
        sb.toString().trim()
    } catch (e: Exception) { "לא הצלחתי לקרוא את ההודעות." }
}

// שליחת הודעה (כתיבה - דורש אישור). chatId = מזהה צ'אט מספרי, או @username של ערוץ/קבוצה.
fun telegramSend(token: String, chatId: String, text: String): String {
    tgNeedToken(token)?.let { return it }
    if (chatId.isBlank()) return "צריך למי לשלוח (chat id מספרי, או @username של ערוץ/קבוצה שהבוט חבר בהם)."
    if (text.isBlank()) return "צריך תוכן להודעה."
    val url = "${tgBase(token)}/sendMessage?chat_id=" + URLEncoder.encode(chatId, "UTF-8") +
        "&text=" + URLEncoder.encode(text, "UTF-8")
    val raw = tgGet(url) ?: return "לא הצלחתי להתחבר לטלגרם."
    tgErr(raw)?.let { return it }
    return "ההודעה נשלחה בטלגרם ל-$chatId ✅"
}
