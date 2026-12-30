package org.sipster.domain

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.sipster.storage.CallDirection
import org.sipster.storage.CredentialCipher
import org.sipster.storage.NoOpCredentialCipher
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import org.sipster.storage.currentEpochMs

/**
 * Syncs missed incoming calls from AmarIP / Webvoice billing CDR APIs after re-registration
 * or Doze wakeups, deduplicating against local [SipStorage] call history and invoking
 * [onMissedCallsFound] when unseen missed calls are saved.
 */
class OfflineMissedCallSyncManager(
    private val storage: SipStorage,
    private val settings: Settings,
    private val credentialCipher: CredentialCipher = NoOpCredentialCipher,
    private val transport: CdrHttpTransport = DefaultCdrHttpTransport,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMs: () -> Long = { currentEpochMs() },
    private val onLog: (String, Boolean) -> Unit = { _, _ -> },
    private val onMissedCallsFound: (List<MissedOfflineCall>) -> Unit = {},
) {
    private val syncMutex = Mutex()

    @Volatile
    private var lastSyncAtMs = 0L

    @Volatile
    private var lastSyncHadSuccess = false

    suspend fun sync(isReconnect: Boolean = false, force: Boolean = false): Int = withContext(ioDispatcher) {
        val now = nowMs()
        val cooldown = when {
            !lastSyncHadSuccess -> FAILURE_RETRY_COOLDOWN_MS
            isReconnect -> RECONNECT_COOLDOWN_MS
            else -> ROUTINE_COOLDOWN_MS
        }
        if (!force && now - lastSyncAtMs < cooldown) return@withContext 0
        if (!syncMutex.tryLock()) return@withContext 0

        try {
            val active = storage.getActiveAccount() ?: return@withContext 0
            val accounts = storage.accountsFlow.first().filter { acc ->
                acc.username.isNotBlank() &&
                    acc.password.isNotBlank() &&
                    SipCdrSyncClient.resolveCdrBaseUrls(acc.server).isNotEmpty()
            }.ifEmpty {
                if (SipCdrSyncClient.resolveCdrBaseUrls(active.server).isNotEmpty()) listOf(active) else emptyList()
            }
            if (accounts.isEmpty()) return@withContext 0

            val existingLogs = storage.getRecentCalls(limit = 500)
            val seenUuids = loadSeenUuids().toMutableSet()

            val windowEnd = nowMs()
            val windowStart = windowEnd - LOOKBACK_WINDOW_MS
            val (dateFromUtc, dateToUtc) = SipCdrSyncClient.buildQueryWindowUtc(windowStart, windowEnd)

            var totalNew = 0
            var anySuccess = false

            for (account in accounts) {
                val found = runCatching {
                    syncAccount(
                        account = account,
                        dateFromUtc = dateFromUtc,
                        dateToUtc = dateToUtc,
                        lookbackSinceMs = windowStart,
                        existingLogs = existingLogs,
                        seenUuids = seenUuids,
                    )
                }.onFailure { err ->
                    onLog("Sync failed for ${account.label.ifBlank { account.username }}: ${err.message}", true)
                }.getOrNull()
                if (found != null) {
                    anySuccess = true
                    totalNew += found
                }
            }

            lastSyncAtMs = nowMs()
            lastSyncHadSuccess = anySuccess
            saveSeenUuids(seenUuids)
            totalNew
        } finally {
            syncMutex.unlock()
        }
    }

    private suspend fun syncAccount(
        account: SavedAccount,
        dateFromUtc: String,
        dateToUtc: String,
        lookbackSinceMs: Long,
        existingLogs: List<org.sipster.storage.CallHistoryEntry>,
        seenUuids: MutableSet<String>,
    ): Int? {
        val baseUrls = SipCdrSyncClient.resolveCdrBaseUrls(account.server)
        if (baseUrls.isEmpty()) return null

        val lineLabel = account.label.trim().ifBlank { account.server.ifBlank { "SIP" } }
        val records = fetchRecordsWithAuth(
            account = account,
            lineLabel = lineLabel,
            baseUrls = baseUrls,
            dateFromUtc = dateFromUtc,
            dateToUtc = dateToUtc,
        ) ?: return null

        val unseen = SipCdrSyncClient.filterUnseenMissedCalls(
            records = records,
            accountId = account.id,
            lineLabel = lineLabel,
            accountUsername = account.username,
            existingLogs = existingLogs,
            notifiedUuids = seenUuids,
            lookbackSinceMs = lookbackSinceMs,
        )

        records.forEach { rec ->
            if (rec.callUuid.isNotBlank() && rec.timestampMs >= lookbackSinceMs &&
                SipCdrSyncClient.isMissedIncomingCall(rec, account.username) &&
                unseen.none { it.callUuid == rec.callUuid }
            ) {
                seenUuids.add(rec.callUuid)
            }
        }

        if (unseen.isEmpty()) {
            onLog("$lineLabel: fetched ${records.size} CDR(s), 0 new missed", false)
            return 0
        }

        unseen.forEach { missed ->
            storage.recordCall(
                number = missed.callerNumber,
                displayName = "",
                direction = CallDirection.MISSED,
                startedAt = missed.timestampMs,
                durationSec = 0L,
                recordingPath = null,
                accountId = missed.accountId,
            )
            seenUuids.add(missed.callUuid)
        }

        onLog("$lineLabel: saved ${unseen.size} offline missed call(s) (latest: ${unseen.first().callerNumber})", false)
        onMissedCallsFound(unseen)
        return unseen.size
    }

    private fun fetchRecordsWithAuth(
        account: SavedAccount,
        lineLabel: String,
        baseUrls: List<String>,
        dateFromUtc: String,
        dateToUtc: String,
    ): List<SipCdrRecord>? {
        val jwtKey = "$KEY_JWT_PREFIX${account.id}"
        for (baseUrl in baseUrls) {
            var token = settings.getStringOrNull(jwtKey)
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { credentialCipher.decrypt(it) }.getOrNull() }
                ?.takeIf { it.isNotBlank() }

            if (token != null) {
                when (
                    val result = SipCdrSyncClient.fetchCdrPage(
                        baseUrl = baseUrl,
                        jwt = token,
                        dateFromUtc = dateFromUtc,
                        dateToUtc = dateToUtc,
                        transport = transport,
                    )
                ) {
                    is CdrFetchResult.Success -> return result.records
                    CdrFetchResult.Unauthorized -> {
                        settings.remove(jwtKey)
                        token = null
                    }
                    is CdrFetchResult.Failed -> {
                        onLog("$lineLabel: fetch failed on $baseUrl: ${result.message}", true)
                        continue
                    }
                }
            }

            when (
                val login = SipCdrSyncClient.loginForJwt(
                    baseUrl = baseUrl,
                    username = account.username,
                    password = account.password,
                    transport = transport,
                )
            ) {
                is CdrLoginResult.Success -> {
                    settings[jwtKey] = credentialCipher.encrypt(login.token)
                    when (
                        val result = SipCdrSyncClient.fetchCdrPage(
                            baseUrl = baseUrl,
                            jwt = login.token,
                            dateFromUtc = dateFromUtc,
                            dateToUtc = dateToUtc,
                            transport = transport,
                        )
                    ) {
                        is CdrFetchResult.Success -> return result.records
                        CdrFetchResult.Unauthorized -> {
                            settings.remove(jwtKey)
                            onLog("$lineLabel: CDR rejected token from ${login.endpoint} on $baseUrl", true)
                        }
                        is CdrFetchResult.Failed -> {
                            onLog("$lineLabel: fetch after login failed on $baseUrl: ${result.message}", true)
                        }
                    }
                }
                is CdrLoginResult.Failed -> {
                    onLog("$lineLabel: login failed on $baseUrl: ${login.message}", true)
                }
            }
        }
        return null
    }

    private fun loadSeenUuids(): List<String> {
        val raw = settings.getStringOrNull(KEY_SEEN_UUIDS).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun saveSeenUuids(uuids: Collection<String>) {
        val trimmed = uuids.toList().takeLast(MAX_SEEN_UUIDS)
        settings[KEY_SEEN_UUIDS] = trimmed.joinToString("\n")
    }

    companion object {
        private const val KEY_SEEN_UUIDS = "cdr_sync_seen_uuids"
        private const val KEY_JWT_PREFIX = "cdr_sync_jwt_"
        private const val MAX_SEEN_UUIDS = 500
        private const val LOOKBACK_WINDOW_MS = 24L * 60L * 60L * 1000L
        private const val ROUTINE_COOLDOWN_MS = 2L * 60L * 1000L
        private const val RECONNECT_COOLDOWN_MS = 15_000L
        private const val FAILURE_RETRY_COOLDOWN_MS = 15_000L
    }
}
