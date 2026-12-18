package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// בדיקות להצפנת הגיבוי: מוכיחות שהצפנה→פענוח מחזיר בדיוק את המקור, שסיסמה שגויה
// נכשלת (ולא מחזירה זבל), ושטקסט ישן לא-מוצפן ממשיך לעבוד. כך לא שולחים קריפטו "עיוור".
class BackupCryptoTest {

    @Test fun roundTrip_returnsOriginal() {
        val original = "[\"אוהב קפה שחור\",\"יום הולדת 12/3\",\"גר בירושלים\"]"
        val enc = BackupCrypto.encrypt(original, "my-secret-pass")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(enc.contains("קפה")) // התוכן לא גלוי בטקסט המוצפן
        assertEquals(original, BackupCrypto.decrypt(enc, "my-secret-pass"))
    }

    @Test fun wrongPassword_returnsNull() {
        val enc = BackupCrypto.encrypt("hello world", "right-pass")
        assertNull(BackupCrypto.decrypt(enc, "wrong-pass"))
    }

    @Test fun legacyPlaintext_passesThrough() {
        // גיבוי ישן לא-מוצפן (בלי הקידומת) מוחזר כמו שהוא.
        val legacy = "[\"old fact\"]"
        assertFalse(BackupCrypto.isEncrypted(legacy))
        assertEquals(legacy, BackupCrypto.decrypt(legacy, "any-pass"))
    }

    @Test fun eachEncryptionIsFresh() {
        // salt+iv אקראיים => אותו קלט נותן פלט מוצפן שונה בכל פעם (לא דטרמיניסטי).
        val a = BackupCrypto.encrypt("same", "pw")
        val b = BackupCrypto.encrypt("same", "pw")
        assertFalse(a == b)
        assertEquals("same", BackupCrypto.decrypt(a, "pw"))
        assertEquals("same", BackupCrypto.decrypt(b, "pw"))
    }

    @Test fun corruptBlob_returnsNull() {
        assertNull(BackupCrypto.decrypt("MAMIENC1:not-valid-base64!!!", "pw"))
    }
}
