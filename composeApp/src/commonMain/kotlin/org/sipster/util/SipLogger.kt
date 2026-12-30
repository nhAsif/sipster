package org.sipster.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.sipster.storage.currentEpochMs

/**
 * In-memory ring buffer capturing live SIP signaling, registration, CDR sync, and diagnostic
 * events for the in-app [org.sipster.ui.screens.ActivityLogScreen].
 */
object SipLogger {
    const val MAX_LINES = 2000

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    fun log(tag: String, message: String, isError: Boolean = false) {
        val level = if (isError) "ERROR" else "INFO"
        val timestamp = formatTimestamp(currentEpochMs())
        val line = "[$timestamp] [$level] [$tag] $message"
        _logs.update { current ->
            if (current.size >= MAX_LINES) {
                current.drop(current.size - (MAX_LINES - 1)) + line
            } else {
                current + line
            }
        }
    }

    fun clear() {
        _logs.value = emptyList()
    }

    fun exportText(): String = _logs.value.joinToString("\n")

    private fun formatTimestamp(epochMs: Long): String {
        val totalSeconds = (epochMs / 1000L).mod(86_400L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val millis = epochMs.mod(1000L)
        return "${hours.pad2()}:${minutes.pad2()}:${seconds.pad2()}.${millis.pad3()}"
    }

    private fun Long.pad2(): String = toString().padStart(2, '0')
    private fun Long.pad3(): String = toString().padStart(3, '0')
}
