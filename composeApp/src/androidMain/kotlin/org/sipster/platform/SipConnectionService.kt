package org.sipster.platform

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import org.sipster.domain.SipCallPhase
import java.util.concurrent.atomic.AtomicReference

/**
 * Self-managed Android [ConnectionService] (`MANAGE_OWN_CALLS`) integrating SIPster calls with
 * system Telecom audio routing, Bluetooth call buttons, and DND/automotive call awareness.
 */
class SipConnectionService : ConnectionService() {

    companion object {
        private const val TAG = "SipConnectionService"
        private const val ACCOUNT_ID = "sipster_self_managed"
        private const val EXTRA_REMOTE_URI = "org.sipster.telecom.REMOTE_URI"
        private const val EXTRA_DISPLAY_NAME = "org.sipster.telecom.DISPLAY_NAME"

        private val activeConnectionRef = AtomicReference<SipConnection?>(null)

        fun accountHandle(context: Context): PhoneAccountHandle = PhoneAccountHandle(
            ComponentName(context.applicationContext, SipConnectionService::class.java),
            ACCOUNT_ID,
        )

        fun registerPhoneAccount(context: Context) {
            val telecom = context.applicationContext.getSystemService(TelecomManager::class.java) ?: return
            runCatching {
                val account = PhoneAccount.builder(accountHandle(context), "SIPster")
                    .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
                    .build()
                telecom.registerPhoneAccount(account)
            }.onFailure { err ->
                Log.w(TAG, "registerPhoneAccount skipped: ${err.message}")
            }
        }

        fun notifyIncomingCall(context: Context, remoteUri: String, displayName: String) {
            if (!hasManageOwnCalls(context)) return
            val telecom = context.applicationContext.getSystemService(TelecomManager::class.java) ?: return
            registerPhoneAccount(context)
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, parseAddress(remoteUri))
                putString(EXTRA_REMOTE_URI, remoteUri)
                putString(EXTRA_DISPLAY_NAME, displayName)
            }
            runCatching {
                telecom.addNewIncomingCall(accountHandle(context), extras)
            }.onFailure { err ->
                Log.w(TAG, "addNewIncomingCall failed: ${err.message}")
            }
        }

        fun notifyOutgoingCall(context: Context, remoteUri: String, displayName: String) {
            if (!hasManageOwnCalls(context)) return
            val telecom = context.applicationContext.getSystemService(TelecomManager::class.java) ?: return
            registerPhoneAccount(context)
            val extras = Bundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle(context))
                putBundle(
                    TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS,
                    Bundle().apply {
                        putString(EXTRA_REMOTE_URI, remoteUri)
                        putString(EXTRA_DISPLAY_NAME, displayName)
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

        private fun hasManageOwnCalls(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.MANAGE_OWN_CALLS) ==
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
    }

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ): Connection {
        val extras = request?.extras
        val address = readIncomingAddress(extras) ?: request?.address
        val callerName = extras?.getString(EXTRA_DISPLAY_NAME).orEmpty()
        return SipConnection(applicationContext, address, callerName, incoming = true).also {
            activeConnectionRef.getAndSet(it)?.destroy()
        }
    }

    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ): Connection {
        val extras = request?.extras
        val callerName = extras?.getString(EXTRA_DISPLAY_NAME).orEmpty()
        return SipConnection(applicationContext, request?.address, callerName, incoming = false).also {
            activeConnectionRef.getAndSet(it)?.destroy()
        }
    }

    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ) {
        Log.w(TAG, "Telecom denied incoming self-managed connection")
    }

    override fun onCreateOutgoingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?,
    ) {
        Log.w(TAG, "Telecom denied outgoing self-managed connection")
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
    ) : Connection() {

        init {
            connectionProperties = PROPERTY_SELF_MANAGED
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
            SipRuntime.getOrInit(context).hangupCall()
            setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
            destroy()
        }

        override fun onDisconnect() {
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
