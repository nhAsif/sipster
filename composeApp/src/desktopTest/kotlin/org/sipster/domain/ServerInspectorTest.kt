package org.sipster.domain

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerInspectorTest {

    @Test
    fun inspectReportsPassForHealthyAmarIpServer() = runBlocking {
        val report = ServerInspector.inspect(
            rawHost = "sip:sip.amarip.net:5060;transport=udp",
            registration = SipRegistrationSnapshot(
                registered = true,
                status = "Registered",
                accountName = "09612345678",
                transport = "UDP",
            ),
            call = SipCallSnapshot(phase = SipCallPhase.ACTIVE, codecName = "OPUS"),
            quality = CallQualitySnapshot(codecName = "OPUS", mos = 4.2, rttMs = 45.0, jitterMs = 4.0),
            dnsResolver = { "103.170.231.10" },
            httpProbe = { 200 },
        )

        assertEquals("sip.amarip.net", report.host)
        assertEquals(InspectStatus.PASS, report.dns.status)
        assertEquals("103.170.231.10", report.dns.resolvedIp)
        assertEquals(InspectStatus.PASS, report.register.status)
        assertEquals(InspectStatus.PASS, report.callQuality.status)
        assertEquals(InspectStatus.PASS, report.cdr.status)
    }

    @Test
    fun inspectReportsFailWhenDnsAndRegistrationFail() = runBlocking {
        val report = ServerInspector.inspect(
            rawHost = "invalid.local",
            registration = SipRegistrationSnapshot(registered = false, status = "Timeout"),
            call = SipCallSnapshot(phase = SipCallPhase.IDLE),
            quality = null,
            dnsResolver = { throw IllegalStateException("Unknown host") },
            httpProbe = { 0 },
        )

        assertEquals(InspectStatus.FAIL, report.dns.status)
        assertEquals(InspectStatus.FAIL, report.register.status)
        assertEquals(InspectStatus.WARN, report.callQuality.status)
        assertEquals(InspectStatus.WARN, report.cdr.status)
    }
}
