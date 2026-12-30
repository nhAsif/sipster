package org.sipster.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.sipster.domain.ScheduledCallRepository
import org.sipster.domain.ScheduledCallStatus
import org.sipster.storage.currentEpochMs

/**
 * Handles scheduled-call alarm triggers, dismiss actions, and 5-minute snoozes.
 * Uses [ScheduledCallRepository] directly with [Settings] so actions work reliably even
 * after process death.
 */
class ScheduledCallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val callId = intent.getStringExtra(CallSchedulerManager.EXTRA_CALL_ID).orEmpty()
        if (callId.isBlank()) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = ScheduledCallRepository(Settings())
                when (action) {
                    CallSchedulerManager.ACTION_TRIGGER_SCHEDULED_CALL -> {
                        val stored = repository.getById(callId)
                        val call = stored
                            ?: CallSchedulerManager.readScheduledCallFromIntent(intent)
                            ?: return@launch
                        if (stored != null && stored.status != ScheduledCallStatus.PENDING) {
                            return@launch
                        }
                        val triggered = repository.updateStatus(callId, ScheduledCallStatus.TRIGGERED)
                            ?: call.copy(status = ScheduledCallStatus.TRIGGERED)
                        ScheduledCallAlertState.trigger(triggered)
                        ScheduledCallAlertService.start(appContext, triggered)
                    }

                    CallSchedulerManager.ACTION_DISMISS_SCHEDULED_CALL -> {
                        repository.updateStatus(callId, ScheduledCallStatus.DISMISSED)
                        CallSchedulerManager.cancel(appContext, callId)
                        ScheduledCallAlertState.clear(callId)
                        ScheduledCallAlertService.stop(appContext)
                    }

                    CallSchedulerManager.ACTION_SNOOZE_SCHEDULED_CALL -> {
                        val baseCall = repository.getById(callId)
                            ?: CallSchedulerManager.readScheduledCallFromIntent(intent)
                            ?: return@launch
                        val snoozed = baseCall.copy(
                            scheduledAtMs = currentEpochMs() + SNOOZE_DURATION_MS,
                            status = ScheduledCallStatus.PENDING,
                        )
                        repository.upsert(snoozed)
                        ScheduledCallAlertState.clear(callId)
                        ScheduledCallAlertService.stop(appContext)
                        CallSchedulerManager.schedule(appContext, snoozed)
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed handling action $action for $callId: ${t.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "ScheduledCallReceiver"
        private const val SNOOZE_DURATION_MS = 5L * 60_000L
    }
}
