package org.sipster.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProximityWakeLockPolicyTest {

    @Test
    fun holdsProximityLockOnEarpieceDuringDialingRingingAndActive() {
        assertTrue(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.DIALING, false, false))
        assertTrue(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.RINGING, false, false))
        assertTrue(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.ACTIVE, false, false))
    }

    @Test
    fun releasesProximityLockOnSpeakerBluetoothWiredOrIdleHoldIncoming() {
        assertFalse(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.ACTIVE, isSpeakerOn = true, isBluetoothOn = false))
        assertFalse(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.ACTIVE, isSpeakerOn = false, isBluetoothOn = true))
        assertFalse(
            ProximityWakeLockPolicy.shouldHoldProximityWakeLock(
                SipCallPhase.ACTIVE,
                isSpeakerOn = false,
                isBluetoothOn = false,
                isWiredHeadsetConnected = true,
            ),
        )
        assertFalse(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.IDLE, false, false))
        assertFalse(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.INCOMING, false, false))
        assertFalse(ProximityWakeLockPolicy.shouldHoldProximityWakeLock(SipCallPhase.HOLD, false, false))
    }

    @Test
    fun cpuWakeLockHeldForAllNonIdlePhases() {
        assertFalse(ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(SipCallPhase.IDLE))
        assertTrue(ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(SipCallPhase.INCOMING))
        assertTrue(ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(SipCallPhase.DIALING))
        assertTrue(ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(SipCallPhase.RINGING))
        assertTrue(ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(SipCallPhase.ACTIVE))
        assertTrue(ProximityWakeLockPolicy.shouldHoldCallCpuWakeLock(SipCallPhase.HOLD))
    }
}
