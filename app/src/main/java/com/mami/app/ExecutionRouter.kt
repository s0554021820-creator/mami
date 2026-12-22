package com.mami.app

import android.content.Context
import android.content.Intent
import android.provider.Settings

// ============================================================================
// ExecutionRouter: שכבת ניתוב אחת שמחליטה דרך איזה "מסלול" (Lane) לבצע כל יכולת,
// מהנקי-ביותר (בלי הרשאות חריגות) אל הפולבק האופציונלי. המטרה: 99% מהמשתמשים
// לא צריכים Shizuku/ADB, ועדיין מקבלים מקסימום "מאחורי המסך" בגבולות אנדרואיד.
//
// עקרונות:
//   • השכבה היא תוספת — היא *עוטפת* את הרכיבים שכבר עובדים (AutoSys, ShizukuManager,
//     MamiNotificationListener, ServerApi, Intents), לא משכתבת אותם.
//   • כל מסלול כבוי = דילוג שקט (false/null/no-op). שום מסלול לא מפיל את האפליקציה.
//   • כל פעולה עוברת דרך PolicyGate (ALLOW/ASK_USER/DENY) ונרשמת ב-Audit.
//
// סדר העדיפות (prod לפני dev):
//   CLOUD (server/)  →  NOTIFICATION (listener)  →  INTENT/Deep-Link  →
//   WRITE_SETTINGS (אישור חד-פעמי רגיל)  →  ACCESSIBILITY (opt-in)  →
//   SHIZUKU (opt-in מתקדם)  →  NONE (no-op מנומס).
//
//   prod ללא הרשאות חריגות : CLOUD, NOTIFICATION, INTENT, WRITE_SETTINGS
//   רק במצב מפתח/opt-in     : ACCESSIBILITY, SHIZUKU
// ============================================================================

enum class Lane { CLOUD, NOTIFICATION, INTENT, WRITE_SETTINGS, ACCESSIBILITY, SHIZUKU, NONE }

data class RouteOutcome(val ok: Boolean, val message: String, val lane: Lane)

// מבצע של מסלול יחיד. מחזיר null אם המסלול הזה לא טיפל בפעולה (ואז הראוטר ממשיך
// למסלול הבא). חייב לא לזרוק — הראוטר עוטף בכל מקרה ב-try/catch.
typealias LaneExecutor = (Context) -> RouteOutcome?

object ExecutionRouter {

    // ---------- זמינות מסלול (בטוח כששירות כבוי: מחזיר false, בלי לזרוק) ----------

    fun cloudAvailable(context: Context): Boolean = try {
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        effectiveServerUrl(prefs).isNotBlank()
    } catch (e: Throwable) { false }

    fun notifListenerEnabled(context: Context): Boolean = try {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: ""
        flat.split(":").any { it.contains(context.packageName) }
    } catch (e: Throwable) { false }

    fun accessibilityOn(): Boolean = try { MamiAccessibilityService.instance != null } catch (e: Throwable) { false }

    fun writeSettingsOn(context: Context): Boolean = try { AutoSys.canWriteSettings(context) } catch (e: Throwable) { false }

    fun shizukuOn(): Boolean = try { ShizukuManager.hasPermission() } catch (e: Throwable) { false }

    fun available(context: Context, lane: Lane): Boolean = when (lane) {
        Lane.CLOUD -> cloudAvailable(context)
        Lane.NOTIFICATION -> notifListenerEnabled(context)
        Lane.INTENT -> true
        Lane.WRITE_SETTINGS -> writeSettingsOn(context)
        Lane.ACCESSIBILITY -> accessibilityOn()
        Lane.SHIZUKU -> shizukuOn()
        Lane.NONE -> true
    }

    // האם מסלול שייך ל-prod (ללא הרשאות חריגות) או רק למצב מפתח/opt-in.
    fun isProdLane(lane: Lane): Boolean = when (lane) {
        Lane.CLOUD, Lane.NOTIFICATION, Lane.INTENT, Lane.WRITE_SETTINGS, Lane.NONE -> true
        Lane.ACCESSIBILITY, Lane.SHIZUKU -> false
    }

    // ---------- טבלת המיפוי: יכולת → תוכנית מסלולים מסודרת ----------
    fun planFor(capability: String): List<Lane> = when (capability.lowercase()) {
        // מענה מהיר להתראת צ'אט: listener (RemoteInput) ואז deep-link
        "chat_reply", "whatsapp_reply" -> listOf(Lane.NOTIFICATION, Lane.INTENT)
        // עיבוד/טיוטות/תזמון/זיכרון/וובהוקים: ענן, ואז כלי מקומי
        "draft", "schedule", "remember", "process", "webhook", "research" ->
            listOf(Lane.CLOUD, Lane.INTENT)
        // פעולות יעד על אפליקציה אחרת: Intent/Deep-Link; נגישות רק כגיבוי opt-in
        "open_app", "navigate", "share", "call", "sms", "email", "whatsapp" ->
            listOf(Lane.INTENT, Lane.ACCESSIBILITY)
        // מתגי מערכת: WRITE_SETTINGS (חוקי, שקט) → נגישות → Shizuku → פתיחת מסך
        "system_toggle" -> listOf(Lane.WRITE_SETTINGS, Lane.ACCESSIBILITY, Lane.SHIZUKU, Lane.INTENT)
        // ניהול אפליקציות (הסרה/עצירה/ניקוי): Shizuku אם opt-in, אחרת Intent+נגישות
        "app_admin" -> listOf(Lane.SHIZUKU, Lane.INTENT, Lane.ACCESSIBILITY)
        else -> listOf(Lane.INTENT)
    }

    // ---------- הכניסה הראשית: PolicyGate → ניסיון מסלולים → Audit → no-op מנומס ----------
    fun execute(
        context: Context,
        capability: String,
        policyCtx: PolicyContext = PolicyContext(),
        executors: Map<Lane, LaneExecutor>,
        onNeedsApproval: ((String) -> Unit)? = null
    ): RouteOutcome {
        // 1) מדיניות
        when (PolicyGate.evaluateAction(capability, policyCtx)) {
            Decision.DENY -> {
                audit(context, capability, Lane.NONE, false, "DENY")
                return RouteOutcome(false, "הפעולה חסומה לפי מדיניות 🔒", Lane.NONE)
            }
            Decision.ASK_USER -> {
                onNeedsApproval?.invoke(capability)
                audit(context, capability, Lane.NONE, false, "ASK_USER")
                return RouteOutcome(false, "דרוש אישור לפני ביצוע", Lane.NONE)
            }
            Decision.ALLOW -> { /* ממשיכים */ }
        }
        // 2) מסלולים לפי הסדר; מדלגים על מה שלא זמין; עוצרים בראשון שטיפל
        for (lane in planFor(capability)) {
            if (!available(context, lane)) continue
            val exec = executors[lane] ?: continue
            val out = try { exec(context) } catch (e: Throwable) {
                MamiLog.e(context, "router.$capability.$lane", e); null
            }
            if (out != null) {
                audit(context, capability, lane, out.ok, out.message)
                return out
            }
        }
        // 3) no-op מנומס — בלי קריסה, עם הכוונה
        audit(context, capability, Lane.NONE, false, "no-lane")
        return RouteOutcome(
            false,
            "לא הצלחתי לבצע את זה בלי הרשאה נוספת. אפשר (אופציונלי) להפעיל נגישות, או Shizuku למתקדמים.",
            Lane.NONE
        )
    }

    // ---------- Audit: טבעת בזיכרון לתצוגה + MamiLog לכשלים (לשרת יש audit_log משלו) ----------
    data class AuditEntry(val ts: Long, val capability: String, val lane: Lane, val ok: Boolean, val note: String)

    @Volatile private var ring: List<AuditEntry> = emptyList()
    fun recent(): List<AuditEntry> = ring

    private fun audit(context: Context, capability: String, lane: Lane, ok: Boolean, note: String) {
        ring = (ring + AuditEntry(System.currentTimeMillis(), capability, lane, ok, note)).takeLast(100)
        if (!ok && lane == Lane.NONE) {
            try { MamiLog.e(context, "route.$capability", "$lane $note") } catch (t: Throwable) {}
        }
    }

    // ============================================================================
    // דוגמת חיווט אמיתית: מתג מערכת — משתמשת ברכיבים הקיימים, בלי לשכתב אותם.
    // זו התבנית לאימוץ הדרגתי; שאר היכולות מחווטות באותו אופן כשמחליטים.
    // ============================================================================
    fun systemToggle(
        context: Context,
        kind: String,
        on: Boolean,
        policyCtx: PolicyContext = PolicyContext()
    ): RouteOutcome = execute(
        context, "system_toggle", policyCtx,
        executors = mapOf(
            Lane.WRITE_SETTINGS to { ctx ->
                AutoSys.resolveDeviceSetting(ctx, kind, on)?.let { RouteOutcome(true, it, Lane.WRITE_SETTINGS) }
            },
            Lane.ACCESSIBILITY to { _ ->
                AutoSys.tryToggle(kind, on)?.let { RouteOutcome(true, it, Lane.ACCESSIBILITY) }
            },
            Lane.SHIZUKU to { _ ->
                val ok = when (kind) {
                    "wifi" -> ShizukuManager.setWifi(on)
                    "bluetooth" -> ShizukuManager.setBluetooth(on)
                    "airplane" -> ShizukuManager.setAirplane(on)
                    "data" -> ShizukuManager.setData(on)
                    else -> false
                }
                if (ok) RouteOutcome(true, "בוצע בשקט דרך Shizuku ✅", Lane.SHIZUKU) else null
            },
            Lane.INTENT to { ctx ->
                try { launchIntent(ctx, Intent(settingsAction(kind))) } catch (e: Exception) {}
                RouteOutcome(false, "פתחתי את מסך ההגדרה המתאים", Lane.INTENT)
            }
        )
    )
}
