package com.mami.app

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// Human-in-the-Loop: גבול קשיח, מעל כל מתג "בלי לשאול" ומעל אישור-מראש בפקודה.
// כל פעולה שיוצאת אל אדם/שירות אחר, או שמפעילה את המסך דרך הנגישות, עוצרת
// בכרטיס אישור עם פירוט מה הולך לקרות. אין דרך לכבות את זה מתוך האפליקציה.
// פעולות מקומיות והפיכות (פנס, ווליום, שעון מעורר) נשארות מיידיות.
// ============================================================================
object Hitl {
    // יוצא מהטלפון אל אדם או שירות אחר
    val EXTERNAL = setOf(
        "call", "sms", "whatsapp", "whatsapp_reply", "email", "share",
        "social_like", "social_comment", "social_post", "reply_comment",
        "telegram_send", "calendar", "calendar_add"
    )

    // שליטה במסך ובמכשיר דרך הנגישות / Shizuku
    val DEVICE_CONTROL = setOf(
        "screen_tap", "screen_type", "screen_scroll", "screen_back", "screen_home", "screen_recents",
        "screen_scroll_back", "screen_long_press", "last_tap",
        "install_app", "install_apk", "device_setting"
    )

    fun isWriteHttp(a: MamiAction): Boolean =
        a.type == "http_request" && a.app.trim().uppercase().let { m ->
            if (m.isBlank()) a.text.isNotBlank() else m != "GET"
        }

    // פעולות יקרות (נספרות במכסה בתשלום)
    val COSTLY = setOf("generate_video")

    fun mustApprove(a: MamiAction): Boolean =
        a.type in EXTERNAL || a.type in COSTLY || a.type in DEVICE_CONTROL || isWriteHttp(a) ||
            PolicyGate.riskOf(a.type).let { it == RiskLevel.FINANCIAL || it == RiskLevel.EXTERNAL_WRITE }
}

// ============================================================================
// הסכמה חד-פעמית בשימוש הראשון בכלי רגיש. נשמרת במכשיר בלבד, וניתן לחזור בה
// (מחיקה מההגדרות מוחקת גם אותה). טקסט קצר, מה הולך לקרות ומה האחריות.
// ============================================================================
enum class ConsentKind(val key: String, val title: String, val body: String) {
    RECORD(
        "consent_record", "לפני הקלטה ראשונה",
        "ההקלטה נשלחת לשרת של מאמי ולספק תמלול כדי להפוך אותה לטקסט, ולא נשמרת אצלנו אחרי העיבוד. " +
            "אם בהקלטה יש אנשים נוספים, באחריותך ליידע אותם ולקבל את הסכמתם לפני שמקליטים. " +
            "אסור להקליט שיחה שאינך צד לה."
    ),
    EXTERNAL(
        "consent_external", "לפני שליחה ראשונה בשמך",
        "מאמי מכינה הודעה, שיחה או פעולה מול אחרים, ושום דבר לא נשלח בלי שתלחצי \"אישור\" בכרטיס. " +
            "האחריות על מה שנשלח, ועל קבלת הסכמה מהנמענים כשצריך, היא שלך. " +
            "מאמי אינה עורכת דין, רואת חשבון, יועצת השקעות או רופאה: בדקי כל תוכן חשוב לפני שליחה."
    ),
    ACCESSIBILITY(
        "consent_a11y", "לפני שליטה ראשונה במסך",
        "דרך שירות הנגישות מאמי קוראת את מה שמוצג במסך ויכולה ללחוץ, להקליד ולגלול בשמך. " +
            "היא משתמשת בזה רק לבקשה שכתבת עכשיו, וכל פעולה עוצרת קודם בכרטיס אישור. " +
            "תוכן המסך נשלח לשרת ולספק AI לעיבוד בלבד. אפשר לכבות את השירות בכל רגע בהגדרות הנגישות."
    );

    companion object {
        fun of(a: MamiAction): ConsentKind? = when {
            a.type == "record_audio" -> RECORD
            a.type in Hitl.DEVICE_CONTROL -> ACCESSIBILITY
            a.type in Hitl.EXTERNAL || Hitl.isWriteHttp(a) -> EXTERNAL
            else -> null
        }

        // הסכמות שעוד לא ניתנו עבור רשימת פעולות (בלי כפילויות, לפי הסדר)
        fun missing(p: SharedPreferences, list: List<MamiAction>): List<ConsentKind> =
            list.mapNotNull { of(it) }.distinct().filter { !p.getBoolean(it.key, false) }

        fun grant(p: SharedPreferences, kinds: List<ConsentKind>) {
            val e = p.edit(); kinds.forEach { e.putBoolean(it.key, true) }; e.apply()
        }

        fun clearAll(p: SharedPreferences) {
            val e = p.edit(); values().forEach { e.remove(it.key) }; e.apply()
        }
    }
}

// מצב הדיאלוג מחוץ ל-MamiScreen: הפונקציה שם ענקית, וכל משתנה נוסף בתוכה מפיל את
// ה-verifier של אנדרואיד (VerifyError בפתיחה). לכן המצב והתצוגה יושבים כאן.
object ConsentUi { val plan = mutableStateOf<List<MamiAction>?>(null) }

@Composable
fun ConsentDialog(prefs: SharedPreferences, onAccept: (List<MamiAction>) -> Unit, onCancel: () -> Unit) {
    val plan = ConsentUi.plan.value ?: return
    val kinds = ConsentKind.missing(prefs, plan)
    val close = { ConsentUi.plan.value = null }
    AlertDialog(
        containerColor = SurfaceColor,
        titleContentColor = TextColor,
        textContentColor = TextColor,
        onDismissRequest = { close(); onCancel() },
        confirmButton = { TextButton(onClick = { ConsentKind.grant(prefs, kinds); close(); onAccept(plan) }) { Text("מסכימה ומבצעת") } },
        dismissButton = { TextButton(onClick = { close(); onCancel() }) { Text("ביטול") } },
        title = { Text(kinds.firstOrNull()?.title ?: "אישור") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (k in kinds) {
                    if (kinds.size > 1) Text(k.title, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(k.body, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                }
                Text("פרטים מלאים: מדיניות הפרטיות, בהגדרות.", fontSize = 12.sp, color = SubColor)
            }
        }
    )
}
