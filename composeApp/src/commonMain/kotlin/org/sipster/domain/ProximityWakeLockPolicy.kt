package org.sipster.domain

/**
 * Pure, JVM-testable rules deciding when Android's proximity screen-off wake lock
 * should be held during a call.
 */
object ProximityWakeLockPolicy {
    fun shouldHoldProximityWakeLock(
        phase: SipCallPhase,
        isSpeakerOn: Boolean,
        isBluetoothOn: Boolean,
        isWiredHeadsetConnected: Boolean = false,
    ): Boolean {
        val isEarpieceCallPhase =
            phase == SipCallPhase.DIALING ||
                phase == SipCallPhase.RINGING ||
                phase == SipCallPhase.ACTIVE
        if (!isEarpieceCallPhase) return false
        if (isSpeakerOn || isBluetoothOn || isWiredHeadsetConnected) return false
        return true
    }

    fun shouldHoldCallCpuWakeLock(phase: SipCallPhase): Boolean =
        phase != SipCallPhase.IDLE
}
