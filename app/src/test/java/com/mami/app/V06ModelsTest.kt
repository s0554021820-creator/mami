package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V06ModelsTest {

    // ---- UpdatePolicy ----
    @Test
    fun update_policy_verdicts() {
        val resp = UpdatePolicyResponse(minSupportedVersionCode = 60, latestVersionCode = 70, disabledVersionCodes = listOf(63))
        assertEquals(UpdateVerdict.UPGRADE_REQUIRED, UpdatePolicy.evaluate(59, resp))
        assertEquals(UpdateVerdict.VERSION_DISABLED, UpdatePolicy.evaluate(63, resp))
        assertEquals(UpdateVerdict.OK, UpdatePolicy.evaluate(65, resp))
        assertTrue(UpdatePolicy.isBlocking(UpdateVerdict.UPGRADE_REQUIRED))
        assertFalse(UpdatePolicy.isBlocking(UpdateVerdict.OK))
    }

    @Test
    fun ota_apply_requires_signature_and_schema() {
        assertTrue(UpdatePolicy.canApply(OtaConfig(2, "{}", signatureOk = true, appSchemaVersion = 3)))
        assertFalse(UpdatePolicy.canApply(OtaConfig(2, "{}", signatureOk = false, appSchemaVersion = 3)))
        assertFalse(UpdatePolicy.canApply(OtaConfig(9, "{}", signatureOk = true, appSchemaVersion = 3)))
    }

    // ---- ProactiveEngine ----
    @Test
    fun blueprint_total_and_gate() {
        val bp = TaskBlueprint(
            id = "t1", titleHe = "טיול", summaryHe = "", explainHe = "",
            steps = listOf(
                BlueprintStep("s1", "חיפוש טיסה", RiskLevel.PUBLIC_READ),
                BlueprintStep("s2", "תשלום", RiskLevel.FINANCIAL, estimatedCost = 1200.0)
            )
        )
        assertEquals(1200.0, ProactiveEngine.estimatedTotal(bp), 0.001)
        assertTrue(ProactiveEngine.hasApprovalGate(bp))
        assertEquals(TaskState.DRAFT, ProactiveEngine.toTask(bp, 0L).state)
    }

    @Test
    fun opportunity_filter_drops_noise() {
        val cards = listOf(
            OpportunityCard("1", "דיל", "ספאם", "2026-01-01", 95, "x"),
            OpportunityCard("2", "טיסה", "יומן", "2026-01-01", 80, "y"),
            OpportunityCard("3", "חלש", "יומן", "2026-01-01", 40, "z")
        )
        val kept = ProactiveEngine.keep(cards, minConfidence = 60, approvedSources = setOf("יומן"))
        assertEquals(1, kept.size)
        assertEquals("2", kept[0].id)
    }

    // ---- Meetings ----
    @Test
    fun meeting_airtime_and_relabel() {
        val m = MeetingSummary(
            id = "m", titleHe = "פגישה", dateIso = "2026-01-01",
            turns = listOf(
                SpeakerTurn("A", "דובר A", 0, 2000, "שלום", 90),
                SpeakerTurn("A", "דובר A", 3000, 4000, "עוד", 90),
                SpeakerTurn("B", "דובר B", 4000, 5000, "כן", 90)
            ),
            execSummaryHe = "", decisions = emptyList(), actionItems = emptyList()
        )
        assertEquals(3000L, Meetings.speakerAirtime(m)["דובר A"])
        val r = Meetings.relabel(m, "A", "משה")
        assertTrue(r.turns.filter { it.speakerId == "A" }.all { it.speakerLabel == "משה" })
    }

    // ---- Persona ----
    @Test
    fun persona_requires_consent_for_imported_assets() {
        val imported = PersonaProfile("p", "קול", voiceAssetRef = "v.wav", consentVerified = false)
        assertFalse(Persona.canActivate(imported))
        val ok = imported.copy(consentVerified = true)
        assertTrue(Persona.canActivate(ok))
        val noBadge = PersonaProfile("p2", "x", isSyntheticBadgeRequired = false)
        assertFalse(Persona.canActivate(noBadge))
    }

    // ---- CreativeStudio ----
    @Test
    fun creative_three_variants_inherit_accent() {
        val base = CreativeSpec("c", CreativeKind.POSTER, "כותרת")
        val vs = CreativeStudio.threeVariants(base, themeAccentArgb = 0x112233)
        assertEquals(3, vs.size)
        assertTrue(vs.all { it.accentArgb == 0x112233 })
    }
}
