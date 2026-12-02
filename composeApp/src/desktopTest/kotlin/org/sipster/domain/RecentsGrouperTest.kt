package org.sipster.domain

import org.sipster.storage.CallDirection
import org.sipster.storage.CallHistoryEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentsGrouperTest {

    @Test
    fun groupsConsecutiveCallsWithSameNumberAndDirection() {
        val calls = listOf(
            CallHistoryEntry(1, "01763680018", "Mom1", CallDirection.OUTGOING, 5000L, 12L, null, "acc1"),
            CallHistoryEntry(2, "sip:01763680018@amarip.net", "", CallDirection.OUTGOING, 4000L, 8L, "/tmp/a.wav", "acc1"),
            CallHistoryEntry(3, "01763680018", "Mom1", CallDirection.INCOMING, 3000L, 20L, null, "acc1"),
            CallHistoryEntry(4, "01763680018", "Mom1", CallDirection.OUTGOING, 2000L, 5L, null, "acc1"),
            CallHistoryEntry(5, "+8809649513872", "", CallDirection.MISSED, 1000L, 0L, null, "acc1"),
        )

        val groups = RecentsGrouper.group(calls)
        assertEquals(4, groups.size)

        assertEquals("Mom1 (2)", groups[0].formattedTitle)
        assertEquals(2, groups[0].count)
        assertEquals(20L, groups[0].totalDurationSec)
        assertEquals("/tmp/a.wav", groups[0].recordingPath)

        assertEquals(CallDirection.INCOMING, groups[1].direction)
        assertEquals(1, groups[1].count)

        assertEquals(CallDirection.OUTGOING, groups[2].direction)
        assertEquals(1, groups[2].count)

        assertEquals(CallDirection.MISSED, groups[3].direction)
        assertEquals("+", groups[3].initial)
    }

    @Test
    fun respectsMaxGroupCountOf99AndRelativeTime() {
        val calls = (1..105).map { idx ->
            CallHistoryEntry(
                id = idx.toLong(),
                number = "01711000001",
                displayName = "Alice",
                direction = CallDirection.OUTGOING,
                startedAt = idx * 1000L,
                durationSec = 1L,
                recordingPath = null,
                accountId = null,
            )
        }
        val groups = RecentsGrouper.group(calls)
        assertEquals(2, groups.size)
        assertEquals(99, groups[0].count)
        assertEquals(6, groups[1].count)

        val now = 10_000_000L
        assertEquals("Now", RecentsGrouper.relativeTime(now - 20_000L, now))
        assertEquals("5m", RecentsGrouper.relativeTime(now - 5 * 60_000L, now))
        assertEquals("2h", RecentsGrouper.relativeTime(now - 2 * 3_600_000L, now))
        assertEquals("3d", RecentsGrouper.relativeTime(now - 3 * 86_400_000L, now))
    }
}
