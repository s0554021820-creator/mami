package com.mami.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

// ============================================================
// תזכורות לפי מיקום ("תזכירי לי כשאגיע הביתה / כשאצא מהעבודה") - בדיוק כמו בסירי.
// מבוסס על LocationManager.addProximityAlert של אנדרואיד (ללא ספריות חיצוניות):
// המערכת מתריעה כשנכנסים/יוצאים מרדיוס סביב נקודת ציון, גם כשהאפליקציה סגורה.
//
// חששות שחשוב לדעת (מתועדים בכוונה):
// 1. דורש הרשאת מיקום. כדי שזה יעבוד *כשהאפליקציה סגורה* צריך "מיקום כל הזמן"
//    (ACCESS_BACKGROUND_LOCATION) - אנדרואיד מבקש את זה בנפרד, ולרוב המשתמש צריך
//    לבחור ידנית "אפשר כל הזמן" במסך ההרשאות של האפליקציה.
// 2. הדיוק תלוי ב-GPS/רשת. addProximityAlert אמין יותר כשה-GPS דלוק; ברדיוס קטן מדי
//    ייתכן שההתראה תאחר או תוחמץ. ברירת המחדל כאן 150 מטר.
// 3. שם המקום מתורגם לקואורדינטות דרך Geocoder של המכשיר (דורש רגע של רשת). אם לא
//    נמצאה כתובת - נבקש מהמשתמש לדייק (עיר/כתובת מלאה).
// 4. אחרי הפעלה מחדש של המכשיר, מאמי רושמת מחדש את כל התזכורות (BootReceiver).
// ============================================================

data class GeoReminder(
    val id: Long,
    val place: String,
    val lat: Double,
    val lng: Double,
    val radius: Float,
    val text: String,
    val onEnter: Boolean
)

fun loadGeoReminders(p: android.content.SharedPreferences): List<GeoReminder> {
    return try {
        val arr = JSONArray(p.getString("geo_reminders", "[]") ?: "[]")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            GeoReminder(
                o.optLong("id"),
                o.optString("place", ""),
                o.optDouble("lat"),
                o.optDouble("lng"),
                o.optDouble("radius", 150.0).toFloat(),
                o.optString("text", ""),
                o.optBoolean("onEnter", true)
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveGeoReminders(p: android.content.SharedPreferences, list: List<GeoReminder>) {
    val arr = JSONArray()
    for (r in list.takeLast(50)) {
        arr.put(
            JSONObject().put("id", r.id).put("place", r.place).put("lat", r.lat)
                .put("lng", r.lng).put("radius", r.radius.toDouble())
                .put("text", r.text).put("onEnter", r.onEnter)
        )
    }
    p.edit().putString("geo_reminders", arr.toString()).apply()
}

fun hasLocationPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

// ממירה שם מקום (עברית/אנגלית) לקואורדינטות דרך ה-Geocoder של המכשיר. חוזר null אם לא נמצא.
@Suppress("DEPRECATION")
fun geocodePlace(context: Context, name: String): Pair<Double, Double>? {
    return try {
        val geo = Geocoder(context, Locale.getDefault())
        val res = geo.getFromLocationName(name, 1)
        val a = res?.firstOrNull() ?: return null
        a.latitude to a.longitude
    } catch (e: Exception) {
        null
    }
}

private fun geoPendingIntent(context: Context, id: Long): PendingIntent {
    val i = Intent(context, ProximityReceiver::class.java)
        .setAction("com.mami.app.PROXIMITY_" + id)
        .putExtra("id", id)
    return PendingIntent.getBroadcast(
        context, ("geo" + id).hashCode(), i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )
}

@SuppressLint("MissingPermission")
fun registerGeoReminder(context: Context, r: GeoReminder): Boolean {
    if (!hasLocationPermission(context)) return false
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm.addProximityAlert(r.lat, r.lng, r.radius, -1L, geoPendingIntent(context, r.id))
        true
    } catch (e: Exception) {
        false
    }
}

fun unregisterGeoReminder(context: Context, id: Long) {
    try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm.removeProximityAlert(geoPendingIntent(context, id))
    } catch (e: Exception) {
    }
}

fun registerAllGeoReminders(context: Context, prefs: android.content.SharedPreferences) {
    if (!hasLocationPermission(context)) return
    for (r in loadGeoReminders(prefs)) registerGeoReminder(context, r)
}

// מתעורר כשנכנסים/יוצאים מהרדיוס. מתריע רק בכיוון שהמשתמש ביקש (הגעה/יציאה).
class ProximityReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entering = intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)
        val id = intent.getLongExtra("id", 0L)
        val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        val r = loadGeoReminders(prefs).firstOrNull { it.id == id } ?: return
        if (entering != r.onEnter) return
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(
            context, id.toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = r.text.ifBlank { (if (r.onEnter) "הגעת ל" else "יצאת מ") + r.place }
        val n = Notification.Builder(context, CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle("תזכורת מיקום ממאמי")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        nm.notify(("loc" + id).hashCode(), n)
    }
}
