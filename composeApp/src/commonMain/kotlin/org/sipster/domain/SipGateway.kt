package org.sipster.domain

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.sipster.storage.SavedAccount

enum class SipCallPhase {
    IDLE,
    INCOMING,
    DIALING,
    RINGING,
    ACTIVE,
    HOLD,
}

data class SipRegistrationSnapshot(
    val registered: Boolean = false,
    val status: String = "Unregistered",
    val accountName: String = "",
    val transport: String = "",
)

data class SipCallSnapshot(
    val phase: SipCallPhase = SipCallPhase.IDLE,
    val remoteUri: String = "",
    val displayName: String = "",
    val codecName: String = "",
    val sampleRate: Int = 0,
    val detail: String = "",
    val isHeld: Boolean = false,
    val isMuted: Boolean = false,
    val isRecording: Boolean = false,
)

data class CallQualitySnapshot(
    val codecName: String = "",
    val sampleRate: Int = 0,
    val packetsRx: Long = 0L,
    val packetsLost: Long = 0L,
    val jitterMs: Double = 0.0,
    val rttMs: Double = 0.0,
    val mos: Double = 0.0,
    val signalLevel: Int = 0,
)

data class AudioDeviceSnapshot(
    val id: String,
    val name: String,
    val isInput: Boolean,
    val isOutput: Boolean,
    val isDefault: Boolean,
    val backend: String,
)

data class CallRecordingStatus(
    val isRecording: Boolean = false,
    val path: String = "",
)

/**
 * Multiplatform SIP engine abstraction bridging [SipViewModel] in `commonMain`
 * to the UniFFI `SipRepository` in `jvmSharedMain`.
 */
interface SipGateway {
    val registrationState: StateFlow<SipRegistrationSnapshot>
    val callState: StateFlow<SipCallSnapshot>
    val qualityStats: StateFlow<CallQualitySnapshot?>
    val recordingStatus: StateFlow<CallRecordingStatus>
    val audioDevices: StateFlow<List<AudioDeviceSnapshot>>
    val callConnectedAtMs: StateFlow<Long?>
    val errors: SharedFlow<String>

    fun initialize()
    fun registerAccount(account: SavedAccount)
    fun registerActiveAccount()
    fun unregister()
    fun placeCall(target: String, pendingDisplayName: String = "")
    fun answerCall()
    fun hangupCall()
    fun setHold(held: Boolean)
    fun transferCall(target: String)
    fun sendDtmf(digits: String)
    fun setMuted(muted: Boolean)
    fun startRecording(customPath: String? = null)
    fun stopRecording()
    fun refreshAudioDevices()
    fun setAudioDevices(inputId: String?, outputId: String?)
    fun onNetworkChanged()
}
