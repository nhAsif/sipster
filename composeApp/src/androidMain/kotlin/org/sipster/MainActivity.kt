package org.sipster

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.sipster.backup.BackupManager
import org.sipster.backup.BackupScheduler
import org.sipster.domain.CallVolumePolicy
import org.sipster.domain.ScheduledCallRepository
import org.sipster.domain.SimUssdOption
import org.sipster.domain.UssdBalanceResult
import org.sipster.platform.AndroidContactsSync
import org.sipster.platform.SipCallService
import org.sipster.platform.SipConnectionService
import org.sipster.platform.SipRuntime
import org.sipster.platform.UssdBalanceFetcher
import org.sipster.scheduler.CallSchedulerManager
import org.sipster.scheduler.ScheduledCallAlertService
import org.sipster.scheduler.ScheduledCallAlertState
import org.sipster.ui.SipsterApp
import org.sipster.viewmodel.MainTab
import org.sipster.widget.AppWidgetUpdater
import org.sipster.widget.WidgetContract
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Edge-to-edge Material 3 Expressive Android activity hosting [SipsterApp], requesting runtime
 * audio/notification/contacts permissions, and handling `sip:` / `sips:` / `tel:` deep links.
 */
class MainActivity : ComponentActivity() {

    private companion object {
        const val AUTO_USSD_REFRESH_INTERVAL_MS = 10 * 60_000L
    }

    private lateinit var runtime: SipRuntime
    private var systemCallingAccountEnabled by mutableStateOf(false)
    private var overlayPermissionEnabled by mutableStateOf(false)
    private var canScheduleExactAlarms by mutableStateOf(true)
    private var availableSims by mutableStateOf<List<SimUssdOption>>(emptyList())
    private var fetchingPortalIds by mutableStateOf<Set<String>>(emptySet())
    private var isAutoFetchingUssd = false
    private val lastAutoAttemptMsByPortal = mutableMapOf<String, Long>()
    private var requestedRoute by mutableStateOf<String?>(null)
    private var openedForTelecomCall = false
    private var pendingJsonImportCallback: ((Result<String>) -> Unit)? = null
    private var recordingPlayer: MediaPlayer? = null

    private val openJsonDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val callback = pendingJsonImportCallback
        pendingJsonImportCallback = null
        if (uri == null || callback == null) return@registerForActivityResult
        val result = runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Unable to read selected file")
        }
        callback(result)
    }

    private val openBackupFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { contentResolver.takePersistableUriPermission(treeUri, flags) }
        val label = BackupManager.resolveFolderLabel(applicationContext, treeUri)
        val updated = runtime.viewModel.updateBackupSettings { current ->
            current.copy(
                folderUri = treeUri.toString(),
                folderLabel = label,
            )
        }
        BackupScheduler.syncSchedule(applicationContext, updated)
        Toast.makeText(this, "Backup folder set to $label", Toast.LENGTH_SHORT).show()
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val contactsGranted = results[Manifest.permission.READ_CONTACTS] == true ||
            checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val callLogGranted = results[Manifest.permission.READ_CALL_LOG] == true ||
            checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        if (contactsGranted || callLogGranted) {
            AndroidContactsSync.syncAsync(applicationContext, runtime.storage, runtime.settings)
        }
        val phoneStateGranted = results[Manifest.permission.READ_PHONE_STATE] == true ||
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val callPhoneGranted = results[Manifest.permission.CALL_PHONE] == true ||
            checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        if (phoneStateGranted || callPhoneGranted) {
            refreshDetectedSimsAndBalances(force = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        runtime = SipRuntime.getOrInit(applicationContext)
        requestMissingPermissions()
        handleIntent(intent)

        setContent {
            val state by runtime.viewModel.uiState.collectAsState()
            val scheduledAlert by ScheduledCallAlertState.activeAlert.collectAsState()
            val scheduledCallRepository = remember { ScheduledCallRepository(runtime.settings) }
            val coroutineScope = rememberCoroutineScope()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.settings.darkThemeMode.lowercase()) {
                "light" -> false
                "dark" -> true
                else -> systemDark
            }
            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            var wasInCall by remember { mutableStateOf(false) }
            LaunchedEffect(state.call.isInCall) {
                setShowWhenLocked(state.call.isInCall)
                setTurnScreenOn(state.call.isInCall)
                if (state.call.isInCall) {
                    wasInCall = true
                } else if (wasInCall) {
                    wasInCall = false
                    if (openedForTelecomCall) {
                        openedForTelecomCall = false
                        moveTaskToBack(true)
                    }
                }
            }
            SipsterApp(
                viewModel = runtime.viewModel,
                systemCallingAccountEnabled = systemCallingAccountEnabled,
                onToggleSystemDialerIntegration = ::handleSystemDialerIntegrationToggle,
                onOpenSystemCallingAccounts = ::openSystemCallingAccounts,
                overlayPermissionEnabled = overlayPermissionEnabled,
                onOpenOverlayPermissionSettings = ::openOverlayPermissionSettings,
                onOpenRecording = ::openRecording,
                onShareRecording = ::shareRecording,
                onPlayPauseRecording = ::playRecordingInline,
                onStopRecordingPlayback = ::stopRecordingPlayback,
                onExportBackupFile = ::saveBackupJsonToDownloads,
                onImportBackupFile = ::pickBackupJsonFile,
                onSelectBackupFolder = { openBackupFolderLauncher.launch(null) },
                onSyncBackupSchedule = {
                    BackupScheduler.syncSchedule(applicationContext, runtime.storage.getBackupSettings())
                },
                onRunFolderBackupNow = {
                    BackupScheduler.runImmediateBackup(applicationContext)
                },
                onRestoreFromFolder = ::restoreLatestBackupFromFolder,
                balancePortalStore = runtime.balancePortalStore,
                onOpenPortalUrl = { url ->
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        Toast.makeText(this, "Unable to open portal URL", Toast.LENGTH_SHORT).show()
                    }
                },
                availableSims = availableSims,
                fetchingPortalIds = fetchingPortalIds,
                onDialUssdCode = { subscriptionId, ussdCode ->
                    if (!UssdBalanceFetcher.hasCallPhonePermission(applicationContext)) {
                        requestUssdPermissions()
                        Toast.makeText(
                            this,
                            "Allow Phone permission to dial $ussdCode",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        UssdBalanceFetcher.dialUssdOnSim(
                            context = applicationContext,
                            subscriptionId = subscriptionId,
                            ussdCode = ussdCode,
                        ).onFailure { error ->
                            Toast.makeText(
                                this,
                                error.message ?: "Unable to dial $ussdCode",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onRefreshSimBalances = { force ->
                    refreshDetectedSimsAndBalances(force = force)
                },
                onFetchUssdBalance = { subscriptionId, ussdCode, onResult ->
                    if (!UssdBalanceFetcher.hasCallPhonePermission(applicationContext)) {
                        requestUssdPermissions()
                        onResult(
                            UssdBalanceResult(
                                subscriptionId = subscriptionId,
                                ussdCode = ussdCode,
                                rawResponse = "",
                                success = false,
                                errorMessage = "Please allow Phone permission and try again.",
                            ),
                        )
                    } else {
                        coroutineScope.launch {
                            val result = UssdBalanceFetcher.fetchBalance(
                                context = applicationContext,
                                subscriptionId = subscriptionId,
                                ussdCode = ussdCode,
                            )
                            onResult(result)
                        }
                    }
                },
                scheduledCallRepository = scheduledCallRepository,
                activeScheduledAlert = scheduledAlert,
                canScheduleExactAlarms = canScheduleExactAlarms,
                onRequestExactAlarmPermission = { CallSchedulerManager.openExactAlarmSettings(this) },
                onScheduleAlarm = { call -> CallSchedulerManager.schedule(applicationContext, call) },
                onCancelAlarm = { callId -> CallSchedulerManager.cancel(applicationContext, callId) },
                onDismissScheduledAlert = { alert ->
                    ScheduledCallAlertService.stop(applicationContext)
                    ScheduledCallAlertState.clear(alert.id)
                },
                onSnoozeScheduledAlert = { alert ->
                    ScheduledCallAlertService.stop(applicationContext)
                    ScheduledCallAlertState.clear(alert.id)
                    val snoozed = alert.copy(
                        scheduledAtMs = System.currentTimeMillis() + 5 * 60_000L,
                        status = org.sipster.domain.ScheduledCallStatus.PENDING,
                    )
                    CallSchedulerManager.schedule(applicationContext, snoozed)
                },
                requestedRoute = requestedRoute,
                onRequestedRouteHandled = { requestedRoute = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        runtime.onAppForeground()
        refreshSystemCallingAccountState()
    }

    override fun onResume() {
        super.onResume()
        refreshSystemCallingAccountState()
        AppWidgetUpdater.refreshAllWidgets(applicationContext)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (CallVolumePolicy.isVolumeKey(event.keyCode)) {
            val callState = runtime.viewModel.uiState.value.call
            if (CallVolumePolicy.shouldSilenceRingerOnVolumeKey(
                    phase = callState.snapshot.phase,
                    isIncomingSilenced = callState.isIncomingSilenced,
                )
            ) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    runtime.silenceIncomingCall()
                }
                // Consume volume key so system ringtone volume is not altered.
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun refreshSystemCallingAccountState() {
        systemCallingAccountEnabled = SipConnectionService.isCallProviderAccountEnabled(applicationContext)
        overlayPermissionEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            Settings.canDrawOverlays(this)
        canScheduleExactAlarms = CallSchedulerManager.canScheduleExactAlarms(applicationContext)
        refreshDetectedSimsAndBalances(force = false)
    }

    private fun refreshDetectedSimsAndBalances(force: Boolean) {
        val sims = UssdBalanceFetcher.listAvailableSims(applicationContext)
        availableSims = sims
        if (!UssdBalanceFetcher.hasReadPhoneStatePermission(applicationContext)) {
            if (force) requestUssdPermissions()
            return
        }
        val portals = runtime.balancePortalStore.syncDetectedSims(sims)
        if (sims.isEmpty() || portals.isEmpty()) return
        if (!UssdBalanceFetcher.hasCallPhonePermission(applicationContext)) {
            if (force) requestUssdPermissions()
            return
        }
        if (isAutoFetchingUssd) return

        val nowMs = System.currentTimeMillis()
        val simsBySubId = sims.associateBy { it.subscriptionId }
        val seenSubIds = mutableSetOf<Int>()
        val toFetch = portals
            .filter { portal ->
                if (!portal.enabled || portal.effectiveUssdCode.isBlank()) return@filter false
                val subId = portal.subscriptionId ?: return@filter false
                if (subId !in simsBySubId) return@filter false
                if (!seenSubIds.add(subId)) return@filter false
                if (force) return@filter true
                val lastAttemptMs = lastAutoAttemptMsByPortal[portal.id] ?: 0L
                if (lastAttemptMs > 0L && (nowMs - lastAttemptMs) < AUTO_USSD_REFRESH_INTERVAL_MS) {
                    return@filter false
                }
                portal.mainBalanceText.isBlank() || (nowMs - portal.lastUpdatedMs) > AUTO_USSD_REFRESH_INTERVAL_MS
            }
            // Fetch previously-succeeding SIMs first so an interactive menu returning -1
            // does not delay the other SIM.
            .sortedWith(
                compareBy(
                    { it.errorMessage.isNotBlank() },
                    { it.effectiveUssdCode == "*566#" },
                    { it.subscriptionId ?: Int.MAX_VALUE },
                ),
            )
        if (toFetch.isEmpty()) return

        toFetch.forEach { lastAutoAttemptMsByPortal[it.id] = nowMs }
        isAutoFetchingUssd = true
        lifecycleScope.launch {
            try {
                for (portal in toFetch) {
                    val subId = portal.subscriptionId ?: continue
                    val code = portal.effectiveUssdCode
                    fetchingPortalIds = fetchingPortalIds + portal.id
                    try {
                        val result = UssdBalanceFetcher.fetchBalance(
                            context = applicationContext,
                            subscriptionId = subId,
                            ussdCode = code,
                        )
                        lastAutoAttemptMsByPortal[portal.id] = System.currentTimeMillis()
                        runtime.balancePortalStore.applyUssdResult(
                            portalId = portal.id,
                            result = result,
                            simOption = simsBySubId[subId],
                        )
                        AppWidgetUpdater.refreshBalanceWidgets(applicationContext)
                    } finally {
                        fetchingPortalIds = fetchingPortalIds - portal.id
                    }
                }
            } finally {
                isAutoFetchingUssd = false
            }
        }
    }

    private fun requestUssdPermissions() {
        val needed = buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
        }.filter { perm ->
            checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun handleSystemDialerIntegrationToggle(enabled: Boolean) {
        runtime.viewModel.setSystemDialerIntegrationEnabled(enabled)
        if (enabled) {
            requestSystemDialerPermissions()
            SipConnectionService.registerCallProviderAccount(applicationContext)
            refreshSystemCallingAccountState()
            if (!systemCallingAccountEnabled) {
                openSystemCallingAccounts()
            } else {
                maybeRequestOverlayPermission()
            }
        } else {
            SipConnectionService.unregisterCallProviderAccount(applicationContext)
            refreshSystemCallingAccountState()
        }
    }

    private fun recordingUri(path: String): Uri? {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(this, "Recording file not found", Toast.LENGTH_SHORT).show()
            return null
        }
        return runCatching {
            FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        }.getOrNull()
    }

    private fun openRecording(path: String) {
        val uri = recordingUri(path) ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "audio/wav")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(intent, "Play call recording"))
        }.onFailure {
            Toast.makeText(this, "No audio player found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareRecording(path: String) {
        val uri = recordingUri(path) ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(intent, "Share call recording"))
        }.onFailure {
            Toast.makeText(this, "Unable to share recording", Toast.LENGTH_SHORT).show()
        }
    }

    private fun playRecordingInline(path: String, onComplete: () -> Unit): Boolean {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(this, "Recording file not found", Toast.LENGTH_SHORT).show()
            return false
        }
        stopRecordingPlayback()
        return runCatching {
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            file.inputStream().use { fis -> player.setDataSource(fis.fd) }
            player.setOnCompletionListener {
                stopRecordingPlayback()
                onComplete()
            }
            player.prepare()
            player.start()
            recordingPlayer = player
            true
        }.onFailure {
            stopRecordingPlayback()
            Toast.makeText(this, "Playback failed", Toast.LENGTH_SHORT).show()
        }.getOrDefault(false)
    }

    private fun stopRecordingPlayback() {
        val player = recordingPlayer ?: return
        recordingPlayer = null
        runCatching {
            if (player.isPlaying) player.stop()
            player.reset()
            player.release()
        }
    }

    override fun onDestroy() {
        stopRecordingPlayback()
        super.onDestroy()
    }

    private fun saveBackupJsonToDownloads(json: String): Result<String> = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "sipster-config-$stamp.json"
        val bytes = json.toByteArray(Charsets.UTF_8)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: error("Could not open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (err: Throwable) {
                resolver.delete(uri, null, null)
                throw err
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadsDir.mkdirs()
            val target = File(downloadsDir, fileName)
            target.writeBytes(bytes)
        }

        Toast.makeText(this, "Saved $fileName to Downloads", Toast.LENGTH_SHORT).show()
        "Downloads/$fileName"
    }

    private fun pickBackupJsonFile(onLoaded: (Result<String>) -> Unit) {
        pendingJsonImportCallback = onLoaded
        openJsonDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    private fun restoreLatestBackupFromFolder(onLoaded: (Result<String>) -> Unit) {
        val uriString = runtime.storage.getBackupSettings().folderUri
        if (uriString.isBlank()) {
            onLoaded(Result.failure(IllegalStateException("No backup folder selected")))
            return
        }
        val treeUri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (treeUri == null) {
            onLoaded(Result.failure(IllegalStateException("Invalid backup folder URI")))
            return
        }
        onLoaded(BackupManager.readLatestBackupFromTreeUri(applicationContext, treeUri))
    }

    private fun maybeRequestOverlayPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (Settings.canDrawOverlays(this)) return
        openOverlayPermissionSettings()
    }

    private fun openOverlayPermissionSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        runCatching {
            startActivity(intent)
            Toast.makeText(
                this,
                "Allow 'Appear on top' / 'Display over other apps' for SIPster",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun openSystemCallingAccounts() {
        SipConnectionService.registerCallProviderAccount(applicationContext)
        val opened = SipConnectionService.openCallingAccountsSettings(this)
        if (opened) {
            Toast.makeText(this, "Enable calling account for SIPster", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Open Phone app > Settings > Calling accounts to enable SIPster", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestSystemDialerPermissions() {
        val needed = buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.filter { perm ->
            checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    override fun onStop() {
        super.onStop()
        runtime.onAppBackground()
    }

    private fun requestMissingPermissions() {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter { perm ->
            checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED
        }

        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == SipCallService.ACTION_INCOMING_CALL) {
            if (intent.getBooleanExtra(SipCallService.EXTRA_FROM_TELECOM, false)) {
                openedForTelecomCall = true
            }
            runtime.viewModel.restoreCallScreen()
            return
        }
        if (intent.action == CallSchedulerManager.ACTION_SCHEDULED_CALL_ALERT) {
            CallSchedulerManager.readScheduledCallFromIntent(intent)?.let { call ->
                ScheduledCallAlertState.trigger(call)
            }
            return
        }
        if (intent.action != null && WidgetContract.isWidgetAction(intent.action)) {
            when (intent.action) {
                WidgetContract.ACTION_WIDGET_CALL -> {
                    val number = intent.getStringExtra(WidgetContract.EXTRA_WIDGET_CALL_NUMBER).orEmpty().trim()
                    val name = intent.getStringExtra(WidgetContract.EXTRA_WIDGET_CALL_NAME).orEmpty().trim()
                    val lineId = intent.getStringExtra(WidgetContract.EXTRA_WIDGET_CALL_LINE_ID).orEmpty().trim()
                    if (lineId.isNotBlank()) {
                        runtime.viewModel.selectAccount(lineId)
                    }
                    if (number.isNotBlank()) {
                        runtime.viewModel.setDialedInput(number)
                        runtime.viewModel.placeCall(number, name)
                    }
                }
                WidgetContract.ACTION_WIDGET_OPEN_BALANCE -> requestedRoute = "balances"
                WidgetContract.ACTION_WIDGET_OPEN_SCHEDULER -> requestedRoute = "call_scheduler"
                WidgetContract.ACTION_WIDGET_OPEN_CONTACTS -> requestedRoute = "contacts"
                WidgetContract.ACTION_WIDGET_OPEN_DIALPAD -> requestedRoute = "keypad"
                WidgetContract.ACTION_WIDGET_OPEN_HOME -> requestedRoute = "recents"
            }
            return
        }
        val data: Uri = intent.data ?: return
        val scheme = data.scheme?.lowercase().orEmpty()
        if (scheme != "sip" && scheme != "sips" && scheme != "tel") return

        val rawTarget = when (scheme) {
            "tel" -> data.schemeSpecificPart.orEmpty().trim()
            else -> {
                val ssp = data.schemeSpecificPart.orEmpty().trim()
                if (ssp.contains('@')) "$scheme:$ssp" else ssp
            }
        }
        if (rawTarget.isBlank()) return

        runtime.viewModel.setDialedInput(rawTarget)
        runtime.viewModel.selectTab(MainTab.KEYPAD)
        if (intent.action == Intent.ACTION_CALL) {
            runtime.viewModel.placeCall(rawTarget)
        }
    }
}
