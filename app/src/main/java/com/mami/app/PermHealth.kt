package com.mami.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

// ============================================================
// "בדיקת בריאות" של ההרשאות של מאמי. מרכז במקום אחד את כל הבדיקות אם היכולות
// החשובות באמת פעילות (מיקרופון, התראות, נגישות, האזנה להתראות, פטור מאופטימיזציית
// סוללה, חלון צף), ומאפשר לפתוח במהירות את המסך לתיקון. פותר את "מחסום ההרשאות"
// שבו המשתמש לא יודע מה פעיל ומה לא, ואת הסיבה מס' 1 שעוזר קולי "מת" ברקע -
// אנדרואיד הורג את השירות בגלל אופטימיזציית סוללה.
// ============================================================
object PermHealth {

    fun micOk(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun notifOk(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33)
            ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
        else true

    fun accessibilityOk(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return flat.contains(ctx.packageName + "/")
    }

    fun notifListenerOk(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(ctx.packageName + "/")
    }

    fun batteryOk(ctx: Context): Boolean {
        return try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(ctx.packageName)
        } catch (e: Exception) { true }
    }

    fun overlayOk(ctx: Context): Boolean = try { Settings.canDrawOverlays(ctx) } catch (e: Exception) { false }

    // --- פתיחת מסכי התיקון ---

    private fun start(ctx: Context, intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            MamiLog.e(ctx, "PermHealth", e)
            try { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (x: Exception) {}
        }
    }

    fun openAppDetails(ctx: Context) =
        start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))

    fun openAccessibility(ctx: Context) = start(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openNotifListener(ctx: Context) = start(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openOverlay(ctx: Context) =
        start(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))

    // בקשת פטור מאופטימיזציית סוללה - דיאלוג ישיר של המערכת (דורש את ההרשאה
    // REQUEST_IGNORE_BATTERY_OPTIMIZATIONS ב-manifest). אם נכשל, נופלים למסך הרשימה.
    fun requestBatteryExemption(ctx: Context) {
        if (batteryOk(ctx)) return
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            start(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
