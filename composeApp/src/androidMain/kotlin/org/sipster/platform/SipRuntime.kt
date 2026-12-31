package org.sipster.platform

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.sipster.db.DatabaseDriverFactory
import org.sipster.db.SipsterDatabase
import org.sipster.domain.AmarIpClient
import org.sipster.domain.OfflineMissedCallSyncManager
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipKeepAlivePolicy
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.domain.SipServiceNotificationPolicy
import org.sipster.util.SipLogger
import org.sipster.sip.SipRepository
import org.sipster.storage.AndroidKeystoreCredentialCipher
import org.sipster.storage.BalancePortalStore
import org.sipster.storage.CredentialCipher
import org.sipster.storage.SipStorage
import org.sipster.viewmodel.SipViewModel
import uniffi.sipster_core.CallPhase
import java.io.File

/**
 * Process-wide Android runtime coordinating [SipRepository], [SipAudioEngine], [SipCallService],
 * [SipConnectionService], [SipNetworkMonitor], and the shared [SipViewModel].
 */
class SipRuntime private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings: Settings = Settings()
    private val credentialCipher: CredentialCipher = AndroidKeystoreCredentialCipher()
    val balancePortalStore: BalancePortalStore = BalancePortalStore(
        settings = settings,
        cipher = credentialCipher,
    )
    private val database: SipsterDatabase = SipsterDatabase(DatabaseDriverFactory(appContext).createDriver())
    val storage: SipStorage = SipStorage(
        database = database,
        settings = settings,
        credentialCipher = credentialCipher,
    )
    private val amarIpClient: AmarIpClient = AmarIpClient(
        settings = settings,
        credentialCipher = credentialCipher,
    )

    val missedCallSyncManager: OfflineMissedCallSyncManager = OfflineMissedCallSyncManager(
        storage = storage,
        settings = settings,
        credentialCipher = credentialCipher,
        onLog = { message, isError -> SipLogger.log("CDR", message, isError) },
    )

    @Volatile
    private var lastRegisteredState: Boolean = false

    val repository: SipRepository = SipRepository(
        storage = storage,
        recordingsDirProvider = { File(appContext.filesDir, "recordings") },
        onRecordingSaved = { file -> exportRecordingToSipRecordings(appContext, file) },
        hasNetworkConnectivity = { SipNetworkMonitor.hasValidatedInternet() },
    )

    val audioEngine: SipAudioEngine = SipAudioEngine(
        context = appContext,
        pushCapturePcm = { samples -> repository.pushCapturePcm(samples) },
        popPlaybackPcm = { count -> repository.popPlaybackPcm(count) },
    )

    val wakeLockManager: SipWakeLockManager = SipWakeLockManager(appContext)

    val viewModel: SipViewModel = SipViewModel(
        storage = storage,
        sipGateway = repository.asGateway(),
        amarIpGateway = amarIpClient,
        appVersion = "v3.0.0",
    )

    @Volatile
    private var appInForeground: Boolean = false

    @Volatile
    private var previousPhase: SipCallPhase = SipCallPhase.IDLE

    @Volatile
    private var telecomInitiatedCall: Boolean = false

    private sealed interface ServiceMode {
        data object Stopped : ServiceMode
        data class Status(
            val text: String,
            val expandedLines: List<String> = emptyList(),
        ) : ServiceMode
        data class Call(
            val caller: String,
            val incoming: Boolean,
            val onHold: Boolean,
            val fromTelecom: Boolean = false,
            val silenced: Boolean = false,
        ) : ServiceMode
    }

    @Volatile
    private var lastServiceMode: ServiceMode? = null

    init {
        SipConnectionService.registerPhoneAccount(appContext)

        audioEngine.setOnRouteChangedListener {
            viewModel.setSpeakerOn(audioEngine.isSpeakerOn())
            updateWakeLocks(repository.callState.value.phase.toDomainPhase())
        }

        storage.settingsFlow
            .map { it.audioEffectsEnabled }
            .distinctUntilChanged()
            .onEach { enabled -> audioEngine.setAudioEffectsEnabled(enabled) }
            .launchIn(scope)

        storage.settingsFlow
            .map { it.preferredOutputDeviceId }
            .distinctUntilChanged()
            .onEach { outputId -> audioEngine.applyPreferredOutputDevice(outputId) }
            .launchIn(scope)

        viewModel.uiState
            .map { it.call.isSpeakerOn }
            .distinctUntilChanged()
            .onEach { speakerOn ->
                if (audioEngine.isSpeakerOn() != speakerOn) {
                    audioEngine.setSpeaker(speakerOn)
                }
                updateWakeLocks(repository.callState.value.phase.toDomainPhase())
            }
            .launchIn(scope)

        repository.callState
            .onEach { call -> handleCallTransition(call.phase.toDomainPhase()) }
            .launchIn(scope)

        repository.registrationState
            .onEach { reg ->
                val wasRegistered = lastRegisteredState
                lastRegisteredState = reg.registered
                if (reg.registered && !wasRegistered) {
                    scope.launch { missedCallSyncManager.sync(isReconnect = true) }
                }
                val activeAccount = storage.getActiveAccount()
                val incomingEnabled = storage.getSettings().incomingCallsEnabled
                val keepAliveEnabled = SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                    hasEnabledAccounts = activeAccount != null,
                    incomingCallsEnabled = incomingEnabled,
                    isExplicitStop = SipKeepAliveScheduler.isExplicitlyStopped(appContext),
                )
                if (reg.registered || (activeAccount != null && incomingEnabled)) {
                    SipKeepAliveScheduler.setExplicitlyStopped(appContext, false)
                    SipKeepAliveScheduler.sync(appContext, enabled = keepAliveEnabled)
                    SipNetworkMonitor.start(
                        context = appContext,
                        isRegistered = { repository.registrationState.value.registered },
                        onNetworkChanged = {
                            if (repository.registrationState.value.registered || repository.callState.value.phase != CallPhase.IDLE) {
                                repository.onNetworkChanged()
                            } else {
                                repository.registerActiveAccount()
                            }
                        },
                    )
                } else if (
                    activeAccount == null ||
                    (!incomingEnabled && repository.callState.value.phase == CallPhase.IDLE)
                ) {
                    SipKeepAliveScheduler.sync(appContext, enabled = false)
                    SipNetworkMonitor.stop()
                }
                updateForegroundService()
            }
            .launchIn(scope)

        storage.settingsFlow
            .map { it.statusNotificationsEnabled }
            .distinctUntilChanged()
            .onEach { updateForegroundService() }
            .launchIn(scope)

        storage.settingsFlow
            .map { it.systemDialerIntegrationEnabled }
            .distinctUntilChanged()
            .onEach { enabled ->
                if (enabled) {
                    SipConnectionService.registerCallProviderAccount(appContext)
                } else {
                    SipConnectionService.unregisterCallProviderAccount(appContext)
                }
            }
            .launchIn(scope)

        viewModel.initialize()
    }

    fun onAppForeground() {
        appInForeground = true
        if (storage.getSettings().incomingCallsEnabled) {
            val active = storage.getActiveAccount()
            val reg = repository.registrationState.value
            if (active != null && !reg.registered && reg.status != "Connecting...") {
                repository.registerAccount(active)
            }
        }
        val phase = viewModel.uiState.value.call.snapshot.phase
        if (phase == SipCallPhase.DIALING || phase == SipCallPhase.RINGING || phase == SipCallPhase.ACTIVE) {
            updateForegroundService(force = true)
        }
        AndroidContactsSync.syncAsync(appContext, storage, settings)
        scope.launch { missedCallSyncManager.sync(isReconnect = false) }
    }

    fun onAppBackground() {
        appInForeground = false
        val callPhase = viewModel.uiState.value.call.snapshot.phase
        if (!storage.getSettings().incomingCallsEnabled && callPhase == SipCallPhase.IDLE) {
            repository.unregister()
        }
    }

    fun answerCall() {
        viewModel.answerCall()
    }

    fun silenceIncomingCall() {
        val callState = viewModel.uiState.value.call
        if (!callState.isIncoming || callState.isIncomingSilenced) return
        viewModel.toggleSilenceIncoming()
        SipCallService.silenceRinger(appContext)
        updateForegroundService(force = true)
    }

    fun hangupCall() {
        viewModel.hangupCall()
    }

    fun setHold(held: Boolean) {
        repository.setHold(held)
    }

    fun sendDtmf(digit: String) {
        repository.sendDtmf(digit)
    }

    fun placeCallFromTelecom(target: String, displayName: String = "") {
        val active = storage.getActiveAccount()
        if (active == null) {
            SipConnectionService.syncCallPhase(SipCallPhase.IDLE)
            return
        }
        telecomInitiatedCall = true
        if (!repository.registrationState.value.registered) {
            repository.registerAccount(active)
        }
        viewModel.placeCall(target, displayName)
    }

    fun setMutedFromTelecom(muted: Boolean) {
        audioEngine.setMuted(muted)
        repository.setMuted(muted)
    }

    fun setSpeakerFromTelecom(on: Boolean) {
        audioEngine.setSpeaker(on)
        viewModel.setSpeakerOn(on)
    }

    fun setBluetoothFromTelecom(on: Boolean) {
        audioEngine.setBluetooth(on)
    }

    private fun handleCallTransition(phase: SipCallPhase) {
        val state = viewModel.uiState.value.call
        val prev = previousPhase
        previousPhase = phase

        when (phase) {
            SipCallPhase.INCOMING -> {
                if (!storage.getSettings().incomingCallsEnabled) {
                    repository.hangupCall()
                    return
                }
                if (prev == SipCallPhase.IDLE) {
                    SipConnectionService.notifyIncomingCall(
                        context = appContext,
                        remoteUri = state.snapshot.remoteUri,
                        displayName = state.callerTitle,
                    )
                }
                SipConnectionService.syncCallPhase(phase)
            }

            SipCallPhase.DIALING -> {
                if (prev == SipCallPhase.IDLE && !SipConnectionService.hasActiveConnection()) {
                    SipConnectionService.notifyOutgoingCall(
                        context = appContext,
                        remoteUri = state.snapshot.remoteUri,
                        displayName = state.callerTitle,
                        forceSelfManaged = telecomInitiatedCall,
                    )
                }
                SipConnectionService.syncCallPhase(phase)
            }

            SipCallPhase.RINGING -> {
                if (prev == SipCallPhase.IDLE && !SipConnectionService.hasActiveConnection()) {
                    SipConnectionService.notifyOutgoingCall(
                        context = appContext,
                        remoteUri = state.snapshot.remoteUri,
                        displayName = state.callerTitle,
                        forceSelfManaged = telecomInitiatedCall,
                    )
                }
                if (state.isSpeakerOn) {
                    audioEngine.setSpeaker(true)
                } else {
                    audioEngine.applyPreferredOutputDevice(storage.getSettings().preferredOutputDeviceId)
                }
                audioEngine.startRingback()
                SipConnectionService.syncCallPhase(phase)
            }

            SipCallPhase.ACTIVE -> {
                audioEngine.setAudioEffectsEnabled(storage.getSettings().audioEffectsEnabled)
                audioEngine.applyPreferredOutputDevice(storage.getSettings().preferredOutputDeviceId)
                audioEngine.setSpeaker(state.isSpeakerOn)
                audioEngine.setMuted(state.snapshot.isMuted)
                audioEngine.start()
                SipConnectionService.syncCallPhase(phase)
            }

            SipCallPhase.HOLD -> {
                audioEngine.stop()
                SipConnectionService.syncCallPhase(phase)
            }

            SipCallPhase.IDLE -> {
                telecomInitiatedCall = false
                audioEngine.release()
                SipConnectionService.syncCallPhase(phase)
                if (!storage.getSettings().incomingCallsEnabled) {
                    repository.unregister()
                }
            }
        }

        if (phase == SipCallPhase.ACTIVE) {
            audioEngine.setMuted(state.snapshot.isMuted)
        }
        updateWakeLocks(phase)
        updateForegroundService(force = phase == SipCallPhase.ACTIVE)
    }

    private fun updateWakeLocks(phase: SipCallPhase) {
        wakeLockManager.updateForCall(
            phase = phase,
            isSpeakerOn = audioEngine.isSpeakerOn(),
            isBluetoothOn = audioEngine.isBluetoothOn(),
        )
    }

    private fun updateForegroundService(force: Boolean = false) {
        val callState = repository.callState.value
        val reg = repository.registrationState.value
        val settingsSnapshot = storage.getSettings()
        val caller = viewModel.uiState.value.call.callerTitle

        val nextMode: ServiceMode = when {
            callState.phase != CallPhase.IDLE -> ServiceMode.Call(
                caller = caller,
                incoming = callState.phase == CallPhase.INCOMING,
                onHold = callState.phase == CallPhase.HOLD,
                fromTelecom = telecomInitiatedCall,
                silenced = viewModel.uiState.value.call.isIncomingSilenced,
            )
            reg.registered && settingsSnapshot.statusNotificationsEnabled -> {
                val accounts = storage.listAccounts()
                val activeId = storage.getActiveAccountId() ?: accounts.firstOrNull()?.id
                val summary = SipServiceNotificationPolicy.buildSummary(
                    accounts = accounts,
                    activeAccountId = activeId,
                    registration = SipRegistrationSnapshot(
                        registered = reg.registered,
                        status = reg.status,
                        accountName = reg.accountName,
                        transport = reg.transport,
                    ),
                    isConnected = SipNetworkMonitor.hasValidatedInternet(),
                )
                ServiceMode.Status(summary.collapsedText, summary.expandedLines)
            }
            else -> ServiceMode.Stopped
        }

        if (!force && nextMode == lastServiceMode) return
        lastServiceMode = nextMode

        when (nextMode) {
            is ServiceMode.Call -> SipCallService.startCall(
                context = appContext,
                caller = nextMode.caller,
                incoming = nextMode.incoming,
                onHold = nextMode.onHold,
                fromTelecom = nextMode.fromTelecom,
                silenced = nextMode.silenced,
            )
            is ServiceMode.Status -> SipCallService.startStatus(
                appContext,
                nextMode.text,
                nextMode.expandedLines,
            )
            ServiceMode.Stopped -> SipCallService.stop(appContext)
        }
    }

    private fun CallPhase.toDomainPhase(): SipCallPhase = when (this) {
        CallPhase.IDLE -> SipCallPhase.IDLE
        CallPhase.INCOMING -> SipCallPhase.INCOMING
        CallPhase.DIALING -> SipCallPhase.DIALING
        CallPhase.RINGING -> SipCallPhase.RINGING
        CallPhase.ACTIVE -> SipCallPhase.ACTIVE
        CallPhase.HOLD -> SipCallPhase.HOLD
    }

    companion object {
        @Volatile
        private var instance: SipRuntime? = null

        fun onServiceDestroyed() {
            instance?.lastServiceMode = null
        }

        fun getOrInit(context: Context): SipRuntime {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: SipRuntime(context).also { instance = it }
            }
        }

        private fun exportRecordingToSipRecordings(context: Context, sourceFile: File) {
            if (!sourceFile.exists() || sourceFile.length() <= 44L) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
                        put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                        put(
                            MediaStore.Audio.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_RECORDINGS}/siprecordings",
                        )
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RECORDINGS)
                    val targetDir = File(root, "siprecordings").apply { mkdirs() }
                    sourceFile.copyTo(File(targetDir, sourceFile.name), overwrite = true)
                }
            }.onFailure { err ->
                Log.w("SipRuntime", "Failed to export recording to siprecordings: ${err.message}")
            }
        }
    }
}
