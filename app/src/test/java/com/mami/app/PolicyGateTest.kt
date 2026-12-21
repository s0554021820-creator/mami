package com.mami.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// בדיקות לשער המדיניות (PolicyGate) - תופסות שבירה של חוקי הברזל:
// כספי תמיד שואל, כתיבה חיצונית שואלת אלא אם אושר מראש, קריאה/מקומי מותרים,
// ולא-חוקי/עוקף-הגנות תמיד נדחה.
class PolicyGateTest {

    private val ctxDefault = PolicyContext(userPreApproved = false, autoToggleOn = false, online = true)

    @Test fun financial_always_asks() {
        assertEquals(Decision.ASK_USER, PolicyGate.evaluate(RiskLevel.FINANCIAL, "checkout.pay", ctxDefault))
        // גם אם יש מתג "בלי לשאול" - כספי עדיין שואל.
        val auto = PolicyContext(userPreApproved = true, autoToggleOn = true)
        assertEquals(Decision.ASK_USER, PolicyGate.evaluate(RiskLevel.FINANCIAL, "checkout.pay", auto))
    }

    @Test fun external_write_asks_unless_preapproved() {
        assertEquals(Decision.ASK_USER, PolicyGate.evaluate(RiskLevel.EXTERNAL_WRITE, "email.send", ctxDefault))
        val pre = PolicyContext(userPreApproved = true)
        assertEquals(Decision.ALLOW, PolicyGate.evaluate(RiskLevel.EXTERNAL_WRITE, "email.send", pre))
    }

    @Test fun public_read_and_local_allowed() {
        assertEquals(Decision.ALLOW, PolicyGate.evaluate(RiskLevel.PUBLIC_READ, "search", ctxDefault))
        assertEquals(Decision.ALLOW, PolicyGate.evaluate(RiskLevel.LOCAL, "files.move", ctxDefault))
    }

    @Test fun forbidden_always_denied() {
        assertEquals(Decision.DENY, PolicyGate.evaluate(RiskLevel.PUBLIC_READ, "ticket.autobuy", ctxDefault))
        assertEquals(Decision.DENY, PolicyGate.evaluate(RiskLevel.FINANCIAL, "captcha.solve", ctxDefault))
        assertTrue(PolicyGate.isForbidden("credential.read"))
    }

    @Test fun risk_mapping_basics() {
        assertEquals(RiskLevel.FINANCIAL, PolicyGate.riskOf("checkout_pay"))
        assertEquals(RiskLevel.EXTERNAL_WRITE, PolicyGate.riskOf("email"))
        assertEquals(RiskLevel.PUBLIC_READ, PolicyGate.riskOf("search"))
        assertEquals(RiskLevel.PUBLIC_READ, PolicyGate.riskOf("watch_add"))
        assertEquals(RiskLevel.LOCAL, PolicyGate.riskOf("play_music"))
    }
}
