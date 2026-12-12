package com.mami.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import java.io.File
import java.io.FileOutputStream

// ============================================================
// כלי סריקה: פענוח QR/ברקוד מתוך תמונה, והפיכת תמונות למסמך PDF (סורק מסמכים).
// משתמש ב-zxing (כבר תלות בפרויקט ליצירת QR) וב-PdfDocument של אנדרואיד.
// ============================================================

// פענוח קוד QR או ברקוד מתוך תמונה. מחזיר את התוכן, או null אם לא נמצא.
fun decodeQrFromImage(bmp: Bitmap): String? {
    return try {
        val w = bmp.width
        val h = bmp.height
        if (w < 2 || h < 2) return null
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = com.google.zxing.RGBLuminanceSource(w, h, pixels)
        val binary = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))
        val reader = com.google.zxing.MultiFormatReader()
        val hints = mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)
        val result = try {
            reader.decode(binary, hints)
        } catch (e: Exception) {
            // ניסיון שני על תמונה הפוכה (ברקודים בהירים על רקע כהה)
            val inverted = com.google.zxing.BinaryBitmap(
                com.google.zxing.common.HybridBinarizer(source.invert())
            )
            reader.decode(inverted, hints)
        }
        result.text?.trim()?.ifBlank { null }
    } catch (e: Exception) {
        null
    }
}

// יוצר מסמך PDF שבו כל תמונה היא עמוד (סורק מסמכים). מחזיר את קובץ ה-PDF או null.
fun imagesToPdf(images: List<File>, title: String): File? {
    return try {
        if (images.isEmpty()) return null
        val pageW = 1240
        val pageH = 1754
        val margin = 40
        val doc = PdfDocument()
        var pageIndex = 0
        var added = 0
        for (img in images.take(60)) {
            val bmp = try { android.graphics.BitmapFactory.decodeFile(img.absolutePath) } catch (e: Exception) { null }
                ?: continue
            pageIndex++
            val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex).create()
            val page = doc.startPage(info)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val availW = pageW - margin * 2
            val availH = pageH - margin * 2
            val scale = minOf(availW.toFloat() / bmp.width, availH.toFloat() / bmp.height)
            val drawW = (bmp.width * scale).toInt().coerceAtLeast(1)
            val drawH = (bmp.height * scale).toInt().coerceAtLeast(1)
            val left = (pageW - drawW) / 2f
            val top = (pageH - drawH) / 2f
            val dst = android.graphics.RectF(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)
            added++
        }
        if (added == 0) {
            doc.close()
            return null
        }
        val safe = title.ifBlank { "סריקה" }
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
            .trim().take(40).ifBlank { "סריקה" }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val f = File(dir, safe.replace(' ', '_') + "_" + System.currentTimeMillis() + ".pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        if (f.length() < 100) null else f
    } catch (e: Exception) {
        null
    }
}
