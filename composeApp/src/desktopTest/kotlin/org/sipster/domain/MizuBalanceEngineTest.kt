package org.sipster.domain

import org.sipster.storage.SavedAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MizuBalanceEngineTest {

    @Test
    fun normalizesCurrenciesAndFormatsCompactValues() {
        assertEquals("BDT", MizuBalanceEngine.normalizeCurrency("৳"))
        assertEquals("BDT", MizuBalanceEngine.normalizeCurrency("Tk."))
        assertEquals("BDT", MizuBalanceEngine.normalizeCurrency("taka"))
        assertEquals("USD", MizuBalanceEngine.normalizeCurrency("$"))
        assertEquals("EUR", MizuBalanceEngine.normalizeCurrency("€"))
        assertEquals("GBP", MizuBalanceEngine.normalizeCurrency("£"))
        assertEquals("INR", MizuBalanceEngine.normalizeCurrency("₹"))
        assertEquals("JPY", MizuBalanceEngine.normalizeCurrency("¥"))

        assertEquals("৳1,234.50", MizuBalanceEngine.formatCompact(1234.5, "BDT"))
        assertEquals("৳125K", MizuBalanceEngine.formatCompact(125_000.0, "BDT"))
        assertEquals("$1.5M", MizuBalanceEngine.formatCompact(1_500_000.0, "USD"))
        assertEquals("৳0.50 BDT", MizuBalanceEngine.formatDisplay(0.5, "TK"))
    }

    @Test
    fun computesBalanceTonesCorrectly() {
        val critical = MizuParsedBalance(1.0, "BDT", "1.0", MizuBalanceSource.SIP_REGISTER, 1L)
        val low = MizuParsedBalance(5.0, "BDT", "5.0", MizuBalanceSource.SIP_REGISTER, 1L)
        val normal = MizuParsedBalance(5.01, "BDT", "5.01", MizuBalanceSource.SIP_REGISTER, 1L)

        assertEquals(MizuBalanceTone.CRITICAL, critical.tone)
        assertEquals(MizuBalanceTone.LOW, low.tone)
        assertEquals(MizuBalanceTone.NORMAL, normal.tone)
    }

    @Test
    fun extractsFromSipHeadersWarningContactAndReasonPhrase() {
        val headerPacket = """
            SIP/2.0 200 OK
            X-Currency: USD
            X-Balance: 18.75
            To: <sip:alice@sip.example.com>

        """.trimIndent()
        val fromHeader = MizuBalanceEngine.extractFromRawSipMessage(headerPacket, nowMs = 1000L)
        assertNotNull(fromHeader)
        assertEquals(18.75, fromHeader.amount, 0.001)
        assertEquals("USD", fromHeader.currency)

        val reasonPacket = "SIP/2.0 200 OK (Balance: ৳42.25)\r\nCall-ID: 123\r\n\r\n"
        val fromReason = MizuBalanceEngine.extractFromRawSipMessage(reasonPacket, nowMs = 1000L)
        assertNotNull(fromReason)
        assertEquals(42.25, fromReason.amount, 0.001)
        assertEquals("BDT", fromReason.currency)

        val warningPacket = """
            SIP/2.0 200 OK
            Warning: 399 pbx.local "Available balance: €9.40"

        """.trimIndent()
        val fromWarning = MizuBalanceEngine.extractFromRawSipMessage(warningPacket, nowMs = 1000L)
        assertNotNull(fromWarning)
        assertEquals(9.40, fromWarning.amount, 0.001)
        assertEquals("EUR", fromWarning.currency)

        val contactPacket = """
            SIP/2.0 200 OK
            Contact: <sip:alice@pbx.local>;balance=7.50;currency=GBP

        """.trimIndent()
        val fromContact = MizuBalanceEngine.extractFromRawSipMessage(contactPacket, nowMs = 1000L)
        assertNotNull(fromContact)
        assertEquals(7.50, fromContact.amount, 0.001)
        assertEquals("GBP", fromContact.currency)
    }

    @Test
    fun extractsFromJsonXmlKvAndBareHttpsBody() {
        val jsonBody = """{"status":"ok","data":{"balance":123.45,"currency":"BDT"}}"""
        val fromJson = MizuBalanceEngine.extractFromRawSipMessage(jsonBody, MizuBalanceSource.BILLING_API, 10L)
        assertNotNull(fromJson)
        assertEquals(123.45, fromJson.amount, 0.001)
        assertEquals("BDT", fromJson.currency)

        val xmlBody = "SIP/2.0 200 OK\r\n\r\n<resp><currency>USD</currency><balance>14.20</balance></resp>"
        val fromXml = MizuBalanceEngine.extractFromRawSipMessage(xmlBody, MizuBalanceSource.SIP_INFO, 10L)
        assertNotNull(fromXml)
        assertEquals(14.20, fromXml.amount, 0.001)
        assertEquals("USD", fromXml.currency)

        val kvBody = "SIP/2.0 200 OK\r\n\r\nbalance=33.10&currency=TK"
        val fromKv = MizuBalanceEngine.extractFromRawSipMessage(kvBody, MizuBalanceSource.SIP_MESSAGE, 10L)
        assertNotNull(fromKv)
        assertEquals(33.10, fromKv.amount, 0.001)
        assertEquals("BDT", fromKv.currency)

        val bareHttps = "৳ 88.00"
        val fromHttps = MizuBalanceEngine.extractFromRawSipMessage(bareHttps, MizuBalanceSource.HTTPS_URL, 10L)
        assertNotNull(fromHttps)
        assertEquals(88.00, fromHttps.amount, 0.001)
        assertEquals("BDT", fromHttps.currency)
    }

    @Test
    fun rawSipLogIgnoresTxAndParsesRx() {
        val txLine = "[TX] SIP/2.0 200 OK X-Balance: 10.00 USD"
        val rxLine = "[RX] SIP/2.0 200 OK\r\nX-Balance: 25.50 USD\r\n\r\n"

        assertNull(MizuBalanceEngine.extractFromRawSipLogMessage(txLine, 10L))
        val parsed = MizuBalanceEngine.extractFromRawSipLogMessage(rxLine, 10L)
        assertNotNull(parsed)
        assertEquals(25.50, parsed.amount, 0.001)
        assertEquals("USD", parsed.currency)
        assertEquals(MizuBalanceSource.SIP_RAW_LOG, parsed.source)
    }

    @Test
    fun matchesAccountAndDetectsBillingProviders() {
        val accounts = listOf(
            SavedAccount(id = "a1", username = "alice", server = "sip.amarip.net"),
            SavedAccount(id = "a2", username = "bob", server = "pbx.company.com"),
        )
        val raw = "SIP/2.0 200 OK\r\nTo: <sip:bob@pbx.company.com>\r\nX-Balance: 12.00\r\n\r\n"
        assertEquals("a2", MizuBalanceEngine.matchAccountIdForRawSipPacket(raw, accounts))

        assertTrue(MizuBalanceEngine.isBillingRestProvider("sip.amarip.net"))
        assertTrue(MizuBalanceEngine.isBillingRestProvider("103.170.231.10"))
        assertTrue(MizuBalanceEngine.isBillingRestProvider("voice.banglacall.com"))
        assertTrue(MizuBalanceEngine.isBillingRestProvider("103.129.202.202"))
        assertTrue(MizuBalanceEngine.isBillingRestProvider("webvoice.example.org"))
        assertFalse(MizuBalanceEngine.isBillingRestProvider("pbx.company.com"))
    }

    @Test
    fun expandsUrlTemplateAndComputesRfc1321Md5() {
        // RFC 1321 test vectors
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", MizuBalanceEngine.md5Hex(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", MizuBalanceEngine.md5Hex("abc"))

        val expanded = MizuBalanceEngine.expandUrlTemplate(
            template = "https://api.example.com/bal?u=%USERNAME%&p={PASSWORD}&a=AUTHUSER&d=%DOMAIN%&sig=%MD5CHECKSUM%",
            username = "alice 1",
            password = "s3cr&t",
            authUser = "auth_alice",
            domain = "pbx.example.com",
        )
        assertTrue(expanded.contains("u=alice%201"))
        assertTrue(expanded.contains("p=s3cr%26t"))
        assertTrue(expanded.contains("a=auth_alice"))
        assertTrue(expanded.contains("d=pbx.example.com"))
        assertTrue(expanded.contains("sig=${MizuBalanceEngine.md5Hex("auth_alice:pbx.example.com:s3cr&t")}"))
    }
}
