package org.sipster.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.sipster.domain.CarrierPortalSnapshot
import org.sipster.domain.HeaderBalanceResolver
import org.sipster.domain.MizuBalanceSource
import org.sipster.domain.MizuParsedBalance
import org.sipster.domain.ScheduledCall
import org.sipster.domain.ScheduledCallRepository
import org.sipster.domain.ScheduledCallStatus
import org.sipster.domain.SimUssdOption
import org.sipster.domain.UssdBalanceResult
import org.sipster.storage.BalancePortalStore
import org.sipster.storage.SavedAccount
import org.sipster.storage.currentEpochMs
import org.sipster.theme.SipMotion
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipsterTheme
import org.sipster.ui.components.AccountEditDialog
import org.sipster.ui.components.AudioPickerDialog
import org.sipster.ui.components.BackupDialog
import org.sipster.ui.components.DesktopNavigationRail
import org.sipster.ui.components.DesktopTopAppBar
import org.sipster.ui.components.MobileBottomNavBar
import org.sipster.ui.components.QuickMessageDialog
import org.sipster.ui.components.ReturnToCallBanner
import org.sipster.ui.components.SettingsTopAppBar
import org.sipster.ui.components.SipTopAppBar
import org.sipster.ui.components.TransferDialog
import org.sipster.ui.screens.ActiveCallScreen
import org.sipster.ui.screens.ActivityLogScreen
import org.sipster.ui.screens.AudioCodecScreen
import org.sipster.ui.screens.BalanceScreen
import org.sipster.ui.screens.CallSchedulerScreen
import org.sipster.ui.screens.ScheduledCallAlertOverlay
import org.sipster.ui.screens.ContactsScreen
import org.sipster.ui.screens.DesktopCallingHubScreen
import org.sipster.ui.screens.IncomingCallScreen
import org.sipster.ui.screens.KeypadScreen
import org.sipster.ui.screens.RecentsScreen
import org.sipster.ui.screens.RecordingsScreen
import org.sipster.ui.screens.ServerInspectorScreen
import org.sipster.ui.screens.SettingsScreen
import org.sipster.ui.screens.StatsScreen
import org.sipster.ui.screens.formatActiveCallMetadata
import org.sipster.viewmodel.MainTab
import org.sipster.viewmodel.SipUiState
import org.sipster.viewmodel.SipViewModel

private sealed interface ActiveDialog {
    data object None : ActiveDialog
    data class EditAccount(val account: SavedAccount?) : ActiveDialog
    data class AudioPicker(val inCall: Boolean) : ActiveDialog
    data object Transfer : ActiveDialog
    data class Backup(val exportedJson: String) : ActiveDialog
    data object QuickMessage : ActiveDialog
}

private enum class DiagnosticsScreen {
    NONE,
    ACTIVITY_LOG,
    SERVER_INSPECTOR,
    AUDIO_CODECS,
    RECORDINGS,
    BALANCES,
    CALL_SCHEDULER,
}

private enum class RootDestination {
    INCOMING_CALL,
    ACTIVE_CALL,
    SETTINGS,
    MAIN,
}

/**
 * Root responsive Material 3 Expressive Compose UI for both Android (`< 600dp`) and Desktop (`>= 600dp`).
 */
@Composable
fun SipsterApp(
    viewModel: SipViewModel,
    onCheckAppUpdate: (() -> Unit)? = null,
    systemCallingAccountEnabled: Boolean = false,
    onToggleSystemDialerIntegration: ((Boolean) -> Unit)? = null,
    onOpenSystemCallingAccounts: (() -> Unit)? = null,
    overlayPermissionEnabled: Boolean = false,
    onOpenOverlayPermissionSettings: (() -> Unit)? = null,
    onOpenRecording: ((String) -> Unit)? = null,
    onShareRecording: ((String) -> Unit)? = null,
    onPlayPauseRecording: ((path: String, onComplete: () -> Unit) -> Boolean)? = null,
    onStopRecordingPlayback: (() -> Unit)? = null,
    onExportBackupFile: ((String) -> Result<String>)? = null,
    onImportBackupFile: (((Result<String>) -> Unit) -> Unit)? = null,
    onSelectBackupFolder: (() -> Unit)? = null,
    onSyncBackupSchedule: (() -> Unit)? = null,
    onRunFolderBackupNow: (() -> Unit)? = null,
    onRestoreFromFolder: (((Result<String>) -> Unit) -> Unit)? = null,
    onImportContactsCsvFile: (((Result<String>) -> Unit) -> Unit)? = null,
    balancePortalStore: BalancePortalStore? = null,
    onOpenPortalUrl: ((String) -> Unit)? = null,
    availableSims: List<SimUssdOption> = emptyList(),
    fetchingPortalIds: Set<String> = emptySet(),
    onDialUssdCode: ((subscriptionId: Int, ussdCode: String) -> Unit)? = null,
    onRefreshSimBalances: ((force: Boolean) -> Unit)? = null,
    onFetchUssdBalance: ((subscriptionId: Int, ussdCode: String, onResult: (UssdBalanceResult) -> Unit) -> Unit)? = null,
    scheduledCallRepository: ScheduledCallRepository? = null,
    activeScheduledAlert: ScheduledCall? = null,
    canScheduleExactAlarms: Boolean = true,
    onRequestExactAlarmPermission: (() -> Unit)? = null,
    onScheduleAlarm: ((ScheduledCall) -> Unit)? = null,
    onCancelAlarm: ((String) -> Unit)? = null,
    onDismissScheduledAlert: ((ScheduledCall) -> Unit)? = null,
    onSnoozeScheduledAlert: ((ScheduledCall) -> Unit)? = null,
    requestedRoute: String? = null,
    onRequestedRouteHandled: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<ActiveDialog>(ActiveDialog.None) }
    var diagnosticsScreen by remember { mutableStateOf(DiagnosticsScreen.NONE) }
    val resolvedBalanceStore = balancePortalStore ?: remember { BalancePortalStore() }
    val resolvedSchedulerRepo = scheduledCallRepository ?: remember { ScheduledCallRepository(Settings()) }
    val scheduledCalls by resolvedSchedulerRepo.scheduledCalls.collectAsState()
    val sipBalances by resolvedBalanceStore.sipBalances.collectAsState()
    val carrierPortals by resolvedBalanceStore.carrierPortals.collectAsState()
    val showUssdInStats by resolvedBalanceStore.showUssdInStats.collectAsState()
    val cardOrder by resolvedBalanceStore.cardOrder.collectAsState()
    val headerSelections by resolvedBalanceStore.headerSelections.collectAsState()
    val headerCustomized by resolvedBalanceStore.headerCustomized.collectAsState()
    val balanceGroups = remember(state.accounts, sipBalances, carrierPortals) {
        HeaderBalanceResolver.buildSourceGroups(
            accounts = state.accounts,
            sipBalances = sipBalances,
            carrierPortals = carrierPortals,
        )
    }
    val selectedHeaderItems = remember(balanceGroups, headerSelections, headerCustomized, state.activeAccount?.id) {
        HeaderBalanceResolver.resolveHeaderItems(
            groups = balanceGroups,
            selectedKeys = headerSelections,
            isCustomized = headerCustomized,
            activeAccountId = state.activeAccount?.id,
        )
    }
    val hasExpiredBalanceSession = remember(selectedHeaderItems) {
        HeaderBalanceResolver.hasExpiredSelectedSession(selectedHeaderItems)
    }

    PlatformBackHandler(enabled = dialog != ActiveDialog.None || diagnosticsScreen != DiagnosticsScreen.NONE || state.canNavigateBack) {
        when {
            dialog != ActiveDialog.None -> dialog = ActiveDialog.None
            diagnosticsScreen != DiagnosticsScreen.NONE -> diagnosticsScreen = DiagnosticsScreen.NONE
            else -> viewModel.navigateBack()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            if (message.isNotBlank()) {
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    LaunchedEffect(state.activeAccount?.id, state.balanceInfo) {
        val accountId = state.activeAccount?.id ?: return@LaunchedEffect
        val info = state.balanceInfo ?: return@LaunchedEffect
        if (info.balance.isNaN() || info.balance.isInfinite()) return@LaunchedEffect
        val existing = resolvedBalanceStore.getSipBalance(accountId)
        val sameValue = existing != null &&
            existing.amount == info.balance &&
            existing.currency.equals(info.currency, ignoreCase = true) &&
            existing.sourceName == MizuBalanceSource.BILLING_API.name
        if (!sameValue) {
            resolvedBalanceStore.saveSipBalance(
                accountId = accountId,
                parsed = MizuParsedBalance(
                    amount = info.balance,
                    currency = info.currency,
                    rawText = state.balanceFullText.ifBlank { "${info.currency} ${info.balance}" },
                    source = MizuBalanceSource.BILLING_API,
                    timestampMs = currentEpochMs(),
                ),
            )
        }
    }

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(requestedRoute) {
        when (requestedRoute) {
            "balances" -> {
                viewModel.closeSettings()
                diagnosticsScreen = DiagnosticsScreen.BALANCES
                onRequestedRouteHandled?.invoke()
            }
            "call_scheduler" -> {
                viewModel.closeSettings()
                diagnosticsScreen = DiagnosticsScreen.CALL_SCHEDULER
                onRequestedRouteHandled?.invoke()
            }
            "contacts" -> {
                diagnosticsScreen = DiagnosticsScreen.NONE
                viewModel.closeSettings()
                viewModel.selectTab(MainTab.CONTACTS)
                onRequestedRouteHandled?.invoke()
            }
            "keypad" -> {
                diagnosticsScreen = DiagnosticsScreen.NONE
                viewModel.closeSettings()
                viewModel.selectTab(MainTab.KEYPAD)
                onRequestedRouteHandled?.invoke()
            }
            "recents" -> {
                diagnosticsScreen = DiagnosticsScreen.NONE
                viewModel.closeSettings()
                viewModel.selectTab(MainTab.RECENTS)
                onRequestedRouteHandled?.invoke()
            }
        }
    }

    SipsterTheme(darkThemeMode = state.settings.darkThemeMode) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            val isDesktop = maxWidth >= 600.dp
            val destination = resolveDestination(state)

            val onImportContactsCsv = onImportContactsCsvFile?.let { picker ->
                {
                    picker { result ->
                        result.onSuccess { raw -> viewModel.importContactsCsv(raw) }
                            .onFailure { err -> viewModel.reportError(err.message ?: "Failed to read CSV file") }
                    }
                }
            }

            val saveableStateHolder = rememberSaveableStateHolder()

            AnimatedContent(
                targetState = diagnosticsScreen,
                transitionSpec = {
                    when {
                        targetState != DiagnosticsScreen.NONE && initialState == DiagnosticsScreen.NONE -> {
                            SipMotion.screenTransform(
                                enter = SipMotion.slideForwardEnter(),
                                exit = SipMotion.slideForwardExit(),
                                targetZIndex = 1f,
                            )
                        }
                        targetState == DiagnosticsScreen.NONE && initialState != DiagnosticsScreen.NONE -> {
                            SipMotion.screenTransform(
                                enter = SipMotion.slideBackEnter(),
                                exit = SipMotion.slideBackExit(),
                                targetZIndex = 0f,
                            )
                        }
                        else -> {
                            SipMotion.screenTransform(
                                enter = SipMotion.fadeCrossEnter(),
                                exit = SipMotion.fadeCrossExit(),
                            )
                        }
                    }
                },
                label = "DiagnosticsOverlayTransition",
                modifier = Modifier.fillMaxSize(),
            ) { diag ->
                saveableStateHolder.SaveableStateProvider(key = "diag_${diag.name}") {
                when (diag) {
                    DiagnosticsScreen.ACTIVITY_LOG -> {
                        ActivityLogScreen(
                            onBack = { diagnosticsScreen = DiagnosticsScreen.NONE },
                            onMessage = { msg -> viewModel.reportError(msg) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DiagnosticsScreen.SERVER_INSPECTOR -> {
                        ServerInspectorScreen(
                            accounts = state.accounts,
                            activeAccount = state.activeAccount,
                            registration = state.registration,
                            call = state.call.snapshot,
                            quality = state.call.quality,
                            onBack = { diagnosticsScreen = DiagnosticsScreen.NONE },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DiagnosticsScreen.AUDIO_CODECS -> {
                        AudioCodecScreen(
                            selectedCodecPreference = state.settings.codecPreference,
                            onSelectCodecPreference = viewModel::setCodecPreference,
                            onBack = { diagnosticsScreen = DiagnosticsScreen.NONE },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DiagnosticsScreen.RECORDINGS -> {
                        RecordingsScreen(
                            recordings = state.stats.recordings,
                            onBack = { diagnosticsScreen = DiagnosticsScreen.NONE },
                            onDeleteRecording = viewModel::deleteRecording,
                            onOpenRecording = onOpenRecording,
                            onShareRecording = onShareRecording,
                            onPlayPauseRecording = onPlayPauseRecording,
                            onStopPlayback = onStopRecordingPlayback,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DiagnosticsScreen.BALANCES -> {
                        LaunchedEffect(Unit) {
                            onRefreshSimBalances?.invoke(false)
                        }
                        BalanceScreen(
                            accounts = state.accounts,
                            registration = state.registration,
                            activeAccountId = state.activeAccount?.id,
                            sipBalances = sipBalances,
                            carrierPortals = carrierPortals,
                            fetchingPortalIds = fetchingPortalIds,
                            cardOrder = cardOrder,
                            headerSelections = headerSelections,
                            headerCustomized = headerCustomized,
                            onBack = { diagnosticsScreen = DiagnosticsScreen.NONE },
                            onRefreshAll = {
                                viewModel.refreshProviderStats()
                                onRefreshSimBalances?.invoke(true)
                            },
                            onRefreshAccount = { accountId ->
                                viewModel.refreshProviderStats(state.accounts.firstOrNull { it.id == accountId })
                            },
                            onOpenPortalUrl = onOpenPortalUrl,
                            availableSims = availableSims,
                            onDialUssdCode = onDialUssdCode,
                            onFetchUssdBalance = onFetchUssdBalance,
                            onSaveCarrierPortal = resolvedBalanceStore::upsertCarrierPortal,
                            onDeleteCarrierPortal = resolvedBalanceStore::removeCarrierPortal,
                            onToggleCarrierEnabled = resolvedBalanceStore::toggleCarrierPortalEnabled,
                            onSaveCardOrder = resolvedBalanceStore::saveCardOrder,
                            onSaveHeaderSelections = resolvedBalanceStore::saveHeaderSelections,
                            onResetHeaderSelections = resolvedBalanceStore::resetHeaderSelections,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DiagnosticsScreen.CALL_SCHEDULER -> {
                        CallSchedulerScreen(
                            calls = scheduledCalls,
                            contacts = state.contacts,
                            accounts = state.accounts,
                            canScheduleExactAlarms = canScheduleExactAlarms,
                            onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                            onBack = { diagnosticsScreen = DiagnosticsScreen.NONE },
                            onSaveCall = { call ->
                                resolvedSchedulerRepo.upsert(call)
                                onScheduleAlarm?.invoke(call)
                            },
                            onDeleteCall = { callId ->
                                onCancelAlarm?.invoke(callId)
                                resolvedSchedulerRepo.delete(callId)
                            },
                            onCallNow = { call ->
                                resolvedSchedulerRepo.updateStatus(call.id, ScheduledCallStatus.COMPLETED)
                                onCancelAlarm?.invoke(call.id)
                                call.lineId?.takeIf { it.isNotBlank() }?.let(viewModel::selectAccount)
                                viewModel.placeCall(call.phoneNumber, call.contactName)
                                diagnosticsScreen = DiagnosticsScreen.NONE
                            },
                            onDismissCall = { callId ->
                                onCancelAlarm?.invoke(callId)
                                resolvedSchedulerRepo.updateStatus(callId, ScheduledCallStatus.DISMISSED)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    DiagnosticsScreen.NONE -> {
                        if (isDesktop) {
                            DesktopScaffold(
                                state = state,
                                destination = destination,
                                viewModel = viewModel,
                                saveableStateHolder = saveableStateHolder,
                                onOpenDialog = { dialog = it },
                                onOpenDiagnostics = { diagnosticsScreen = it },
                                hasExpiredBalanceSession = hasExpiredBalanceSession,
                                carrierPortals = carrierPortals,
                                showUssdInStats = showUssdInStats,
                                fetchingPortalIds = fetchingPortalIds,
                                onToggleShowUssdInStats = resolvedBalanceStore::setShowUssdInStats,
                                onRefreshUssdBalances = { onRefreshSimBalances?.invoke(true) },
                                onCheckAppUpdate = onCheckAppUpdate,
                                systemCallingAccountEnabled = systemCallingAccountEnabled,
                                onToggleSystemDialerIntegration = onToggleSystemDialerIntegration,
                                onOpenSystemCallingAccounts = onOpenSystemCallingAccounts,
                                overlayPermissionEnabled = overlayPermissionEnabled,
                                onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                                onOpenRecording = onOpenRecording,
                                onShareRecording = onShareRecording,
                                onImportContactsCsv = onImportContactsCsv,
                            )
                        } else {
                            MobileScaffold(
                                state = state,
                                destination = destination,
                                viewModel = viewModel,
                                saveableStateHolder = saveableStateHolder,
                                onOpenDialog = { dialog = it },
                                onOpenDiagnostics = { diagnosticsScreen = it },
                                hasExpiredBalanceSession = hasExpiredBalanceSession,
                                carrierPortals = carrierPortals,
                                showUssdInStats = showUssdInStats,
                                fetchingPortalIds = fetchingPortalIds,
                                onToggleShowUssdInStats = resolvedBalanceStore::setShowUssdInStats,
                                onRefreshUssdBalances = { onRefreshSimBalances?.invoke(true) },
                                onCheckAppUpdate = onCheckAppUpdate,
                                systemCallingAccountEnabled = systemCallingAccountEnabled,
                                onToggleSystemDialerIntegration = onToggleSystemDialerIntegration,
                                onOpenSystemCallingAccounts = onOpenSystemCallingAccounts,
                                overlayPermissionEnabled = overlayPermissionEnabled,
                                onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                                onOpenRecording = onOpenRecording,
                                onShareRecording = onShareRecording,
                                onImportContactsCsv = onImportContactsCsv,
                            )
                        }
                    }
                }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                snackbar = { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = MaterialTheme.shapes.small,
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        actionColor = MaterialTheme.colorScheme.inversePrimary,
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (!isDesktop && destination == RootDestination.MAIN) 88.dp else SipSpacing.GutterLg),
            )

            DialogHost(
                dialog = dialog,
                state = state,
                viewModel = viewModel,
                onExportBackupFile = onExportBackupFile,
                onImportBackupFile = onImportBackupFile,
                onSelectBackupFolder = onSelectBackupFolder,
                onSyncBackupSchedule = onSyncBackupSchedule,
                onRunFolderBackupNow = onRunFolderBackupNow,
                onRestoreFromFolder = onRestoreFromFolder,
                onDismiss = { dialog = ActiveDialog.None },
            )

            var lastScheduledAlert by remember { mutableStateOf(activeScheduledAlert) }
            if (activeScheduledAlert != null) {
                lastScheduledAlert = activeScheduledAlert
            }
            AnimatedVisibility(
                visible = activeScheduledAlert != null,
                enter = SipMotion.overlayPopEnter(),
                exit = SipMotion.overlayPopExit(),
                modifier = Modifier.fillMaxSize(),
            ) {
                lastScheduledAlert?.let { alertData ->
                    ScheduledCallAlertOverlay(
                        call = alertData,
                        onCallNow = { alert ->
                            resolvedSchedulerRepo.updateStatus(alert.id, ScheduledCallStatus.COMPLETED)
                            onDismissScheduledAlert?.invoke(alert)
                            alert.lineId?.takeIf { it.isNotBlank() }?.let(viewModel::selectAccount)
                            viewModel.placeCall(alert.phoneNumber, alert.contactName)
                        },
                        onSnooze = { alert ->
                            val snoozed = alert.copy(
                                scheduledAtMs = currentEpochMs() + 5 * 60_000L,
                                status = ScheduledCallStatus.PENDING,
                            )
                            resolvedSchedulerRepo.upsert(snoozed)
                            if (onSnoozeScheduledAlert != null) {
                                onSnoozeScheduledAlert(alert)
                            } else {
                                onScheduleAlarm?.invoke(snoozed)
                            }
                        },
                        onDismiss = { alert ->
                            resolvedSchedulerRepo.updateStatus(alert.id, ScheduledCallStatus.DISMISSED)
                            onDismissScheduledAlert?.invoke(alert)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private fun resolveDestination(state: SipUiState): RootDestination = when {
    state.call.isIncoming && !state.call.isMinimized -> RootDestination.INCOMING_CALL
    state.call.isInCall && !state.call.isMinimized -> RootDestination.ACTIVE_CALL
    state.isSettingsOpen -> RootDestination.SETTINGS
    else -> RootDestination.MAIN
}

private val MobileMainTabs = listOf(
    MainTab.RECENTS,
    MainTab.CONTACTS,
    MainTab.STATS,
    MainTab.KEYPAD,
)

private fun tabOrder(tab: MainTab): Int = when (tab) {
    MainTab.RECENTS -> 0
    MainTab.CONTACTS -> 1
    MainTab.STATS -> 2
    MainTab.KEYPAD -> 3
}

@Composable
private fun MobileScaffold(
    state: SipUiState,
    destination: RootDestination,
    viewModel: SipViewModel,
    saveableStateHolder: SaveableStateHolder,
    onOpenDialog: (ActiveDialog) -> Unit,
    onOpenDiagnostics: (DiagnosticsScreen) -> Unit,
    hasExpiredBalanceSession: Boolean,
    carrierPortals: List<CarrierPortalSnapshot>,
    showUssdInStats: Boolean,
    fetchingPortalIds: Set<String>,
    onToggleShowUssdInStats: (Boolean) -> Unit,
    onRefreshUssdBalances: () -> Unit,
    onCheckAppUpdate: (() -> Unit)?,
    systemCallingAccountEnabled: Boolean,
    onToggleSystemDialerIntegration: ((Boolean) -> Unit)?,
    onOpenSystemCallingAccounts: (() -> Unit)?,
    overlayPermissionEnabled: Boolean,
    onOpenOverlayPermissionSettings: (() -> Unit)?,
    onOpenRecording: ((String) -> Unit)?,
    onShareRecording: ((String) -> Unit)?,
    onImportContactsCsv: (() -> Unit)?,
) {
    AnimatedContent(
        targetState = destination,
        transitionSpec = {
            when {
                targetState == RootDestination.SETTINGS && initialState == RootDestination.MAIN -> {
                    SipMotion.screenTransform(
                        enter = SipMotion.slideForwardEnter(fractionDivisor = 5),
                        exit = SipMotion.slideForwardExit(fractionDivisor = 10),
                        targetZIndex = 1f,
                    )
                }

                targetState == RootDestination.MAIN && initialState == RootDestination.SETTINGS -> {
                    SipMotion.screenTransform(
                        enter = SipMotion.slideBackEnter(fractionDivisor = 10),
                        exit = SipMotion.slideBackExit(fractionDivisor = 5),
                        targetZIndex = 0f,
                    )
                }

                targetState == RootDestination.ACTIVE_CALL || targetState == RootDestination.INCOMING_CALL -> {
                    SipMotion.screenTransform(
                        enter = SipMotion.modalVerticalEnter(fractionDivisor = 7),
                        exit = SipMotion.fadeCrossExit(),
                        targetZIndex = 2f,
                    )
                }

                initialState == RootDestination.ACTIVE_CALL || initialState == RootDestination.INCOMING_CALL -> {
                    SipMotion.screenTransform(
                        enter = SipMotion.fadeCrossEnter(),
                        exit = SipMotion.modalVerticalExit(fractionDivisor = 7),
                        targetZIndex = 0f,
                    )
                }

                else -> {
                    SipMotion.screenTransform(
                        enter = SipMotion.fadeCrossEnter(),
                        exit = SipMotion.fadeCrossExit(),
                    )
                }
            }
        },
        label = "MobileRootDestination",
        modifier = Modifier.fillMaxSize(),
    ) { dest ->
        saveableStateHolder.SaveableStateProvider(key = "mobile_${dest.name}") {
        when (dest) {
            RootDestination.INCOMING_CALL -> {
                IncomingCallScreen(
                    call = state.call,
                    activeAccount = state.activeAccount,
                    registration = state.registration,
                    isDesktop = false,
                    onSilence = viewModel::toggleSilenceIncoming,
                    onMessage = { onOpenDialog(ActiveDialog.QuickMessage) },
                    onDecline = viewModel::declineCall,
                    onAnswer = viewModel::answerCall,
                )
            }

            RootDestination.ACTIVE_CALL -> {
                ActiveCallScreen(
                    call = state.call,
                    activeAccount = state.activeAccount,
                    registration = state.registration,
                    isDesktop = false,
                    onMinimize = viewModel::minimizeCallScreen,
                    onToggleMute = viewModel::toggleMute,
                    onToggleKeypad = viewModel::toggleInCallDialpad,
                    onToggleSpeaker = viewModel::toggleSpeaker,
                    onToggleHold = viewModel::toggleHold,
                    onToggleRecord = viewModel::toggleRecord,
                    onOpenTransfer = { onOpenDialog(ActiveDialog.Transfer) },
                    onOpenAudioPicker = {
                        viewModel.refreshAudioDevices()
                        onOpenDialog(ActiveDialog.AudioPicker(inCall = true))
                    },
                    onSendDtmf = viewModel::sendDtmf,
                    onHangup = viewModel::hangupCall,
                )
            }

            RootDestination.SETTINGS -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsTopAppBar(onBack = viewModel::closeSettings)
                    SettingsScreen(
                        isDesktop = false,
                        accounts = state.accounts,
                        activeAccount = state.activeAccount,
                        registration = state.registration,
                        settings = state.settings,
                        appVersion = state.appVersion,
                        onSelectAccount = viewModel::selectAccount,
                        onEditAccount = { acc -> onOpenDialog(ActiveDialog.EditAccount(acc)) },
                        onAddAccount = { onOpenDialog(ActiveDialog.EditAccount(null)) },
                        onOpenAudioPicker = {
                            viewModel.refreshAudioDevices()
                            onOpenDialog(ActiveDialog.AudioPicker(inCall = false))
                        },
                        onToggleAudioEffects = viewModel::setAudioEffectsEnabled,
                        onToggleAutoRecord = viewModel::setAutoRecordEnabled,
                        onToggleIncomingCalls = viewModel::setIncomingCallsEnabled,
                        onReRegister = viewModel::reRegister,
                        onCheckUpdate = {
                            onCheckAppUpdate?.invoke()
                        },
                        onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                        onCycleThemeMode = { viewModel.setDarkThemeMode(nextThemeMode(state.settings.darkThemeMode)) },
                        onToggleStatusNotifications = viewModel::setStatusNotificationsEnabled,
                        onOpenBackup = {
                            val json = viewModel.exportBackupJson()
                            onOpenDialog(ActiveDialog.Backup(json))
                        },
                        onOpenActivityLog = { onOpenDiagnostics(DiagnosticsScreen.ACTIVITY_LOG) },
                        onOpenServerInspector = { onOpenDiagnostics(DiagnosticsScreen.SERVER_INSPECTOR) },
                        onOpenAudioCodecs = { onOpenDiagnostics(DiagnosticsScreen.AUDIO_CODECS) },
                        onOpenRecordings = { onOpenDiagnostics(DiagnosticsScreen.RECORDINGS) },
                        onOpenBalances = { onOpenDiagnostics(DiagnosticsScreen.BALANCES) },
                        onOpenCallScheduler = { onOpenDiagnostics(DiagnosticsScreen.CALL_SCHEDULER) },
                        showUssdInStats = showUssdInStats,
                        onToggleShowUssdInStats = onToggleShowUssdInStats,
                        systemCallingAccountEnabled = systemCallingAccountEnabled,
                        onToggleSystemDialerIntegration = { enabled ->
                            onToggleSystemDialerIntegration?.invoke(enabled)
                                ?: viewModel.setSystemDialerIntegrationEnabled(enabled)
                        },
                        onOpenSystemCallingAccounts = onOpenSystemCallingAccounts,
                        overlayPermissionEnabled = overlayPermissionEnabled,
                        onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            RootDestination.MAIN -> {
                val pagerState = rememberPagerState(
                    initialPage = tabOrder(state.selectedTab),
                    pageCount = { MobileMainTabs.size },
                )
                val pagerScope = rememberCoroutineScope()
                val latestSelectedTab by rememberUpdatedState(state.selectedTab)
                var isProgrammaticSwitch by remember { mutableStateOf(false) }
                var activeTapJob by remember { mutableStateOf<Job?>(null) }
                var tapGeneration by remember { mutableIntStateOf(0) }

                // Direct source->target pill morph for non-adjacent taps so intermediate tabs
                // never flicker while HorizontalPager glides smoothly across warmed pages.
                var directMorphFrom by remember { mutableIntStateOf(-1) }
                var directMorphTo by remember { mutableIntStateOf(-1) }
                val directMorphProgress = remember { Animatable(0f) }

                // Keep startup fast with 1 adjacent page, then warm all 4 mobile tabs
                // right after initial idle so any bottom-nav jump is pure GPU translation.
                var warmBeyondCount by remember { mutableIntStateOf(1) }
                LaunchedEffect(Unit) {
                    delay(250L)
                    warmBeyondCount = MobileMainTabs.size - 1
                }

                // Continuous 0f..1f progress per tab read only in measure/draw/layer phases
                val tabProgressProvider: (Int) -> Float = remember(pagerState) {
                    { index ->
                        val from = directMorphFrom
                        val to = directMorphTo
                        if (from >= 0 && to >= 0) {
                            val t = directMorphProgress.value.coerceIn(0f, 1f)
                            when (index) {
                                from -> 1f - t
                                to -> t
                                else -> 0f
                            }
                        } else {
                            val pos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            (1f - abs(pos - index)).coerceIn(0f, 1f)
                        }
                    }
                }

                val displayedTab by remember(pagerState) {
                    derivedStateOf {
                        val to = directMorphTo
                        if (to >= 0) {
                            MobileMainTabs[to]
                        } else {
                            MobileMainTabs[pagerState.currentPage.coerceIn(0, MobileMainTabs.lastIndex)]
                        }
                    }
                }

                fun navigateToTab(tab: MainTab, commitToViewModel: Boolean) {
                    val targetPage = tabOrder(tab)
                    val startPage = pagerState.currentPage
                    val distance = abs(targetPage - startPage)
                    val alreadySettled = distance == 0 && abs(pagerState.currentPageOffsetFraction) < 0.01f

                    activeTapJob?.cancel()
                    val gen = ++tapGeneration

                    if (alreadySettled) {
                        isProgrammaticSwitch = false
                        directMorphFrom = -1
                        directMorphTo = -1
                        if (commitToViewModel && tab != latestSelectedTab) {
                            viewModel.selectTab(tab)
                        }
                        return
                    }

                    isProgrammaticSwitch = true
                    val job = pagerScope.launch {
                        try {
                            if (distance > 1) {
                                directMorphFrom = startPage
                                directMorphTo = targetPage
                                directMorphProgress.snapTo(0f)
                                val morphJob = launch {
                                    directMorphProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = SipMotion.NavPillSpec,
                                    )
                                }
                                pagerState.animateScrollToPage(
                                    page = targetPage,
                                    animationSpec = SipMotion.PagerScrollSpring,
                                )
                                morphJob.join()
                            } else {
                                directMorphFrom = -1
                                directMorphTo = -1
                                pagerState.animateScrollToPage(
                                    page = targetPage,
                                    animationSpec = SipMotion.PagerScrollSpring,
                                )
                            }
                            if (commitToViewModel && gen == tapGeneration && tab != latestSelectedTab) {
                                viewModel.selectTab(tab)
                            }
                        } finally {
                            if (gen == tapGeneration) {
                                directMorphFrom = -1
                                directMorphTo = -1
                                isProgrammaticSwitch = false
                            }
                        }
                    }
                    activeTapJob = job
                }

                // Handle external tab changes (deep links, back stack, row tap -> keypad)
                LaunchedEffect(state.selectedTab) {
                    val targetPage = tabOrder(state.selectedTab)
                    if (!isProgrammaticSwitch &&
                        targetPage != pagerState.currentPage &&
                        targetPage != pagerState.settledPage
                    ) {
                        navigateToTab(state.selectedTab, commitToViewModel = false)
                    }
                }

                // Sync user swipe gestures back to the ViewModel once settled
                LaunchedEffect(pagerState) {
                    snapshotFlow {
                        if (pagerState.isScrollInProgress) null else pagerState.settledPage
                    }
                        .distinctUntilChanged()
                        .collect { page ->
                            if (page != null && !isProgrammaticSwitch) {
                                val tab = MobileMainTabs[page]
                                if (tab != latestSelectedTab) {
                                    viewModel.selectTab(tab)
                                }
                            }
                        }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SipTopAppBar(
                            registration = state.registration,
                            balanceCompactText = state.balanceCompactText,
                            hasExpiredBalanceSession = hasExpiredBalanceSession,
                            onOpenBalances = { onOpenDiagnostics(DiagnosticsScreen.BALANCES) },
                            onOpenSettings = viewModel::openSettings,
                            selectedTab = displayedTab,
                            onSyncServer = { viewModel.refreshProviderStats() },
                            isSyncing = state.stats.isRefreshingProviderStats,
                        )
                        AnimatedVisibility(
                            visible = state.call.isInCall && state.call.isMinimized,
                            enter = SipMotion.expandVerticalEnter(),
                            exit = SipMotion.shrinkVerticalExit(),
                        ) {
                            ReturnToCallBanner(
                                call = state.call,
                                onRestore = viewModel::restoreCallScreen,
                                onHangup = viewModel::hangupCall,
                            )
                        }

                        HorizontalPager(
                            state = pagerState,
                            key = { MobileMainTabs[it] },
                            beyondViewportPageCount = warmBeyondCount,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) { page ->
                            when (MobileMainTabs[page]) {
                                MainTab.RECENTS -> RecentsScreen(
                                    recentGroups = state.recentGroups,
                                    onCallTarget = { number, name -> viewModel.placeCall(number, name) },
                                    onSelectRecent = { group ->
                                        viewModel.setDialedInput(group.number)
                                        viewModel.selectTab(MainTab.KEYPAD)
                                    },
                                )

                                MainTab.CONTACTS -> ContactsScreen(
                                    contacts = state.contacts,
                                    onCallTarget = { number, name -> viewModel.placeCall(number, name) },
                                    onSelectContact = { contact ->
                                        viewModel.setDialedInput(contact.number)
                                        viewModel.selectTab(MainTab.KEYPAD)
                                    },
                                    onImportCsv = onImportContactsCsv,
                                )

                                MainTab.KEYPAD -> KeypadScreen(
                                    dialedInput = state.dialedInput,
                                    isUriMode = state.isUriMode,
                                    dialpadMatches = state.dialpadMatches,
                                    dialedRatePreview = state.dialedRatePreview,
                                    activeAccount = state.activeAccount,
                                    registration = state.registration,
                                    onAppendChar = viewModel::appendDialChar,
                                    onSetInput = viewModel::setDialedInput,
                                    onBackspace = viewModel::backspaceDial,
                                    onClearDial = viewModel::clearDial,
                                    onToggleUriMode = viewModel::toggleUriMode,
                                    onSelectContact = { contact ->
                                        viewModel.placeCall(contact.number, contact.displayName)
                                    },
                                    onPlaceCall = { viewModel.placeCall() },
                                )

                                MainTab.STATS -> StatsScreen(
                                    stats = state.stats,
                                    isDesktop = false,
                                    onRefreshProvider = { viewModel.refreshProviderStats() },
                                    onDeleteRecording = viewModel::deleteRecording,
                                    onOpenRecording = onOpenRecording,
                                    onShareRecording = onShareRecording,
                                    onManageRecordings = { onOpenDiagnostics(DiagnosticsScreen.RECORDINGS) },
                                    carrierPortals = carrierPortals,
                                    showUssdBalances = showUssdInStats,
                                    fetchingPortalIds = fetchingPortalIds,
                                    onRefreshUssdBalances = onRefreshUssdBalances,
                                    onOpenBalances = { onOpenDiagnostics(DiagnosticsScreen.BALANCES) },
                                )
                            }
                        }
                    }

                    MobileBottomNavBar(
                        selectedTab = displayedTab,
                        onSelectTab = { tab -> navigateToTab(tab, commitToViewModel = true) },
                        tabProgressProvider = tabProgressProvider,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun DesktopScaffold(
    state: SipUiState,
    destination: RootDestination,
    viewModel: SipViewModel,
    saveableStateHolder: SaveableStateHolder,
    onOpenDialog: (ActiveDialog) -> Unit,
    onOpenDiagnostics: (DiagnosticsScreen) -> Unit,
    hasExpiredBalanceSession: Boolean,
    carrierPortals: List<CarrierPortalSnapshot>,
    showUssdInStats: Boolean,
    fetchingPortalIds: Set<String>,
    onToggleShowUssdInStats: (Boolean) -> Unit,
    onRefreshUssdBalances: () -> Unit,
    onCheckAppUpdate: (() -> Unit)?,
    systemCallingAccountEnabled: Boolean,
    onToggleSystemDialerIntegration: ((Boolean) -> Unit)?,
    onOpenSystemCallingAccounts: (() -> Unit)?,
    overlayPermissionEnabled: Boolean,
    onOpenOverlayPermissionSettings: (() -> Unit)?,
    onOpenRecording: ((String) -> Unit)?,
    onShareRecording: ((String) -> Unit)?,
    onImportContactsCsv: (() -> Unit)?,
) {
    val accountSummary = state.activeAccount?.let { acc ->
        val name = acc.label.ifBlank { acc.username }
        "$name · ${acc.transport.uppercase()}"
    } ?: if (state.registration.accountName.isNotBlank()) {
        "${state.registration.accountName} · ${state.registration.transport.ifBlank { "UDP" }}"
    } else {
        ""
    }

    Row(modifier = Modifier.fillMaxSize()) {
        DesktopNavigationRail(
            selectedTab = state.selectedTab,
            isSettingsOpen = destination == RootDestination.SETTINGS,
            onSelectCalls = {
                if (state.call.isInCall && state.call.isMinimized) {
                    viewModel.restoreCallScreen()
                }
                viewModel.selectTab(MainTab.RECENTS)
            },
            onSelectContacts = {
                if (state.call.isInCall && !state.call.isMinimized) {
                    viewModel.minimizeCallScreen()
                }
                viewModel.selectTab(MainTab.CONTACTS)
            },
            onSelectStats = {
                if (state.call.isInCall && !state.call.isMinimized) {
                    viewModel.minimizeCallScreen()
                }
                viewModel.selectTab(MainTab.STATS)
            },
            onSelectSettings = {
                if (state.call.isInCall && !state.call.isMinimized) {
                    viewModel.minimizeCallScreen()
                }
                viewModel.openSettings()
            },
        )

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
            DesktopTopAppBar(
                title = if (destination == RootDestination.SETTINGS) "Settings" else "SIPster",
                showStatusDot = destination != RootDestination.SETTINGS,
                registration = state.registration,
                accountSummary = accountSummary,
                balanceCompactText = state.balanceCompactText,
                hasExpiredBalanceSession = hasExpiredBalanceSession,
                onOpenBalances = { onOpenDiagnostics(DiagnosticsScreen.BALANCES) },
                trailingLockCodec = if (destination == RootDestination.ACTIVE_CALL) {
                    formatActiveCallMetadata(state.call, state.activeAccount, state.registration)
                } else {
                    null
                },
                onSyncServer = if (destination != RootDestination.SETTINGS) {
                    { viewModel.refreshProviderStats() }
                } else {
                    null
                },
                isSyncing = state.stats.isRefreshingProviderStats,
            )

            AnimatedVisibility(
                visible = state.call.isInCall && state.call.isMinimized && destination != RootDestination.ACTIVE_CALL,
                enter = SipMotion.expandVerticalEnter(),
                exit = SipMotion.shrinkVerticalExit(),
            ) {
                ReturnToCallBanner(
                    call = state.call,
                    onRestore = viewModel::restoreCallScreen,
                    onHangup = viewModel::hangupCall,
                )
            }

            AnimatedContent(
                targetState = destination,
                transitionSpec = {
                    when {
                        targetState == RootDestination.ACTIVE_CALL || targetState == RootDestination.INCOMING_CALL -> {
                            SipMotion.screenTransform(
                                enter = SipMotion.modalVerticalEnter(fractionDivisor = 12),
                                exit = SipMotion.fadeCrossExit(),
                                targetZIndex = 2f,
                            )
                        }
                        else -> {
                            SipMotion.screenTransform(
                                enter = SipMotion.fadeCrossEnter(),
                                exit = SipMotion.fadeCrossExit(),
                            )
                        }
                    }
                },
                label = "DesktopRootDestination",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { dest ->
                saveableStateHolder.SaveableStateProvider(key = "desktop_${dest.name}") {
                when (dest) {
                    RootDestination.INCOMING_CALL -> {
                        IncomingCallScreen(
                            call = state.call,
                            activeAccount = state.activeAccount,
                            registration = state.registration,
                            isDesktop = true,
                            onSilence = viewModel::toggleSilenceIncoming,
                            onMessage = { onOpenDialog(ActiveDialog.QuickMessage) },
                            onDecline = viewModel::declineCall,
                            onAnswer = viewModel::answerCall,
                        )
                    }

                    RootDestination.ACTIVE_CALL -> {
                        ActiveCallScreen(
                            call = state.call,
                            activeAccount = state.activeAccount,
                            registration = state.registration,
                            isDesktop = true,
                            onMinimize = viewModel::minimizeCallScreen,
                            onToggleMute = viewModel::toggleMute,
                            onToggleKeypad = viewModel::toggleInCallDialpad,
                            onToggleSpeaker = viewModel::toggleSpeaker,
                            onToggleHold = viewModel::toggleHold,
                            onToggleRecord = viewModel::toggleRecord,
                            onOpenTransfer = { onOpenDialog(ActiveDialog.Transfer) },
                            onOpenAudioPicker = {
                                viewModel.refreshAudioDevices()
                                onOpenDialog(ActiveDialog.AudioPicker(inCall = true))
                            },
                            onSendDtmf = viewModel::sendDtmf,
                            onHangup = viewModel::hangupCall,
                        )
                    }

                    RootDestination.SETTINGS -> {
                        SettingsScreen(
                            isDesktop = true,
                            accounts = state.accounts,
                            activeAccount = state.activeAccount,
                            registration = state.registration,
                            settings = state.settings,
                            appVersion = state.appVersion,
                            onSelectAccount = viewModel::selectAccount,
                            onEditAccount = { acc -> onOpenDialog(ActiveDialog.EditAccount(acc)) },
                            onAddAccount = { onOpenDialog(ActiveDialog.EditAccount(null)) },
                            onOpenAudioPicker = {
                                viewModel.refreshAudioDevices()
                                onOpenDialog(ActiveDialog.AudioPicker(inCall = false))
                            },
                            onToggleAudioEffects = viewModel::setAudioEffectsEnabled,
                            onToggleAutoRecord = viewModel::setAutoRecordEnabled,
                            onToggleIncomingCalls = viewModel::setIncomingCallsEnabled,
                            onReRegister = viewModel::reRegister,
                            onCheckUpdate = {
                                onCheckAppUpdate?.invoke()
                            },
                            onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                            onCycleThemeMode = { viewModel.setDarkThemeMode(nextThemeMode(state.settings.darkThemeMode)) },
                            onToggleStatusNotifications = viewModel::setStatusNotificationsEnabled,
                            onOpenBackup = {
                                val json = viewModel.exportBackupJson()
                                onOpenDialog(ActiveDialog.Backup(json))
                            },
                            onOpenActivityLog = { onOpenDiagnostics(DiagnosticsScreen.ACTIVITY_LOG) },
                            onOpenServerInspector = { onOpenDiagnostics(DiagnosticsScreen.SERVER_INSPECTOR) },
                            onOpenBalances = { onOpenDiagnostics(DiagnosticsScreen.BALANCES) },
                            onOpenCallScheduler = { onOpenDiagnostics(DiagnosticsScreen.CALL_SCHEDULER) },
                            showUssdInStats = showUssdInStats,
                            onToggleShowUssdInStats = onToggleShowUssdInStats,
                            systemCallingAccountEnabled = systemCallingAccountEnabled,
                            onToggleSystemDialerIntegration = { enabled ->
                                onToggleSystemDialerIntegration?.invoke(enabled)
                                    ?: viewModel.setSystemDialerIntegrationEnabled(enabled)
                            },
                            onOpenSystemCallingAccounts = onOpenSystemCallingAccounts,
                            overlayPermissionEnabled = overlayPermissionEnabled,
                            onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                        )
                    }

                    RootDestination.MAIN -> {
                        val desktopTab = when (state.selectedTab) {
                            MainTab.CONTACTS -> MainTab.CONTACTS
                            MainTab.STATS -> MainTab.STATS
                            else -> MainTab.RECENTS
                        }
                        AnimatedContent(
                            targetState = desktopTab,
                            transitionSpec = {
                                val forward = tabOrder(targetState) >= tabOrder(initialState)
                                SipMotion.screenTransform(
                                    enter = slideInHorizontally(SipMotion.ScreenEnterOffsetSpec) {
                                        if (forward) it / 12 else -it / 12
                                    } + fadeIn(SipMotion.ScreenEnterFadeSpec, initialAlpha = 0.25f),
                                    exit = fadeOut(SipMotion.FadeCrossExitSpec),
                                )
                            },
                            label = "DesktopMainTab",
                            modifier = Modifier.fillMaxSize(),
                        ) { tab ->
                            saveableStateHolder.SaveableStateProvider(key = "desktop_tab_${tab.name}") {
                            when (tab) {
                                MainTab.CONTACTS -> {
                                    ContactsScreen(
                                        contacts = state.contacts,
                                        onCallTarget = { number, name -> viewModel.placeCall(number, name) },
                                        onSelectContact = { contact ->
                                            viewModel.setDialedInput(contact.number)
                                            viewModel.selectTab(MainTab.RECENTS)
                                        },
                                        isDesktop = true,
                                        onImportCsv = onImportContactsCsv,
                                    )
                                }

                                MainTab.STATS -> {
                                    StatsScreen(
                                        stats = state.stats,
                                        isDesktop = true,
                                        onRefreshProvider = { viewModel.refreshProviderStats() },
                                        onDeleteRecording = viewModel::deleteRecording,
                                        onOpenRecording = onOpenRecording,
                                        onShareRecording = onShareRecording,
                                        onManageRecordings = { onOpenDiagnostics(DiagnosticsScreen.RECORDINGS) },
                                        carrierPortals = carrierPortals,
                                        showUssdBalances = showUssdInStats,
                                        fetchingPortalIds = fetchingPortalIds,
                                        onRefreshUssdBalances = onRefreshUssdBalances,
                                        onOpenBalances = { onOpenDiagnostics(DiagnosticsScreen.BALANCES) },
                                    )
                                }

                                else -> {
                                    DesktopCallingHubScreen(
                                        recentGroups = state.recentGroups,
                                        dialedInput = state.dialedInput,
                                        isUriMode = state.isUriMode,
                                        dialpadMatches = state.dialpadMatches,
                                        dialedRatePreview = state.dialedRatePreview,
                                        activeAccount = state.activeAccount,
                                        registration = state.registration,
                                        onCallTarget = { number, name -> viewModel.placeCall(number, name) },
                                        onSelectRecent = { group -> viewModel.setDialedInput(group.number) },
                                        onAppendChar = viewModel::appendDialChar,
                                        onSetInput = viewModel::setDialedInput,
                                        onBackspace = viewModel::backspaceDial,
                                        onClearDial = viewModel::clearDial,
                                        onToggleUriMode = viewModel::toggleUriMode,
                                        onSelectContact = { contact ->
                                            viewModel.placeCall(contact.number, contact.displayName)
                                        },
                                        onPlaceCall = { viewModel.placeCall() },
                                    )
                                }
                            }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun DialogHost(
    dialog: ActiveDialog,
    state: SipUiState,
    viewModel: SipViewModel,
    onExportBackupFile: ((String) -> Result<String>)?,
    onImportBackupFile: (((Result<String>) -> Unit) -> Unit)?,
    onSelectBackupFolder: (() -> Unit)?,
    onSyncBackupSchedule: (() -> Unit)?,
    onRunFolderBackupNow: (() -> Unit)?,
    onRestoreFromFolder: (((Result<String>) -> Unit) -> Unit)?,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        ActiveDialog.None -> Unit

        is ActiveDialog.EditAccount -> {
            AccountEditDialog(
                initialAccount = dialog.account,
                onDismiss = onDismiss,
                onSave = { account ->
                    viewModel.saveAccount(account, activate = true)
                    onDismiss()
                },
                onDelete = dialog.account?.let { existing ->
                    { accountId ->
                        viewModel.deleteAccount(accountId)
                        onDismiss()
                    }
                },
            )
        }

        is ActiveDialog.AudioPicker -> {
            AudioPickerDialog(
                devices = state.audioDevices,
                selectedInputId = state.settings.preferredInputDeviceId,
                selectedOutputId = state.settings.preferredOutputDeviceId,
                selectedCodec = state.settings.codecPreference,
                isSpeakerOn = if (dialog.inCall) state.call.isSpeakerOn else null,
                onToggleSpeaker = if (dialog.inCall) viewModel::setSpeakerOn else null,
                onSelectDevices = viewModel::setAudioDevices,
                onSelectCodec = if (!dialog.inCall) viewModel::setCodecPreference else null,
                onRefreshDevices = viewModel::refreshAudioDevices,
                onDismiss = onDismiss,
            )
        }

        ActiveDialog.Transfer -> {
            TransferDialog(
                contacts = state.contacts,
                recentGroups = state.recentGroups,
                onDismiss = onDismiss,
                onTransfer = viewModel::transferCall,
            )
        }

        is ActiveDialog.Backup -> {
            val backupSettings by viewModel.backupSettings.collectAsState()
            BackupDialog(
                exportedJson = dialog.exportedJson,
                onImportJson = { raw, passphrase ->
                    viewModel.importBackupJson(raw, passphrase).map { }
                },
                onSaveJsonFile = onExportBackupFile,
                onPickJsonFile = onImportBackupFile,
                backupSettings = backupSettings,
                onUpdateBackupSettings = { updated ->
                    viewModel.updateBackupSettings { updated }
                    onSyncBackupSchedule?.invoke()
                },
                onSelectBackupFolder = onSelectBackupFolder,
                onRunFolderBackupNow = onRunFolderBackupNow,
                onRestoreFromFolder = onRestoreFromFolder,
                onDismiss = onDismiss,
            )
        }

        ActiveDialog.QuickMessage -> {
            QuickMessageDialog(
                callerTitle = state.call.callerTitle,
                onDeclineWithMessage = { viewModel.declineCall() },
                onDismiss = onDismiss,
            )
        }
    }
}

private fun nextThemeMode(current: String): String = when (current.lowercase()) {
    "system" -> "dark"
    "dark" -> "light"
    else -> "system"
}
