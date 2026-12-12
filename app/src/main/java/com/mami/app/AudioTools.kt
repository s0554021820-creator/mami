package com.mami.app

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// תמלול אודיו לטקסט באמצעות מודל Whisper החזק של Groq (whisper-large-v3).
// שולח את קובץ השמע ב-multipart/form-data ומחזיר את הטקסט המתומלל.
fun transcribeAudio(file: File, key: String, language: String = ""): String? {
    val k = key.ifBlank { BuildConfig.GROQ_API_KEY }
    if (k.isBlank() || !file.exists() || file.length() < 100) return null
    // מגבלת Groq: עד 100MB לקובץ.
    if (file.length() > 95_000_000L) return null
    return try {
        val boundary = "----mami" + System.currentTimeMillis()
        val conn = URL("https://api.groq.com/openai/v1/audio/transcriptions")
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20000
        conn.readTimeout = 180000
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer $k")
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        val dash = "--"
        val crlf = "\r\n"
        conn.outputStream.use { out ->
            fun field(name: String, value: String) {
                out.write((dash + boundary + crlf).toByteArray())
                out.write(("Content-Disposition: form-data; name=\"$name\"" + crlf + crlf).toByteArray())
                out.write((value + crlf).toByteArray())
            }
            field("model", "whisper-large-v3")
            field("response_format", "text")
            if (language.isNotBlank()) field("language", language)
            // חלק הקובץ
            out.write((dash + boundary + crlf).toByteArray())
            out.write(
                ("Content-Disposition: form-data; name=\"file\"; filename=\"" + file.name + "\"" + crlf).toByteArray()
            )
            out.write(("Content-Type: application/octet-stream" + crlf + crlf).toByteArray())
            file.inputStream().use { it.copyTo(out) }
            out.write(crlf.toByteArray())
            out.write((dash + boundary + dash + crlf).toByteArray())
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return null
        }
        val resp = conn.inputStream.bufferedReader().use { it.readText() }.trim()
        conn.disconnect()
        // response_format=text מחזיר טקסט גולמי; ליתר ביטחון, אם חזר JSON, נחלץ את השדה text.
        val out = if (resp.startsWith("{")) {
            try { org.json.JSONObject(resp).optString("text", resp) } catch (e: Exception) { resp }
        } else resp
        out.trim().ifBlank { null }
    } catch (e: Exception) {
        null
    }
}
