package com.mami.app

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecureStore {
    private const val ALIAS = "mami_key_v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getKey(ALIAS, null)
        if (existing != null) return existing as SecretKey
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    fun decrypt(enc: String): String {
        return try {
            val parts = enc.split(":")
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(c.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}

// prefKey מאפשר לשמור יותר ממפתח אחד (למשל מפתח Groq ומפתח Claude בנפרד),
// עם אותה הצפנה. ברירת המחדל "api_key" שומרת תאימות מלאה אחורה למפתח ה-Groq הקיים.
fun loadApiKey(prefs: SharedPreferences, prefKey: String = "api_key"): String {
    val enc = prefs.getString(prefKey + "_enc", "") ?: ""
    if (enc.isNotBlank()) {
        val d = SecureStore.decrypt(enc)
        if (d.isNotBlank()) return d
    }
    val old = prefs.getString(prefKey, "") ?: ""
    if (old.isNotBlank()) {
        saveApiKey(prefs, old, prefKey)
        return old
    }
    return ""
}

// מנקה תווים בלתי-נראים שלפעמים נדבקים יחד עם טקסט לטיני (כמו מפתח API) כשמעתיקים
// אותו דרך מקלדת/ממשק בעברית - סימוני כיווניות (RTL/LTR), רווח ברוחב אפס, ו-BOM.
// בלי זה, מפתח "תקין לכאורה" יכול להיכשל כל פעם באימות מול השרת בלי שרואים למה.
private val INVISIBLE_CHARS = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")

fun sanitizeKey(raw: String): String = raw.replace(INVISIBLE_CHARS, "").trim()

fun saveApiKey(prefs: SharedPreferences, key: String, prefKey: String = "api_key") {
    val clean = sanitizeKey(key)
    try {
        prefs.edit().putString(prefKey + "_enc", SecureStore.encrypt(clean)).remove(prefKey).apply()
    } catch (e: Exception) {
        prefs.edit().putString(prefKey, clean).apply()
    }
}

fun isLocked(context: Context): Boolean {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    return km.isKeyguardLocked
}

fun lockIntent(context: Context): Intent? {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    if (!km.isDeviceSecure) return null
    return km.createConfirmDeviceCredentialIntent("מאמי", "אשר כדי להיכנס")
}
