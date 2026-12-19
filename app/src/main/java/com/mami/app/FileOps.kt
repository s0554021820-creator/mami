package com.mami.app

import android.os.Environment
import java.io.File

// ============================================================
// ניהול קבצים עמוק: שינוי שם, העתקה, העברה ומחיקה - גם על הרבה קבצים בבת אחת.
// דורש הרשאת "גישה לכל הקבצים" (כבר מתבקשת ב-Lion). משתמש ב-searchFiles הקיים.
// ============================================================

// מאתר רשימת קבצים לפעולה: אם ה-query הוא שם תיקייה - כל הקבצים בה; אחרת כל הקבצים
// ששמם מכיל את ה-query (לפעולות על הרבה קבצים בבת אחת).
fun resolveFilesForOp(query: String): List<File> {
    val q = query.trim()
    if (q.isBlank()) return emptyList()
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
