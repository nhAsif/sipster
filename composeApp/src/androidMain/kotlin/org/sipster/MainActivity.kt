package org.sipster

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.sipster.platform.AndroidContactsSync
import org.sipster.platform.SipCallService
import org.sipster.platform.SipRuntime
import org.sipster.ui.SipsterApp
import org.sipster.viewmodel.MainTab

/**
 * Edge-to-edge Material 3 Expressive Android activity hosting [SipsterApp], requesting runtime
 * audio/notification/contacts permissions, and handling `sip:` / `sips:` / `tel:` deep links.
 */
class MainActivity : ComponentActivity() {

    private lateinit var runtime: SipRuntime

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
            LaunchedEffect(state.call.isInCall) {
                setShowWhenLocked(state.call.isInCall)
                setTurnScreenOn(state.call.isInCall)
            }
            SipsterApp(viewModel = runtime.viewModel)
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
