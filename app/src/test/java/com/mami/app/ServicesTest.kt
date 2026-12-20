package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServicesTest {
    @Test fun findsByHebrewName() {
        assertEquals("vercel", findKnownService("וורסל")?.id)
        assertEquals("vercel", findKnownService("ורסל")?.id)
        assertEquals("notion", findKnownService("נושן")?.id)
    }

    @Test fun findsByEnglishName() {
        assertEquals("vercel", findKnownService("Vercel")?.id)
        assertEquals("openai", findKnownService("OpenAI")?.id)
        assertEquals("cloudflare", findKnownService("cloudflare")?.id)
    }

    @Test fun findsInsideSentence() {
        assertEquals("vercel", findKnownService("תחברי לי את וורסל בבקשה")?.id)
        assertEquals("github", findKnownService("connect github for me")?.id)
    }

    @Test fun unknownReturnsNull() {
        assertNull(findKnownService("שירות שלא קיים כזה"))
        assertNull(findKnownService(""))
    }

    @Test fun authHeaderBuilds() {
        val vercel = findKnownService("vercel")!!
        assertEquals("Bearer abc123", vercel.authWith("abc123"))
        val anthropic = findKnownService("anthropic")!!
        assertEquals("x-api-key: k9", anthropic.authWith(" k9 "))
    }

    @Test fun howtoMentionsService() {
        val h = findKnownService("vercel")!!.howto()
        assertTrue(h.contains("Vercel"))
        assertTrue(h.contains("vercel.com/account/tokens"))
    }

    @Test fun kindsAreValid() {
        val valid = setOf("token", "oauth-google", "builtin-github", "builtin-telegram", "oauth-other")
        MAMI_KNOWN_SERVICES.forEach { assertTrue(it.kind in valid) }
    }

    @Test fun tokenServicesHaveApiAndAuth() {
        MAMI_KNOWN_SERVICES.filter { it.kind == "token" }.forEach {
            assertTrue(it.id, it.apiBase.startsWith("https://"))
            assertTrue(it.id, it.authHeader.contains("{token}"))
        }
    }
}
