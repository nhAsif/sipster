package org.sipster.domain

import org.sipster.storage.SavedAccount

enum class LineRegState {
    REGISTERED,
    REGISTERING,
    UNREGISTERED,
    ERROR,
}

data class ServiceNotificationRegistrationSummary(
    val collapsedText: String,
    val headerBadge: String,
    val expandedLines: List<String>,
)

/**
 * Formats per-line green/amber/red registration status dots for all configured SIP accounts
 * inside the persistent Android foreground service notification.
 */
object SipServiceNotificationPolicy {

    const val DOT_ONLINE = "\uD83D\uDFE2"      // 🟢
    const val DOT_REGISTERING = "\uD83D\uDFE0" // 🟠 (amber)
    const val DOT_OFFLINE = "\uD83D\uDD34"     // 🔴

    private val sipCodeRegex = Regex("""\b([3-6]\d{2})\b""")

    fun statusDot(state: LineRegState, isConnected: Boolean = true): String {
        if (!isConnected) return DOT_OFFLINE
        return when (state) {
            LineRegState.REGISTERED -> DOT_ONLINE
            LineRegState.REGISTERING -> DOT_REGISTERING
            LineRegState.UNREGISTERED, LineRegState.ERROR -> DOT_OFFLINE
        }
    }

    fun resolveLineState(
        account: SavedAccount,
        activeAccountId: String?,
        registration: SipRegistrationSnapshot,
        isConnected: Boolean = true,
    ): LineRegState {
        if (!isConnected) return LineRegState.UNREGISTERED
        if (account.id != activeAccountId) return LineRegState.UNREGISTERED
        val lower = registration.status.lowercase()
        return when {
            registration.registered -> LineRegState.REGISTERED
            lower.contains("connect") || lower.contains("registering") -> LineRegState.REGISTERING
            lower.contains("error") || lower.contains("fail") || lower.contains("unreach") ||
                lower.contains("timeout") || lower.contains("denied") || lower.contains("401") ||
                lower.contains("403") || lower.contains("503") -> LineRegState.ERROR
            else -> LineRegState.UNREGISTERED
        }
    }

    fun formatLineStatusLabel(
        state: LineRegState,
        rawStatus: String = "",
        isConnected: Boolean = true,
    ): String {
        if (!isConnected) return "Offline"
        val trimmed = rawStatus.trim()
        val lower = trimmed.lowercase()
        return when (state) {
            LineRegState.REGISTERED -> "Online"
            LineRegState.REGISTERING -> "Registering…"
            LineRegState.UNREGISTERED -> "Standby"
            LineRegState.ERROR -> {
                val code = sipCodeRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
                when {
                    code == 503 -> "Server busy (503)"
                    code == 401 || code == 403 || code == 407 || lower.contains("auth") ->
                        if (code != null) "Auth failed ($code)" else "Auth failed"
                    code == 408 || lower.contains("timeout") -> "Timeout"
                    lower.contains("dns") -> "DNS error"
                    code != null -> "Error ($code)"
                    trimmed.isNotBlank() -> trimmed.take(28)
                    else -> "Unavailable"
                }
            }
        }
    }

    fun buildSummary(
        accounts: List<SavedAccount>,
        activeAccountId: String?,
        registration: SipRegistrationSnapshot,
        isConnected: Boolean = true,
    ): ServiceNotificationRegistrationSummary {
        if (accounts.isEmpty()) {
            return ServiceNotificationRegistrationSummary(
                collapsedText = "No SIP accounts",
                headerBadge = "",
                expandedLines = emptyList(),
            )
        }

        val fullNames = accounts.map { acc ->
            acc.label.trim().ifBlank {
                when {
                    acc.username.isNotBlank() && acc.server.isNotBlank() -> "${acc.username}@${acc.server}"
                    acc.server.isNotBlank() -> acc.server
                    else -> acc.username.ifBlank { "SIP" }
                }
            }
        }
        val nameCounts = fullNames.groupingBy { it }.eachCount()

        val entries = accounts.mapIndexed { index, acc ->
            val baseName = fullNames[index]
            val fullLabel = if ((nameCounts[baseName] ?: 0) > 1 && acc.username.isNotBlank()) {
                "$baseName (${acc.username})"
            } else {
                baseName
            }
            val shortName = if ((nameCounts[baseName] ?: 0) > 1 && acc.username.isNotBlank()) {
                acc.username.take(10).trim()
            } else {
                baseName.take(12).trim()
            }
            val state = resolveLineState(acc, activeAccountId, registration, isConnected)
            val rawStatus = if (acc.id == activeAccountId) registration.status else ""
            val label = formatLineStatusLabel(state, rawStatus, isConnected)
            Triple(state, fullLabel, shortName to label)
        }

        val total = entries.size
        val expandedLines = entries.map { (state, fullLabel, pair) ->
            "${statusDot(state, isConnected)} $fullLabel — ${pair.second}"
        }

        val onlineCount = entries.count { isConnected && it.first == LineRegState.REGISTERED }
        val registeringCount = entries.count { isConnected && it.first == LineRegState.REGISTERING }
        val downCount = total - onlineCount - registeringCount
        val allOffline = !isConnected
        val allRegistering = isConnected && registeringCount == total

        val collapsedText = when {
            allOffline -> "$DOT_OFFLINE Offline"
            total == 1 -> {
                val (state, fullLabel, pair) = entries.first()
                when (state) {
                    LineRegState.REGISTERED -> "$DOT_ONLINE $fullLabel"
                    LineRegState.REGISTERING -> "$DOT_REGISTERING $fullLabel · Registering"
                    else -> "$DOT_OFFLINE $fullLabel · ${pair.second}"
                }
            }
            total <= 3 -> entries.joinToString("  ") { (state, _, pair) ->
                "${statusDot(state, isConnected)} ${pair.first}"
            }
            onlineCount == total -> "$DOT_ONLINE $onlineCount/$total online"
            allRegistering -> "$DOT_REGISTERING Registering ($total)"
            else -> buildList {
                if (onlineCount > 0) add("$DOT_ONLINE $onlineCount/$total")
                if (registeringCount > 0) add("$DOT_REGISTERING $registeringCount")
                if (downCount > 0) add("$DOT_OFFLINE $downCount")
            }.joinToString(" · ")
        }

        val headerBadge = when {
            allOffline -> "$DOT_OFFLINE Offline"
            onlineCount == total -> "$DOT_ONLINE $onlineCount/$total"
            allRegistering -> "$DOT_REGISTERING Registering"
            else -> "$DOT_ONLINE $onlineCount/$total"
        }

        return ServiceNotificationRegistrationSummary(
            collapsedText = collapsedText,
            headerBadge = headerBadge,
            expandedLines = expandedLines,
        )
    }
}
