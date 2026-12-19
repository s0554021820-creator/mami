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
// 4. אחרי הפעלה מחדש של המכשיר, Lion רושמת מחדש את כל התזכורות (BootReceiver).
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

// המיקום הנוכחי ככתובת קריאה, או null. חוסם (לקרוא מ-thread רקע). דורש הרשאת מיקום.
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
// מחזיר את הקואורדינטות הנוכחיות (lat,lng) מהמיקום האחרון הידוע, או null.
fun currentLatLng(context: Context): Pair<Double, Double>? {
    if (!hasLocationPermission(context)) return null
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } }
            .maxByOrNull { it.time } ?: return null
        Pair(loc.latitude, loc.longitude)
    } catch (e: Exception) {
        null
    }
}

fun currentAddress(context: Context): String? {
    if (!hasLocationPermission(context)) return null
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        // ניסיון ראשון: מיקום אחרון ידוע מכל ספק זמין
        var loc = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } }
            .maxByOrNull { it.time }
        // אם אין - בקשת עדכון בודד עם המתנה קצרה
        if (loc == null) {
            val latch = java.util.concurrent.CountDownLatch(1)
            val holder = arrayOfNulls<android.location.Location>(1)
            val listener = object : android.location.LocationListener {
                override fun onLocationChanged(l: android.location.Location) {
                    holder[0] = l
                    latch.countDown()
                }
                override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER
            else LocationManager.GPS_PROVIDER
            try {
                lm.requestSingleUpdate(provider, listener, android.os.Looper.getMainLooper())
                latch.await(6, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: Exception) {
            }
            loc = holder[0]
        }
        if (loc == null) return null
        val geo = Geocoder(context, Locale.getDefault())
        val res = geo.getFromLocation(loc.latitude, loc.longitude, 1)
        val a = res?.firstOrNull()
        if (a != null) {
            val parts = ArrayList<String>()
            if (!a.thoroughfare.isNullOrBlank()) parts.add(a.thoroughfare + (if (!a.subThoroughfare.isNullOrBlank()) " " + a.subThoroughfare else ""))
            if (!a.locality.isNullOrBlank()) parts.add(a.locality)
            if (!a.countryName.isNullOrBlank()) parts.add(a.countryName)
            if (parts.isNotEmpty()) parts.joinToString(", ") else (a.getAddressLine(0) ?: (loc.latitude.toString() + ", " + loc.longitude))
        } else {
            loc.latitude.toString() + ", " + loc.longitude
        }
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
            .setContentTitle("תזכורת מיקום מ-Lion")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        nm.notify(("loc" + id).hashCode(), n)
    }
}
