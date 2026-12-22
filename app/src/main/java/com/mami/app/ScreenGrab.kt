package com.mami.app

import android.app.assist.AssistStructure
import android.graphics.Bitmap
import android.text.InputType
import android.util.Base64
import android.view.View
import java.io.ByteArrayOutputStream

// ============================================================
// מה שהיה על המסך ברגע שקראו למאמי. אנדרואיד מוסר לעוזרת ברירת המחדל את טקסט המסך
// וצילום שלו - בלי נגישות, ובכל גרסת אנדרואיד שמאמי תומכת בה. הכול נשאר בזיכרון
// בלבד, נמחק כשהחלונית נסגרת, ונשלח ל-AI רק אם המשתמש ביקש פעולה על המסך.
// ============================================================
object ScreenGrab {
    @Volatile var text: String = ""
        private set
    @Volatile var imageB64: String? = null
        private set

    fun clear() { text = ""; imageB64 = null }

    fun setText(s: String) { text = s; qa("text chars=${s.length} lines=${s.lines().size}", s) }

    fun setImage(b: Bitmap) {
        imageB64 = try { encodeJpeg(b) } catch (e: Throwable) { null }
        qa("image ${b.width}x${b.height} encoded=${imageB64?.length ?: 0}", "")
    }

    // רק בבנייה של הבדיקות האוטומטיות (מספר בנייה 0): כותב ליומן כמה מהמסך נקלט, כדי
    // שהבדיקה תשווה למה שבאמת היה על המסך. בגרסה שמותקנת אצל משתמשים זה לא קורה.
    private fun qa(summary: String, body: String) {
        if (BuildConfig.BUILD_NUMBER != 0) return
        android.util.Log.i("MAMI_QA", summary)
        body.lines().take(400).forEach { android.util.Log.i("MAMI_QA_TEXT", it) }
    }

    fun encodeJpeg(src: Bitmap, maxDim: Int = 1400): String {
        val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        val k = minOf(1f, maxDim.toFloat() / maxOf(soft.width, soft.height))
        val out = ByteArrayOutputStream()
        val scaled = if (k < 1f) Bitmap.createScaledBitmap(soft, (soft.width * k).toInt(), (soft.height * k).toInt(), true) else soft
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // דפי אינטרנט מוסרים את כל הכתבה, לא רק את מה שגלוי. 40 אלף תווים מספיקים לכתבה ארוכה.
    fun readStructure(st: AssistStructure, limit: Int = 40000): String {
        val lines = ArrayList<String>()
        var total = 0
        fun visit(n: AssistStructure.ViewNode, depth: Int) {
            if (total >= limit || depth > 80 || n.visibility != View.VISIBLE || n.isAssistBlocked) return
            if (!isPassword(n.inputType)) {
                val t = (n.text?.toString()?.trim().orEmpty()).ifBlank { n.contentDescription?.toString()?.trim().orEmpty() }
                if (t.isNotBlank() && t != lines.lastOrNull()) { lines.add(t); total += t.length + 1 }
            }
            for (i in 0 until n.childCount) n.getChildAt(i)?.let { visit(it, depth + 1) }
        }
        for (i in 0 until st.windowNodeCount) st.getWindowNodeAt(i)?.rootViewNode?.let { visit(it, 0) }
        return lines.joinToString("\n").take(limit)
    }

    private fun isPassword(type: Int): Boolean {
        val v = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> v == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
}

// לאיזו שפה לתרגם דף: לשפה של מאמי, ואם הדף כבר כתוב בה - לאנגלית (או לעברית).
fun translateTarget(pageText: String, mamiLang: String): String {
    var he = 0; var latin = 0; var ar = 0; var ru = 0
    for (c in pageText) when (c) {
        in '\u05D0'..'\u05EA' -> he++
        in 'a'..'z', in 'A'..'Z' -> latin++
        in '\u0621'..'\u064A' -> ar++
        in '\u0400'..'\u04FF' -> ru++
        else -> {}
    }
    val top = maxOf(he, latin, ar, ru)
    if (top == 0) return mamiLang
    val page = when (top) { he -> "he"; ar -> "ar"; ru -> "ru"; else -> "en" }
    return if (page != mamiLang) mamiLang else if (mamiLang == "en") "he" else "en"
}
