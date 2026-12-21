package com.mami.app

import android.os.Environment
import java.io.File

// ============================================================
// ניהול קבצים עמוק: שינוי שם, העתקה, העברה ומחיקה - גם על הרבה קבצים בבת אחת.
// דורש הרשאת "גישה לכל הקבצים" (כבר מתבקשת במאמי). משתמש ב-searchFiles הקיים.
// ============================================================

// תיקיות המדיה של וואטסאפ (רגיל + ביזנס, נתיב חדש תחת Android/media ונתיב ישן).
// החיפוש הרגיל מדלג על Android/, ושמות הקבצים (IMG-...-WA0001.jpg) לא מכילים את
// המילה "וואטסאפ" - לכן בלי זיהוי ייעודי "כל התמונות מוואטסאפ" לא נמצאות לעולם.
private val WA_IMAGE_SUBPATHS = listOf(
    "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images",
    "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Images",
    "WhatsApp/Media/WhatsApp Images",
    "WhatsApp Business/Media/WhatsApp Business Images",
    "Pictures/WhatsApp Images"
)
private val WA_VIDEO_SUBPATHS = listOf(
    "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video",
    "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Video",
    "WhatsApp/Media/WhatsApp Video",
    "WhatsApp Business/Media/WhatsApp Business Video",
    "Pictures/WhatsApp Video"
)
private val WA_IMG_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
private val WA_VID_EXT = setOf("mp4", "3gp", "mkv", "webm", "mov", "avi")

// מחזיר את קבצי המדיה שקיבלת בוואטסאפ (רק הקבצים הישירים בתיקייה - לא תת-התיקייה
// "Sent" של מה ששלחת), ממוינים מהחדש לישן.
fun whatsappMediaFiles(videos: Boolean): List<File> {
    val base = Environment.getExternalStorageDirectory()
    val subs = if (videos) WA_VIDEO_SUBPATHS else WA_IMAGE_SUBPATHS
    val exts = if (videos) WA_VID_EXT else WA_IMG_EXT
    val out = ArrayList<File>()
    for (sp in subs) {
        val dir = File(base, sp)
        if (!dir.isDirectory) continue
        try {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && !f.name.startsWith(".") && f.extension.lowercase() in exts) out.add(f)
            }
        } catch (e: Exception) {}
    }
    return out.sortedByDescending { it.lastModified() }
}

private fun isWhatsappMediaRequest(query: String): Boolean {
    val q = query.lowercase()
    return listOf("וואטסאפ", "ווטסאפ", "וואצאפ", "וואטסאף", "וואסאפ", "whatsapp", "whats app").any { q.contains(it) }
}

private fun wantsVideos(query: String): Boolean {
    val q = query.lowercase()
    return listOf("סרטון", "סרטונים", "וידאו", "וידיאו", "קליפ", "video", "videos", "clip").any { q.contains(it) }
}

// מאתר רשימת קבצים לפעולה: אם מדובר במדיה מוואטסאפ - שולף ישירות מתיקיות וואטסאפ;
// אם ה-query הוא שם תיקייה - כל הקבצים בה; אחרת כל הקבצים ששמם מכיל את ה-query.
fun resolveFilesForOp(query: String): List<File> {
    val q = query.trim()
    if (q.isBlank()) return emptyList()
    if (isWhatsappMediaRequest(q)) {
        val wa = whatsappMediaFiles(wantsVideos(q))
        if (wa.isNotEmpty()) return wa
    }
    val folder = searchFiles(q, true).firstOrNull { it.isDirectory }
    if (folder != null) {
        return folder.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }
    return searchFiles(q, false)
}

private fun resolveDestDir(destName: String, fallbackParent: File?): File {
    val d = destName.trim()
    if (d.isBlank()) return fallbackParent ?: Environment.getExternalStorageDirectory()
    val existing = searchFiles(d, true).firstOrNull { it.isDirectory }
    if (existing != null) return existing
    // לא קיימת - יוצרים תיקייה חדשה בשורש האחסון
    return File(Environment.getExternalStorageDirectory(), d)
}

private fun copyOne(src: File, destDir: File): File? {
    return try {
        if (!destDir.exists()) destDir.mkdirs()
        var target = File(destDir, src.name)
        if (target.exists() && target.absolutePath != src.absolutePath) {
            val ext = if (src.extension.isNotBlank()) "." + src.extension else ""
            target = File(destDir, src.nameWithoutExtension + "_copy" + ext)
        }
        src.inputStream().use { i -> target.outputStream().use { o -> i.copyTo(o) } }
        target
    } catch (e: Exception) {
        null
    }
}

fun renameFileOp(query: String, newName: String): String {
    val src = searchFiles(query, false).firstOrNull() ?: return "לא מצאתי קובץ בשם \"" + query + "\""
    if (newName.isBlank()) return "לא קיבלתי שם חדש"
    val clean = newName.trim().replace("/", "_")
    val finalName = if (!clean.contains(".") && src.extension.isNotBlank()) clean + "." + src.extension else clean
    val target = File(src.parentFile, finalName)
    if (target.exists()) return "כבר קיים קובץ בשם \"" + finalName + "\""
    return if (src.renameTo(target)) "שיניתי את שם הקובץ \"" + src.name + "\" ל-\"" + finalName + "\""
    else "לא הצלחתי לשנות את שם הקובץ"
}

fun copyFilesOp(query: String, destName: String): String {
    val files = resolveFilesForOp(query)
    if (files.isEmpty()) return "לא מצאתי קבצים בשם \"" + query + "\""
    val destDir = resolveDestDir(destName, files.first().parentFile)
    var ok = 0
    for (f in files.take(200)) if (copyOne(f, destDir) != null) ok++
    return "העתקתי " + ok + " קבצים לתיקייה \"" + destDir.name + "\""
}

fun moveFilesOp(query: String, destName: String): String {
    val files = resolveFilesForOp(query)
    if (files.isEmpty()) return "לא מצאתי קבצים בשם \"" + query + "\""
    val destDir = resolveDestDir(destName, files.first().parentFile)
    if (!destDir.exists()) destDir.mkdirs()
    var ok = 0
    for (f in files.take(200)) {
        val target = File(destDir, f.name)
        val moved = (target.absolutePath != f.absolutePath) &&
            (f.renameTo(target) || (copyOne(f, destDir)?.let { f.delete() } == true))
        if (moved) ok++
    }
    return "העברתי " + ok + " קבצים לתיקייה \"" + destDir.name + "\""
}

fun deleteFilesOp(query: String): String {
    val files = resolveFilesForOp(query)
    if (files.isEmpty()) return "לא מצאתי קבצים בשם \"" + query + "\""
    val names = ArrayList<String>()
    var ok = 0
    for (f in files.take(200)) {
        val n = f.name
        if (f.delete()) { ok++; names.add(n) }
    }
    return "מחקתי " + ok + " קבצים" + (if (ok in 1..6) ": " + names.joinToString(", ") else "")
}
