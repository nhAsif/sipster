package org.sipster.scheduler

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.sipster.R
import org.sipster.domain.ScheduledCall

/**
 * Foreground service presenting a high-priority scheduled-call alert notification with
 * full-screen intent, ringtone/vibration feedback, and Dismiss/Snooze 5m actions.
 */
class ScheduledCallAlertService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var autoSilenceJob: Job? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val call = intent?.let { CallSchedulerManager.readScheduledCallFromIntent(it) }
        if (call == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(call)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "startForeground failed, posting fallback notification: ${t.message}")
            runCatching {
                getSystemService(NotificationManager::class.java)
                    ?.notify(NOTIFICATION_ID, notification)
            }
        }

        startAlertFeedback()
        scheduleAutoSilence()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopAlertFeedback()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Scheduled Call Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "High-priority alerts when a scheduled SIP call is due"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(call: ScheduledCall): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            CallSchedulerManager.requestCodeFor(call.id),
            CallSchedulerManager.buildAlertActivityIntent(this, call),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = PendingIntent.getBroadcast(
            this,
            CallSchedulerManager.requestCodeFor("${call.id}_dismiss"),
            Intent(this, ScheduledCallReceiver::class.java).apply {
                action = CallSchedulerManager.ACTION_DISMISS_SCHEDULED_CALL
                CallSchedulerManager.putScheduledCallExtras(this, call)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            this,
            CallSchedulerManager.requestCodeFor("${call.id}_snooze"),
            Intent(this, ScheduledCallReceiver::class.java).apply {
                action = CallSchedulerManager.ACTION_SNOOZE_SCHEDULED_CALL
                CallSchedulerManager.putScheduledCallExtras(this, call)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = buildString {
            if (call.phoneNumber.isNotBlank()) append(call.phoneNumber)
            if (call.note.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(call.note)
            }
            if (isEmpty()) append("Tap to place scheduled call")
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sipster)
            .setContentTitle("Scheduled Call: ${call.displayTitle()}")
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenIntent)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(0, "Dismiss", dismissIntent)
            .addAction(0, "Snooze 5m", snoozeIntent)
            .build()
    }

    private fun startAlertFeedback() {
        stopAlertFeedback()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }.onFailure { t ->
            Log.w(TAG, "Unable to play ringtone: ${t.message}")
        }

        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val pattern = longArrayOf(0L, 600L, 400L)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }.onFailure { t ->
            Log.w(TAG, "Unable to start vibration: ${t.message}")
        }
    }

    private fun stopAlertFeedback() {
        autoSilenceJob?.cancel()
        autoSilenceJob = null
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun scheduleAutoSilence() {
        autoSilenceJob?.cancel()
        autoSilenceJob = serviceScope.launch {
            delay(AUTO_SILENCE_MS)
            stopAlertFeedback()
        }
    }

    companion object {
        const val CHANNEL_ID = "sipster_scheduled_calls_v1"
        const val NOTIFICATION_ID = 2042
        private const val AUTO_SILENCE_MS = 45_000L
        private const val TAG = "ScheduledCallAlertSvc"

        fun start(context: Context, call: ScheduledCall) {
            val intent = Intent(context, ScheduledCallAlertService::class.java).apply {
                CallSchedulerManager.putScheduledCallExtras(this, call)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure { err ->
                Log.w(TAG, "startForegroundService failed: ${err.message}")
                runCatching {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ScheduledCallAlertService::class.java))
            }
            runCatching {
                context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            }
        }
    }
}
