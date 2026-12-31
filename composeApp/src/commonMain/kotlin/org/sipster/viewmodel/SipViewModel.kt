package org.sipster.viewmodel

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.sipster.domain.AmarIpGateway
import org.sipster.domain.AudioDeviceSnapshot
import org.sipster.domain.BalanceInfo
import org.sipster.domain.CallQualitySnapshot
import org.sipster.domain.CallRates
import org.sipster.domain.CallRecordingStatus
import org.sipster.domain.ContactsCsvParser
import org.sipster.domain.ContactsMatcher
import org.sipster.domain.ProviderStats
import org.sipster.domain.RecentCallGroup
import org.sipster.domain.RecentsGrouper
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipCallSnapshot
import org.sipster.domain.SipGateway
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.AppSettingsSnapshot
import org.sipster.storage.BackupCrypto
import org.sipster.storage.BackupSettings
import org.sipster.storage.CallDirection
import org.sipster.storage.CallHistoryEntry
import org.sipster.storage.ContactEntry
import org.sipster.storage.ImportResult
import org.sipster.storage.OutgoingStatsSummary
import org.sipster.storage.RecordingEntry
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import org.sipster.storage.currentEpochMs

enum class MainTab {
    RECENTS,
    CONTACTS,
    KEYPAD,
    STATS,
}

data class PerNumberStatUi(
    val number: String,
    val displayName: String,
    val totalDurationSec: Long,
    val callCount: Long,
    val ratePerMin: Double,
    val rateFormatted: String,
    val estimatedCostBdt: Double,
    val costFormatted: String,
    val progressFraction: Float,
) {
    val label: String
        get() = displayName.ifBlank { number }
}

@Immutable
data class StatsUiState(
    val summary: OutgoingStatsSummary = OutgoingStatsSummary(),
    val avgDurationSec: Long = 0L,
    val estimatedCostBdt: Double = 0.0,
    val estimatedCostFormatted: String = "\u09F30.00",
    val perNumberStats: List<PerNumberStatUi> = emptyList(),
    val recordings: List<RecordingEntry> = emptyList(),
    val providerStats: ProviderStats? = null,
    val isRefreshingProviderStats: Boolean = false,
    val providerStatsError: String? = null,
)

data class CallUiState(
    val snapshot: SipCallSnapshot = SipCallSnapshot(),
    val quality: CallQualitySnapshot? = null,
    val recording: CallRecordingStatus = CallRecordingStatus(),
    val elapsedSec: Long = 0L,
    val timerText: String = "00:00",
    val rateLabel: String = "Free",
    val isSpeakerOn: Boolean = false,
    val isIncomingSilenced: Boolean = false,
    val isInCallDialpadOpen: Boolean = false,
    val isMinimized: Boolean = false,
    val dtmfHistory: String = "",
) {
    val isInCall: Boolean
        get() = snapshot.phase != SipCallPhase.IDLE

    val isIncoming: Boolean
        get() = snapshot.phase == SipCallPhase.INCOMING

    val callerNumber: String
        get() = SipStorage.cleanSipNumber(snapshot.remoteUri).ifBlank { snapshot.remoteUri }

    val callerTitle: String
        get() = snapshot.displayName.takeIf { it.isNotBlank() } ?: callerNumber.ifBlank { "Unknown" }
}

@Immutable
data class SipUiState(
    val selectedTab: MainTab = MainTab.RECENTS,
    val isSettingsOpen: Boolean = false,
    val canNavigateBack: Boolean = false,
    val registration: SipRegistrationSnapshot = SipRegistrationSnapshot(),
    val accounts: List<SavedAccount> = emptyList(),
    val activeAccount: SavedAccount? = null,
    val balanceInfo: BalanceInfo? = null,
    val balanceCompactText: String = "",
    val balanceFullText: String = "",
    val recentGroups: List<RecentCallGroup> = emptyList(),
    val contacts: List<ContactEntry> = emptyList(),
    val dialedInput: String = "",
    val isUriMode: Boolean = false,
    val dialpadMatches: List<ContactEntry> = emptyList(),
    val dialedRatePreview: String = "",
    val stats: StatsUiState = StatsUiState(),
    val settings: AppSettingsSnapshot = AppSettingsSnapshot(),
    val audioDevices: List<AudioDeviceSnapshot> = emptyList(),
    val call: CallUiState = CallUiState(),
    val appVersion: String = "v3.0.0",
    val statusMessage: String? = null,
)

/**
 * Shared MVI/MVVM state holder driving both Mobile and Desktop Compose UI screens.
 */
class SipViewModel(
    private val storage: SipStorage,
    private val sipGateway: SipGateway,
    private val amarIpGateway: AmarIpGateway,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val appVersion: String = "v3.0.0",
) {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)

    private val selectedTab = MutableStateFlow(MainTab.RECENTS)
    private val tabBackStack = MutableStateFlow<List<MainTab>>(emptyList())
    private val isSettingsOpen = MutableStateFlow(false)
    private val dialedInput = MutableStateFlow("")
    private val isUriMode = MutableStateFlow(false)
    private val balanceInfo = MutableStateFlow<BalanceInfo?>(null)
    private val providerStats = MutableStateFlow<ProviderStats?>(null)
    private val isRefreshingProviderStats = MutableStateFlow(false)
    private val providerStatsError = MutableStateFlow<String?>(null)
    private val callElapsedSec = MutableStateFlow(0L)
    private val isSpeakerOn = MutableStateFlow(false)
    private val isIncomingSilenced = MutableStateFlow(false)
    private val isInCallDialpadOpen = MutableStateFlow(false)
    private val isCallMinimized = MutableStateFlow(false)
    private val dtmfHistory = MutableStateFlow("")
    private val statusMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var timerJob: Job? = null
    private var previousCallPhase: SipCallPhase = sipGateway.callState.value.phase

    // Cache expensive derived collections so tab switches, settings navigation,
    // dialpad typing, and 1Hz call timer ticks never rebuild unchanged lists,
    // and subscribe to each SQLDelight query flow only once.
    private val callsAndStatsFlow = combine(
        storage.recentCallsFlow(200).distinctUntilChanged(),
        storage.recordingsFlow(100).distinctUntilChanged(),
    ) { calls, recs ->
        CallsStatsRaw(calls, recs)
    }.let { rawFlow ->
        var lastCalls: List<CallHistoryEntry>? = null
        var lastRecs: List<RecordingEntry>? = null
        var cachedGroups: List<RecentCallGroup> = emptyList()
        var cachedStats = StatsBaseSlice()
        rawFlow.map { (calls, recs) ->
            val callsChanged = calls != lastCalls
            val recsChanged = recs != lastRecs
            if (callsChanged) {
                cachedGroups = RecentsGrouper.group(calls, limit = 60)
            }
            if (callsChanged || recsChanged) {
                cachedStats = buildStatsBase(calls, recs)
            }
            lastCalls = calls
            lastRecs = recs
            CallsStatsSlice(recentGroups = cachedGroups, statsBase = cachedStats)
        }
    }

    private val dialMatchFlow = combine(
        storage.contactsFlow.distinctUntilChanged(),
        dialedInput,
        isUriMode,
    ) { contacts, input, uriMode ->
        val matches = if (uriMode) {
            ContactsMatcher.filter(contacts, input).take(5)
        } else {
            ContactsMatcher.matchDialpad(contacts, input, limit = 3)
        }
        val ratePreview = if (!uriMode && input.isNotBlank()) {
            CallRates.formatRate(CallRates.ratePerMin(input))
        } else {
            ""
        }
        DialMatchSlice(contacts = contacts, matches = matches, ratePreview = ratePreview)
    }

    private val navigationAndDialFlow = combine(
        selectedTab,
        tabBackStack,
        isSettingsOpen,
        dialedInput,
        isUriMode,
        statusMessage,
    ) { values ->
        NavigationDialSlice(
            tab = values[0] as MainTab,
            hasTabBackStack = (values[1] as List<*>).isNotEmpty(),
            settingsOpen = values[2] as Boolean,
            dialedInput = values[3] as String,
            uriMode = values[4] as Boolean,
            statusMessage = values[5] as String?,
        )
    }

    private val storageCoreFlow = combine(
        storage.accountsFlow,
        storage.activeAccountFlow,
        callsAndStatsFlow,
        dialMatchFlow,
        storage.settingsFlow,
    ) { values ->
        val callsStats = values[2] as CallsStatsSlice
        @Suppress("UNCHECKED_CAST")
        StorageSlice(
            accounts = values[0] as List<SavedAccount>,
            activeAccount = values[1] as SavedAccount?,
            recentGroups = callsStats.recentGroups,
            dialMatch = values[3] as DialMatchSlice,
            statsBase = callsStats.statsBase,
            settings = values[4] as AppSettingsSnapshot,
        )
    }

    private val providerFlow = combine(
        balanceInfo,
        providerStats,
        isRefreshingProviderStats,
        providerStatsError,
    ) { bal, stats, refreshing, err ->
        ProviderSlice(bal, stats, refreshing, err)
    }

    private val callUiFlow = combine(
        sipGateway.callState,
        sipGateway.qualityStats,
        sipGateway.recordingStatus,
        callElapsedSec,
        isSpeakerOn,
        isIncomingSilenced,
        isInCallDialpadOpen,
        isCallMinimized,
        dtmfHistory,
    ) { values ->
        val snapshot = values[0] as SipCallSnapshot
        val quality = values[1] as CallQualitySnapshot?
        val recording = values[2] as CallRecordingStatus
        val elapsed = values[3] as Long
        val speaker = values[4] as Boolean
        val silenced = values[5] as Boolean
        val dialpadOpen = values[6] as Boolean
        val minimized = values[7] as Boolean
        val dtmf = values[8] as String
        val cleanNum = SipStorage.cleanSipNumber(snapshot.remoteUri)
        val rateLabel = when {
            snapshot.isHeld || snapshot.phase == SipCallPhase.HOLD -> "On hold"
            snapshot.phase == SipCallPhase.DIALING -> "Calling…"
            snapshot.phase == SipCallPhase.RINGING -> "Ringing…"
            snapshot.phase == SipCallPhase.INCOMING -> "Ringing…"
            else -> CallRates.formatRate(CallRates.ratePerMin(cleanNum))
        }
        CallUiState(
            snapshot = snapshot,
            quality = quality,
            recording = recording,
            elapsedSec = elapsed,
            timerText = CallRates.formatCallTimer(elapsed),
            rateLabel = rateLabel,
            isSpeakerOn = speaker,
            isIncomingSilenced = silenced,
            isInCallDialpadOpen = dialpadOpen,
            isMinimized = minimized,
            dtmfHistory = dtmf,
        )
    }

    val uiState: StateFlow<SipUiState> = combine(
        navigationAndDialFlow,
        storageCoreFlow,
        providerFlow,
        sipGateway.registrationState,
        sipGateway.audioDevices,
        callUiFlow,
    ) { values ->
        val nav = values[0] as NavigationDialSlice
        val store = values[1] as StorageSlice
        val prov = values[2] as ProviderSlice
        val reg = values[3] as SipRegistrationSnapshot
        @Suppress("UNCHECKED_CAST")
        val devices = values[4] as List<AudioDeviceSnapshot>
        val callUi = values[5] as CallUiState

        val statsUi = StatsUiState(
            summary = store.statsBase.summary,
            avgDurationSec = store.statsBase.avgDurationSec,
            estimatedCostBdt = store.statsBase.estimatedCostBdt,
            estimatedCostFormatted = store.statsBase.estimatedCostFormatted,
            perNumberStats = store.statsBase.perNumberStats,
            recordings = store.statsBase.recordings,
            providerStats = prov.stats,
            isRefreshingProviderStats = prov.refreshing,
            providerStatsError = prov.error,
        )

        val effectiveBalance = prov.stats?.balance ?: prov.balance
        val compactBal = effectiveBalance?.let { amarIpGateway.formatCompactBalance(it) }.orEmpty()
        val fullBal = effectiveBalance?.let { amarIpGateway.formatBalance(it) }.orEmpty()

        val canGoBack = (callUi.isIncoming && !callUi.isMinimized) ||
            (callUi.isInCall && !callUi.isMinimized) ||
            nav.settingsOpen ||
            nav.hasTabBackStack

        SipUiState(
            selectedTab = nav.tab,
            isSettingsOpen = nav.settingsOpen,
            canNavigateBack = canGoBack,
            registration = reg,
            accounts = store.accounts,
            activeAccount = store.activeAccount,
            balanceInfo = effectiveBalance,
            balanceCompactText = compactBal,
            balanceFullText = fullBal,
            recentGroups = store.recentGroups,
            contacts = store.dialMatch.contacts,
            dialedInput = nav.dialedInput,
            isUriMode = nav.uriMode,
            dialpadMatches = store.dialMatch.matches,
            dialedRatePreview = store.dialMatch.ratePreview,
            stats = statsUi,
            settings = store.settings,
            audioDevices = devices,
            call = callUi,
            appVersion = appVersion,
            statusMessage = nav.statusMessage,
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SipUiState(
            accounts = storage.listAccounts(),
            activeAccount = storage.getActiveAccount(),
            settings = storage.getSettings(),
            appVersion = appVersion,
        ),
    )

    init {
        sipGateway.errors
            .onEach { _events.tryEmit(it) }
            .launchIn(scope)

        storage.activeAccountFlow
            .distinctUntilChanged()
            .onEach { account ->
                if (account != null && isProviderSupported(account)) {
                    balanceInfo.value = amarIpGateway.loadCachedBalance(account.username)
                    providerStats.value = amarIpGateway.loadCachedStats(account.username)
                    refreshProviderStats(account)
                } else {
                    balanceInfo.value = null
                    providerStats.value = null
                }
            }
            .launchIn(scope)

        sipGateway.callState
            .onEach { call ->
                val prev = previousCallPhase
                previousCallPhase = call.phase
                if (call.phase == SipCallPhase.INCOMING && !storage.getSettings().incomingCallsEnabled) {
                    sipGateway.hangupCall()
                }
                if (call.phase == SipCallPhase.IDLE) {
                    stopCallTimer()
                    callElapsedSec.value = 0L
                    isIncomingSilenced.value = false
                    isInCallDialpadOpen.value = false
                    isCallMinimized.value = false
                    dtmfHistory.value = ""
                    if (prev != SipCallPhase.IDLE && !storage.getSettings().incomingCallsEnabled) {
                        sipGateway.unregister()
                    }
                }
            }
            .launchIn(scope)

        sipGateway.callConnectedAtMs
            .onEach { connectedAt ->
                if (connectedAt == null) {
                    stopCallTimer()
                    callElapsedSec.value = 0L
                } else {
                    startCallTimer(connectedAt)
                }
            }
            .launchIn(scope)
    }

    fun initialize() {
        sipGateway.initialize()
        if (storage.getSettings().incomingCallsEnabled && storage.getActiveAccount() != null) {
            sipGateway.registerActiveAccount()
        }
    }

    // --- Navigation ---

    fun selectTab(tab: MainTab) {
        val current = selectedTab.value
        if (tab != current) {
            tabBackStack.value = (tabBackStack.value + current).takeLast(20)
            selectedTab.value = tab
        }
        isSettingsOpen.value = false
        if (tab == MainTab.STATS) {
            refreshProviderStats()
        }
    }

    /**
     * Steps back through in-app screens (in-call dialpad, call screen, settings, tab history).
     * Returns `true` if a back step was consumed, or `false` when already at the root screen.
     */
    fun navigateBack(): Boolean {
        val callState = uiState.value.call
        if (callState.isIncoming && !callState.isMinimized) {
            minimizeCallScreen()
            return true
        }
        if (callState.isInCall && !callState.isMinimized) {
            if (callState.isInCallDialpadOpen) {
                toggleInCallDialpad()
            } else {
                minimizeCallScreen()
            }
            return true
        }
        if (isSettingsOpen.value) {
            closeSettings()
            return true
        }
        val stack = tabBackStack.value
        if (stack.isNotEmpty()) {
            val previousTab = stack.last()
            tabBackStack.value = stack.dropLast(1)
            selectedTab.value = previousTab
            if (previousTab == MainTab.STATS) {
                refreshProviderStats()
            }
            return true
        }
        return false
    }

    fun openSettings() {
        isSettingsOpen.value = true
    }

    fun closeSettings() {
        isSettingsOpen.value = false
    }

    fun minimizeCallScreen() {
        isCallMinimized.value = true
    }

    fun restoreCallScreen() {
        isCallMinimized.value = false
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    // --- Keypad & Calling ---

    fun appendDialChar(ch: Char) {
        dialedInput.value += ch
    }

    fun setDialedInput(value: String) {
        dialedInput.value = value
    }

    fun backspaceDial() {
        val current = dialedInput.value
        if (current.isNotEmpty()) {
            dialedInput.value = current.dropLast(1)
        }
    }

    fun clearDial() {
        dialedInput.value = ""
    }

    fun toggleUriMode() {
        isUriMode.value = !isUriMode.value
    }

    fun placeCall(target: String = dialedInput.value, pendingDisplayName: String = "") {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) {
            _events.tryEmit("Enter a number or SIP URI")
            return
        }
        val resolvedName = pendingDisplayName.ifBlank {
            storage.resolveContactName(trimmed)
        }
        isCallMinimized.value = false
        sipGateway.placeCall(trimmed, resolvedName)
    }

    fun answerCall() {
        isCallMinimized.value = false
        sipGateway.answerCall()
    }

    fun declineCall() {
        sipGateway.hangupCall()
    }

    fun hangupCall() {
        sipGateway.hangupCall()
    }

    fun toggleMute() {
        val next = !uiState.value.call.snapshot.isMuted
        sipGateway.setMuted(next)
    }

    fun toggleHold() {
        val next = !uiState.value.call.snapshot.isHeld
        sipGateway.setHold(next)
    }

    fun toggleRecord() {
        val recording = uiState.value.call.recording.isRecording || uiState.value.call.snapshot.isRecording
        if (recording) {
            sipGateway.stopRecording()
        } else {
            sipGateway.startRecording()
        }
    }

    fun toggleSpeaker() {
        isSpeakerOn.value = !isSpeakerOn.value
    }

    fun setSpeakerOn(enabled: Boolean) {
        isSpeakerOn.value = enabled
    }

    fun toggleSilenceIncoming() {
        isIncomingSilenced.value = !isIncomingSilenced.value
    }

    fun toggleInCallDialpad() {
        isInCallDialpadOpen.value = !isInCallDialpadOpen.value
    }

    fun sendDtmf(digit: String) {
        if (digit.isEmpty()) return
        dtmfHistory.value += digit
        sipGateway.sendDtmf(digit)
    }

    fun transferCall(target: String) {
        val trimmed = target.trim()
        if (trimmed.isEmpty()) return
        sipGateway.transferCall(trimmed)
    }

    // --- Stats & Provider Sync ---

    fun refreshProviderStats(accountOverride: SavedAccount? = null) {
        val account = accountOverride ?: storage.getActiveAccount() ?: return
        if (!isProviderSupported(account)) return
        if (isRefreshingProviderStats.value) return

        scope.launch {
            isRefreshingProviderStats.value = true
            providerStatsError.value = null
            try {
                val serverUrl = storage.getSettings().amarIpServerUrl
                val stats = amarIpGateway.fetchProviderStats(account, serverUrl)
                if (stats != null) {
                    providerStats.value = stats
                    balanceInfo.value = stats.balance
                } else {
                    val bal = amarIpGateway.fetchBalance(account, serverUrl)
                    if (bal != null) balanceInfo.value = bal
                    providerStatsError.value = "Unable to load AmarIP telemetry. Check connection or account credentials."
                }
            } catch (t: Throwable) {
                providerStatsError.value = t.message?.takeIf { it.isNotBlank() }
                    ?: "Telemetry sync failed. Check network connection."
            } finally {
                isRefreshingProviderStats.value = false
            }
        }
    }

    fun deleteRecording(recordingId: Long) {
        storage.deleteRecording(recordingId)
    }

    fun clearCallHistory() {
        storage.clearCallHistory()
    }

    // --- Accounts & Settings ---

    fun saveAccount(account: SavedAccount, activate: Boolean = true): SavedAccount {
        val saved = storage.saveAccount(account, activate = activate)
        if (activate) {
            if (storage.getSettings().incomingCallsEnabled) {
                sipGateway.registerAccount(saved)
            } else if (sipGateway.callState.value.phase == SipCallPhase.IDLE) {
                sipGateway.unregister()
            }
        }
        return saved
    }

    fun selectAccount(accountId: String) {
        val selected = storage.selectAccount(accountId) ?: return
        if (storage.getSettings().incomingCallsEnabled) {
            sipGateway.registerAccount(selected)
        } else if (sipGateway.callState.value.phase == SipCallPhase.IDLE) {
            sipGateway.unregister()
        }
    }

    fun deleteAccount(accountId: String) {
        val next = storage.deleteAccount(accountId)
        if (next != null && storage.getSettings().incomingCallsEnabled) {
            sipGateway.registerAccount(next)
        } else {
            sipGateway.unregister()
        }
    }

    fun reRegister() {
        if (!storage.getSettings().incomingCallsEnabled && sipGateway.callState.value.phase == SipCallPhase.IDLE) {
            sipGateway.unregister()
            _events.tryEmit("Incoming calls are off — connects only when dialing")
            return
        }
        sipGateway.registerActiveAccount()
    }

    fun onNetworkChanged() {
        if (storage.getSettings().incomingCallsEnabled || sipGateway.callState.value.phase != SipCallPhase.IDLE) {
            sipGateway.onNetworkChanged()
        }
    }

    fun setCodecPreference(codec: String) {
        storage.setCodecPreference(codec)
        if (storage.getSettings().incomingCallsEnabled) {
            sipGateway.registerActiveAccount()
        }
    }

    fun setAudioEffectsEnabled(enabled: Boolean) {
        storage.setAudioEffectsEnabled(enabled)
        if (storage.getSettings().incomingCallsEnabled) {
            sipGateway.registerActiveAccount()
        }
    }

    fun setAutoRecordEnabled(enabled: Boolean) {
        storage.setAutoRecordEnabled(enabled)
    }

    fun setIncomingCallsEnabled(enabled: Boolean) {
        storage.setIncomingCallsEnabled(enabled)
        if (enabled) {
            if (storage.getActiveAccount() != null) {
                sipGateway.registerActiveAccount()
            }
        } else if (sipGateway.callState.value.phase == SipCallPhase.IDLE) {
            sipGateway.unregister()
        }
    }

    fun setStatusNotificationsEnabled(enabled: Boolean) {
        storage.setStatusNotificationsEnabled(enabled)
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        storage.setAutoUpdateEnabled(enabled)
    }

    fun setDarkThemeMode(mode: String) {
        storage.setDarkThemeMode(mode)
    }

    fun setSystemDialerIntegrationEnabled(enabled: Boolean) {
        storage.setSystemDialerIntegrationEnabled(enabled)
    }

    fun setAudioDevices(inputId: String?, outputId: String?) {
        sipGateway.setAudioDevices(inputId, outputId)
    }

    fun refreshAudioDevices() {
        sipGateway.refreshAudioDevices()
    }

    val backupSettings: StateFlow<BackupSettings> = storage.backupSettingsFlow

    fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings): BackupSettings =
        storage.updateBackupSettings(transform)

    fun exportBackupJson(encrypt: Boolean = false, passphrase: String = ""): String {
        val json = storage.exportBackupJson()
        val payload = if (encrypt && passphrase.isNotBlank()) {
            BackupCrypto.encrypt(json, passphrase)
        } else {
            json
        }
        statusMessage.value = if (encrypt && passphrase.isNotBlank()) {
            "Encrypted SIP configuration exported"
        } else {
            "SIP configuration exported"
        }
        return payload
    }

    fun importBackupJson(rawJson: String, passphrase: String = ""): Result<ImportResult> {
        val result = runCatching {
            val decrypted = if (BackupCrypto.isEncryptedBackup(rawJson)) {
                BackupCrypto.decrypt(rawJson, passphrase)
            } else {
                rawJson
            }
            storage.importBackupJson(decrypted)
        }
        result.onSuccess { imported ->
            statusMessage.value = "Imported ${imported.importedAccounts} account(s)"
            if (imported.activeAccountId != null && storage.getSettings().incomingCallsEnabled) {
                sipGateway.registerActiveAccount()
            } else if (sipGateway.callState.value.phase == SipCallPhase.IDLE) {
                sipGateway.unregister()
            }
        }.onFailure { err ->
            _events.tryEmit(err.message ?: "Failed to import backup")
        }
        return result
    }

    fun importContactsCsv(rawCsv: String): Result<Int> {
        val result = runCatching {
            val contacts = ContactsCsvParser.parse(rawCsv)
            storage.replaceContactsForSource(ContactsCsvParser.SOURCE_CSV, contacts)
            contacts.size
        }
        result.onSuccess { count ->
            statusMessage.value = if (count == 1) "Imported 1 contact" else "Imported $count contacts"
        }.onFailure { err ->
            _events.tryEmit(err.message ?: "Failed to import contacts CSV")
        }
        return result
    }

    fun reportError(message: String) {
        if (message.isNotBlank()) {
            _events.tryEmit(message)
        }
    }

    fun close() {
        stopCallTimer()
        scope.cancel()
    }

    // --- Internal Helpers ---

    private fun isProviderSupported(account: SavedAccount): Boolean {
        val settings = storage.getSettings()
        if (!settings.amarIpEnabled) return false
        return amarIpGateway.isSupportedAccount(account) || settings.amarIpServerUrl.isNotBlank()
    }

    private fun startCallTimer(connectedAtMs: Long) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                val now = currentEpochMs()
                callElapsedSec.value = ((now - connectedAtMs) / 1000L).coerceAtLeast(0L)
                delay(1_000L)
            }
        }
    }

    private fun stopCallTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun buildStatsBase(
        recentCalls: List<CallHistoryEntry>,
        recordings: List<RecordingEntry>,
    ): StatsBaseSlice {
        val outgoing = recentCalls.filter {
            it.direction == CallDirection.OUTGOING &&
                it.accountId != "android_call_log"
        }
        val totalDuration = outgoing.sumOf { it.durationSec.coerceAtLeast(0L) }
        val totalCalls = outgoing.size.toLong()
        val answeredCalls = outgoing.count { it.durationSec > 0L }.toLong()
        val recordedCalls = outgoing.count { !it.recordingPath.isNullOrBlank() }.toLong()
        val avgDuration = if (answeredCalls > 0L) totalDuration / answeredCalls else 0L

        val grouped = outgoing.groupBy { it.number }
        val rawStats = grouped.entries.map { (number, calls) ->
            val duration = calls.sumOf { it.durationSec.coerceAtLeast(0L) }
            val resolvedName = calls.firstOrNull {
                it.displayName.isNotBlank() && it.displayName != it.number
            }?.displayName.orEmpty()
            val rate = CallRates.ratePerMin(number)
            val cost = CallRates.costFor(duration, rate)
            RawPerNumber(
                number = number,
                displayName = resolvedName,
                totalDurationSec = duration,
                callCount = calls.size.toLong(),
                lastAt = calls.maxOfOrNull { it.startedAt } ?: 0L,
                ratePerMin = rate,
                cost = cost,
            )
        }.sortedWith(
            compareByDescending<RawPerNumber> { it.totalDurationSec }
                .thenByDescending { it.callCount }
                .thenByDescending { it.lastAt },
        )

        val maxDuration = rawStats.maxOfOrNull { it.totalDurationSec }?.coerceAtLeast(1L) ?: 1L
        val perNumberUi = rawStats.map { item ->
            val fraction = if (item.totalDurationSec > 0L) {
                (item.totalDurationSec.toFloat() / maxDuration.toFloat()).coerceIn(0.08f, 1f)
            } else {
                0.08f
            }
            PerNumberStatUi(
                number = item.number,
                displayName = item.displayName,
                totalDurationSec = item.totalDurationSec,
                callCount = item.callCount,
                ratePerMin = item.ratePerMin,
                rateFormatted = CallRates.formatRate(item.ratePerMin),
                estimatedCostBdt = item.cost,
                costFormatted = if (item.ratePerMin <= 0.0) "Free" else CallRates.formatCost(item.cost),
                progressFraction = fraction,
            )
        }

        val totalCost = rawStats.sumOf { it.cost }
        val summary = OutgoingStatsSummary(
            totalDurationSec = totalDuration,
            totalCalls = totalCalls,
            recordedCalls = recordedCalls,
            answeredCalls = answeredCalls,
        )

        return StatsBaseSlice(
            summary = summary,
            avgDurationSec = avgDuration,
            estimatedCostBdt = totalCost,
            estimatedCostFormatted = CallRates.formatCost(totalCost),
            perNumberStats = perNumberUi,
            recordings = recordings,
        )
    }

    private data class NavigationDialSlice(
        val tab: MainTab,
        val hasTabBackStack: Boolean,
        val settingsOpen: Boolean,
        val dialedInput: String,
        val uriMode: Boolean,
        val statusMessage: String?,
    )

    private data class CallsStatsRaw(
        val calls: List<CallHistoryEntry>,
        val recordings: List<RecordingEntry>,
    )

    private data class CallsStatsSlice(
        val recentGroups: List<RecentCallGroup>,
        val statsBase: StatsBaseSlice,
    )

    private data class DialMatchSlice(
        val contacts: List<ContactEntry>,
        val matches: List<ContactEntry>,
        val ratePreview: String,
    )

    private data class StatsBaseSlice(
        val summary: OutgoingStatsSummary = OutgoingStatsSummary(),
        val avgDurationSec: Long = 0L,
        val estimatedCostBdt: Double = 0.0,
        val estimatedCostFormatted: String = "\u09F30.00",
        val perNumberStats: List<PerNumberStatUi> = emptyList(),
        val recordings: List<RecordingEntry> = emptyList(),
    )

    private data class StorageSlice(
        val accounts: List<SavedAccount>,
        val activeAccount: SavedAccount?,
        val recentGroups: List<RecentCallGroup>,
        val dialMatch: DialMatchSlice,
        val statsBase: StatsBaseSlice,
        val settings: AppSettingsSnapshot,
    )

    private data class ProviderSlice(
        val balance: BalanceInfo?,
        val stats: ProviderStats?,
        val refreshing: Boolean,
        val error: String?,
    )

    private data class RawPerNumber(
        val number: String,
        val displayName: String,
        val totalDurationSec: Long,
        val callCount: Long,
        val lastAt: Long,
        val ratePerMin: Double,
        val cost: Double,
    )
}
