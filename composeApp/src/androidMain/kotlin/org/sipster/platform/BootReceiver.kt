package org.sipster.platform

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.sipster.domain.ScheduledCallRepository
import org.sipster.domain.SipKeepAlivePolicy
import org.sipster.scheduler.CallSchedulerManager

/**
 * Restores SIP registration and periodic keep-alive scheduling after device reboot or app update.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val runtime = SipRuntime.getOrInit(appContext)
                CallSchedulerManager.rescheduleAllPending(
                    appContext,
                    ScheduledCallRepository(runtime.settings),
                )
                val activeAccount = runtime.storage.getActiveAccount()
                val hasMic = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                val shouldSchedule = SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                    hasEnabledAccounts = activeAccount != null,
                    incomingCallsEnabled = runtime.storage.getSettings().incomingCallsEnabled,
                    isExplicitStop = SipKeepAliveScheduler.isExplicitlyStopped(appContext),
                    hasRecordAudioPermission = hasMic,
                )
                SipKeepAliveScheduler.sync(appContext, enabled = shouldSchedule)
                if (shouldSchedule && activeAccount != null) {
                    runtime.repository.registerAccount(activeAccount)
                    if (runtime.storage.getSettings().statusNotificationsEnabled) {
                        SipCallService.startStatus(appContext, "Connecting · ${activeAccount.username}")
                    }
                }
            } catch (e: Exception) {
                Log.e("BootReceiver", "Failed to reschedule after boot/update", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
        )
    }
}
