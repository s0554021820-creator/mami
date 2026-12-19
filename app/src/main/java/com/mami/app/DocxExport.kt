package com.mami.app

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// ============================================================
// יצירת קובץ Word (.docx) אמיתי - בלי שום ספרייה חיצונית.
// docx הוא ארכיב ZIP עם קבצי XML בפורמט OOXML (WordprocessingML). אנחנו בונים
// את המבנה המינימלי התקין ביד כך שהקובץ נפתח ב-Word, Google Docs ו-LibreOffice.
// הטקסט מיושר לימין (bidi + rtl) כדי שעברית תיראה נכון.
//
// פורמט התוכן (markdown-lite) ש-Lion מעבירה ב-text:
//   # כותרת ראשית     ## כותרת משנה     ### כותרת קטנה
//   - פריט רשימה (או *)      שורה ריקה = פסקה חדשה      שאר = פסקה רגילה
// ============================================================

private fun dx(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")

private fun runXml(text: String, bold: Boolean, sizeHalfPt: Int): String {
    val rPr = StringBuilder("<w:rPr><w:rtl/>")
    if (bold) rPr.append("<w:b/><w:bCs/>")
    if (sizeHalfPt > 0) rPr.append("<w:sz w:val=\"$sizeHalfPt\"/><w:szCs w:val=\"$sizeHalfPt\"/>")
    rPr.append("</w:rPr>")
    return "<w:r>$rPr<w:t xml:space=\"preserve\">" + dx(text) + "</w:t></w:r>"
}

private fun paraXml(text: String, bold: Boolean, sizeHalfPt: Int, heading: Boolean): String {
    val spacing = if (heading) "<w:spacing w:before=\"200\" w:after=\"120\"/>" else "<w:spacing w:after=\"80\"/>"
    val body = if (text.isBlank()) "" else runXml(text, bold, sizeHalfPt)
    return "<w:p><w:pPr><w:bidi/>$spacing</w:pPr>$body</w:p>"
}

private fun bodyFromContent(content: String): String {
    val sb = StringBuilder()
    val lines = content.replace("\r\n", "\n").split("\n")
    for (raw in lines) {
        val line = raw.trimEnd()
        val t = line.trim()
        when {
            t.isEmpty() -> sb.append(paraXml("", false, 0, false))
            t.startsWith("### ") -> sb.append(paraXml(t.removePrefix("### "), true, 28, true))
            t.startsWith("## ") -> sb.append(paraXml(t.removePrefix("## "), true, 32, true))
            t.startsWith("# ") -> sb.append(paraXml(t.removePrefix("# "), true, 40, true))
            t.startsWith("- ") -> sb.append(paraXml("• " + t.removePrefix("- "), false, 24, false))
            t.startsWith("* ") -> sb.append(paraXml("• " + t.removePrefix("* "), false, 24, false))
            else -> sb.append(paraXml(t, false, 24, false))
        }
    }
    return sb.toString()
}

fun createDocx(context: Context, title: String, content: String): File? {
    return try {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val safe = title.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }
            .trim().ifBlank { "document" }
        val out = File(dir, safe + "_" + System.currentTimeMillis() + ".docx")

        // כותרת מודגשת בראש המסמך, ואז התוכן.
        val heading = if (title.isNotBlank()) paraXml(title, true, 44, true) else ""
        val bodyParas = heading + bodyFromContent(content)

        val contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "</Types>"

        val rootRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
            "</Relationships>"

        val document = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
            "<w:body>" + bodyParas +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
            "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/>" +
            "<w:bidi/></w:sectPr>" +
            "</w:body></w:document>"

        ZipOutputStream(FileOutputStream(out)).use { zip ->
            fun put(name: String, data: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("word/document.xml", document)
        }

        try {
            MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
        } catch (e: Exception) {
        }
        out
    } catch (e: Exception) {
        null
    }
}
