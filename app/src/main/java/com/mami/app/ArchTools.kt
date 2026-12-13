package com.mami.app

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.ceil
import kotlin.math.roundToInt

// כלים לאדריכלים, מהנדסים ואנשי בנייה

private fun aNums(s: String): List<Double> =
    Regex("\\d+(?:[.,]\\d+)?").findAll(s).map { it.value.replace(",", ".").toDouble() }.toList()

private fun aFmt(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else BigDecimal(d).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

// המרת קנה מידה אדריכלי (1:50, 1:100 וכו')
fun scaleConvert(q: String): String {
    val scaleMatch = Regex("1\\s*[:/]\\s*(\\d+)").find(q)
    val scale = scaleMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: return "תגיד לי קנה מידה (למשל 1:100) ואורך. לדוגמה: 'בקנה מידה 1:50 כמה 4 מטר'."
    // האורך הוא המספר שאינו חלק מקנה המידה
    val nums = aNums(q.replace(scaleMatch.value, ""))
    val len = nums.firstOrNull() ?: return "תגיד לי גם אורך להמרה."
    val l = q.lowercase()
    return if (l.contains("ס\"מ") || l.contains("סמ") || l.contains("מילימ") || l.contains("על הדף") || l.contains("בשרטוט") || l.contains("בתוכנית")) {
        // מידה בשרטוט -> מידה אמיתית
        val realCm = len * scale
        "בקנה מידה 1:${aFmt(scale)}, ${aFmt(len)} ס\"מ בשרטוט = ${aFmt(realCm / 100)} מטר במציאות."
    } else {
        // מידה אמיתית (מטר) -> מידה בשרטוט
        val drawCm = len * 100 / scale
        "בקנה מידה 1:${aFmt(scale)}, ${aFmt(len)} מטר במציאות = ${aFmt(drawCm)} ס\"מ בשרטוט (${aFmt(drawCm * 10)} מ\"מ)."
    }
}

// חישוב כמות בטון ליציקה (אורך × רוחב × עובי)
fun concreteCalc(q: String): String {
    val nums = aNums(q)
    if (nums.size < 3) return "צריך אורך, רוחב ועובי במטרים. לדוגמה: 'בטון ליציקה 5 על 4 בעובי 0.2'."
    val (l, w, t) = listOf(nums[0], nums[1], nums[2])
    val volume = l * w * t
    val withWaste = volume * 1.05
    return "יציקת בטון ${aFmt(l)}×${aFmt(w)} בעובי ${aFmt(t)} מ':\nנפח: ${aFmt((volume * 100).roundToInt() / 100.0)} מ\"ק\nעם 5% פחת מומלץ להזמין: ${aFmt((withWaste * 100).roundToInt() / 100.0)} מ\"ק"
}

// חישוב כמות צבע לקירות
fun paintCalc(q: String): String {
    val nums = aNums(q)
    if (nums.isEmpty()) return "תגיד לי את שטח הקירות במ\"ר (או אורך וגובה). לדוגמה: 'כמה צבע ל-40 מטר מרובע'."
    // אם יש 2 מספרים ושניהם קטנים - אולי אורך×גובה
    val area = if (nums.size >= 2 && nums[0] < 30 && nums[1] < 10) nums[0] * nums[1] else nums[0]
    val coats = aNums(q).firstOrNull { it in 1.0..4.0 && it != area }?.takeIf { q.contains("שכב") }?.toInt() ?: 2
    val coverage = 10.0 // מ"ר לליטר לשכבה
    val liters = area * coats / coverage
    return "לשטח ${aFmt(area)} מ\"ר ב-$coats שכבות:\nצריך בערך ${aFmt((liters * 10).roundToInt() / 10.0)} ליטר צבע (כיסוי ~10 מ\"ר/ליטר לשכבה)."
}

// חישוב כמות אריחים לרצפה
fun tilesCalc(q: String): String {
    val nums = aNums(q)
    if (nums.isEmpty()) return "תגיד לי את שטח הרצפה במ\"ר וגודל אריח. לדוגמה: 'כמה אריחים 60 על 60 לחדר 20 מטר'."
    val l = q.lowercase()
    // גודל אריח בס"מ (מספרים כמו 30,60,45,20)
    val tileNums = nums.filter { it in 10.0..120.0 }
    var floorArea = nums.firstOrNull { it > 5 && it !in tileNums } ?: nums.maxOrNull() ?: 1.0
    // אם צוין אורך×רוחב חדר
    var tileAreaM = 0.36 // ברירת מחדל 60x60
    if (tileNums.size >= 2) tileAreaM = (tileNums[0] / 100) * (tileNums[1] / 100)
    else if (tileNums.size == 1) tileAreaM = (tileNums[0] / 100) * (tileNums[0] / 100)
    if (l.contains("על") && nums.size >= 3) {
        // "חדר 5 על 4" + אריח
        floorArea = nums[0] * nums[1]
    }
    val count = ceil(floorArea / tileAreaM * 1.1).toInt() // 10% פחת
    return "לרצפה ${aFmt(floorArea)} מ\"ר עם אריח ${aFmt(sqrtArea(tileAreaM))}:\nצריך בערך $count אריחים (כולל 10% פחת)."
}

private fun sqrtArea(areaM: Double): String {
    val cm = Math.sqrt(areaM) * 100
    return "${cm.roundToInt()}×${cm.roundToInt()} ס\"מ"
}

// חישוב מדרגות לפי גובה קומה
fun stairsCalc(q: String): String {
    val nums = aNums(q)
    val height = nums.firstOrNull() ?: return "תגיד לי את גובה הקומה (במטרים או ס\"מ). לדוגמה: 'כמה מדרגות לגובה 3 מטר'."
    val heightCm = if (height < 10) height * 100 else height
    // גובה רום אידיאלי ~17 ס"מ
    val risers = (heightCm / 17).roundToInt().coerceAtLeast(1)
    val riserHeight = heightCm / risers
    val tread = 63 - 2 * riserHeight // נוסחת בלונדל: 2R+T=63
    return "לגובה קומה ${aFmt(heightCm)} ס\"מ:\nמספר רומים (מדרגות): $risers\nגובה כל רום: ${aFmt((riserHeight * 10).roundToInt() / 10.0)} ס\"מ\nעומק שלח מומלץ: ${aFmt((tread * 10).roundToInt() / 10.0)} ס\"מ (לפי נוסחת בלונדל 2R+T=63)."
}
