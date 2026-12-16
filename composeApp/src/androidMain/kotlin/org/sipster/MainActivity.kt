package org.sipster

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.runtime.setValue
import org.sipster.platform.AndroidContactsSync
import org.sipster.platform.SipCallService
import org.sipster.platform.SipConnectionService
import org.sipster.platform.SipRuntime
import org.sipster.ui.SipsterApp
import org.sipster.viewmodel.MainTab
import java.io.File

/**
 * Edge-to-edge Material 3 Expressive Android activity hosting [SipsterApp], requesting runtime
 * audio/notification/contacts permissions, and handling `sip:` / `sips:` / `tel:` deep links.
 */
class MainActivity : ComponentActivity() {

    private lateinit var runtime: SipRuntime
    private var systemCallingAccountEnabled by mutableStateOf(false)
    private var openedForTelecomCall = false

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
                onOpenRecording = ::openRecording,
                onShareRecording = ::shareRecording,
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
    }

    private fun refreshSystemCallingAccountState() {
        systemCallingAccountEnabled = SipConnectionService.isCallProviderAccountEnabled(applicationContext)
    }

    private fun handleSystemDialerIntegrationToggle(enabled: Boolean) {
        runtime.viewModel.setSystemDialerIntegrationEnabled(enabled)
        if (enabled) {
            requestSystemDialerPermissions()
            SipConnectionService.registerCallProviderAccount(applicationContext)
            refreshSystemCallingAccountState()
            if (!systemCallingAccountEnabled) {
                openSystemCallingAccounts()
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
