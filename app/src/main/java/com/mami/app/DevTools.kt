package com.mami.app

import java.security.MessageDigest

// כלים טכניים/טקסט אופליין: Base64, hash, קידוד URL, המרת צבע,
// צופן קיסר, טקסט<->בינארי, יצירת מזהה (UUID).

fun base64Tool(payload: String, decode: Boolean): String {
    val t = payload.trim()
    if (t.isEmpty()) return "מה להמיר?"
    return try {
        if (decode) {
            val bytes = android.util.Base64.decode(t, android.util.Base64.DEFAULT)
            "פענוח Base64: " + String(bytes, Charsets.UTF_8)
        } else {
            "Base64: " + android.util.Base64.encodeToString(t.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        }
    } catch (e: Exception) {
        "לא הצלחתי להמיר (ייתכן ש-Base64 לא תקין)."
    }
}

fun hashTool(payload: String, algoRaw: String): String {
    val t = payload
    if (t.isBlank()) return "מה לגבב (hash)?"
    val algo = when {
        algoRaw.contains("1") -> "SHA-1"
        algoRaw.contains("md5", true) -> "MD5"
        algoRaw.contains("256") -> "SHA-256"
        else -> "SHA-256"
    }
    return try {
        val md = MessageDigest.getInstance(algo)
        val digest = md.digest(t.toByteArray(Charsets.UTF_8))
        algo + ": " + digest.joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        "לא הצלחתי לחשב hash."
    }
}

fun urlTool(payload: String, decode: Boolean): String {
    val t = payload.trim()
    if (t.isEmpty()) return "מה לקודד/לפענח?"
    return try {
        if (decode) "פענוח URL: " + java.net.URLDecoder.decode(t, "UTF-8")
        else "קידוד URL: " + java.net.URLEncoder.encode(t, "UTF-8")
    } catch (e: Exception) {
        "לא הצלחתי להמיר את הכתובת."
    }
}

// המרת צבע: HEX <-> RGB.
fun colorConvert(query: String): String {
    val q = query.trim()
    val hex = Regex("#?([0-9a-fA-F]{6})").find(q)?.groupValues?.get(1)
    val nums = Regex("\\d{1,3}").findAll(q).map { it.value.toInt() }.toList()
    return when {
        hex != null && !q.contains("rgb", true) && nums.count { it in 0..255 } < 3 -> {
            val r = hex.substring(0, 2).toInt(16)
            val g = hex.substring(2, 4).toInt(16)
            val b = hex.substring(4, 6).toInt(16)
            "#" + hex.uppercase() + " = rgb($r, $g, $b)"
        }
        nums.size >= 3 -> {
            val (r, g, b) = Triple(nums[0].coerceIn(0, 255), nums[1].coerceIn(0, 255), nums[2].coerceIn(0, 255))
            "rgb($r, $g, $b) = " + String.format("#%02X%02X%02X", r, g, b)
        }
        else -> "תני צבע ב-HEX (למשל #3366FF) או ב-RGB (למשל 51 102 255)."
    }
}

// צופן קיסר / ROT13 על אותיות לטיניות. query מכיל את ההיסט אם צוין (ברירת מחדל 13).
fun caesarTool(text: String, query: String): String {
    val t = text.ifBlank { query }
    if (t.isBlank()) return "מה להצפין?"
    val shift = (Regex("-?\\d+").find(query)?.value?.toIntOrNull() ?: 13).mod(26)
    val out = t.map { c ->
        when (c) {
            in 'a'..'z' -> 'a' + ((c - 'a' + shift) % 26)
            in 'A'..'Z' -> 'A' + ((c - 'A' + shift) % 26)
            else -> c
        }
    }.joinToString("")
    return "צופן (היסט $shift): " + out
}

fun binaryTextTool(payload: String, decode: Boolean): String {
    val t = payload.trim()
    if (t.isEmpty()) return "מה להמיר?"
    val looksBinary = t.all { it == '0' || it == '1' || it == ' ' } && t.any { it == '0' || it == '1' }
    return try {
        if (decode || looksBinary) {
            val chars = t.split(Regex("\\s+")).filter { it.isNotBlank() }
                .map { it.toInt(2).toChar() }.joinToString("")
            "טקסט: " + chars
        } else {
            "בינארי: " + t.map { it.code.toString(2).padStart(8, '0') }.joinToString(" ")
        }
    } catch (e: Exception) {
        "לא הצלחתי להמיר."
    }
}

fun uuidTool(): String = "מזהה ייחודי: " + java.util.UUID.randomUUID().toString()
