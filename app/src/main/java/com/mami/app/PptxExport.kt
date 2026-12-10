package com.mami.app

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// ============================================================
// ייצוא מצגת לקובץ PowerPoint (.pptx) אמיתי - בלי שום ספרייה חיצונית.
// קובץ pptx הוא פשוט ארכיון ZIP עם קבצי XML בפורמט OOXML. אנחנו בונים את
// המבנה המינימלי התקין ביד (סוגי תוכן, יחסים, master, layout, theme, שקפים),
// כך שהקובץ נפתח ב-PowerPoint, ב-Google Slides וב-LibreOffice.
// הטקסט מיושר לימין עם rtl=1 כדי שעברית תיראה נכון.
// ============================================================

private const val PPTX_NS =
    "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
    "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" " +
    "xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""

private fun xml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")

// מייצר קובץ pptx בתיקיית Documents/Mami ומחזיר אותו (או null אם נכשל).
fun exportPresentationToPptx(context: Context, pres: Presentation): File? {
    return try {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val safe = pres.title.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }
            .trim().ifBlank { "presentation" }
        val out = File(dir, safe + "_" + System.currentTimeMillis() + ".pptx")

        ZipOutputStream(FileOutputStream(out)).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val n = pres.slides.size.coerceAtLeast(1)

            // [Content_Types].xml
            val ctOverrides = StringBuilder()
            for (i in 1..n) {
                ctOverrides.append(
                    "<Override PartName=\"/ppt/slides/slide$i.xml\" " +
                    "ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>"
                )
            }
            put("[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>" +
                "<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>" +
                "<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>" +
                "<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>" +
                ctOverrides.toString() +
                "</Types>"
            )

            // _rels/.rels
            put("_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"ppt/presentation.xml\"/>" +
                "</Relationships>"
            )

            // ppt/presentation.xml  (rId1=master, rId2..=slides)
            val sldIds = StringBuilder()
            for (i in 1..n) {
                sldIds.append("<p:sldId id=\"${255 + i}\" r:id=\"rId${i + 1}\"/>")
            }
            put("ppt/presentation.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<p:presentation $PPTX_NS>" +
                "<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst>" +
                "<p:sldIdLst>" + sldIds.toString() + "</p:sldIdLst>" +
                "<p:sldSz cx=\"12192000\" cy=\"6858000\" type=\"screen16x9\"/>" +
                "<p:notesSz cx=\"6858000\" cy=\"9144000\"/>" +
                "</p:presentation>"
            )

            // ppt/_rels/presentation.xml.rels
            val presRels = StringBuilder()
            presRels.append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>")
            for (i in 1..n) {
                presRels.append("<Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide$i.xml\"/>")
            }
            put("ppt/_rels/presentation.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                presRels.toString() + "</Relationships>"
            )

            // ppt/slideMasters/slideMaster1.xml
            put("ppt/slideMasters/slideMaster1.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<p:sldMaster $PPTX_NS>" +
                "<p:cSld><p:spTree>" +
                "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
                "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>" +
                "</p:spTree></p:cSld>" +
                "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>" +
                "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst>" +
                "</p:sldMaster>"
            )
            put("ppt/slideMasters/_rels/slideMaster1.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>" +
                "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"../theme/theme1.xml\"/>" +
                "</Relationships>"
            )

            // ppt/slideLayouts/slideLayout1.xml  (blank)
            put("ppt/slideLayouts/slideLayout1.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<p:sldLayout $PPTX_NS type=\"blank\" preserve=\"1\">" +
                "<p:cSld name=\"Blank\"><p:spTree>" +
                "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
                "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>" +
                "</p:spTree></p:cSld>" +
                "<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>" +
                "</p:sldLayout>"
            )
            put("ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/>" +
                "</Relationships>"
            )

            // ppt/theme/theme1.xml
            put("ppt/theme/theme1.xml", themeXml())

            // ppt/slides/slideN.xml + rels
            for (i in 1..n) {
                val slide = pres.slides.getOrNull(i - 1) ?: SlideItem(pres.title, "")
                put("ppt/slides/slide$i.xml", slideXml(slide))
                put("ppt/slides/_rels/slide$i.xml.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>" +
                    "</Relationships>"
                )
            }
        }

        // לרשום את הקובץ במערכת כדי שאפשר יהיה לשתף/לפתוח אותו
        try {
            MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath),
                arrayOf("application/vnd.openxmlformats-officedocument.presentationml.presentation"), null)
        } catch (e: Exception) {
        }
        out
    } catch (e: Exception) {
        null
    }
}

private fun slideXml(slide: SlideItem): String {
    // כותרת בתיבת טקסט עליונה, ותוכן בתיבה מתחתיה - שתיהן מיושרות לימין (rtl).
    val titleRun =
        "<a:p><a:pPr algn=\"r\" rtl=\"1\"/>" +
        "<a:r><a:rPr lang=\"he-IL\" sz=\"3600\" b=\"1\" dirty=\"0\"/>" +
        "<a:t>" + xml(slide.title) + "</a:t></a:r></a:p>"

    val bodyLines = if (slide.body.isBlank()) listOf("") else slide.body.split("\n")
    val bodyRuns = StringBuilder()
    for (line in bodyLines) {
        bodyRuns.append("<a:p><a:pPr algn=\"r\" rtl=\"1\"/>")
        if (line.isNotBlank()) {
            bodyRuns.append("<a:r><a:rPr lang=\"he-IL\" sz=\"2000\" dirty=\"0\"/><a:t>" + xml(line) + "</a:t></a:r>")
        }
        bodyRuns.append("</a:p>")
    }

    return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<p:sld $PPTX_NS>" +
        "<p:cSld><p:spTree>" +
        "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
        "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>" +
        // כותרת
        "<p:sp>" +
        "<p:nvSpPr><p:cNvPr id=\"2\" name=\"Title\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr/></p:nvSpPr>" +
        "<p:spPr><a:xfrm><a:off x=\"685800\" y=\"381000\"/><a:ext cx=\"10820400\" cy=\"1143000\"/></a:xfrm>" +
        "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr>" +
        "<p:txBody><a:bodyPr wrap=\"square\" rtlCol=\"1\"><a:normAutofit/></a:bodyPr><a:lstStyle/>" +
        titleRun + "</p:txBody></p:sp>" +
        // גוף
        "<p:sp>" +
        "<p:nvSpPr><p:cNvPr id=\"3\" name=\"Body\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr/></p:nvSpPr>" +
        "<p:spPr><a:xfrm><a:off x=\"685800\" y=\"1676400\"/><a:ext cx=\"10820400\" cy=\"4600000\"/></a:xfrm>" +
        "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr>" +
        "<p:txBody><a:bodyPr wrap=\"square\" rtlCol=\"1\"><a:normAutofit/></a:bodyPr><a:lstStyle/>" +
        bodyRuns.toString() + "</p:txBody></p:sp>" +
        "</p:spTree></p:cSld>" +
        "<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>" +
        "</p:sld>"
}

private fun themeXml(): String {
    return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"Mami\">" +
        "<a:themeElements>" +
        "<a:clrScheme name=\"Mami\">" +
        "<a:dk1><a:sysClr val=\"windowText\" lastClr=\"000000\"/></a:dk1>" +
        "<a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1>" +
        "<a:dk2><a:srgbClr val=\"3F4A63\"/></a:dk2>" +
        "<a:lt2><a:srgbClr val=\"EDEDED\"/></a:lt2>" +
        "<a:accent1><a:srgbClr val=\"3F4A63\"/></a:accent1>" +
        "<a:accent2><a:srgbClr val=\"8C7250\"/></a:accent2>" +
        "<a:accent3><a:srgbClr val=\"6F675B\"/></a:accent3>" +
        "<a:accent4><a:srgbClr val=\"4A5A4E\"/></a:accent4>" +
        "<a:accent5><a:srgbClr val=\"5B6680\"/></a:accent5>" +
        "<a:accent6><a:srgbClr val=\"A98E66\"/></a:accent6>" +
        "<a:hlink><a:srgbClr val=\"5B6680\"/></a:hlink>" +
        "<a:folHlink><a:srgbClr val=\"8893A8\"/></a:folHlink>" +
        "</a:clrScheme>" +
        "<a:fontScheme name=\"Mami\">" +
        "<a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont>" +
        "<a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont>" +
        "</a:fontScheme>" +
        "<a:fmtScheme name=\"Mami\">" +
        "<a:fillStyleLst>" +
        "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>" +
        "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>" +
        "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>" +
        "</a:fillStyleLst>" +
        "<a:lnStyleLst>" +
        "<a:ln w=\"6350\" cap=\"flat\" cmpd=\"sng\" algn=\"ctr\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:prstDash val=\"solid\"/></a:ln>" +
        "<a:ln w=\"12700\" cap=\"flat\" cmpd=\"sng\" algn=\"ctr\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:prstDash val=\"solid\"/></a:ln>" +
        "<a:ln w=\"19050\" cap=\"flat\" cmpd=\"sng\" algn=\"ctr\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:prstDash val=\"solid\"/></a:ln>" +
        "</a:lnStyleLst>" +
        "<a:effectStyleLst>" +
        "<a:effectStyle><a:effectLst/></a:effectStyle>" +
        "<a:effectStyle><a:effectLst/></a:effectStyle>" +
        "<a:effectStyle><a:effectLst/></a:effectStyle>" +
        "</a:effectStyleLst>" +
        "<a:bgFillStyleLst>" +
        "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>" +
        "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>" +
        "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>" +
        "</a:bgFillStyleLst>" +
        "</a:fmtScheme>" +
        "</a:themeElements>" +
        "</a:theme>"
}
