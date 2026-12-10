package com.mami.app

// מנוע חישוב מתמטי בטוח, לא מריץ קוד שרירותי - רק ביטויים חשבוניים.
// תומך ב: + - * / % ^ סוגריים, שברים עשרוניים, מינוס/פלוס חד-איברי,
// פונקציות: sqrt, sin, cos, tan, log, ln, abs, round, floor, ceil
// קבועים: pi, e
object CalcEngine {

    fun tryEval(exprRaw: String): Double? {
        return try {
            val cleaned = exprRaw.replace(",", "").replace("×", "*").replace("÷", "/").trim()
            if (cleaned.isEmpty()) return null
            val p = Parser(cleaned)
            val v = p.parseExpression()
            p.skipWs()
            if (p.pos != p.text.length) null else v
        } catch (e: Exception) {
            null
        }
    }

    fun format(v: Double): String {
        return if (v == v.toLong().toDouble() && kotlin.math.abs(v) < 1e15) {
            v.toLong().toString()
        } else {
            val s = String.format(java.util.Locale.US, "%.6f", v)
            s.trimEnd('0').trimEnd('.')
        }
    }

    private class Parser(val text: String) {
        var pos = 0

        fun skipWs() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun peek(): Char? = if (pos < text.length) text[pos] else null

        fun parseExpression(): Double {
            var v = parseTerm()
            while (true) {
                skipWs()
                when (peek()) {
                    '+' -> { pos++; v += parseTerm() }
                    '-' -> { pos++; v -= parseTerm() }
                    else -> return v
                }
            }
        }

        fun parseTerm(): Double {
            var v = parseUnary()
            while (true) {
                skipWs()
                when (peek()) {
                    '*' -> { pos++; v *= parseUnary() }
                    '/' -> { pos++; val d = parseUnary(); v /= d }
                    '%' -> { pos++; val d = parseUnary(); v %= d }
                    else -> return v
                }
            }
        }

        fun parseUnary(): Double {
            skipWs()
            if (peek() == '-') { pos++; return -parseUnary() }
            if (peek() == '+') { pos++; return parseUnary() }
            return parsePower()
        }

        fun parsePower(): Double {
            val base = parseAtom()
            skipWs()
            if (peek() == '^') {
                pos++
                val exp = parseUnary()
                return Math.pow(base, exp)
            }
            return base
        }

        fun parseAtom(): Double {
            skipWs()
            val c = peek() ?: throw RuntimeException("eof")
            if (c == '(') {
                pos++
                val v = parseExpression()
                skipWs()
                if (peek() != ')') throw RuntimeException("expected )")
                pos++
                return v
            }
            if (c.isLetter()) {
                val start = pos
                while (pos < text.length && text[pos].isLetter()) pos++
                val name = text.substring(start, pos).lowercase(java.util.Locale.US)
                skipWs()
                if (peek() == '(') {
                    pos++
                    val arg = parseExpression()
                    skipWs()
                    if (peek() != ')') throw RuntimeException("expected )")
                    pos++
                    return when (name) {
                        "sqrt" -> Math.sqrt(arg)
                        "sin" -> Math.sin(arg)
                        "cos" -> Math.cos(arg)
                        "tan" -> Math.tan(arg)
                        "log" -> Math.log10(arg)
                        "ln" -> Math.log(arg)
                        "abs" -> Math.abs(arg)
                        "round" -> Math.round(arg).toDouble()
                        "floor" -> Math.floor(arg)
                        "ceil" -> Math.ceil(arg)
                        else -> throw RuntimeException("unknown func")
                    }
                }
                return when (name) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    else -> throw RuntimeException("unknown const")
                }
            }
            if (c.isDigit() || c == '.') {
                val start = pos
                while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
                return text.substring(start, pos).toDouble()
            }
            throw RuntimeException("unexpected char")
        }
    }
}
