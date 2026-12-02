package org.sipster.domain

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CallRatesTest {

    @AfterTest
    fun resetDynamicRates() {
        CallRates.clearDynamicRates()
    }

    @Test
    fun longestPrefixMatchAndNormalization() {
        val freeIptsp = CallRates.match("sip:+8809649513872@amarip.net")
        assertNotNull(freeIptsp)
        assertEquals("+8809649", freeIptsp.prefix)
        assertEquals(0.0, freeIptsp.ratePerMin)

        val mobile = CallRates.match("sip:+8801763680018@103.170.231.10:5060")
        assertNotNull(mobile)
        assertEquals("+8801", mobile.prefix)
        assertEquals(0.30, mobile.ratePerMin)

        val localMobile = CallRates.match("01752-831761")
        assertNotNull(localMobile)
        assertEquals("01", localMobile.prefix)
        assertEquals(0.30, localMobile.ratePerMin)

        assertNull(CallRates.match("sip:alice@example.com"))
    }

    @Test
    fun costCalculationAndFormatting() {
        assertEquals(0.0, CallRates.costFor(0L, 0.30))
        assertEquals(0.0, CallRates.costFor(30L, 0.0))
        assertEquals(0.15, CallRates.costFor(30L, 0.30), 0.0001)
        assertEquals("\u09F30.03", CallRates.formatCost(CallRates.costFor(7L, 0.30)))
        assertEquals("Free", CallRates.formatRate(0.0))
        assertEquals("\u09F30.30/min", CallRates.formatRate(0.30))
        assertEquals("01:24", CallRates.formatCallTimer(84L))
        assertEquals("7s", CallRates.formatDurationCompact(7L))
    }

    @Test
    fun dynamicRatesOverrideDefaultAndFallback() {
        CallRates.setDynamicRates(
            listOf(
                CallRates.RateEntry("017", 0.25, "GP Promo"),
                CallRates.RateEntry("01", 0.35, "BD Standard"),
            ),
        )
        assertEquals(0.25, CallRates.ratePerMin("01711000001"))
        assertEquals(0.35, CallRates.ratePerMin("01811000001"))
        // Falls back to default when dynamic list doesn't match
        assertEquals(0.0, CallRates.ratePerMin("09649513872"))
    }
}
