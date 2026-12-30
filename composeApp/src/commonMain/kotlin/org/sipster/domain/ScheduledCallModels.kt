package org.sipster.domain

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sipster.storage.currentEpochMs
import kotlin.random.Random

/** Lifecycle status for a scheduled outbound call reminder. */
@Serializable
enum class ScheduledCallStatus {
    PENDING,
    TRIGGERED,
    COMPLETED,
    DISMISSED,
}

/** Vertical swipe decision produced by the scheduled-call alert overlay. */
enum class ScheduledCallSwipeAction {
    NONE,
    CONFIRM_UP,
    REJECT_DOWN,
}

/**
 * Resolves a vertical drag offset (in pixels) into a swipe action.
 * Negative offsets move upward (confirm & call); positive offsets move downward (dismiss).
 */
fun resolveVerticalSlideAction(offsetY: Float, thresholdPx: Float): ScheduledCallSwipeAction {
    if (thresholdPx <= 0f) return ScheduledCallSwipeAction.NONE
    return when {
        offsetY <= -thresholdPx -> ScheduledCallSwipeAction.CONFIRM_UP
        offsetY >= thresholdPx -> ScheduledCallSwipeAction.REJECT_DOWN
        else -> ScheduledCallSwipeAction.NONE
    }
}

/**
 * Represents a user-scheduled outbound SIP call reminder persisted locally.
 */
@Serializable
data class ScheduledCall(
    val id: String,
    val contactName: String = "",
    val phoneNumber: String = "",
    val scheduledAtMs: Long = 0L,
    val note: String = "",
    val lineId: String? = null,
    val lineLabel: String? = null,
    val status: ScheduledCallStatus = ScheduledCallStatus.PENDING,
    val createdAtMs: Long = 0L,
) {
    /** Returns the best human-readable title for lists and alerts. */
    fun displayTitle(): String =
        contactName.trim().ifBlank { phoneNumber.trim().ifBlank { "Scheduled Call" } }

    /** True while the call has not yet been completed or dismissed. */
    val isActive: Boolean
        get() = status == ScheduledCallStatus.PENDING || status == ScheduledCallStatus.TRIGGERED
}

/** Pure KMP calendar date-time representation (UTC-epoch based for deterministic cross-platform math). */
data class SimpleDateTime(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
)

private const val MS_PER_MINUTE = 60_000L
private const val MS_PER_HOUR = 60L * MS_PER_MINUTE
private const val MS_PER_DAY = 24L * MS_PER_HOUR

private val MONTH_NAMES = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/**
 * Converts epoch milliseconds to a [SimpleDateTime] using Howard Hinnant's civil-from-days algorithm.
 */
fun epochMsToDateTime(epochMs: Long): SimpleDateTime {
    val totalMinutes = floorDivLong(epochMs, MS_PER_MINUTE)
    val daysSinceEpoch = floorDivLong(totalMinutes, 24L * 60L)
    val minuteOfDay = (totalMinutes - daysSinceEpoch * 24L * 60L).toInt()
    val hour = minuteOfDay / 60
    val minute = minuteOfDay % 60

    val z = daysSinceEpoch + 719_468L
    val era = (if (z >= 0L) z else z - 146_096L) / 146_097L
    val doe = z - era * 146_097L // [0, 146096]
    val yoe = (doe - doe / 1460L + doe / 36_524L - doe / 146_096L) / 365L // [0, 399]
    var y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L) // [0, 365]
    val mp = (5L * doy + 2L) / 153L // [0, 11]
    val d = doy - (153L * mp + 2L) / 5L + 1L // [1, 31]
    val m = mp + if (mp < 10L) 3L else -9L // [1, 12]
    if (m <= 2L) y += 1L

    return SimpleDateTime(
        year = y.toInt(),
        month = m.toInt(),
        day = d.toInt(),
        hour = hour,
        minute = minute,
    )
}

/**
 * Converts a [SimpleDateTime] to epoch milliseconds using Howard Hinnant's days-from-civil algorithm.
 */
fun dateTimeToEpochMs(dt: SimpleDateTime): Long {
    val safeMonth = dt.month.coerceIn(1, 12)
    val maxDay = daysInMonth(dt.year, safeMonth)
    val safeDay = dt.day.coerceIn(1, maxDay)
    val safeHour = dt.hour.coerceIn(0, 23)
    val safeMinute = dt.minute.coerceIn(0, 59)

    val y = dt.year.toLong() - if (safeMonth <= 2) 1L else 0L
    val era = (if (y >= 0L) y else y - 399L) / 400L
    val yoe = y - era * 400L // [0, 399]
    val m = safeMonth.toLong()
    val doy = (153L * (m + if (m > 2L) -3L else 9L) + 2L) / 5L + safeDay.toLong() - 1L // [0, 365]
    val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy // [0, 146096]
    val days = era * 146_097L + doe - 719_468L

    return days * MS_PER_DAY + safeHour * MS_PER_HOUR + safeMinute * MS_PER_MINUTE
}

/** Returns the number of calendar days in the given Gregorian year and 1-based month. */
fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (isLeapYear(year)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

private fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

private fun floorDivLong(a: Long, b: Long): Long {
    var q = a / b
    val r = a % b
    if (r != 0L && (a xor b) < 0L) {
        q -= 1L
    }
    return q
}

/** Formats an epoch timestamp into a compact cross-platform date/time label (e.g. `Dec 30, 14:45`). */
fun formatScheduledDateTime(epochMs: Long, nowMs: Long = currentEpochMs()): String {
    val dt = epochMsToDateTime(epochMs)
    val nowDt = epochMsToDateTime(nowMs)
    val monthLabel = MONTH_NAMES[(dt.month - 1).coerceIn(0, 11)]
    val hh = dt.hour.toString().padStart(2, '0')
    val mm = dt.minute.toString().padStart(2, '0')
    return if (dt.year == nowDt.year) {
        "$monthLabel ${dt.day}, $hh:$mm"
    } else {
        "$monthLabel ${dt.day}, ${dt.year} · $hh:$mm"
    }
}

/** Returns the epoch timestamp for tomorrow at 09:00 relative to [nowMs]. */
fun tomorrowNineAmMs(nowMs: Long): Long {
    val today = epochMsToDateTime(nowMs)
    val baseDayMs = dateTimeToEpochMs(today.copy(hour = 9, minute = 0))
    return baseDayMs + MS_PER_DAY
}

/**
 * Formats the remaining time until [targetMs] relative to [nowMs].
 * Returns `"Due now"`, `"In Xd Yh"`, `"In Xh Ym"`, or `"In Xm"`.
 */
fun formatCountdownLabel(targetMs: Long, nowMs: Long): String {
    val diffMs = targetMs - nowMs
    if (diffMs <= 0L) return "Due now"
    val totalMinutes = diffMs / MS_PER_MINUTE
    if (totalMinutes <= 0L) return "Due now"
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L
    return when {
        days > 0L -> "In ${days}d ${hours}h"
        hours > 0L -> "In ${hours}h ${minutes}m"
        else -> "In ${minutes}m"
    }
}

/** Generates a unique identifier for a newly scheduled call. */
fun generateScheduledCallId(): String =
    "sc_${currentEpochMs()}_${Random.nextInt(1000, 9999)}"

/**
 * Persists and manages scheduled calls in Multiplatform [Settings] as a JSON array.
 * Active calls (`PENDING` / `TRIGGERED`) are always ordered ascending by scheduled time,
 * followed by past calls (`COMPLETED` / `DISMISSED`) ordered descending.
 */
class ScheduledCallRepository(
    private val settings: Settings,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _scheduledCalls = MutableStateFlow(loadSorted())
    val scheduledCalls: StateFlow<List<ScheduledCall>> = _scheduledCalls.asStateFlow()

    /** Returns all scheduled calls sorted with upcoming active calls first. */
    fun listAll(): List<ScheduledCall> = _scheduledCalls.value

    /** Looks up a single scheduled call by [id]. */
    fun getById(id: String): ScheduledCall? = _scheduledCalls.value.firstOrNull { it.id == id }

    /** Returns all `PENDING` calls scheduled at or after [nowMs]. */
    fun pendingFutureCalls(nowMs: Long = currentEpochMs()): List<ScheduledCall> =
        _scheduledCalls.value.filter {
            it.status == ScheduledCallStatus.PENDING && it.scheduledAtMs >= nowMs
        }

    /** Returns the count of active (`PENDING` or `TRIGGERED`) scheduled calls. */
    fun pendingActiveCount(): Int =
        _scheduledCalls.value.count { it.isActive }

    /** Inserts or updates [call], persists to [Settings], and updates [scheduledCalls]. */
    fun upsert(call: ScheduledCall): ScheduledCall {
        val existing = loadRaw().filterNot { it.id == call.id }
        val normalized = call.copy(
            id = call.id.trim().ifEmpty { generateScheduledCallId() },
            contactName = call.contactName.trim(),
            phoneNumber = call.phoneNumber.trim(),
            note = call.note.trim(),
            createdAtMs = if (call.createdAtMs > 0L) call.createdAtMs else currentEpochMs(),
        )
        saveAndPublish(existing + normalized)
        return normalized
    }

    /** Transitions the status of the call identified by [id], if present. */
    fun updateStatus(id: String, status: ScheduledCallStatus): ScheduledCall? {
        val current = loadRaw()
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return null
        val updated = current[index].copy(status = status)
        val mutable = current.toMutableList()
        mutable[index] = updated
        saveAndPublish(mutable)
        return updated
    }

    /** Deletes the call identified by [id], if present. */
    fun delete(id: String) {
        val remaining = loadRaw().filterNot { it.id == id }
        saveAndPublish(remaining)
    }

    private fun loadRaw(): List<ScheduledCall> {
        val raw = settings.getStringOrNull(KEY_SCHEDULED_CALLS_JSON).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ScheduledCall>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun loadSorted(): List<ScheduledCall> = sortCalls(loadRaw())

    private fun saveAndPublish(calls: List<ScheduledCall>) {
        val sorted = sortCalls(calls)
        settings[KEY_SCHEDULED_CALLS_JSON] = json.encodeToString(sorted)
        _scheduledCalls.value = sorted
    }

    private fun sortCalls(calls: List<ScheduledCall>): List<ScheduledCall> {
        val active = calls
            .filter { it.isActive }
            .sortedBy { it.scheduledAtMs }
        val past = calls
            .filterNot { it.isActive }
            .sortedByDescending { it.scheduledAtMs }
        return active + past
    }

    companion object {
        const val KEY_SCHEDULED_CALLS_JSON = "scheduled_calls_json"
    }
}
