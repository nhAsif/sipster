package org.sipster.domain

import org.sipster.storage.SipStorage
import kotlin.concurrent.Volatile
import kotlin.math.roundToLong

/**
 * Outgoing call tariff lookup and BDT cost calculation using longest-prefix match.
 * Ported from `SipCallRates.kt` into pure multiplatform Kotlin.
 */
object CallRates {

    data class RateEntry(
        val prefix: String,
        val ratePerMin: Double,
        val description: String,
    )

    private val DEFAULT_ENTRIES: List<RateEntry> = listOf(
        RateEntry("+8809649", 0.00, "Sarker_IPTSP+8809649"),
        RateEntry("+88096", 0.00, "BD-All IPTSP +096"),
        RateEntry("008801", 0.30, "BD-008801"),
        RateEntry("+8801", 0.30, "BD-+8801"),
        RateEntry("09649", 0.00, "Sarker_IPTSP"),
        RateEntry("88096", 0.50, "IPTSP_Check"),
        RateEntry("8801", 0.30, "BDAll_8801"),
        RateEntry("096", 0.00, "BD-All IPTSP 096"),
        RateEntry("100", 0.00, "Emergency Helpline BTRC"),
        RateEntry("123", 0.00, "Balance IVR"),
        RateEntry("131", 0.00, "Emergency Helpline"),
        RateEntry("01", 0.30, "BD"),
        RateEntry("16", 0.00, "BD-ALL Short Code"),
    ).sortedByDescending { it.prefix.length }

    @Volatile
    private var dynamicEntries: List<RateEntry>? = null

    fun setDynamicRates(entries: List<RateEntry>) {
        dynamicEntries = if (entries.isEmpty()) {
            null
        } else {
            entries.sortedByDescending { it.prefix.length }
        }
    }

    fun clearDynamicRates() {
        dynamicEntries = null
    }

    fun normalizeForRate(raw: String): String {
        val clean = SipStorage.cleanSipNumber(raw)
        val sb = StringBuilder(clean.length)
        for (ch in clean) {
            if (ch in '0'..'9' || (ch == '+' && sb.isEmpty())) {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun match(rawNumber: String): RateEntry? {
        val normalized = normalizeForRate(rawNumber)
        if (normalized.isEmpty()) return null
        val active = dynamicEntries ?: DEFAULT_ENTRIES
        return active.firstOrNull { normalized.startsWith(it.prefix) }
            ?: DEFAULT_ENTRIES.firstOrNull { normalized.startsWith(it.prefix) }
    }

    fun ratePerMin(rawNumber: String): Double = match(rawNumber)?.ratePerMin ?: 0.0

    fun costFor(durationSec: Long, ratePerMin: Double): Double {
        if (durationSec <= 0L || ratePerMin <= 0.0) return 0.0
        return (durationSec / 60.0) * ratePerMin
    }

    fun costForNumber(rawNumber: String, durationSec: Long): Double =
        costFor(durationSec, ratePerMin(rawNumber))

    fun formatCost(costBdt: Double): String =
        "\u09F3${formatTwoDecimals(costBdt.coerceAtLeast(0.0))}"

    fun formatRate(ratePerMin: Double): String =
        if (ratePerMin <= 0.0) "Free" else "\u09F3${formatTwoDecimals(ratePerMin)}/min"

    fun formatTwoDecimals(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        val scaled = (safe * 100.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = kotlin.math.abs(scaled)
        val whole = absScaled / 100L
        val frac = (absScaled % 100L).toString().padStart(2, '0')
        return "$sign$whole.$frac"
    }

    fun formatOneDecimal(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        val scaled = (safe * 10.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = kotlin.math.abs(scaled)
        val whole = absScaled / 10L
        val frac = absScaled % 10L
        return "$sign$whole.$frac"
    }

    fun formatDurationCompact(durationSec: Long): String {
        val safe = durationSec.coerceAtLeast(0L)
        if (safe < 60L) return "${safe}s"
        val mins = safe / 60L
        val secs = safe % 60L
        if (mins < 60L) return if (secs == 0L) "${mins}m" else "${mins}m ${secs}s"
        val hours = mins / 60L
        val remMins = mins % 60L
        return if (remMins == 0L) "${hours}h" else "${hours}h ${remMins}m"
    }

    fun formatCallTimer(durationSec: Long): String {
        val safe = durationSec.coerceAtLeast(0L)
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hours > 0L) {
            "${hours.toString().padStart(2, '0')}:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        } else {
            "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        }
    }
}
