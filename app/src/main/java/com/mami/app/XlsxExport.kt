package com.mami.app

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// ============================================================
// יצירת קובץ Excel (.xlsx) אמיתי - בלי שום ספרייה חיצונית.
// xlsx הוא ארכיב ZIP עם קבצי XML בפורמט OOXML (SpreadsheetML). בונים מבנה
// מינימלי תקין ביד כך שהקובץ נפתח ב-Excel, Google Sheets ו-LibreOffice.
// הגיליון מוגדר rightToLeft=1 כדי שעברית תיראה נכון.
//
// פורמט התוכן ש-Lion מעבירה ב-text: כל שורה = שורת טבלה. התאים מופרדים ב-"|"
// (עדיף), או טאב, או פסיק. תא שהוא מספר נשמר כמספר אמיתי (אפשר לחשב עליו).
// ============================================================

private fun sx(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")

private fun colLetter(index0: Int): String {
    var n = index0
    val sb = StringBuilder()
    while (true) {
        val rem = n % 26
        sb.insert(0, ('A' + rem))
        n = n / 26 - 1
        if (n < 0) break
    }
    return sb.toString()
}

private fun parseRows(content: String): List<List<String>> {
    val rows = ArrayList<List<String>>()
    val lines = content.replace("\r\n", "\n").split("\n")
    for (raw in lines) {
        val line = raw.trimEnd()
        if (line.isBlank()) continue
        val sep = when {
            line.contains("|") -> "|"
            line.contains("\t") -> "\t"
            else -> ","
        }
        rows.add(line.split(sep).map { it.trim() })
    }
    return rows
}

private fun xlsxIsNumber(s: String): Boolean {
    if (s.isBlank()) return false
    val t = s.replace(",", "")
    return t.toDoubleOrNull() != null && t.matches(Regex("^-?[0-9]+(\\.[0-9]+)?$"))
}

fun createXlsx(context: Context, title: String, content: String): File? {
    return try {
        val rows = parseRows(content)
        if (rows.isEmpty()) return null

        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val safe = title.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }
            .trim().ifBlank { "sheet" }
        val out = File(dir, safe + "_" + System.currentTimeMillis() + ".xlsx")

        val sheetName = title.filter { it.isLetterOrDigit() || it == ' ' || it == '_' }
            .trim().take(28).ifBlank { "Sheet1" }

        val sheetData = StringBuilder()
        for ((ri, row) in rows.withIndex()) {
            val rNum = ri + 1
            sheetData.append("<row r=\"$rNum\">")
            for ((ci, cellRaw) in row.withIndex()) {
                val ref = colLetter(ci) + rNum
                val cell = cellRaw
                if (xlsxIsNumber(cell)) {
                    sheetData.append("<c r=\"$ref\"><v>" + cell.replace(",", "") + "</v></c>")
                } else {
                    // כותרות (שורה ראשונה) מודגשות בעזרת style s=1
                    val style = if (ri == 0) " s=\"1\"" else ""
                    sheetData.append("<c r=\"$ref\"$style t=\"inlineStr\"><is><t xml:space=\"preserve\">" + sx(cell) + "</t></is></c>")
                }
            }
            sheetData.append("</row>")
        }

        val contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
            "</Types>"

        val rootRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"

        val workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets><sheet name=\"" + sx(sheetName) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"

        val workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
            "</Relationships>"

        // סגנונות: ברירת מחדל (s=0) ומודגש (s=1) לכותרות.
        val styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
            "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
            "<fills count=\"1\"><fill><patternFill patternType=\"none\"/></fill></fills>" +
            "<borders count=\"1\"><border/></borders>" +
            "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
            "<cellXfs count=\"2\">" +
            "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
            "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
            "</cellXfs></styleSheet>"

        val sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews>" +
            "<sheetData>" + sheetData.toString() + "</sheetData></worksheet>"

        ZipOutputStream(FileOutputStream(out)).use { zip ->
            fun put(name: String, data: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("xl/workbook.xml", workbook)
            put("xl/_rels/workbook.xml.rels", workbookRels)
            put("xl/styles.xml", styles)
            put("xl/worksheets/sheet1.xml", sheet)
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
