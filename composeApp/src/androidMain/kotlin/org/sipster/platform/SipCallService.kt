package org.sipster.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import org.sipster.MainActivity
import org.sipster.R

/**
 * Foreground service keeping SIP registration alive in the background with a silent status
 * notification and promoting incoming/active calls to high-priority call notifications with
 * full-screen intent support and Answer/Decline/Hangup actions.
 */
class SipCallService : Service() {

    companion object {
        const val CHANNEL_STATUS = "sip_status"
        const val CHANNEL_INCOMING = "sip_incoming_call"
        const val CHANNEL_INCOMING_SILENT = "sip_incoming_call_silent"
        const val CHANNEL_OUTGOING = "sip_outgoing_call"
        const val CHANNEL_ONGOING = "sip_ongoing_call"

        const val ACTION_INCOMING_CALL = "org.sipster.action.INCOMING_CALL"
        const val ACTION_SILENCE_RINGER = "org.sipster.action.SILENCE_RINGER"
        const val EXTRA_FROM_TELECOM = "org.sipster.extra.FROM_TELECOM"
        private const val ACTION_STATUS = "org.sipster.action.STATUS"
        private const val ACTION_CALL = "org.sipster.action.CALL"
        private const val ACTION_ANSWER = "org.sipster.action.ANSWER"
        private const val ACTION_HANGUP = "org.sipster.action.HANGUP"

        private const val EXTRA_STATUS_TEXT = "status_text"
        private const val EXTRA_STATUS_LINES = "status_lines"
        private const val EXTRA_CALLER = "caller"
        private const val EXTRA_INCOMING = "incoming"
        private const val EXTRA_ON_HOLD = "on_hold"
        private const val EXTRA_SILENCED = "silenced"

        private const val NOTIFICATION_STATUS = 1
        private const val NOTIFICATION_CALL = 2
        private const val TAG = "SipCallService"

        fun startStatus(
            context: Context,
            statusText: String = "Registered",
            expandedLines: List<String> = emptyList(),
        ) {
            val intent = Intent(context, SipCallService::class.java)
                .setAction(ACTION_STATUS)
                .putExtra(EXTRA_STATUS_TEXT, statusText)
                .putStringArrayListExtra(EXTRA_STATUS_LINES, ArrayList(expandedLines))
            startCompat(context, intent)
        }

        fun startCall(
            context: Context,
            caller: String,
            incoming: Boolean,
            onHold: Boolean = false,
            fromTelecom: Boolean = false,
            silenced: Boolean = false,
        ) {
            val intent = Intent(context, SipCallService::class.java)
                .setAction(ACTION_CALL)
                .putExtra(EXTRA_CALLER, caller)
                .putExtra(EXTRA_INCOMING, incoming)
                .putExtra(EXTRA_ON_HOLD, onHold)
                .putExtra(EXTRA_FROM_TELECOM, fromTelecom)
                .putExtra(EXTRA_SILENCED, silenced)
            startCompat(context, intent)
        }

        fun silenceRinger(context: Context) {
            val intent = Intent(context, SipCallService::class.java)
                .setAction(ACTION_SILENCE_RINGER)
            startCompat(context, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, SipCallService::class.java))
            }
        }

        private fun startCompat(context: Context, intent: Intent) {
            runCatching {
                context.startForegroundService(intent)
            }.onFailure { err ->
                Log.w(TAG, "startForegroundService failed: ${err.message}")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        when (intent?.action) {
            ACTION_STATUS -> {
                manager?.cancel(NOTIFICATION_CALL)
                val statusText = intent.getStringExtra(EXTRA_STATUS_TEXT).orEmpty().ifBlank { "Registered" }
                val expandedLines = intent.getStringArrayListExtra(EXTRA_STATUS_LINES).orEmpty()
                startForegroundCompat(NOTIFICATION_STATUS, statusNotification(statusText, expandedLines))
            }

            ACTION_CALL -> {
                manager?.cancel(NOTIFICATION_STATUS)
                val caller = intent.getStringExtra(EXTRA_CALLER).orEmpty()
                val incoming = intent.getBooleanExtra(EXTRA_INCOMING, false)
                val onHold = intent.getBooleanExtra(EXTRA_ON_HOLD, false)
                val fromTelecom = intent.getBooleanExtra(EXTRA_FROM_TELECOM, false)
                val silenced = intent.getBooleanExtra(EXTRA_SILENCED, false)
                val includeMic = !incoming && !onHold
                startForegroundCompat(
                    NOTIFICATION_CALL,
                    callNotification(caller, incoming, onHold, fromTelecom, silenced),
                    includeMic = includeMic,
                )
            }

            ACTION_SILENCE_RINGER -> {
                val caller = SipRuntime.getOrInit(applicationContext).viewModel.uiState.value.call.callerTitle
                startForegroundCompat(
                    NOTIFICATION_CALL,
                    callNotification(caller, incoming = true, onHold = false, fromTelecom = false, silenced = true),
                    includeMic = false,
                )
            }

            ACTION_ANSWER -> {
                SipRuntime.getOrInit(applicationContext).answerCall()
                val showUi = Intent(this, MainActivity::class.java)
                    .setAction(ACTION_INCOMING_CALL)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(showUi)
            }

            ACTION_HANGUP -> {
                SipRuntime.getOrInit(applicationContext).hangupCall()
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(
        id: Int,
        notification: Notification,
        includeMic: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val baseType = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            val wantsMic = includeMic &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (wantsMic) {
                val combinedType = baseType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                try {
                    startForeground(id, notification, combinedType)
                    return
                } catch (err: SecurityException) {
                    Log.w(TAG, "Microphone FGS denied in current state; falling back to phoneCall: ${err.message}")
                }
            }
            try {
                startForeground(id, notification, baseType)
            } catch (err: SecurityException) {
                Log.e(TAG, "phoneCall FGS start failed: ${err.message}")
            }
        } else {
            startForeground(id, notification)
        }
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val status = NotificationChannel(
            CHANNEL_STATUS,
            "SIPster status",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Silent SIP registration status"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val incoming = NotificationChannel(
            CHANNEL_INCOMING,
            "Incoming calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts for incoming SIP calls"
            setShowBadge(true)
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val outgoing = NotificationChannel(
            CHANNEL_OUTGOING,
            "Outgoing dialer calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Silent high-priority alert for calls started from the native dialer"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            "Ongoing calls",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Active SIP call controls"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val incomingSilent = NotificationChannel(
            CHANNEL_INCOMING_SILENT,
            "Incoming calls (silent)",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Silent incoming call alerts after pressing a volume button"
            setShowBadge(true)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(status)
        manager.createNotificationChannel(incoming)
        manager.createNotificationChannel(incomingSilent)
        manager.createNotificationChannel(outgoing)
        manager.createNotificationChannel(ongoing)
    }

    private fun statusNotification(
        statusText: String,
        expandedLines: List<String> = emptyList(),
    ): Notification {
        val builder = Notification.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_sipster)
            .setContentTitle("SIPster")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(openMainActivity(incoming = false))
        if (expandedLines.isNotEmpty()) {
            builder.style = Notification.BigTextStyle()
                .bigText(expandedLines.joinToString("\n"))
        }
        return builder.build()
    }

    private fun callNotification(
        caller: String,
        incoming: Boolean,
        onHold: Boolean,
        fromTelecom: Boolean = false,
        silenced: Boolean = false,
    ): Notification {
        val title = when {
            incoming && silenced -> "Incoming call (silenced)"
            incoming -> "Incoming call"
            onHold -> "Call on hold"
            else -> "Call in progress"
        }
        val isTelecomOutgoing = fromTelecom && !incoming && !onHold
        val channelId = when {
            incoming && silenced -> CHANNEL_INCOMING_SILENT
            incoming -> CHANNEL_INCOMING
            isTelecomOutgoing -> CHANNEL_OUTGOING
            else -> CHANNEL_ONGOING
        }
        val contentIntent = openMainActivity(incoming = incoming, fromTelecom = fromTelecom)
        val builder = Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_sipster)
            .setContentTitle(title)
            .setContentText(caller.ifBlank { "SIPster" })
            .setOngoing(true)
            .setOnlyAlertOnce(silenced || (!incoming && !isTelecomOutgoing))
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)

        if (incoming) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_HIGH)
            builder.setFullScreenIntent(contentIntent, true)
            @Suppress("DEPRECATION")
            builder.addAction(0, "Answer", serviceIntent(ACTION_ANSWER))
            @Suppress("DEPRECATION")
            builder.addAction(0, "Decline", serviceIntent(ACTION_HANGUP))
        } else {
            if (isTelecomOutgoing) {
                @Suppress("DEPRECATION")
                builder.setPriority(Notification.PRIORITY_HIGH)
                builder.setFullScreenIntent(contentIntent, true)
            }
            @Suppress("DEPRECATION")
            builder.addAction(0, "Hang up", serviceIntent(ACTION_HANGUP))
        }
        return builder.build()
    }

    private fun openMainActivity(incoming: Boolean, fromTelecom: Boolean = false): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            if (incoming || fromTelecom) action = ACTION_INCOMING_CALL
            if (fromTelecom) putExtra(EXTRA_FROM_TELECOM, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val reqCode = when {
            incoming -> 1
            fromTelecom -> 2
            else -> 0
        }
        return PendingIntent.getActivity(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun serviceIntent(action: String): PendingIntent {
        val intent = Intent(this, SipCallService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun onDestroy() {
        SipRuntime.onServiceDestroyed()
        super.onDestroy()
    }
}
