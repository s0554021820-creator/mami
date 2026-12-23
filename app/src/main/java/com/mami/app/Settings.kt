package com.mami.app

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val PRIVACY_URL = "https://github.com/s0554021820-creator/mami/blob/main/docs/legal/PRIVACY_POLICY.md"

// ============================================================
// הגדרות: שורה אחת לכל דבר, עם מצב אמיתי. כל השאר עובר דרך הצ'אט.
// ============================================================
@Composable
fun CompactSettings(
    prefs: android.content.SharedPreferences,
    facts: List<String>,
    onFactsChange: (List<String>) -> Unit,
    convCount: Int,
    onClearHistory: () -> Unit,
    wakeEnabled: Boolean,
    onWakeChange: (Boolean) -> Unit,
    onRequestMic: () -> Unit,
    accountEmail: String,
    onLogout: () -> Unit,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var status by remember { mutableStateOf<ServerStatus?>(null) }
    var tick by remember { mutableStateOf(0) }
    var resumeTick by remember { mutableStateOf(0) }
    var showMemory by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var serverWipe by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // חוזרים מהגדרות המערכת: מרעננים את מצב ההרשאות.
    @Suppress("DEPRECATION") val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(tick) {
        status = null
        status = withContext(Dispatchers.IO) { serverStatus(effectiveServerUrl(prefs), effectiveServerToken(prefs), stableDeviceId(prefs)) }
    }
    val mic = remember(resumeTick) { context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    val access = remember(resumeTick) { MamiAccessibilityService.instance != null }
    val assistant = remember(resumeTick) { isDefaultAssistant(context) }

    Column(Modifier.fillMaxSize().background(BgColor).clickable(enabled = false) { }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseIcon(color = TextColor, modifier = Modifier.padding(12.dp).clickable(role = Role.Button) { onClose() })
            Text("הגדרות", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            val s = status
            Row1("חיבור", when {
                s == null -> "בודקת…"
                !s.reachable -> "שגיאה · " + s.code
                !s.claude -> "שגיאה · claude_key_missing"
                else -> "מחובר"
            }, if (s != null && (!s.reachable || !s.claude)) ErrorColor else null) { tick++ }
            Row1("מכסה היום", when {
                s == null -> "…"
                !s.reachable -> "לא זמין"
                s.usedToday == null -> "שגיאה · " + s.dbCode
                else -> "${s.usedToday} / ${s.limit}"
            }, if (s != null && s.reachable && s.usedToday == null) ErrorColor else null)
            Row1("מדיה", when {
                s == null -> "…"
                !s.reachable -> "לא זמין"
                s.mediaCode != "ok" -> "לא מחובר · " + s.mediaCode
                !s.mediaImage && !s.mediaVideo -> "לא מוגדר · media_config_missing"
                s.imagesLeft == null -> "שגיאה · db_not_connected"
                s.mediaImage && s.mediaVideo -> "${s.imagesLeft} תמונות · ${s.videosLeft} סרטונים"
                s.mediaImage -> "תמונה בלבד · ${s.imagesLeft} להיום"
                else -> "וידאו בלבד · ${s.videosLeft} להיום"
            }, if (s != null && s.reachable && (s.mediaCode != "ok" || s.imagesLeft == null)) ErrorColor else null)
            Gap()
            Row1("מיקרופון", if (mic) "מאושר" else "לא מאושר", if (mic) null else ErrorColor) { if (!mic) onRequestMic() else openAppSettings(context) }
            Row1("נגישות", if (access) "פעילה" else "כבויה", null) {
                // גילוי בולט לפני הפעלה (דרישת Google Play): מה השירות עושה, לפני שנכנסים להגדרות.
                if (access) open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) else confirm = "a11y"
            }
            Row1("עוזרת ברירת מחדל", if (assistant) "מאמי" else "לא מוגדרת", null) { open(context, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("מילת הפעלה", color = TextColor, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Switch(checked = wakeEnabled, onCheckedChange = onWakeChange,
                    modifier = Modifier.semantics { contentDescription = "מילת הפעלה" },
                    colors = SwitchDefaults.colors(checkedTrackColor = AccentColor, checkedThumbColor = OnAccent))
            }
            Gap()
            Row1("זיכרון", if (facts.isEmpty()) "ריק" else "${facts.size} פריטים", null) { showMemory = !showMemory }
            if (showMemory) {
                for (f in facts) Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f, color = SubColor, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    CloseIcon(SubColor, Modifier.size(44.dp).clickable(role = Role.Button) { onFactsChange(facts - f) }.padding(12.dp), label = "מחיקת הפריט")
                }
                if (facts.isNotEmpty()) Row1("מחיקת כל הזיכרון", "", ErrorColor) { confirm = "memory" }
            }
            Row1("היסטוריית שיחות", if (convCount == 0) "ריקה" else "$convCount שיחות", null) { if (convCount > 0) confirm = "history" }
            Row1("הנתונים שלי בשרת", serverWipe ?: "מחיקה", if (serverWipe?.startsWith("שגיאה") == true) ErrorColor else null) { confirm = "server" }
            Gap()
            if (accountEmail.isNotBlank()) Row1("חשבון", accountEmail, null) { confirm = "logout" }
            Row1("פרטיות ותנאי שימוש", "", null) { open(context, Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) }
            Text("גרסה " + appVersion(context), color = SubColor, fontSize = 12.sp, modifier = Modifier.padding(vertical = 16.dp))
        }
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(when (what) { "memory" -> "למחוק את כל הזיכרון?"; "logout" -> "להתנתק מ-$accountEmail?"; "a11y" -> ConsentKind.ACCESSIBILITY.title; "server" -> "למחוק את כל הנתונים שלך בשרת?"; else -> "למחוק את כל השיחות?" }) },
            text = { Text(when (what) { "logout" -> "הנתונים נשארים שמורים בחשבון."; "a11y" -> ConsentKind.ACCESSIBILITY.body
                "server" -> "זיכרון מגובה, רשימות, תזכורות, מעקבים, משימות, יומן פעולות וחיבור טלגרם. מה שבטלפון נשאר. אי אפשר לשחזר."
                else -> "אי אפשר לשחזר." }) },
            confirmButton = { TextButton(onClick = {
                when (what) {
                    "memory" -> { onFactsChange(emptyList()); showMemory = false }
                    "logout" -> onLogout()
                    "a11y" -> { ConsentKind.grant(prefs, listOf(ConsentKind.ACCESSIBILITY)); open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    "server" -> {
                        serverWipe = "מוחקת…"
                        scope.launch {
                            val code = withContext(Dispatchers.IO) { serverDeleteAll(effectiveServerUrl(prefs), effectiveServerToken(prefs), stableDeviceId(prefs)) }
                            serverWipe = if (code.isBlank()) "נמחק" else "שגיאה · $code"
                        }
                    }
                    else -> onClearHistory()
                }
                confirm = null
            }) { Text(when (what) { "logout" -> "התנתקות"; "a11y" -> "הבנתי, להגדרות"; else -> "מחיקה" }, color = if (what == "a11y") AccentColor else ErrorColor) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("ביטול", color = TextColor) } }
        )
    }
}

private val ErrorColor = Color(0xFFE5484D)

@Composable
private fun Gap() = Spacer(Modifier.height(14.dp))

@Composable
private fun Row1(label: String, value: String, valueColor: Color?, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick() } else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (valueColor == ErrorColor && value.isEmpty()) ErrorColor else TextColor, fontSize = 16.sp, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(12.dp))
        Text(value, color = valueColor ?: SubColor, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

fun isDefaultAssistant(context: Context): Boolean = try {
    if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    else (Settings.Secure.getString(context.contentResolver, "voice_interaction_service") ?: "").startsWith(context.packageName)
} catch (e: Exception) { false }

private fun open(context: Context, i: Intent) {
    try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { openAppSettings(context) }
}

private fun openAppSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {}
}

private fun appVersion(context: Context): String = try {
    (context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "") + " · build " + BuildConfig.BUILD_NUMBER
} catch (e: Exception) { "" }
