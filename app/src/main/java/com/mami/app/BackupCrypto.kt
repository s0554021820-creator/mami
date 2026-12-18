package com.mami.app

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// ============================================================
// הצפנת גיבוי מקצה-לקצה (E2E) של הזיכרון בענן. ההצפנה נעשית *על הטלפון* עם מפתח
// שנגזר מ"סיסמת גיבוי" שהמשתמש בוחר (PBKDF2), כך שאף אחד - גם לא מי שיש לו גישה
// לאחסון בענן - לא יכול לקרוא את התוכן בלי הסיסמה. אותה סיסמה במכשיר אחר מאפשרת
// לפענח (לכן זה "סיסמה" ולא מפתח קשור-למכשיר - שלא היה ניתן לשחזור בטלפון חדש).
//
// פורמט: "MAMIENC1:" + base64( salt[16] | iv[12] | ciphertext+tag ). בלי הקידומת -
// טקסט ישן לא-מוצפן (תאימות אחורה: טעינה מחזירה אותו כמו שהוא).
//
// שימוש ב-java.util.Base64 (זמין מ-API 26, וגם ב-JVM) כדי שההצפנה תהיה ניתנת
// לבדיקת-יחידה אמיתית ב-CI ולא "קוד עיוור".
// ============================================================
object BackupCrypto {
    private const val PREFIX = "MAMIENC1:"
    private const val ITER = 120_000
    private const val KEY_BITS = 256
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    fun isEncrypted(blob: String): Boolean = blob.startsWith(PREFIX)

    fun encrypt(plain: String, password: String): String {
        val rnd = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rnd.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rnd.nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = salt + iv + ct
        return PREFIX + Base64.getEncoder().encodeToString(out)
    }

    // מפענח. מחזיר null אם הסיסמה שגויה או שהנתונים פגומים. טקסט לא-מוצפן (בלי
    // הקידומת) מוחזר כמו שהוא - כך גיבויים ישנים ממשיכים לעבוד.
    fun decrypt(blob: String, password: String): String? {
        if (!blob.startsWith(PREFIX)) return blob
        return try {
            val raw = Base64.getDecoder().decode(blob.substring(PREFIX.length))
            if (raw.size < SALT_LEN + IV_LEN + 1) return null
            val salt = raw.copyOfRange(0, SALT_LEN)
            val iv = raw.copyOfRange(SALT_LEN, SALT_LEN + IV_LEN)
            val ct = raw.copyOfRange(SALT_LEN + IV_LEN, raw.size)
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITER, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
