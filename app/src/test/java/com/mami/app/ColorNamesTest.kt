package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** בדיקות למפרש הצבעים של מנוע המראה בשליטת צ'אט. */
class ColorNamesTest {

    @Test
    fun parses_hebrew_color_names() {
        assertEquals(0xFF1E88E5.toInt(), ColorNames.parse("כחול"))
        assertEquals(0xFFE53935.toInt(), ColorNames.parse("אדום"))
        assertEquals(0xFF43A047.toInt(), ColorNames.parse("ירוק"))
        assertEquals(0xFFFFFFFF.toInt(), ColorNames.parse("לבן"))
    }

    @Test
    fun parses_english_color_names() {
        assertEquals(0xFF1E88E5.toInt(), ColorNames.parse("blue"))
        assertEquals(0xFF43A047.toInt(), ColorNames.parse("green"))
    }

    @Test
    fun finds_color_inside_a_sentence() {
        assertEquals(0xFF1E88E5.toInt(), ColorNames.parse("תעשי לי רקע כחול יפה"))
        assertEquals(0xFF43A047.toInt(), ColorNames.parse("בועות בצבע ירוק"))
    }

    @Test
    fun parses_hex_codes() {
        assertEquals(0xFF101820.toInt(), ColorNames.parse("רקע #101820"))
        assertEquals(0xFF101820.toInt(), ColorNames.parse("101820"))
        assertEquals(0xFFABCDEF.toInt(), ColorNames.parse("#abcdef"))
    }

    @Test
    fun hex_result_is_opaque() {
        val c = ColorNames.parse("#123456")!!
        // האלפא חייב להיות אטום מלא (0xFF) כדי שהצבע לא יהיה שקוף
        assertEquals(0xFF, (c ushr 24) and 0xFF)
    }

    @Test
    fun returns_null_when_no_color() {
        assertNull(ColorNames.parse("מצב כהה"))
        assertNull(ColorNames.parse("תצוגה קטנה"))
        assertNull(ColorNames.parse(""))
    }
}
