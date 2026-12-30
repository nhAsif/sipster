package org.sipster.domain

/**
 * Pure, JVM-testable policy constants and predicates governing periodic SIP keep-alive
 * wakeups and background restart decisions on boot/update.
 */
object SipKeepAlivePolicy {
    const val MIN_WAKE_INTERVAL_MS: Long = 60_000L
    const val DEFAULT_WAKE_INTERVAL_MS: Long = 4L * 60_000L
    const val CELLULAR_WAKE_INTERVAL_MS: Long = 3L * 60_000L
    const val WIFI_WAKE_INTERVAL_MS: Long = 5L * 60_000L
    const val WORK_WATCHDOG_REPEAT_MINUTES: Long = 15L

    enum class NetworkKind {
        OFFLINE,
        WIFI,
        CELLULAR,
        OTHER,
    }

    fun recommendedIntervalMs(networkKind: NetworkKind): Long = when (networkKind) {
        NetworkKind.CELLULAR -> CELLULAR_WAKE_INTERVAL_MS
        NetworkKind.WIFI -> WIFI_WAKE_INTERVAL_MS
        NetworkKind.OTHER -> DEFAULT_WAKE_INTERVAL_MS
        NetworkKind.OFFLINE -> DEFAULT_WAKE_INTERVAL_MS
    }

    fun clampIntervalMs(intervalMs: Long): Long =
        intervalMs.coerceAtLeast(MIN_WAKE_INTERVAL_MS)

    /**
     * Returns true when background keep-alive scheduling should be active.
     */
    fun shouldScheduleBackgroundKeepAlive(
        hasEnabledAccounts: Boolean,
        incomingCallsEnabled: Boolean,
        isExplicitStop: Boolean,
        hasRecordAudioPermission: Boolean = true,
    ): Boolean = hasEnabledAccounts && incomingCallsEnabled && !isExplicitStop && hasRecordAudioPermission
}
