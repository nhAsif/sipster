package org.sipster.domain

import com.russhwolf.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduledCallTest {

    private class InMemorySettings : Settings {
        private val map = linkedMapOf<String, Any>()

        override val keys: Set<String> get() = map.keys.toSet()
        override val size: Int get() = map.size

        override fun clear() { map.clear() }
        override fun remove(key: String) { map.remove(key) }
        override fun hasKey(key: String): Boolean = map.containsKey(key)

        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
        override fun getIntOrNull(key: String): Int? = map[key] as? Int

        override fun putLong(key: String, value: Long) { map[key] = value }
        override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
        override fun getLongOrNull(key: String): Long? = map[key] as? Long

        override fun putString(key: String, value: String) { map[key] = value }
        override fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue
        override fun getStringOrNull(key: String): String? = map[key] as? String

        override fun putFloat(key: String, value: Float) { map[key] = value }
        override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
        override fun getFloatOrNull(key: String): Float? = map[key] as? Float

        override fun putDouble(key: String, value: Double) { map[key] = value }
        override fun getDouble(key: String, defaultValue: Double): Double = map[key] as? Double ?: defaultValue
        override fun getDoubleOrNull(key: String): Double? = map[key] as? Double

        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
        override fun getBooleanOrNull(key: String): Boolean? = map[key] as? Boolean
    }

    @Test
    fun repositoryPersistsAndReloadsScheduledCalls() {
        val settings = InMemorySettings()
        val repo1 = ScheduledCallRepository(settings)

        val saved = repo1.upsert(
            ScheduledCall(
                id = "c1",
                contactName = "Alice",
                phoneNumber = "+15551234567",
                scheduledAtMs = 1_800_000_000_000L,
                note = "Follow up on invoice",
                lineId = "acc-1",
                lineLabel = "Office",
                status = ScheduledCallStatus.PENDING,
                createdAtMs = 1_799_999_000_000L,
            ),
        )

        val repo2 = ScheduledCallRepository(settings)
        val loaded = repo2.getById(saved.id)
        assertNotNull(loaded)
        assertEquals("Alice", loaded.displayTitle())
        assertEquals("+15551234567", loaded.phoneNumber)
        assertEquals("Office", loaded.lineLabel)
        assertEquals(ScheduledCallStatus.PENDING, loaded.status)
    }

    @Test
    fun sortingPlacesActiveAscendingBeforePastDescending() {
        val repo = ScheduledCallRepository(InMemorySettings())

        repo.upsert(ScheduledCall(id = "past-old", phoneNumber = "1", scheduledAtMs = 100L, status = ScheduledCallStatus.COMPLETED))
        repo.upsert(ScheduledCall(id = "active-late", phoneNumber = "2", scheduledAtMs = 500L, status = ScheduledCallStatus.PENDING))
        repo.upsert(ScheduledCall(id = "past-new", phoneNumber = "3", scheduledAtMs = 300L, status = ScheduledCallStatus.DISMISSED))
        repo.upsert(ScheduledCall(id = "active-soon", phoneNumber = "4", scheduledAtMs = 200L, status = ScheduledCallStatus.TRIGGERED))

        assertEquals(
            listOf("active-soon", "active-late", "past-new", "past-old"),
            repo.listAll().map { it.id },
        )
        assertEquals(2, repo.pendingActiveCount())
        assertEquals(listOf("active-late"), repo.pendingFutureCalls(nowMs = 400L).map { it.id })
    }

    @Test
    fun statusTransitionsAndDeleteWork() {
        val repo = ScheduledCallRepository(InMemorySettings())
        repo.upsert(ScheduledCall(id = "x", phoneNumber = "999", scheduledAtMs = 10_000L, status = ScheduledCallStatus.PENDING))

        val triggered = repo.updateStatus("x", ScheduledCallStatus.TRIGGERED)
        assertEquals(ScheduledCallStatus.TRIGGERED, triggered?.status)
        assertEquals(1, repo.pendingActiveCount())

        val dismissed = repo.updateStatus("x", ScheduledCallStatus.DISMISSED)
        assertEquals(ScheduledCallStatus.DISMISSED, dismissed?.status)
        assertEquals(0, repo.pendingActiveCount())

        repo.delete("x")
        assertNull(repo.getById("x"))
        assertTrue(repo.listAll().isEmpty())
    }

    @Test
    fun countdownLabelsFormatCorrectly() {
        val now = 1_000_000L
        assertEquals("Due now", formatCountdownLabel(now, now))
        assertEquals("Due now", formatCountdownLabel(now - 5_000L, now))
        assertEquals("Due now", formatCountdownLabel(now + 30_000L, now))
        assertEquals("In 5m", formatCountdownLabel(now + 5L * 60_000L, now))
        assertEquals("In 2h 15m", formatCountdownLabel(now + (2L * 60L + 15L) * 60_000L, now))
        assertEquals("In 1d 3h", formatCountdownLabel(now + (27L * 60L + 10L) * 60_000L, now))
    }

    @Test
    fun swipeThresholdResolvesActions() {
        assertEquals(ScheduledCallSwipeAction.CONFIRM_UP, resolveVerticalSlideAction(-120f, 100f))
        assertEquals(ScheduledCallSwipeAction.REJECT_DOWN, resolveVerticalSlideAction(100f, 100f))
        assertEquals(ScheduledCallSwipeAction.NONE, resolveVerticalSlideAction(-99.9f, 100f))
        assertEquals(ScheduledCallSwipeAction.NONE, resolveVerticalSlideAction(99.9f, 100f))
        assertEquals(ScheduledCallSwipeAction.NONE, resolveVerticalSlideAction(-500f, 0f))
    }

    @Test
    fun pureKmpDateTimeRoundTripIsExact() {
        val dt = SimpleDateTime(year = 2026, month = 12, day = 30, hour = 14, minute = 45)
        val ms = dateTimeToEpochMs(dt)
        assertEquals(dt, epochMsToDateTime(ms))
    }
}
