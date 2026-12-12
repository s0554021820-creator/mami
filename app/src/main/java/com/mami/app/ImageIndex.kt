package com.mami.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Environment
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

const val VISION_MODEL = "qwen/qwen3.8-27b"

data class PhotoEntry(val path: String, val mtime: Long, val desc: String)

fun mediaRoots(): List<File> {
    val base = Environment.getExternalStorageDirectory()
    return listOf(
        File(base, "DCIM/Camera"),
        File(base, "Pictures"),
        File(base, "Movies"),
        File(base, "DCIM")
    ).distinct()
}

fun isIndexableMedia(f: File): Boolean {
    val ext = f.extension.lowercase()
    return ext in setOf("jpg", "jpeg", "png", "webp") || ext in setOf("mp4", "3gp", "mkv", "webm")
}

fun loadPhotoIndex(context: Context): MutableMap<String, PhotoEntry> {
    val out = LinkedHashMap<String, PhotoEntry>()
    return try {
        val f = File(context.filesDir, "photo_index.json")
        if (!f.exists()) return out
        val arr = JSONArray(f.readText())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val p = o.getString("path")
            out[p] = PhotoEntry(p, o.optLong("mtime", 0L), o.optString("desc", ""))
        }
        out
    } catch (e: Exception) {
        out
    }
}

fun savePhotoIndex(context: Context, map: Map<String, PhotoEntry>) {
    try {
        val arr = JSONArray()
        for (e in map.values) {
            arr.put(JSONObject().put("path", e.path).put("mtime", e.mtime).put("desc", e.desc))
        }
        File(context.filesDir, "photo_index.json").writeText(arr.toString())
    } catch (e: Exception) {
    }
}

fun bitmapToBase64Jpeg(bmp: Bitmap, quality: Int = 70): String {
    val bos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos)
    return android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)
}

fun frameOfVideo(file: File): Bitmap? {
    return try {
        val mmr = MediaMetadataRetriever()
        mmr.setDataSource(file.absolutePath)
        val b = mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        mmr.release()
        b
    } catch (e: Exception) {
        null
    }
}

fun describeImage(key: String, bmp: Bitmap): String? {
    val k = key.ifBlank { BuildConfig.GROQ_API_KEY }
    if (k.isBlank()) return null
    val small = if (bmp.width > 768 || bmp.height > 768) {
        val scale = 768f / maxOf(bmp.width, bmp.height)
        Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
    } else {
        bmp
    }
    val b64 = bitmapToBase64Jpeg(small)
    val content = JSONArray()
        .put(JSONObject().put("type", "text").put("text", "תאר בעברית, במשפט אחד קצר, מה רואים בתמונה הזו: אנשים, חיות, חפצים, מקום, אירוע. בלי לנחש שמות."))
        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
    val messages = JSONArray().put(JSONObject().put("role", "user").put("content", content))
    val conn = URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $k")
        conn.doOutput = true
        val body = JSONObject().put("model", VISION_MODEL).put("messages", messages)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(text).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "").trim().ifEmpty { null }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

// שאלה חופשית על תמונה (למשל "מה הצמח הזה?", "איזו חיה זו?", "כמה קלוריות במנה הזו?").
fun askAboutImage(key: String, bmp: Bitmap, question: String): String? {
    val k = key.ifBlank { BuildConfig.GROQ_API_KEY }
    if (k.isBlank()) return null
    val small = if (bmp.width > 768 || bmp.height > 768) {
        val scale = 768f / maxOf(bmp.width, bmp.height)
        Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
    } else {
        bmp
    }
    val b64 = bitmapToBase64Jpeg(small)
    val q = question.ifBlank { "מה רואים בתמונה הזו? תאר והסבר בעברית." }
    val content = JSONArray()
        .put(JSONObject().put("type", "text").put("text", q + " ענה בעברית, בקצרה וברור."))
        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
    val messages = JSONArray().put(JSONObject().put("role", "user").put("content", content))
    val conn = URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $k")
        conn.doOutput = true
        val body = JSONObject().put("model", VISION_MODEL).put("messages", messages)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(text).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "").trim().ifEmpty { null }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

fun extractTextFromImage(key: String, bmp: Bitmap): String? {
    val k = key.ifBlank { BuildConfig.GROQ_API_KEY }
    if (k.isBlank()) return null
    val small = if (bmp.width > 1280 || bmp.height > 1280) {
        val scale = 1280f / maxOf(bmp.width, bmp.height)
        Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
    } else {
        bmp
    }
    val b64 = bitmapToBase64Jpeg(small, 85)
    val prompt = "קרא בעיון את כל הטקסט שמופיע בתמונה הזו, כולל כתובות אתרים וקישורים (URL). " +
        "תמלל אותו מדויק, אות באות, בלי לתרגם ובלי לשנות שום דבר. " +
        "אם יש קישור אחד ברור, תן אותו קודם בשורה נפרדת. אם אין בתמונה שום טקסט קריא, כתוב בדיוק את המשפט: אין טקסט בתמונה."
    val content = JSONArray()
        .put(JSONObject().put("type", "text").put("text", prompt))
        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
    val messages = JSONArray().put(JSONObject().put("role", "user").put("content", content))
    val conn = URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $k")
        conn.doOutput = true
        val body = JSONObject().put("model", VISION_MODEL).put("messages", messages)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) return null
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(text).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "").trim().ifEmpty { null }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

fun buildPhotoIndex(context: Context, key: String, limit: Int = 25): Int {
    val index = loadPhotoIndex(context)
    var done = 0
    for (dir in mediaRoots()) {
        val files = dir.listFiles()?.filter { isIndexableMedia(it) } ?: continue
        for (f in files.sortedByDescending { it.lastModified() }) {
            if (done >= limit) return done
            val existing = index[f.absolutePath]
            if (existing != null && existing.mtime == f.lastModified()) continue
            val bmp = if (f.extension.lowercase() in setOf("mp4", "3gp", "mkv", "webm")) {
                frameOfVideo(f)
            } else {
                loadBitmap(f, 900)
            }
            if (bmp == null) continue
            val desc = describeImage(key, bmp) ?: continue
            index[f.absolutePath] = PhotoEntry(f.absolutePath, f.lastModified(), desc)
            done++
        }
    }
    if (done > 0) savePhotoIndex(context, index)
    return done
}

fun searchPhotoIndex(context: Context, query: String): List<Pair<File, String>> {
    val q = query.trim().lowercase().split(" ").filter { it.length > 1 }
    if (q.isEmpty()) return emptyList()
    val index = loadPhotoIndex(context)
    val out = ArrayList<Pair<File, String>>()
    for (e in index.values) {
        val low = e.desc.lowercase()
        if (q.any { low.contains(it) }) {
            val f = File(e.path)
            if (f.exists()) out.add(Pair(f, e.desc))
        }
    }
    return out.take(10)
}
