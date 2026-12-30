package org.sipster.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SipKeepAlivePolicyTest {

    @Test
    fun shouldScheduleOnlyWhenEnabledAndNotExplicitlyStopped() {
        assertTrue(
            SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                hasEnabledAccounts = true,
                incomingCallsEnabled = true,
                isExplicitStop = false,
                hasRecordAudioPermission = true,
            ),
        )
        assertFalse(
            SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                hasEnabledAccounts = false,
                incomingCallsEnabled = true,
                isExplicitStop = false,
            ),
        )
        assertFalse(
            SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                hasEnabledAccounts = true,
                incomingCallsEnabled = false,
                isExplicitStop = false,
            ),
        )
        assertFalse(
            SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                hasEnabledAccounts = true,
                incomingCallsEnabled = true,
                isExplicitStop = true,
            ),
        )
        assertFalse(
            SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                hasEnabledAccounts = true,
                incomingCallsEnabled = true,
                isExplicitStop = false,
                hasRecordAudioPermission = false,
            ),
        )
    }

    @Test
    fun recommendedIntervalsMatchNetworkKindAndClampMinimum() {
        assertEquals(
            SipKeepAlivePolicy.CELLULAR_WAKE_INTERVAL_MS,
            SipKeepAlivePolicy.recommendedIntervalMs(SipKeepAlivePolicy.NetworkKind.CELLULAR),
        )
        assertEquals(
            SipKeepAlivePolicy.WIFI_WAKE_INTERVAL_MS,
            SipKeepAlivePolicy.recommendedIntervalMs(SipKeepAlivePolicy.NetworkKind.WIFI),
        )
        assertEquals(
            SipKeepAlivePolicy.MIN_WAKE_INTERVAL_MS,
            SipKeepAlivePolicy.clampIntervalMs(1_000L),
        )
        assertEquals(
            120_000L,
            SipKeepAlivePolicy.clampIntervalMs(120_000L),
        )
    }
}
