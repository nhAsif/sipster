package org.sipster.sip

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.sipster.domain.AudioDeviceSnapshot
import org.sipster.domain.CallQualitySnapshot
import org.sipster.domain.CallRecordingStatus
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipCallSnapshot
import org.sipster.domain.SipGateway
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.CallDirection
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import org.sipster.storage.currentEpochMs
import org.sipster.util.SipLogger
import uniffi.sipster_core.AudioDeviceInfo
import uniffi.sipster_core.CallPhase
import uniffi.sipster_core.CallQualityStats
import uniffi.sipster_core.CodecPreference
import uniffi.sipster_core.SipAccountConfig
import uniffi.sipster_core.SipCallState
import uniffi.sipster_core.SipCore
import uniffi.sipster_core.SipCoreInterface
import uniffi.sipster_core.SipEventListener
import uniffi.sipster_core.SipRegistrationState
import uniffi.sipster_core.SipTransport
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RecordingStatus(
    val isRecording: Boolean = false,
    val path: String = "",
)

/**
 * Reactive repository wrapping the UniFFI [SipCore] native engine and [SipEventListener]
 * callbacks into Kotlin [StateFlow]s on [Dispatchers.IO].
 */
class SipRepository(
    private val storage: SipStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val recordingsDirProvider: () -> File = { defaultRecordingsDir() },
    private val onRecordingSaved: (File) -> Unit = {},
    private val coreFactory: (SipEventListener) -> SipCoreInterface = { listener -> SipCore(listener) },
    private val hasNetworkConnectivity: () -> Boolean = { true },
) : AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val commandQueue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val coreLock = Any()

    @Volatile
    private var core: SipCoreInterface? = null

    private val _registrationState = MutableStateFlow(
        SipRegistrationState(
            registered = false,
            status = "Unregistered",
            accountName = "",
            transport = "",
        ),
    )
    val registrationState: StateFlow<SipRegistrationState> = _registrationState.asStateFlow()

    private val _callState = MutableStateFlow(idleCallState())
    val callState: StateFlow<SipCallState> = _callState.asStateFlow()

    private val _qualityStats = MutableStateFlow<CallQualityStats?>(null)
    val qualityStats: StateFlow<CallQualityStats?> = _qualityStats.asStateFlow()

    private val _recordingStatus = MutableStateFlow(RecordingStatus())
    val recordingStatus: StateFlow<RecordingStatus> = _recordingStatus.asStateFlow()

    private val _audioDevices = MutableStateFlow<List<AudioDeviceInfo>>(emptyList())
    val audioDevices: StateFlow<List<AudioDeviceInfo>> = _audioDevices.asStateFlow()

    private val _callConnectedAtMs = MutableStateFlow<Long?>(null)
    val callConnectedAtMs: StateFlow<Long?> = _callConnectedAtMs.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    // Session tracking guarded by sessionLock
    private val sessionLock = Any()
    private val retryLock = Any()
    private var previousPhase: CallPhase = CallPhase.IDLE
    private var sessionNumber: String = ""
    private var sessionDisplayName: String = ""
    private var pendingOutgoingName: String = ""
    private var sessionDirection: Int = CallDirection.OUTGOING
    private var sessionStartedAtMs: Long = 0L
    private var sessionConnectedAtMs: Long = 0L
    private var sessionRecordingPath: String? = null

    private var lastConfiguredConfig: SipAccountConfig? = null
    private var lastConfigureAtMs: Long = 0L
    private var networkFailurePendingRetry: Boolean = false
    private var userUnregistered: Boolean = false
    private var retryAttempt: Int = 0
    private var retryJob: Job? = null

    private val listener = object : SipEventListener {
        override fun onRegistrationChanged(state: SipRegistrationState) {
            _registrationState.value = state
            SipLogger.log("SIP", "Registration: ${state.status} (registered=${state.registered}, account=${state.accountName})")
            if (state.registered) {
                resetRetryState()
            } else if (isNetworkFailureMessage(state.status)) {
                markNetworkFailureAndScheduleRetry()
            }
        }

        override fun onCallChanged(state: SipCallState) {
            SipLogger.log("SIP", "Call state: ${state.phase} remote=${state.remoteUri} detail=${state.detail}")
            handleCallStateUpdate(state)
        }

        override fun onQualityStats(stats: CallQualityStats) {
            _qualityStats.value = stats
        }

        override fun onRecordingChanged(recording: Boolean, path: String) {
            synchronized(sessionLock) {
                if (path.isNotBlank()) {
                    sessionRecordingPath = path
                }
            }
            _recordingStatus.value = RecordingStatus(isRecording = recording, path = path)
        }

        override fun onError(message: String) {
            SipLogger.log("SIP", message, isError = true)
            if (isNetworkFailureMessage(message)) {
                markNetworkFailureAndScheduleRetry()
            }
            _errors.tryEmit(message)
        }
    }

    init {
        scope.launch {
            for (action in commandQueue) {
                action()
            }
        }
    }

    /** Ensures the native [SipCore] engine is initialized and refreshes audio devices. */
    fun initialize() {
        enqueueCommand("Failed to initialize SIP core") {
            val instance = ensureCore()
            _audioDevices.value = instance.listAudioDevices()
        }
    }

    fun registerAccount(account: SavedAccount) {
        synchronized(retryLock) {
            userUnregistered = false
            retryJob?.cancel()
            retryJob = null
        }
        enqueueCommand("Registration failed") {
            val instance = ensureCore()
            val config = effectiveUniffiConfig(account)
            if (shouldSkipDuplicateConfigure(config)) return@enqueueCommand
            instance.configureAndRegister(config)
            applyPreferredAudioDevices(instance)
        }
    }

    fun registerActiveAccount() {
        synchronized(retryLock) {
            userUnregistered = false
            retryJob?.cancel()
            retryJob = null
        }
        enqueueCommand("Registration failed") {
            val active = storage.getActiveAccount()
            if (active == null) {
                _registrationState.value = SipRegistrationState(
                    registered = false,
                    status = "No account configured",
                    accountName = "",
                    transport = "",
                )
                return@enqueueCommand
            }
            val instance = ensureCore()
            val config = effectiveUniffiConfig(active)
            if (shouldSkipDuplicateConfigure(config)) return@enqueueCommand
            instance.configureAndRegister(config)
            applyPreferredAudioDevices(instance)
        }
    }

    fun unregister() {
        synchronized(retryLock) {
            userUnregistered = true
            networkFailurePendingRetry = false
            retryAttempt = 0
            retryJob?.cancel()
            retryJob = null
            lastConfiguredConfig = null
            lastConfigureAtMs = 0L
        }
        enqueueCommand("Unregister failed") {
            val instance = core
            if (instance != null) {
                instance.unregister()
            } else {
                val active = storage.getActiveAccount()
                _registrationState.value = SipRegistrationState(
                    registered = false,
                    status = "Offline",
                    accountName = active?.username.orEmpty(),
                    transport = active?.transport?.uppercase().orEmpty(),
                )
            }
        }
    }

    fun placeCall(target: String, pendingDisplayName: String = "") {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return
        synchronized(sessionLock) {
            pendingOutgoingName = pendingDisplayName.trim()
        }
        enqueueCommand("Failed to place call") {
            val instance = ensureCore()
            val active = storage.getActiveAccount()
            if (active != null) {
                instance.placeCallWithConfig(effectiveUniffiConfig(active), trimmed)
                applyPreferredAudioDevices(instance)
            } else {
                instance.placeCall(trimmed)
            }
        }
    }

    fun answerCall() {
        scope.launch {
            runCatching { ensureCore().answerCall() }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to answer call") }
        }
    }

    fun hangupCall() {
        scope.launch {
            runCatching { ensureCore().hangupCall() }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to hang up") }
        }
    }

    fun setHold(held: Boolean) {
        scope.launch {
            runCatching { ensureCore().setHold(held) }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to update hold state") }
        }
    }

    fun transferCall(target: String) {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            runCatching { ensureCore().transferCall(trimmed) }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Call transfer failed") }
        }
    }

    fun sendDtmf(digits: String) {
        if (digits.isEmpty()) return
        scope.launch {
            runCatching { ensureCore().sendDtmf(digits) }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to send DTMF") }
        }
    }

    fun setMuted(muted: Boolean) {
        scope.launch {
            runCatching { ensureCore().setMuted(muted) }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to set mute") }
        }
    }

    fun startRecording(customPath: String? = null) {
        scope.launch {
            runCatching {
                val path = customPath?.takeIf { it.isNotBlank() } ?: nextRecordingPath()
                ensureCore().startRecording(path)
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Failed to start recording")
            }
        }
    }

    fun stopRecording() {
        scope.launch {
            runCatching { ensureCore().stopRecording() }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to stop recording") }
        }
    }

    fun refreshAudioDevices() {
        scope.launch {
            runCatching {
                _audioDevices.value = ensureCore().listAudioDevices()
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Failed to enumerate audio devices")
            }
        }
    }

    fun setAudioDevices(inputId: String?, outputId: String?) {
        storage.setPreferredAudioDevices(inputId, outputId)
        scope.launch {
            runCatching { ensureCore().setAudioDevices(inputId, outputId) }
                .onFailure { err -> _errors.tryEmit(err.message ?: "Failed to set audio devices") }
        }
    }

    fun onNetworkChanged() {
        enqueueCommand("Network rebind failed") {
            if (storage.getSettings().incomingCallsEnabled || _callState.value.phase != CallPhase.IDLE) {
                core?.onNetworkChanged()
            }
        }
    }

    /** Direct low-latency PCM capture push for Android AudioRecord loop. */
    fun pushCapturePcm(samples: ShortArray) {
        core?.pushCapturePcm(samples.asList())
    }

    /** Direct low-latency PCM playback pull for Android AudioTrack loop. */
    fun popPlaybackPcm(frameSamples: Int): ShortArray {
        val list = core?.popPlaybackPcm(frameSamples.coerceAtLeast(0).toUInt()) ?: return ShortArray(0)
        return list.toShortArray()
    }

    /** Exposes this repository through the multiplatform [SipGateway] contract for `commonMain` ViewModels. */
    fun asGateway(): SipGateway = object : SipGateway {
        override val registrationState: StateFlow<SipRegistrationSnapshot> =
            this@SipRepository.registrationState
                .map { it.toSnapshot() }
                .stateIn(scope, SharingStarted.Eagerly, this@SipRepository.registrationState.value.toSnapshot())

        override val callState: StateFlow<SipCallSnapshot> =
            this@SipRepository.callState
                .map { it.toSnapshot() }
                .stateIn(scope, SharingStarted.Eagerly, this@SipRepository.callState.value.toSnapshot())

        override val qualityStats: StateFlow<CallQualitySnapshot?> =
            this@SipRepository.qualityStats
                .map { it?.toSnapshot() }
                .stateIn(scope, SharingStarted.Eagerly, this@SipRepository.qualityStats.value?.toSnapshot())

        override val recordingStatus: StateFlow<CallRecordingStatus> =
            this@SipRepository.recordingStatus
                .map { CallRecordingStatus(isRecording = it.isRecording, path = it.path) }
                .stateIn(
                    scope,
                    SharingStarted.Eagerly,
                    CallRecordingStatus(
                        isRecording = this@SipRepository.recordingStatus.value.isRecording,
                        path = this@SipRepository.recordingStatus.value.path,
                    ),
                )

        override val audioDevices: StateFlow<List<AudioDeviceSnapshot>> =
            this@SipRepository.audioDevices
                .map { devices -> devices.map { it.toSnapshot() } }
                .stateIn(
                    scope,
                    SharingStarted.Eagerly,
                    this@SipRepository.audioDevices.value.map { it.toSnapshot() },
                )

        override val callConnectedAtMs: StateFlow<Long?> = this@SipRepository.callConnectedAtMs
        override val errors: SharedFlow<String> = this@SipRepository.errors

        override fun initialize() = this@SipRepository.initialize()
        override fun registerAccount(account: SavedAccount) = this@SipRepository.registerAccount(account)
        override fun registerActiveAccount() = this@SipRepository.registerActiveAccount()
        override fun unregister() = this@SipRepository.unregister()
        override fun placeCall(target: String, pendingDisplayName: String) =
            this@SipRepository.placeCall(target, pendingDisplayName)
        override fun answerCall() = this@SipRepository.answerCall()
        override fun hangupCall() = this@SipRepository.hangupCall()
        override fun setHold(held: Boolean) = this@SipRepository.setHold(held)
        override fun transferCall(target: String) = this@SipRepository.transferCall(target)
        override fun sendDtmf(digits: String) = this@SipRepository.sendDtmf(digits)
        override fun setMuted(muted: Boolean) = this@SipRepository.setMuted(muted)
        override fun startRecording(customPath: String?) = this@SipRepository.startRecording(customPath)
        override fun stopRecording() = this@SipRepository.stopRecording()
        override fun refreshAudioDevices() = this@SipRepository.refreshAudioDevices()
        override fun setAudioDevices(inputId: String?, outputId: String?) =
            this@SipRepository.setAudioDevices(inputId, outputId)
        override fun onNetworkChanged() = this@SipRepository.onNetworkChanged()
    }

    override fun close() {
        commandQueue.close()
        scope.cancel()
        synchronized(coreLock) {
            val instance = core
            core = null
            if (instance is AutoCloseable) {
                runCatching { instance.close() }
            }
        }
    }

    private fun enqueueCommand(fallbackError: String, block: suspend () -> Unit) {
        commandQueue.trySend {
            runCatching { block() }
                .onFailure { err -> _errors.tryEmit(err.message ?: fallbackError) }
        }
    }

    private fun effectiveUniffiConfig(account: SavedAccount): SipAccountConfig {
        val settings = storage.getSettings()
        return account.copy(
            codecPreference = account.codecPreference.takeIf { it.isNotBlank() && it != "auto" }
                ?: settings.codecPreference,
            echoCancellation = settings.audioEffectsEnabled && account.echoCancellation,
        ).toUniffiConfig()
    }

    private fun ensureCore(): SipCoreInterface {
        core?.let { return it }
        synchronized(coreLock) {
            core?.let { return it }
            return coreFactory(listener).also { core = it }
        }
    }

    private fun applyPreferredAudioDevices(instance: SipCoreInterface) {
        val settings = storage.getSettings()
        if (settings.preferredInputDeviceId != null || settings.preferredOutputDeviceId != null) {
            instance.setAudioDevices(
                settings.preferredInputDeviceId,
                settings.preferredOutputDeviceId,
            )
        }
    }

    private fun handleCallStateUpdate(state: SipCallState) {
        if (state.phase == CallPhase.INCOMING && !storage.getSettings().incomingCallsEnabled) {
            hangupCall()
            return
        }
        val now = currentEpochMs()
        var finalizedCall: FinalizedCall? = null
        var shouldAutoRecord = false
        var resolvedState = state

        synchronized(sessionLock) {
            val cleanedNumber = SipStorage.cleanSipNumber(state.remoteUri)
            if (state.phase != CallPhase.IDLE) {
                val rawName = state.displayName.trim()
                val cleanedName = if (
                    rawName.startsWith("sip:", ignoreCase = true) ||
                    rawName.startsWith("sips:", ignoreCase = true)
                ) {
                    SipStorage.cleanSipNumber(rawName)
                } else {
                    rawName
                }

                val candidateName = when {
                    cleanedName.isNotBlank() && !cleanedName.equals(cleanedNumber, ignoreCase = true) -> cleanedName
                    pendingOutgoingName.isNotBlank() -> pendingOutgoingName
                    sessionDisplayName.isNotBlank() && sessionNumber.equals(cleanedNumber, ignoreCase = true) -> sessionDisplayName
                    cleanedNumber.isNotBlank() -> storage.resolveContactName(cleanedNumber)
                    else -> ""
                }

                if (previousPhase == CallPhase.IDLE || sessionStartedAtMs == 0L) {
                    sessionStartedAtMs = now
                    sessionConnectedAtMs = 0L
                    sessionRecordingPath = null
                    sessionDirection = if (state.phase == CallPhase.INCOMING) {
                        CallDirection.INCOMING
                    } else {
                        CallDirection.OUTGOING
                    }
                    sessionNumber = cleanedNumber
                    sessionDisplayName = candidateName
                    _callConnectedAtMs.value = null
                } else {
                    if (sessionNumber.isBlank() && cleanedNumber.isNotBlank()) {
                        sessionNumber = cleanedNumber
                    }
                    if (candidateName.isNotBlank()) {
                        sessionDisplayName = candidateName
                    }
                }

                if (sessionDisplayName.isNotBlank()) {
                    resolvedState = state.copy(displayName = sessionDisplayName)
                }

                if (state.phase == CallPhase.ACTIVE && sessionConnectedAtMs == 0L) {
                    sessionConnectedAtMs = now
                    _callConnectedAtMs.value = now
                    if (storage.getSettings().autoRecordEnabled && !state.isRecording) {
                        shouldAutoRecord = true
                    }
                }
            } else if (previousPhase != CallPhase.IDLE) {
                val recordedNumber = sessionNumber.ifBlank { cleanedNumber }
                val recordedName = sessionDisplayName
                val startedAt = sessionStartedAtMs.takeIf { it > 0L } ?: now
                val connectedAt = sessionConnectedAtMs
                val durationSec = if (connectedAt > 0L) {
                    ((now - connectedAt) / 1000L).coerceAtLeast(1L)
                } else {
                    0L
                }
                val direction = if (sessionDirection == CallDirection.INCOMING && connectedAt == 0L) {
                    CallDirection.MISSED
                } else {
                    sessionDirection
                }
                val recordingPath = sessionRecordingPath

                sessionNumber = ""
                sessionDisplayName = ""
                pendingOutgoingName = ""
                sessionDirection = CallDirection.OUTGOING
                sessionStartedAtMs = 0L
                sessionConnectedAtMs = 0L
                sessionRecordingPath = null
                _callConnectedAtMs.value = null
                _qualityStats.value = null
                _recordingStatus.value = RecordingStatus()

                if (recordedNumber.isNotBlank()) {
                    finalizedCall = FinalizedCall(
                        number = recordedNumber,
                        displayName = recordedName,
                        direction = direction,
                        startedAt = startedAt,
                        durationSec = durationSec,
                        recordingPath = recordingPath,
                    )
                }
            }
            previousPhase = state.phase
        }

        _callState.value = resolvedState

        if (shouldAutoRecord) {
            startRecording()
        }
        finalizedCall?.let { call ->
            scope.launch {
                val resolvedName = if (call.displayName.isBlank() || call.displayName == call.number) {
                    storage.resolveContactName(call.number)
                } else {
                    call.displayName
                }
                val recFile = call.recordingPath?.let(::File)
                val validRecPath = recFile?.takeIf { it.exists() && it.length() > 44L }?.absolutePath
                val recBytes = recFile?.takeIf { validRecPath != null }?.length() ?: 0L
                if (validRecPath != null && recFile != null) {
                    runCatching { onRecordingSaved(recFile) }
                }
                storage.recordCall(
                    number = call.number,
                    displayName = resolvedName,
                    direction = call.direction,
                    startedAt = call.startedAt,
                    durationSec = call.durationSec,
                    recordingPath = validRecPath,
                    recordingSizeBytes = recBytes,
                )
            }
        }
    }

    private fun shouldSkipDuplicateConfigure(config: SipAccountConfig): Boolean {
        val now = currentEpochMs()
        synchronized(retryLock) {
            val sameConfig = lastConfiguredConfig == config
            val withinWindow = now - lastConfigureAtMs < REGISTER_DEDUP_WINDOW_MS
            if (sameConfig && withinWindow && !networkFailurePendingRetry) {
                return true
            }
            lastConfiguredConfig = config
            lastConfigureAtMs = now
            networkFailurePendingRetry = false
            return false
        }
    }

    private fun resetRetryState() {
        synchronized(retryLock) {
            networkFailurePendingRetry = false
            retryAttempt = 0
            retryJob?.cancel()
            retryJob = null
        }
    }

    private fun markNetworkFailureAndScheduleRetry() {
        val delayMs: Long
        synchronized(retryLock) {
            networkFailurePendingRetry = true
            if (userUnregistered || !storage.getSettings().incomingCallsEnabled) {
                return
            }
            if (retryAttempt >= MAX_REGISTER_RETRIES) {
                return
            }
            if (!hasNetworkConnectivity()) {
                return
            }
            if (retryJob?.isActive == true) {
                return
            }
            delayMs = RETRY_BACKOFF_MS[retryAttempt.coerceAtMost(RETRY_BACKOFF_MS.lastIndex)]
            retryAttempt += 1
            retryJob = scope.launch {
                delay(delayMs)
                synchronized(retryLock) {
                    retryJob = null
                    if (userUnregistered || _registrationState.value.registered || !hasNetworkConnectivity()) {
                        return@launch
                    }
                }
                val active = storage.getActiveAccount() ?: return@launch
                enqueueCommand("Registration retry failed") {
                    val instance = ensureCore()
                    val config = effectiveUniffiConfig(active)
                    synchronized(retryLock) {
                        lastConfiguredConfig = config
                        lastConfigureAtMs = currentEpochMs()
                        networkFailurePendingRetry = false
                    }
                    instance.configureAndRegister(config)
                    applyPreferredAudioDevices(instance)
                }
            }
        }
    }

    private fun isNetworkFailureMessage(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("unreachable") ||
            lower.contains("timed out") ||
            lower.contains("timeout") ||
            lower.contains("dns") ||
            lower.contains("lookup") ||
            lower.contains("connection lost") ||
            lower.contains("network")
    }

    private fun nextRecordingPath(): String {
        val dir = recordingsDirProvider()
        dir.mkdirs()
        val rawNumber: String
        val rawName: String
        val direction: Int
        synchronized(sessionLock) {
            rawNumber = sessionNumber
            rawName = sessionDisplayName
            direction = sessionDirection
        }
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .format(ZonedDateTime.now())
        val dirTag = if (direction == CallDirection.INCOMING) "in" else "out"
        val number = rawNumber
            .replace(Regex("[^A-Za-z0-9_+-]"), "")
            .ifBlank { "call" }
        val resolvedName = if (rawName.isBlank() || rawName == rawNumber) {
            storage.resolveContactName(rawNumber)
        } else {
            rawName
        }
        val safeName = resolvedName
            .trim()
            .replace(Regex("[^A-Za-z0-9_.-]+"), "_")
            .trim('_')
            .takeIf { it.isNotBlank() && it != number }
        val filename = buildString {
            append(timestamp)
            append('_').append(dirTag)
            append('_').append(number)
            if (safeName != null) {
                append('_').append(safeName)
            }
            append(".wav")
        }
        return File(dir, filename).absolutePath
    }

    private data class FinalizedCall(
        val number: String,
        val displayName: String,
        val direction: Int,
        val startedAt: Long,
        val durationSec: Long,
        val recordingPath: String?,
    )

    companion object {
        private const val REGISTER_DEDUP_WINDOW_MS = 2_000L
        private const val MAX_REGISTER_RETRIES = 5
        private val RETRY_BACKOFF_MS = longArrayOf(2_000L, 5_000L, 10_000L, 20_000L)

        fun idleCallState(): SipCallState = SipCallState(
            phase = CallPhase.IDLE,
            remoteUri = "",
            displayName = "",
            codecName = "",
            sampleRate = 0u,
            detail = "",
            isHeld = false,
            isMuted = false,
            isRecording = false,
        )

        fun defaultRecordingsDir(): File {
            val base = File(System.getProperty("user.home"), ".local/share/sipster/recordings")
            return base
        }
    }
}

fun SavedAccount.toUniffiConfig(): SipAccountConfig = SipAccountConfig(
    username = username,
    password = password,
    server = server,
    port = port.coerceIn(1, 65535).toUShort(),
    transport = if (transport.equals("tcp", ignoreCase = true)) SipTransport.TCP else SipTransport.UDP,
    displayName = displayName.ifBlank { label },
    codecPreference = when (codecPreference.lowercase()) {
        "opus_first" -> CodecPreference.OPUS_FIRST
        "pcmu_first" -> CodecPreference.PCMU_FIRST
        "pcma_only" -> CodecPreference.PCMA_ONLY
        "pcmu_only" -> CodecPreference.PCMU_ONLY
        // G.722, G.729, and GSM preferences are persisted and negotiate via AUTO on the current native engine.
        "g722_first", "g722_only", "g729_first", "g729_only", "gsm_first", "gsm_only" -> CodecPreference.AUTO
        else -> CodecPreference.AUTO
    },
    stunServer = stunServer,
    echoCancellation = echoCancellation,
)

private fun SipRegistrationState.toSnapshot(): SipRegistrationSnapshot = SipRegistrationSnapshot(
    registered = registered,
    status = status,
    accountName = accountName,
    transport = transport,
)

private fun SipCallState.toSnapshot(): SipCallSnapshot = SipCallSnapshot(
    phase = when (phase) {
        CallPhase.IDLE -> SipCallPhase.IDLE
        CallPhase.INCOMING -> SipCallPhase.INCOMING
        CallPhase.DIALING -> SipCallPhase.DIALING
        CallPhase.RINGING -> SipCallPhase.RINGING
        CallPhase.ACTIVE -> SipCallPhase.ACTIVE
        CallPhase.HOLD -> SipCallPhase.HOLD
    },
    remoteUri = remoteUri,
    displayName = displayName,
    codecName = codecName,
    sampleRate = sampleRate.toInt(),
    detail = detail,
    isHeld = isHeld,
    isMuted = isMuted,
    isRecording = isRecording,
)

private fun CallQualityStats.toSnapshot(): CallQualitySnapshot = CallQualitySnapshot(
    codecName = codecName,
    sampleRate = sampleRate.toInt(),
    packetsRx = packetsRx.toLong(),
    packetsLost = packetsLost.toLong(),
    jitterMs = jitterMs,
    rttMs = rttMs,
    mos = mos,
    signalLevel = signalLevel.toInt(),
)

private fun AudioDeviceInfo.toSnapshot(): AudioDeviceSnapshot = AudioDeviceSnapshot(
    id = id,
    name = name,
    isInput = isInput,
    isOutput = isOutput,
    isDefault = isDefault,
    backend = backend,
)
