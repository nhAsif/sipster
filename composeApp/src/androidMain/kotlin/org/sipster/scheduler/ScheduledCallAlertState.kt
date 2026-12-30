package org.sipster.scheduler

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.sipster.domain.ScheduledCall

/**
 * In-process state holder exposing the currently ringing scheduled call alert to Compose UI.
 */
object ScheduledCallAlertState {
    @Volatile
    private var currentCall: ScheduledCall? = null

    private val _activeAlert = MutableStateFlow<ScheduledCall?>(null)
    val activeAlert: StateFlow<ScheduledCall?> = _activeAlert.asStateFlow()

    /** Marks [call] as the active full-screen alert. */
    fun trigger(call: ScheduledCall) {
        currentCall = call
        _activeAlert.value = call
    }

    /** Clears the active alert, optionally only when its ID matches [callId]. */
    fun clear(callId: String? = null) {
        if (callId == null || currentCall?.id == callId) {
            currentCall = null
            _activeAlert.value = null
        }
    }
}
