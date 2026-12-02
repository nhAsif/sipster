package org.sipster.domain

import org.sipster.storage.CallDirection
import org.sipster.storage.CallHistoryEntry
import org.sipster.storage.SipStorage

/**
 * Consecutive recent-call grouping and display helpers ported from `SipRecents.kt`.
 */
data class RecentCallGroup(
    val number: String,
    val displayName: String,
    val direction: Int,
    val count: Int,
    val lastStartedAt: Long,
    val totalDurationSec: Long = 0L,
    val recordingPath: String? = null,
) {
    val label: String
        get() = displayName.ifBlank { number }

    val formattedTitle: String
        get() = if (count > 1) "$label ($count)" else label

    val initial: String
        get() = RecentsGrouper.initial(label)
}

object RecentsGrouper {
    const val MAX_GROUP_COUNT = 99

    fun group(calls: List<CallHistoryEntry>, limit: Int = 60): List<RecentCallGroup> {
        if (calls.isEmpty() || limit <= 0) return emptyList()
        val sorted = calls.sortedByDescending { it.startedAt }
        val grouped = ArrayList<RecentCallGroup>()

        for (entry in sorted) {
            val previous = grouped.lastOrNull()
            val normEntry = SipStorage.cleanSipNumber(entry.number)
            val normPrev = previous?.let { SipStorage.cleanSipNumber(it.number) }

            if (previous != null &&
                normPrev == normEntry &&
                previous.direction == entry.direction &&
                previous.count < MAX_GROUP_COUNT
            ) {
                grouped[grouped.lastIndex] = previous.copy(
                    displayName = previous.displayName.takeIf { it.isNotBlank() }
                        ?: entry.displayName.takeIf { it.isNotBlank() }.orEmpty(),
                    count = previous.count + 1,
                    lastStartedAt = maxOf(previous.lastStartedAt, entry.startedAt),
                    totalDurationSec = previous.totalDurationSec + entry.durationSec.coerceAtLeast(0L),
                    recordingPath = previous.recordingPath ?: entry.recordingPath,
                )
            } else {
                if (grouped.size >= limit) break
                grouped.add(
                    RecentCallGroup(
                        number = entry.number,
                        displayName = entry.displayName,
                        direction = entry.direction,
                        count = 1,
                        lastStartedAt = entry.startedAt,
                        totalDurationSec = entry.durationSec.coerceAtLeast(0L),
                        recordingPath = entry.recordingPath,
                    ),
                )
            }
        }
        return grouped
    }

    fun initial(value: String): String =
        value.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#"

    fun directionLabel(direction: Int): String = when (direction) {
        CallDirection.INCOMING -> "Incoming"
        CallDirection.MISSED -> "Missed"
        else -> "Outgoing"
    }

    fun relativeTime(epochMillis: Long, nowMillis: Long): String {
        val deltaMs = (nowMillis - epochMillis).coerceAtLeast(0L)
        val minutes = deltaMs / 60_000L
        return when {
            minutes < 1L -> "Now"
            minutes < 60L -> "${minutes}m"
            minutes < 60L * 24L -> "${minutes / 60L}h"
            minutes < 60L * 24L * 7L -> "${minutes / (60L * 24L)}d"
            else -> "${minutes / (60L * 24L * 7L)}w"
        }
    }
}
