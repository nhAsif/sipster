package org.sipster.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.sipster.domain.SipKeepAlivePolicy
import java.util.concurrent.TimeUnit

/**
 * Coordinates periodic SIP keep-alive wakeups via [AlarmManager] and a [WorkManager]
 * watchdog worker to survive Doze mode and process kills.
 */
object SipKeepAliveScheduler {

    const val ACTION_KEEPALIVE_TICK = "org.sipster.action.KEEPALIVE_TICK"

    private const val TAG = "SipKeepAliveScheduler"
    private const val ALARM_REQUEST_CODE = 4041
    private const val UNIQUE_WATCHDOG_WORK = "sipster_keepalive_watchdog"
    private const val PREFS_NAME = "sipster_keepalive_prefs"
    private const val KEY_EXPLICIT_STOP = "explicit_stop"

    fun detectNetworkKind(cm: ConnectivityManager?): SipKeepAlivePolicy.NetworkKind {
        if (cm == null) return SipKeepAlivePolicy.NetworkKind.OFFLINE
        return try {
            val active = cm.activeNetwork ?: return SipKeepAlivePolicy.NetworkKind.OFFLINE
            val caps = cm.getNetworkCapabilities(active) ?: return SipKeepAlivePolicy.NetworkKind.OFFLINE
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                return SipKeepAlivePolicy.NetworkKind.OFFLINE
            }
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                    SipKeepAlivePolicy.NetworkKind.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                    SipKeepAlivePolicy.NetworkKind.CELLULAR
                else -> SipKeepAlivePolicy.NetworkKind.OTHER
            }
        } catch (_: Throwable) {
            SipKeepAlivePolicy.NetworkKind.OFFLINE
        }
    }

    fun detectNetworkKind(context: Context): SipKeepAlivePolicy.NetworkKind {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        return detectNetworkKind(cm)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            am.canScheduleExactAlarms()
        } catch (_: Throwable) {
            false
        }
    }

    fun isExplicitlyStopped(context: Context): Boolean = try {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_EXPLICIT_STOP, false)
    } catch (_: Throwable) {
        false
    }

    fun setExplicitlyStopped(context: Context, stopped: Boolean) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_EXPLICIT_STOP, stopped)
                .apply()
        } catch (_: Throwable) {
        }
    }

    fun sync(
        context: Context,
        enabled: Boolean,
        intervalMs: Long = SipKeepAlivePolicy.recommendedIntervalMs(detectNetworkKind(context)),
        exact: Boolean = false,
    ) {
        val appContext = context.applicationContext
        if (!enabled) {
            cancelAlarm(appContext)
            cancelWatchdog(appContext)
            return
        }
        scheduleNextAlarm(appContext, intervalMs, exact = exact)
        scheduleWatchdog(appContext)
    }

    fun scheduleNextAlarm(
        context: Context,
        intervalMs: Long = SipKeepAlivePolicy.DEFAULT_WAKE_INTERVAL_MS,
        exact: Boolean = false,
    ) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildTickPendingIntent(appContext)
        val clampedDelayMs = SipKeepAlivePolicy.clampIntervalMs(intervalMs)
        val triggerAtElapsed = SystemClock.elapsedRealtime() + clampedDelayMs
        try {
            if (exact && canScheduleExactAlarms(appContext)) {
                try {
                    am.setExactAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAtElapsed,
                        pi,
                    )
                    return
                } catch (se: SecurityException) {
                    Log.w(TAG, "Exact keepalive alarm denied, falling back to inexact: ${se.message}")
                }
            }
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsed,
                pi,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to schedule keepalive alarm: ${t.message}")
        }
    }

    fun cancelAlarm(context: Context) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        try {
            am.cancel(buildTickPendingIntent(appContext))
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to cancel keepalive alarm: ${t.message}")
        }
    }

    private fun scheduleWatchdog(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SipKeepAliveWorker>(
                repeatInterval = SipKeepAlivePolicy.WORK_WATCHDOG_REPEAT_MINUTES,
                repeatIntervalTimeUnit = TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WATCHDOG_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }.onFailure { t ->
            Log.w(TAG, "Failed to schedule keepalive watchdog worker: ${t.message}")
        }
    }

    private fun cancelWatchdog(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WATCHDOG_WORK)
        }
    }

    private fun buildTickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, SipKeepAliveReceiver::class.java).apply {
            action = ACTION_KEEPALIVE_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
