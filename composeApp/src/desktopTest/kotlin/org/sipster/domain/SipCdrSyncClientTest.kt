package org.sipster.domain

import org.sipster.storage.CallDirection
import org.sipster.storage.CallHistoryEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SipCdrSyncClientTest {

    @Test
    fun loginFallsBackToMobileLoginEndpoint() {
        val seenUrls = mutableListOf<String>()
        val fakeToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.validtoken"
        val transport = object : CdrHttpTransport {
            override fun postJson(url: String, jsonBody: String, origin: String): Pair<Int, String> {
                seenUrls.add(url)
                return if (url.endsWith("/api/mobile/login")) {
                    200 to """{"data":{"access_token":"$fakeToken"}}"""
                } else {
                    404 to """{"error":"not found"}"""
                }
            }

            override fun getJson(url: String, bearerToken: String, origin: String): Pair<Int, String> =
                404 to ""
        }

        val result = SipCdrSyncClient.loginForJwt(
            baseUrl = "https://sip.amarip.net",
            username = "09612345678",
            password = "secret",
            transport = transport,
        )

        assertIs<CdrLoginResult.Success>(result)
        assertEquals(fakeToken, result.token)
        assertEquals("/api/mobile/login", result.endpoint)
        assertEquals(
            listOf("https://sip.amarip.net/api/login", "https://sip.amarip.net/api/mobile/login"),
            seenUrls,
        )
    }

    @Test
    fun buildQueryWindowWidensForUtcPlusSixServers() {
        val startMs = 1_700_000_000_000L // 2023-11-14T22:13Z
        val endMs = startMs + 24L * 60L * 60L * 1000L
        val (fromUtc, toUtc) = SipCdrSyncClient.buildQueryWindowUtc(startMs, endMs)
        assertEquals("2023-11-14T15:13", fromUtc)
        assertEquals("2023-11-16T22:13", toUtc)
    }

    @Test
    fun parseAndFilterUnseenMissedCallsDeduplicatesAndCollapsesRetries() {
        val baseTime = 1_700_000_000_000L
        val json = """
            {
              "data": {
                "records": [
                  {
                    "call_uuid": "uuid-1",
                    "caller_number": "+8801711223344",
                    "callee_number": "09612345678",
                    "status": "no_answer",
                    "sip_status_code": 487,
                    "start_time": "${baseTime + 60_000L}",
                    "duration": 0,
                    "direction": "inbound"
                  },
                  {
                    "call_uuid": "uuid-1-retry",
                    "caller_number": "01711223344",
                    "callee_number": "09612345678",
                    "status": "cancelled",
                    "sip_status_code": 487,
                    "start_time": "${baseTime + 65_000L}",
                    "duration": 0,
                    "direction": "inbound"
                  },
                  {
                    "call_uuid": "uuid-already-logged",
                    "caller_number": "01811223344",
                    "callee_number": "09612345678",
                    "status": "missed",
                    "start_time": "${baseTime + 120_000L}",
                    "duration": 0,
                    "direction": "inbound"
                  },
                  {
                    "call_uuid": "uuid-outbound",
                    "caller_number": "09612345678",
                    "callee_number": "01911223344",
                    "status": "no_answer",
                    "start_time": "${baseTime + 180_000L}",
                    "duration": 0,
                    "direction": "outbound"
                  }
                ]
              }
            }
        """.trimIndent()

        val records = SipCdrSyncClient.parseCdrResponse(json)
        assertEquals(4, records.size)

        val existingLogs = listOf(
            CallHistoryEntry(
                id = 1L,
                number = "01811223344",
                displayName = "",
                direction = CallDirection.MISSED,
                startedAt = baseTime + 125_000L,
                durationSec = 0L,
                recordingPath = null,
                accountId = "acc1",
            ),
        )

        val unseen = SipCdrSyncClient.filterUnseenMissedCalls(
            records = records,
            accountId = "acc1",
            lineLabel = "AmarIP",
            accountUsername = "09612345678",
            existingLogs = existingLogs,
            notifiedUuids = emptySet(),
            lookbackSinceMs = baseTime,
        )

        assertEquals(1, unseen.size)
        assertEquals("uuid-1-retry", unseen.first().callUuid)
        assertTrue(SipCdrSyncClient.numbersMatch(unseen.first().callerNumber, "01711223344"))
    }
}
