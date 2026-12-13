package com.mami.app

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

// כלים לגרפיקאים ומעצבים

private fun dNums(s: String): List<Double> =
    Regex("\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

// שליפת RGB מטקסט: HEX או שלושה מספרים 0-255
private fun parseRgb(q: String): Triple<Int, Int, Int>? {
    val hex = Regex("#?([0-9a-fA-F]{6})").find(q)?.groupValues?.get(1)
    if (hex != null) {
        return Triple(hex.substring(0, 2).toInt(16), hex.substring(2, 4).toInt(16), hex.substring(4, 6).toInt(16))
    }
    val nums = dNums(q).map { it.toInt() }.filter { it in 0..255 }
    if (nums.size >= 3) return Triple(nums[0], nums[1], nums[2])
    return null
}

// המרת צבע ל-CMYK (לדפוס)
fun cmykConvert(q: String): String {
    val (r, g, b) = parseRgb(q) ?: return "תן לי צבע HEX (כמו #3498db) או RGB. לדוגמה: 'תמירי #FF5733 ל-CMYK'."
    val rf = r / 255.0; val gf = g / 255.0; val bf = b / 255.0
    val k = 1 - maxOf(rf, gf, bf)
    if (k >= 0.9999) return "שחור מלא: C:0% M:0% Y:0% K:100%"
    val c = (1 - rf - k) / (1 - k)
    val m = (1 - gf - k) / (1 - k)
    val y = (1 - bf - k) / (1 - k)
    fun pct(v: Double) = (v * 100).roundToInt()
    return "הצבע RGB($r,$g,$b) ב-CMYK (לדפוס):\nC:${pct(c)}% M:${pct(m)}% Y:${pct(y)}% K:${pct(k)}%"
}

// המרת צבע ל-HSL
fun hslConvert(q: String): String {
    val (r, g, b) = parseRgb(q) ?: return "תן לי צבע HEX או RGB. לדוגמה: 'תמירי #3498db ל-HSL'."
    val rf = r / 255.0; val gf = g / 255.0; val bf = b / 255.0
    val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf)
    val l = (max + min) / 2
    var h = 0.0; var s = 0.0
    if (max != min) {
        val d = max - min
        s = if (l > 0.5) d / (2 - max - min) else d / (max + min)
        h = when (max) {
            rf -> (gf - bf) / d + (if (gf < bf) 6 else 0)
            gf -> (bf - rf) / d + 2
            else -> (rf - gf) / d + 4
        } / 6
    }
    return "הצבע RGB($r,$g,$b) ב-HSL:\nH:${(h * 360).roundToInt()}° S:${(s * 100).roundToInt()}% L:${(l * 100).roundToInt()}%"
}

// צבע משלים (קומפלמנטרי)
fun colorComplement(q: String): String {
    val (r, g, b) = parseRgb(q) ?: return "תן לי צבע HEX. לדוגמה: 'מה הצבע המשלים של #3498db'."
    val cr = 255 - r; val cg = 255 - g; val cb = 255 - b
    val hex = String.format("#%02X%02X%02X", cr, cg, cb)
    return "הצבע המשלים (קומפלמנטרי) של #%02X%02X%02X הוא $hex (RGB $cr,$cg,$cb).".format(r, g, b)
}

// חישוב DPI / גודל הדפסה
fun dpiCalc(q: String): String {
    val nums = dNums(q)
    val l = q.lowercase()
    val dpi = Regex("(\\d+)\\s*dpi").find(l)?.groupValues?.get(1)?.toDoubleOrNull() ?: 300.0
    val others = nums.filter { it != dpi }
    return when {
        l.contains("פיקסל") && (l.contains("ס\"מ") || l.contains("אינץ") || l.contains("גודל")) -> {
            // יש פיקסלים -> חשב גודל הדפסה
            val px = others.firstOrNull() ?: return "תן לי מספר פיקסלים."
            val inches = px / dpi
            "תמונה ברוחב ${px.roundToInt()} פיקסלים ב-${dpi.roundToInt()} DPI:\nמתאימה להדפסה ברוחב ${((inches * 2.54) * 10).roundToInt() / 10.0} ס\"מ (${(inches * 10).roundToInt() / 10.0} אינץ')."
        }
        l.contains("ס\"מ") || l.contains("סמ") || l.contains("אינץ") -> {
            // יש גודל פיזי -> חשב פיקסלים נדרשים
            val size = others.firstOrNull() ?: return "תן לי גודל פיזי."
            val inches = if (l.contains("אינץ")) size else size / 2.54
            "להדפסה ברוחב ${size.roundToInt()} ${if (l.contains("אינץ")) "אינץ'" else "ס\"מ"} ב-${dpi.roundToInt()} DPI:\nצריך תמונה ברוחב ${ceil(inches * dpi).toInt()} פיקסלים."
        }
        else -> "אני יכולה לחשב גודל הדפסה מפיקסלים, או כמה פיקסלים צריך לגודל מסוים. ציין DPI (ברירת מחדל 300), ופיקסלים או ס\"מ."
    }
}

// יחס גובה-רוחב (Aspect Ratio) וחישוב מידות חדשות
fun aspectRatio(q: String): String {
    val nums = dNums(q).map { it }
    if (nums.size < 2) return "תן לי רוחב וגובה. לדוגמה: 'מה יחס הגובה-רוחב של 1920 על 1080'."
    val w = nums[0]; val h = nums[1]
    fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
    val g = gcd(w.toLong(), h.toLong()).coerceAtLeast(1)
    val rw = (w / g).roundToInt(); val rh = (h / g).roundToInt()
    var r = "היחס של ${w.roundToInt()}×${h.roundToInt()} הוא $rw:$rh (${((w / h) * 100).roundToInt() / 100.0}:1)."
    // אם יש מידה שלישית - חשב את החסרה לפי היחס
    if (nums.size >= 3) {
        val newW = nums[2]
        val newH = newW * h / w
        r += "\nלרוחב ${newW.roundToInt()} בשמירת היחס, הגובה יהיה ${newH.roundToInt()}."
    }
    return r
}
