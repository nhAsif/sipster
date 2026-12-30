package org.sipster.platform

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.sipster.domain.SipKeepAlivePolicy

/**
 * Periodic [WorkManager] watchdog ensuring SIP registration and the keep-alive alarm stay
 * healthy after Doze cycles or unexpected process restarts.
 */
class SipKeepAliveWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val runtime = SipRuntime.getOrInit(applicationContext)
            val activeAccount = runtime.storage.getActiveAccount()
            val shouldKeepAlive = SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                hasEnabledAccounts = activeAccount != null,
                incomingCallsEnabled = runtime.storage.getSettings().incomingCallsEnabled,
                isExplicitStop = SipKeepAliveScheduler.isExplicitlyStopped(applicationContext),
            )
            if (!shouldKeepAlive) {
                SipKeepAliveScheduler.sync(applicationContext, enabled = false)
                return Result.success()
            }

            if (!runtime.repository.registrationState.value.registered && activeAccount != null) {
                runtime.repository.registerAccount(activeAccount)
            }
            runtime.missedCallSyncManager.sync(isReconnect = true)

            val interval = SipKeepAlivePolicy.recommendedIntervalMs(
                SipKeepAliveScheduler.detectNetworkKind(applicationContext),
            )
            SipKeepAliveScheduler.scheduleNextAlarm(applicationContext, interval)
            Result.success()
        } catch (t: Throwable) {
            Log.w("SipKeepAliveWorker", "Watchdog check failed: ${t.message}")
            Result.retry()
        }
    }
}
