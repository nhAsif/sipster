package org.sipster.platform

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import org.sipster.MainActivity
import org.sipster.R
import org.sipster.domain.SipCallPhase
import java.util.concurrent.atomic.AtomicReference

/**
 * Android [ConnectionService] integrating SIPster with Telecom:
 * - Self-managed (`CAPABILITY_SELF_MANAGED`) for default audio routing, Bluetooth, and DND awareness.
 * - Managed Call Provider (`CAPABILITY_CALL_PROVIDER`) for native system dialer / SIM-picker integration.
 */
class SipConnectionService : ConnectionService() {

    companion object {
        private const val TAG = "SipConnectionService"
        private const val ACCOUNT_ID_SELF_MANAGED = "sipster_self_managed"
        private const val ACCOUNT_ID_CALL_PROVIDER = "sipster_call_provider"
        private const val EXTRA_REMOTE_URI = "org.sipster.telecom.REMOTE_URI"
        private const val EXTRA_DISPLAY_NAME = "org.sipster.telecom.DISPLAY_NAME"
        private const val EXTRA_INITIATED_BY_SIPSTER = "org.sipster.telecom.INITIATED_BY_SIPSTER"

        private val activeConnectionRef = AtomicReference<SipConnection?>(null)

        fun accountHandle(context: Context): PhoneAccountHandle = selfManagedHandle(context)

        fun selfManagedHandle(context: Context): PhoneAccountHandle = PhoneAccountHandle(
            ComponentName(context.applicationContext, SipConnectionService::class.java),
            ACCOUNT_ID_SELF_MANAGED,
        )

        fun callProviderHandle(context: Context): PhoneAccountHandle = PhoneAccountHandle(
            ComponentName(context.applicationContext, SipConnectionService::class.java),
            ACCOUNT_ID_CALL_PROVIDER,
        )

        fun registerPhoneAccount(context: Context) {
            val telecom = context.applicationContext.getSystemService(TelecomManager::class.java) ?: return
            runCatching {
                val account = PhoneAccount.builder(selfManagedHandle(context), "SIPster")
                    .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
                    .build()
                telecom.registerPhoneAccount(account)
            }.onFailure { err ->
                Log.w(TAG, "registerPhoneAccount skipped: ${err.message}")
            }
        }

        fun registerCallProviderAccount(context: Context) {
            val appContext = context.applicationContext
            val telecom = appContext.getSystemService(TelecomManager::class.java) ?: return
            runCatching {
                val account = PhoneAccount.builder(callProviderHandle(appContext), "SIPster")
                    .setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER)
                    .setIcon(Icon.createWithResource(appContext, R.mipmap.ic_launcher))
                    .setShortDescription("SIPster VoIP calling")
                    .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
                    .build()
                telecom.registerPhoneAccount(account)
            }.onFailure { err ->
                Log.w(TAG, "registerCallProviderAccount failed: ${err.message}")
            }
        }

        fun unregisterCallProviderAccount(context: Context) {
            val appContext = context.applicationContext
            val telecom = appContext.getSystemService(TelecomManager::class.java) ?: return
            runCatching {
                telecom.unregisterPhoneAccount(callProviderHandle(appContext))
            }.onFailure { err ->
                Log.w(TAG, "unregisterCallProviderAccount skipped: ${err.message}")
            }
        }

        fun isCallProviderAccountEnabled(context: Context): Boolean {
            val appContext = context.applicationContext
            val telecom = appContext.getSystemService(TelecomManager::class.java) ?: return false
            return runCatching {
                telecom.getPhoneAccount(callProviderHandle(appContext))?.isEnabled == true
            }.getOrDefault(false)
        }

        fun openCallingAccountsSettings(context: Context): Boolean {
            val intent = Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        fun hasActiveConnection(): Boolean = activeConnectionRef.get() != null

        fun notifyIncomingCall(context: Context, remoteUri: String, displayName: String) {
            val appContext = context.applicationContext
            val telecom = appContext.getSystemService(TelecomManager::class.java) ?: return
            val useCallProvider = shouldUseCallProvider(appContext)
            val handle = when {
                useCallProvider -> {
                    registerCallProviderAccount(appContext)
                    callProviderHandle(appContext)
                }
                hasManageOwnCalls(appContext) -> {
                    registerPhoneAccount(appContext)
                    selfManagedHandle(appContext)
                }
                else -> return
            }
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, parseAddress(remoteUri))
                putString(EXTRA_REMOTE_URI, remoteUri)
                putString(EXTRA_DISPLAY_NAME, displayName)
            }
            runCatching {
                telecom.addNewIncomingCall(handle, extras)
            }.onFailure { err ->
                Log.w(TAG, "addNewIncomingCall failed: ${err.message}")
            }
        }

        fun notifyOutgoingCall(
            context: Context,
            remoteUri: String,
            displayName: String,
            forceSelfManaged: Boolean = false,
        ) {
            val appContext = context.applicationContext
            val telecom = appContext.getSystemService(TelecomManager::class.java) ?: return
            val useCallProvider = !forceSelfManaged && shouldUseCallProvider(appContext) && hasCallPhone(appContext)
            val handle = when {
                useCallProvider -> {
                    registerCallProviderAccount(appContext)
                    callProviderHandle(appContext)
                }
                hasManageOwnCalls(appContext) -> {
                    registerPhoneAccount(appContext)
                    selfManagedHandle(appContext)
                }
                else -> return
            }
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                putBundle(
                    TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS,
                    Bundle().apply {
                        putString(EXTRA_REMOTE_URI, remoteUri)
                        putString(EXTRA_DISPLAY_NAME, displayName)
                        putBoolean(EXTRA_INITIATED_BY_SIPSTER, true)
                    },
                )
            }
            runCatching {
                telecom.placeCall(parseAddress(remoteUri), extras)
            }.onFailure { err ->
                Log.w(TAG, "Telecom placeCall failed: ${err.message}")
            }
        }

        fun syncCallPhase(phase: SipCallPhase) {
            val conn = activeConnectionRef.get() ?: return
            when (phase) {
                SipCallPhase.IDLE -> {
                    activeConnectionRef.compareAndSet(conn, null)
                    conn.setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
                    conn.destroy()
                }
                SipCallPhase.INCOMING -> conn.setRinging()
                SipCallPhase.DIALING, SipCallPhase.RINGING -> conn.setDialing()
                SipCallPhase.ACTIVE -> conn.setActive()
                SipCallPhase.HOLD -> conn.setOnHold()
            }
        }

        private fun shouldUseCallProvider(context: Context): Boolean {
            val runtime = SipRuntime.getOrInit(context)
            return runtime.storage.getSettings().systemDialerIntegrationEnabled &&
                isCallProviderAccountEnabled(context)
        }

        private fun hasManageOwnCalls(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.MANAGE_OWN_CALLS) ==
                PackageManager.PERMISSION_GRANTED

        private fun hasCallPhone(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED

        private fun parseAddress(raw: String): Uri {
            val trimmed = raw.trim()
            return when {
                trimmed.startsWith("sip:", ignoreCase = true) ||
                    trimmed.startsWith("sips:", ignoreCase = true) ||
                    trimmed.startsWith("tel:", ignoreCase = true) -> Uri.parse(trimmed)
                trimmed.contains('@') -> Uri.fromParts(PhoneAccount.SCHEME_SIP, trimmed, null)
                else -> Uri.fromParts(PhoneAccount.SCHEME_TEL, trimmed.ifBlank { "unknown" }, null)
            }
        }

        internal fun extractDialTarget(uri: Uri?): String {
            if (uri == null) return ""
            val scheme = uri.scheme?.lowercase().orEmpty()
            val ssp = uri.schemeSpecificPart.orEmpty().trim()
            return when (scheme) {
                "tel" -> ssp
                "sip", "sips" -> if (ssp.contains('@')) "$scheme:$ssp" else ssp
                else -> ssp
            }
        }
    }

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ): Connection {
        val extras = request?.extras
        val address = readIncomingAddress(extras) ?: request?.address
        val callerName = extras?.getString(EXTRA_DISPLAY_NAME).orEmpty()
        val isSelfManaged = isSelfManagedRequest(connectionManagerPhoneAccount, request)
        return SipConnection(
            context = applicationContext,
            address = address,
            callerName = callerName,
            incoming = true,
            selfManaged = isSelfManaged,
        ).also {
            activeConnectionRef.getAndSet(it)?.destroy()
        }
    }

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ): Connection {
        val extras = request?.extras
        val address = request?.address
        val isSelfManaged = isSelfManagedRequest(connectionManagerPhoneAccount, request)
        val initiatedBySipster = extras?.getBoolean(EXTRA_INITIATED_BY_SIPSTER, false) == true

        if (initiatedBySipster) {
            val callerName = extras?.getString(EXTRA_DISPLAY_NAME).orEmpty()
            return SipConnection(
                context = applicationContext,
                address = address,
                callerName = callerName,
                incoming = false,
                selfManaged = isSelfManaged,
            ).also {
                activeConnectionRef.getAndSet(it)?.destroy()
            }
        }

        val target = extractDialTarget(address)
        val runtime = SipRuntime.getOrInit(applicationContext)
        if (target.isBlank() || runtime.storage.getActiveAccount() == null) {
            Log.w(TAG, "Rejecting system dialer call: target='$target', activeAccount=${runtime.storage.getActiveAccount() != null}")
            return Connection.createFailedConnection(
                DisconnectCause(DisconnectCause.ERROR, "No active SIP account"),
            )
        }

        val callerName = extras?.getString(EXTRA_DISPLAY_NAME).orEmpty().ifBlank {
            runtime.storage.resolveContactName(target)
        }
        SipCallService.startCall(
            context = applicationContext,
            caller = callerName.ifBlank { target },
            incoming = false,
            onHold = false,
            fromTelecom = true,
        )
        val canShowOwnCallScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            Settings.canDrawOverlays(applicationContext)
        if (canShowOwnCallScreen) {
            // Cancel the managed Telecom connection so the native dialer's InCallUI
            // does not open on top of SIPster's own call screen; SipRuntime tracks the
            // active call with a self-managed connection for audio routing/Bluetooth.
            launchCallScreen(applicationContext)
            runtime.placeCallFromTelecom(target, callerName)
            return Connection.createCanceledConnection()
        }
        val connection = SipConnection(
            context = applicationContext,
            address = address,
            callerName = callerName,
            incoming = false,
            selfManaged = isSelfManaged,
        ).also {
            activeConnectionRef.getAndSet(it)?.destroy()
        }
        launchCallScreen(applicationContext)
        runtime.placeCallFromTelecom(target, callerName)
        return connection
    }

    private fun launchCallScreen(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = SipCallService.ACTION_INCOMING_CALL
            putExtra(SipCallService.EXTRA_FROM_TELECOM, true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure { err ->
            Log.w(TAG, "Failed to launch call screen: ${err.message}")
        }
    }

    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ) {
        Log.w(TAG, "Telecom denied incoming connection")
    }

    override fun onCreateOutgoingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ) {
        Log.w(TAG, "Telecom denied outgoing connection")
    }

    private fun isSelfManagedRequest(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ): Boolean {
        val id = request?.accountHandle?.id ?: connectionManagerPhoneAccount?.id
        return id != ACCOUNT_ID_CALL_PROVIDER
    }

    private fun readIncomingAddress(extras: Bundle?): Uri? {
        if (extras == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS)
        }
    }

    private class SipConnection(
        private val context: Context,
        address: Uri?,
        callerName: String,
        incoming: Boolean,
        selfManaged: Boolean,
    ) : Connection() {

        init {
            if (selfManaged) {
                connectionProperties = PROPERTY_SELF_MANAGED
            }
            connectionCapabilities = CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD or CAPABILITY_MUTE
            audioModeIsVoip = true
            if (address != null) {
                setAddress(address, TelecomManager.PRESENTATION_ALLOWED)
            }
            if (callerName.isNotBlank()) {
                setCallerDisplayName(callerName, TelecomManager.PRESENTATION_ALLOWED)
            }
            if (incoming) setRinging() else setDialing()
        }

        override fun onShowIncomingCallUi() {
            val runtime = SipRuntime.getOrInit(context)
            val call = runtime.viewModel.uiState.value.call
            SipCallService.startCall(
                context = context,
                caller = call.callerTitle,
                incoming = true,
                onHold = false,
            )
        }

        override fun onAnswer() {
            SipRuntime.getOrInit(context).answerCall()
            setActive()
        }

        override fun onReject() {
            activeConnectionRef.compareAndSet(this, null)
            SipRuntime.getOrInit(context).hangupCall()
            setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
            destroy()
        }

        override fun onAbort() {
            activeConnectionRef.compareAndSet(this, null)
            SipRuntime.getOrInit(context).hangupCall()
            setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
            destroy()
        }

        override fun onDisconnect() {
            activeConnectionRef.compareAndSet(this, null)
            SipRuntime.getOrInit(context).hangupCall()
            setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
            destroy()
        }

        override fun onHold() {
            SipRuntime.getOrInit(context).setHold(true)
            setOnHold()
        }

        override fun onUnhold() {
            SipRuntime.getOrInit(context).setHold(false)
            setActive()
        }

        override fun onPlayDtmfTone(c: Char) {
            SipRuntime.getOrInit(context).sendDtmf(c.toString())
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onCallAudioStateChanged(state: CallAudioState?) {
            val audioState = state ?: return
            val runtime = SipRuntime.getOrInit(context)
            runtime.setMutedFromTelecom(audioState.isMuted)
            @Suppress("DEPRECATION")
            when (audioState.route) {
                CallAudioState.ROUTE_SPEAKER -> runtime.setSpeakerFromTelecom(true)
                CallAudioState.ROUTE_BLUETOOTH -> runtime.setBluetoothFromTelecom(true)
                CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_WIRED_HEADSET -> {
                    runtime.setSpeakerFromTelecom(false)
                    runtime.setBluetoothFromTelecom(false)
                }
            }
        }
    }
}
