package org.sipster.domain

import org.sipster.storage.SavedAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CarrierPortalModelsTest {

    @Test
    fun normalizesBdMsisdnFormats() {
        assertEquals("01712345678", CarrierBalanceParsers.normalizeBdMsisdn("01712345678"))
        assertEquals("01712345678", CarrierBalanceParsers.normalizeBdMsisdn("+880 1712-345678"))
        assertEquals("01912345678", CarrierBalanceParsers.normalizeBdMsisdn("8801912345678"))
        assertEquals("01612345678", CarrierBalanceParsers.normalizeBdMsisdn("08801612345678"))
        assertEquals("01812345678", CarrierBalanceParsers.normalizeBdMsisdn("1812345678"))
        assertNull(CarrierBalanceParsers.normalizeBdMsisdn("01212345678")) // invalid operator prefix
        assertNull(CarrierBalanceParsers.normalizeBdMsisdn("12345"))
    }

    @Test
    fun parsesMyBlAndCirkleJsonPayloads() {
        val myBlJson = """
            {
              "data": {
                "msisdn": "+8801911223344",
                "balance": 54.75,
                "internet_mb": 2048,
                "minutes": 120,
                "sms": 45,
                "validity": "2027-01-15"
              }
            }
        """.trimIndent()
        val bl = CarrierBalanceParsers.parseMyBlBalanceJson(myBlJson)
        assertNotNull(bl)
        assertEquals(CarrierPortalType.BANGLALINK, bl.type)
        assertEquals("01911223344", bl.phoneNumber)
        assertEquals("৳54.75", bl.mainBalanceText)
        assertEquals("2 GB", bl.dataText)
        assertEquals("120 min", bl.voiceText)
        assertEquals("45 SMS", bl.smsText)

        val cirkleJson = """
            {
              "dashboard": {
                "phone": "8801611223344",
                "balances": {
                  "main": 18.2,
                  "data_mb": 512,
                  "voice_minutes": 35,
                  "sms": 10
                },
                "validity": "30 Jan"
              }
            }
        """.trimIndent()
        val ck = CarrierBalanceParsers.parseCirkleDashboardJson(cirkleJson)
        assertNotNull(ck)
        assertEquals(CarrierPortalType.AIRTEL_CIRKLE, ck.type)
        assertEquals("01611223344", ck.phoneNumber)
        assertEquals("৳18.20", ck.mainBalanceText)
        assertEquals("512 MB", ck.dataText)
        assertEquals("35 min", ck.voiceText)
        assertEquals("10 SMS", ck.smsText)
    }

    @Test
    fun resolvesHeaderItemsAndDetectsExpiredSessions() {
        val accounts = listOf(
            SavedAccount(id = "sip1", label = "Work", username = "1001", server = "pbx.test"),
        )
        val sipBalances = mapOf(
            "sip1" to SipAccountBalanceCache(
                accountId = "sip1",
                amount = 40.0,
                currency = "BDT",
                rawText = "X-Balance: 40.0",
                updatedAtMs = 100L,
            ),
        )
        val portals = listOf(
            CarrierPortalSnapshot(
                id = "gp1",
                type = CarrierPortalType.GP,
                label = "Personal GP",
                enabled = true,
                mainBalanceText = "৳12.00",
                dataText = "1.5 GB",
                requiresReauth = true,
            ),
        )

        val groups = HeaderBalanceResolver.buildSourceGroups(accounts, sipBalances, portals)
        assertEquals(2, groups.size)

        // Default selects active SIP account
        val defaultItems = HeaderBalanceResolver.resolveHeaderItems(groups, emptySet(), false, "sip1")
        assertEquals(1, defaultItems.size)
        assertEquals("sip:sip1:main", defaultItems.first().key)
        assertFalse(HeaderBalanceResolver.hasExpiredSelectedSession(defaultItems))

        // Customized selection including expired GP session
        val customItems = HeaderBalanceResolver.resolveHeaderItems(
            groups = groups,
            selectedKeys = setOf("sip:sip1:main", "sim:gp1:data"),
            isCustomized = true,
            activeAccountId = "sip1",
        )
        assertEquals(2, customItems.size)
        assertTrue(HeaderBalanceResolver.hasExpiredSelectedSession(customItems))
    }

    @Test
    fun mergesAndMovesBalanceCardOrder() {
        val merged = BalanceGridOrder.mergeBalanceCardOrder(
            currentKeys = listOf("sip:1", "sim:gp", "sip:2", "sim:bl"),
            savedOrder = listOf("sim:bl", "deleted:key", "sip:1"),
        )
        assertEquals(listOf("sim:bl", "sip:1", "sim:gp", "sip:2"), merged)

        val moved = BalanceGridOrder.moveCardKey(merged, fromKey = "sip:2", toKey = "sim:bl")
        assertEquals(listOf("sip:2", "sim:bl", "sip:1", "sim:gp"), moved)
    }
}
