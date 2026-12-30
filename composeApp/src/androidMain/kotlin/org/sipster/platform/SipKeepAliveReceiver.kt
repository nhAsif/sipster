package org.sipster.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.sipster.domain.SipKeepAlivePolicy

/**
 * Receives periodic keep-alive ticks from [AlarmManager] and refreshes SIP registration
 * when incoming calls are enabled and an account is configured.
 */
class SipKeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SipKeepAliveScheduler.ACTION_KEEPALIVE_TICK) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val runtime = SipRuntime.getOrInit(appContext)
                val activeAccount = runtime.storage.getActiveAccount()
                val shouldKeepAlive = SipKeepAlivePolicy.shouldScheduleBackgroundKeepAlive(
                    hasEnabledAccounts = activeAccount != null,
                    incomingCallsEnabled = runtime.storage.getSettings().incomingCallsEnabled,
                    isExplicitStop = SipKeepAliveScheduler.isExplicitlyStopped(appContext),
                )
                if (!shouldKeepAlive) {
                    SipKeepAliveScheduler.sync(appContext, enabled = false)
                    return@launch
                }

                val networkKind = SipKeepAliveScheduler.detectNetworkKind(appContext)
                if (networkKind != SipKeepAlivePolicy.NetworkKind.OFFLINE) {
                    if (runtime.repository.registrationState.value.registered) {
                        runtime.repository.onNetworkChanged()
                    } else if (activeAccount != null) {
                        runtime.repository.registerAccount(activeAccount)
                    }
                }
                SipKeepAliveScheduler.scheduleNextAlarm(
                    context = appContext,
                    intervalMs = SipKeepAlivePolicy.recommendedIntervalMs(networkKind),
                )
            } catch (t: Throwable) {
                Log.w("SipKeepAliveReceiver", "Keep-alive tick failed: ${t.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
