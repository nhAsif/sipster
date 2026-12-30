package org.sipster.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import org.sipster.MainActivity
import org.sipster.domain.ScheduledCall
import org.sipster.domain.ScheduledCallRepository
import org.sipster.domain.ScheduledCallStatus
import org.sipster.storage.currentEpochMs

/**
 * Manages exact/inexact [AlarmManager] alarms for [ScheduledCall] reminders and builds
 * alert/action intents for [ScheduledCallReceiver], [ScheduledCallAlertService], and [MainActivity].
 */
object CallSchedulerManager {
    const val ACTION_TRIGGER_SCHEDULED_CALL = "org.sipster.action.TRIGGER_SCHEDULED_CALL"
    const val ACTION_DISMISS_SCHEDULED_CALL = "org.sipster.action.DISMISS_SCHEDULED_CALL"
    const val ACTION_SNOOZE_SCHEDULED_CALL = "org.sipster.action.SNOOZE_SCHEDULED_CALL"
    const val ACTION_SCHEDULED_CALL_ALERT = "org.sipster.action.SCHEDULED_CALL_ALERT"

    const val EXTRA_CALL_ID = "extra_scheduled_call_id"
    const val EXTRA_CALL_NUMBER = "extra_scheduled_call_number"
    const val EXTRA_CALL_NAME = "extra_scheduled_call_name"
    const val EXTRA_CALL_NOTE = "extra_scheduled_call_note"
    const val EXTRA_CALL_LINE_ID = "extra_scheduled_call_line_id"
    const val EXTRA_CALL_LINE_LABEL = "extra_scheduled_call_line_label"
    const val EXTRA_CALL_AT_MS = "extra_scheduled_call_at_ms"

    private const val TAG = "CallSchedulerManager"

    /** Returns true when the app is permitted to schedule exact alarms. */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            am.canScheduleExactAlarms()
        } catch (_: Throwable) {
            false
        }
    }

    /** Opens the system exact-alarm permission screen, falling back to app details settings. */
    fun openExactAlarmSettings(context: Context) {
        val appContext = context.applicationContext
        val exactIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${appContext.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            null
        }
        val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${appContext.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(exactIntent ?: fallbackIntent)
        } catch (_: Throwable) {
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    /** Schedules an alarm for [call] if it is `PENDING`; otherwise cancels any existing alarm. */
    fun schedule(context: Context, call: ScheduledCall) {
        val appContext = context.applicationContext
        if (call.status != ScheduledCallStatus.PENDING) {
            cancel(appContext, call.id)
            return
        }
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildTriggerPendingIntent(appContext, call)
        val triggerAtMs = call.scheduledAtMs.coerceAtLeast(currentEpochMs() + 1_000L)
        try {
            if (canScheduleExactAlarms(appContext)) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                    return
                } catch (se: SecurityException) {
                    Log.w(TAG, "Exact alarm denied for ${call.id}, falling back: ${se.message}")
                }
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to schedule alarm for ${call.id}: ${t.message}")
        }
    }

    /** Cancels any scheduled alarm associated with [callId]. */
    fun cancel(context: Context, callId: String) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        try {
            val intent = Intent(appContext, ScheduledCallReceiver::class.java).apply {
                action = ACTION_TRIGGER_SCHEDULED_CALL
                putExtra(EXTRA_CALL_ID, callId)
            }
            val pi = PendingIntent.getBroadcast(
                appContext,
                requestCodeFor(callId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.cancel(pi)
            pi.cancel()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to cancel alarm for $callId: ${t.message}")
        }
    }

    /** Reschedules all future `PENDING` calls stored in [repository]. */
    fun rescheduleAllPending(context: Context, repository: ScheduledCallRepository) {
        val appContext = context.applicationContext
        val pending = repository.pendingFutureCalls(currentEpochMs())
        pending.forEach { schedule(appContext, it) }
    }

    /** Builds the launch intent targeting [MainActivity] for displaying [call]'s alert overlay. */
    fun buildAlertActivityIntent(context: Context, call: ScheduledCall): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_SCHEDULED_CALL_ALERT
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            putScheduledCallExtras(this, call)
        }

    fun putScheduledCallExtras(intent: Intent, call: ScheduledCall): Intent = intent.apply {
        putExtra(EXTRA_CALL_ID, call.id)
        putExtra(EXTRA_CALL_NUMBER, call.phoneNumber)
        putExtra(EXTRA_CALL_NAME, call.contactName)
        putExtra(EXTRA_CALL_NOTE, call.note)
        putExtra(EXTRA_CALL_LINE_ID, call.lineId)
        putExtra(EXTRA_CALL_LINE_LABEL, call.lineLabel)
        putExtra(EXTRA_CALL_AT_MS, call.scheduledAtMs)
    }

    fun readScheduledCallFromIntent(intent: Intent): ScheduledCall? {
        val id = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
        if (id.isBlank()) return null
        return ScheduledCall(
            id = id,
            contactName = intent.getStringExtra(EXTRA_CALL_NAME).orEmpty(),
            phoneNumber = intent.getStringExtra(EXTRA_CALL_NUMBER).orEmpty(),
            scheduledAtMs = intent.getLongExtra(EXTRA_CALL_AT_MS, 0L),
            note = intent.getStringExtra(EXTRA_CALL_NOTE).orEmpty(),
            lineId = intent.getStringExtra(EXTRA_CALL_LINE_ID),
            lineLabel = intent.getStringExtra(EXTRA_CALL_LINE_LABEL),
            status = ScheduledCallStatus.TRIGGERED,
        )
    }

    private fun buildTriggerPendingIntent(context: Context, call: ScheduledCall): PendingIntent {
        val intent = Intent(context, ScheduledCallReceiver::class.java).apply {
            action = ACTION_TRIGGER_SCHEDULED_CALL
            putScheduledCallExtras(this, call)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(call.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun requestCodeFor(callId: String): Int =
        (callId.hashCode() and 0x7FFFFFFF)
}
