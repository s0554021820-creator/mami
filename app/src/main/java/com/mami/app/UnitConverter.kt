package com.mami.app

import java.util.Locale

// המרת יחידות מקומית (ללא רשת) - אורך, משקל, נפח וטמפרטורה.
// הטמעה best-effort: מזהה מספר ושתי יחידות מתוך טקסט חופשי בעברית/אנגלית.
object UnitConverter {

    private data class LinearUnit(val category: String, val toBase: Double)

    // כל הכינויים כתובים ללא מרכאות כפולות בתוך המחרוזת, כדי למנוע בעיות escaping.
    private val UNITS: Map<String, LinearUnit> = mapOf(
        "מטרים" to LinearUnit("length", 1.0),
        "מטר" to LinearUnit("length", 1.0),
        "meters" to LinearUnit("length", 1.0),
        "meter" to LinearUnit("length", 1.0),
        "קילומטר" to LinearUnit("length", 1000.0),
        "קילומטרים" to LinearUnit("length", 1000.0),
        "קמ" to LinearUnit("length", 1000.0),
        "km" to LinearUnit("length", 1000.0),
        "kilometers" to LinearUnit("length", 1000.0),
        "סנטימטר" to LinearUnit("length", 0.01),
        "סנטימטרים" to LinearUnit("length", 0.01),
        "סמ" to LinearUnit("length", 0.01),
        "cm" to LinearUnit("length", 0.01),
        "centimeters" to LinearUnit("length", 0.01),
        "מילימטר" to LinearUnit("length", 0.001),
        "מילימטרים" to LinearUnit("length", 0.001),
        "ממ" to LinearUnit("length", 0.001),
        "mm" to LinearUnit("length", 0.001),
        "מייל" to LinearUnit("length", 1609.344),
        "מיילים" to LinearUnit("length", 1609.344),
        "miles" to LinearUnit("length", 1609.344),
        "mile" to LinearUnit("length", 1609.344),
        "רגל" to LinearUnit("length", 0.3048),
        "feet" to LinearUnit("length", 0.3048),
        "ft" to LinearUnit("length", 0.3048),
        "אינץ" to LinearUnit("length", 0.0254),
        "inch" to LinearUnit("length", 0.0254),
        "inches" to LinearUnit("length", 0.0254),
        "יארד" to LinearUnit("length", 0.9144),
        "yard" to LinearUnit("length", 0.9144),
        "yards" to LinearUnit("length", 0.9144),

        "קילוגרם" to LinearUnit("weight", 1.0),
        "קילוגרמים" to LinearUnit("weight", 1.0),
        "קילו" to LinearUnit("weight", 1.0),
        "קג" to LinearUnit("weight", 1.0),
        "kg" to LinearUnit("weight", 1.0),
        "kilograms" to LinearUnit("weight", 1.0),
        "גרם" to LinearUnit("weight", 0.001),
        "גרמים" to LinearUnit("weight", 0.001),
        "gram" to LinearUnit("weight", 0.001),
        "grams" to LinearUnit("weight", 0.001),
        "פאונד" to LinearUnit("weight", 0.453592),
        "פאונדים" to LinearUnit("weight", 0.453592),
        "pound" to LinearUnit("weight", 0.453592),
        "pounds" to LinearUnit("weight", 0.453592),
        "lbs" to LinearUnit("weight", 0.453592),
        "lb" to LinearUnit("weight", 0.453592),
        "אונקיה" to LinearUnit("weight", 0.0283495),
        "אונקיות" to LinearUnit("weight", 0.0283495),
        "ounce" to LinearUnit("weight", 0.0283495),
        "ounces" to LinearUnit("weight", 0.0283495),
        "oz" to LinearUnit("weight", 0.0283495),
        "טון" to LinearUnit("weight", 1000.0),
        "tonne" to LinearUnit("weight", 1000.0),
        "ton" to LinearUnit("weight", 1000.0),

        "ליטר" to LinearUnit("volume", 1.0),
        "ליטרים" to LinearUnit("volume", 1.0),
        "liter" to LinearUnit("volume", 1.0),
        "liters" to LinearUnit("volume", 1.0),
        "litre" to LinearUnit("volume", 1.0),
        "מיליליטר" to LinearUnit("volume", 0.001),
        "מל" to LinearUnit("volume", 0.001),
        "ml" to LinearUnit("volume", 0.001),
        "גלון" to LinearUnit("volume", 3.78541),
        "גלונים" to LinearUnit("volume", 3.78541),
        "gallon" to LinearUnit("volume", 3.78541),
        "gallons" to LinearUnit("volume", 3.78541)
    )

    private val TEMP_WORDS: Map<String, String> = mapOf(
        "צלזיוס" to "C",
        "celsius" to "C",
        "פרנהייט" to "F",
        "fahrenheit" to "F",
        "קלווין" to "K",
        "kelvin" to "K"
    )

    private fun toCelsius(v: Double, unit: String): Double = when (unit) {
        "C" -> v
        "F" -> (v - 32.0) * 5.0 / 9.0
        "K" -> v - 273.15
        else -> v
    }

    private fun fromCelsius(v: Double, unit: String): Double = when (unit) {
        "C" -> v
        "F" -> v * 9.0 / 5.0 + 32.0
        "K" -> v + 273.15
        else -> v
    }

    private fun fmt(v: Double): String {
        val r = Math.round(v * 1000.0) / 1000.0
        return if (r == r.toLong().toDouble()) r.toLong().toString()
        else String.format(Locale.US, "%.3f", r).trimEnd('0').trimEnd('.')
    }

    fun convert(query: String): String? {
        val q = query.trim()
        val numMatch = Regex("-?[0-9]+([.,][0-9]+)?").find(q) ?: return null
        val amount = numMatch.value.replace(",", ".").toDoubleOrNull() ?: return null
        val lower = q.lowercase(Locale.US)

        val tempFound = ArrayList<String>()
        for ((word, code) in TEMP_WORDS.entries.sortedByDescending { it.key.length }) {
            if (lower.contains(word.lowercase(Locale.US)) && code !in tempFound) {
                tempFound.add(code)
            }
        }
        if (tempFound.size >= 2) {
            val celsius = toCelsius(amount, tempFound[0])
            val result = fromCelsius(celsius, tempFound[1])
            return fmt(amount) + " מעלות " + tempFound[0] + " = " + fmt(result) + " מעלות " + tempFound[1]
        }

        val found = ArrayList<Pair<String, LinearUnit>>()
        for ((word, u) in UNITS.entries.sortedByDescending { it.key.length }) {
            if (lower.contains(word.lowercase(Locale.US))) {
                if (found.none { it.second.category == u.category && it.first == word }) {
                    found.add(Pair(word, u))
                }
            }
        }
        val distinctCategories = found.map { it.second.category }.distinct()
        if (found.size < 2 || distinctCategories.size != 1) return null
        val from = found[0].second
        val to = found[1].second
        val base = amount * from.toBase
        val result = base / to.toBase
        return fmt(amount) + " " + found[0].first + " = " + fmt(result) + " " + found[1].first
    }
}
