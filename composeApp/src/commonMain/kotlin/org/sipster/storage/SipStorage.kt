package org.sipster.storage

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sipster.db.CallHistory
import org.sipster.db.CallRecording
import org.sipster.db.Contact
import org.sipster.db.SipAccount
import org.sipster.db.SipsterDatabase
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random

/** Call direction constants persisted in [CallHistory] and [CallRecording]. */
object CallDirection {
    const val OUTGOING = 0
    const val INCOMING = 1
    const val MISSED = 2
}

@Serializable
data class SavedAccount(
    val id: String = "",
    val label: String = "",
    val username: String,
    val password: String = "",
    val server: String,
    val port: Int = 5060,
    val transport: String = "udp",
    val displayName: String = "",
    val codecPreference: String = "auto",
    val stunServer: String = "",
    val echoCancellation: Boolean = true,
    val createdAt: Long = 0L,
) {
    val uriLabel: String
        get() = "$username@$server"
}

data class CallHistoryEntry(
    val id: Long,
    val number: String,
    val displayName: String,
    val direction: Int,
    val startedAt: Long,
    val durationSec: Long,
    val recordingPath: String?,
    val accountId: String?,
)

data class ContactEntry(
    val id: String,
    val displayName: String,
    val number: String,
    val t9Digits: String,
    val source: String = "local",
    val updatedAt: Long = 0L,
)

data class RecordingEntry(
    val id: Long,
    val callHistoryId: Long?,
    val number: String,
    val displayName: String,
    val direction: Int,
    val startedAt: Long,
    val durationSec: Long,
    val filePath: String,
    val sizeBytes: Long,
)

data class OutgoingStatsSummary(
    val totalDurationSec: Long = 0L,
    val totalCalls: Long = 0L,
    val recordedCalls: Long = 0L,
    val answeredCalls: Long = 0L,
)

data class PerNumberStat(
    val number: String,
    val displayName: String,
    val totalDurationSec: Long,
    val callCount: Long,
    val lastCallAt: Long,
    val recordingCount: Long,
)

@Serializable
data class AppSettingsSnapshot(
    val codecPreference: String = "auto",
    val audioEffectsEnabled: Boolean = true,
    val autoRecordEnabled: Boolean = false,
    val incomingCallsEnabled: Boolean = true,
    val statusNotificationsEnabled: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val preferredInputDeviceId: String? = null,
    val preferredOutputDeviceId: String? = null,
    val amarIpEnabled: Boolean = true,
    val amarIpServerUrl: String = "",
    val amarIpUsername: String = "",
    val amarIpPassword: String = "",
    val darkThemeMode: String = "system",
    val systemDialerIntegrationEnabled: Boolean = false,
)

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val exportedAt: Long = 0L,
    val activeAccountId: String? = null,
    val accounts: List<SavedAccount> = emptyList(),
    val settings: AppSettingsSnapshot? = null,
)

data class ImportResult(
    val importedAccounts: Int,
    val activeAccountId: String?,
)

/**
 * Cross-platform local persistence backed by SQLDelight ([SipsterDatabase]) and
 * Multiplatform Settings ([Settings]).
 */
class SipStorage(
    private val database: SipsterDatabase,
    private val settings: Settings = Settings(),
    private val queryContext: CoroutineContext = Dispatchers.Default,
    private val credentialCipher: CredentialCipher = NoOpCredentialCipher,
) {
    private val queries = database.sipsterQueries

    init {
        migratePlaintextCredentials()
    }

    private val _activeAccountId = MutableStateFlow(
        settings.getStringOrNull(KEY_ACTIVE_ACCOUNT_ID),
    )
    val activeAccountIdFlow: StateFlow<String?> = _activeAccountId.asStateFlow()

    private val _settingsFlow = MutableStateFlow(readSettingsSnapshot())
    val settingsFlow: StateFlow<AppSettingsSnapshot> = _settingsFlow.asStateFlow()

    private val _backupSettingsFlow = MutableStateFlow(readBackupSettings())
    val backupSettingsFlow: StateFlow<BackupSettings> = _backupSettingsFlow.asStateFlow()

    val accountsFlow: Flow<List<SavedAccount>> =
        queries.selectAllAccounts()
            .asFlow()
            .mapToList(queryContext)
            .map { rows -> rows.map { it.toModel(credentialCipher) } }

    val activeAccountFlow: Flow<SavedAccount?> =
        combine(accountsFlow, activeAccountIdFlow) { accounts, activeId ->
            accounts.firstOrNull { it.id == activeId } ?: accounts.firstOrNull()
        }

    fun recentCallsFlow(limit: Int = 100): Flow<List<CallHistoryEntry>> =
        queries.selectRecentCalls(limit.toLong())
            .asFlow()
            .mapToList(queryContext)
            .map { rows -> rows.map { it.toModel() } }

    val contactsFlow: Flow<List<ContactEntry>> =
        queries.selectAllContacts()
            .asFlow()
            .mapToList(queryContext)
            .map { rows -> rows.map { it.toModel() } }

    fun recordingsFlow(limit: Int = 100): Flow<List<RecordingEntry>> =
        queries.selectRecordings(limit.toLong())
            .asFlow()
            .mapToList(queryContext)
            .map { rows -> rows.map { it.toModel() } }

    // --- Accounts ---

    fun listAccounts(): List<SavedAccount> =
        queries.selectAllAccounts().executeAsList().map { it.toModel(credentialCipher) }

    fun getActiveAccountId(): String? = _activeAccountId.value

    fun getActiveAccount(): SavedAccount? {
        val accounts = listAccounts()
        if (accounts.isEmpty()) return null
        val activeId = _activeAccountId.value
        return accounts.firstOrNull { it.id == activeId } ?: accounts.first()
    }

    fun saveAccount(account: SavedAccount, activate: Boolean = true): SavedAccount {
        val now = currentEpochMs()
        val id = account.id.trim().ifEmpty { generateAccountId() }
        val existing = queries.selectAccountById(id).executeAsOneOrNull()
        val normalized = normalizeAccountInput(
            account.copy(
                id = id,
                createdAt = existing?.created_at ?: account.createdAt.takeIf { it > 0L } ?: now,
            ),
        )
        queries.upsertAccount(
            id = normalized.id,
            label = normalized.label,
            username = normalized.username,
            password = credentialCipher.encrypt(normalized.password),
            server = normalized.server,
            port = normalized.port.toLong(),
            transport = normalized.transport,
            display_name = normalized.displayName,
            codec_preference = normalized.codecPreference,
            stun_server = normalized.stunServer,
            echo_cancellation = if (normalized.echoCancellation) 1L else 0L,
            created_at = normalized.createdAt,
        )
        if (activate || _activeAccountId.value.isNullOrBlank()) {
            setActiveAccountId(normalized.id)
        }
        return normalized
    }

    fun selectAccount(accountId: String): SavedAccount? {
        val chosen = queries.selectAccountById(accountId).executeAsOneOrNull()?.toModel(credentialCipher) ?: return null
        setActiveAccountId(chosen.id)
        return chosen
    }

    fun deleteAccount(accountId: String): SavedAccount? {
        val wasActive = _activeAccountId.value == accountId
        queries.deleteAccountById(accountId)
        val remaining = listAccounts()
        if (remaining.isEmpty()) {
            setActiveAccountId(null)
            return null
        }
        val nextActive = if (wasActive) {
            remaining.first()
        } else {
            remaining.firstOrNull { it.id == _activeAccountId.value } ?: remaining.first()
        }
        setActiveAccountId(nextActive.id)
        return nextActive
    }

    private fun setActiveAccountId(accountId: String?) {
        if (accountId.isNullOrBlank()) {
            settings.remove(KEY_ACTIVE_ACCOUNT_ID)
            _activeAccountId.value = null
        } else {
            settings[KEY_ACTIVE_ACCOUNT_ID] = accountId
            _activeAccountId.value = accountId
        }
    }

    // --- Call History & Recordings ---

    fun recordCall(
        number: String,
        displayName: String,
        direction: Int,
        startedAt: Long,
        durationSec: Long,
        recordingPath: String? = null,
        recordingSizeBytes: Long = 0L,
        accountId: String? = getActiveAccountId(),
    ): Long {
        val cleanPath = recordingPath?.trim()?.takeIf { it.isNotEmpty() }
        val safeDuration = durationSec.coerceAtLeast(0L)
        var insertedId = 0L
        database.transaction {
            queries.insertCall(
                number = number.trim(),
                display_name = displayName.trim(),
                direction = direction.toLong(),
                started_at = startedAt,
                duration_sec = safeDuration,
                recording_path = cleanPath,
                account_id = accountId,
            )
            insertedId = queries.lastInsertedCallId().executeAsOne()
            if (cleanPath != null) {
                queries.insertOrReplaceRecording(
                    call_history_id = insertedId,
                    number = number.trim(),
                    display_name = displayName.trim(),
                    direction = direction.toLong(),
                    started_at = startedAt,
                    duration_sec = safeDuration,
                    file_path = cleanPath,
                    size_bytes = recordingSizeBytes.coerceAtLeast(0L),
                )
            }
        }
        return insertedId
    }

    fun getRecentCalls(limit: Int = 100): List<CallHistoryEntry> =
        queries.selectRecentCalls(limit.toLong()).executeAsList().map { it.toModel() }

    fun getOutgoingSummary(sinceEpochMs: Long = 0L): OutgoingStatsSummary {
        val row = queries.selectOutgoingSummary(sinceEpochMs).executeAsOne()
        return OutgoingStatsSummary(
            totalDurationSec = row.total_duration_sec,
            totalCalls = row.total_calls,
            recordedCalls = row.recorded_calls,
            answeredCalls = row.answered_calls,
        )
    }

    fun getPerNumberOutgoingStats(sinceEpochMs: Long = 0L, limit: Int = 50): List<PerNumberStat> =
        queries.selectPerNumberOutgoingStats(sinceEpochMs, limit.toLong()).executeAsList().map { row ->
            PerNumberStat(
                number = row.number,
                displayName = row.resolved_name.orEmpty(),
                totalDurationSec = row.total_sec,
                callCount = row.call_count,
                lastCallAt = row.last_at ?: 0L,
                recordingCount = row.rec_count,
            )
        }

    fun clearCallHistory() {
        queries.clearCallHistory()
    }

    fun getRecordings(limit: Int = 100): List<RecordingEntry> =
        queries.selectRecordings(limit.toLong()).executeAsList().map { it.toModel() }

    /** Deletes a recording entry from the database and returns its file path for disk cleanup. */
    fun deleteRecording(recordingId: Long): String? {
        val existing = queries.selectRecordingById(recordingId).executeAsOneOrNull() ?: return null
        database.transaction {
            queries.deleteRecordingById(recordingId)
            queries.clearCallHistoryRecordingPath(existing.file_path)
        }
        return existing.file_path
    }

    // --- Contacts ---

    fun listContacts(): List<ContactEntry> =
        queries.selectAllContacts().executeAsList().map { it.toModel() }

    fun searchContacts(query: String, limit: Int = 50): List<ContactEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return listContacts().take(limit)
        return queries.searchContacts(trimmed, limit.toLong()).executeAsList().map { it.toModel() }
    }

    fun resolveContactName(number: String): String {
        val clean = cleanSipNumber(number)
        if (clean.isEmpty()) return ""
        queries.selectContactByNumber(clean).executeAsOneOrNull()?.let { return it.display_name }
        val targetDigits = clean.filter { it.isDigit() }
        if (targetDigits.length < 7) return ""
        val tail = targetDigits.takeLast(10)
        return listContacts().firstOrNull { contact ->
            val rowDigits = contact.number.filter { it.isDigit() }
            rowDigits == targetDigits || (rowDigits.length >= 7 && rowDigits.takeLast(10) == tail)
        }?.displayName.orEmpty()
    }

    fun upsertContact(contact: ContactEntry) {
        queries.upsertContact(
            id = contact.id,
            display_name = contact.displayName,
            number = contact.number,
            t9_digits = contact.t9Digits.ifBlank { computeT9Digits(contact.displayName) },
            source = contact.source,
            updated_at = contact.updatedAt.takeIf { it > 0L } ?: currentEpochMs(),
        )
    }

    fun replaceContactsForSource(source: String, contacts: List<ContactEntry>) {
        val now = currentEpochMs()
        database.transaction {
            queries.deleteContactsBySource(source)
            for (contact in contacts) {
                queries.upsertContact(
                    id = contact.id,
                    display_name = contact.displayName,
                    number = contact.number,
                    t9_digits = contact.t9Digits.ifBlank { computeT9Digits(contact.displayName) },
                    source = source,
                    updated_at = contact.updatedAt.takeIf { it > 0L } ?: now,
                )
            }
        }
    }

    // --- Settings Flags ---

    fun getSettings(): AppSettingsSnapshot = _settingsFlow.value

    fun updateSettings(transform: (AppSettingsSnapshot) -> AppSettingsSnapshot): AppSettingsSnapshot {
        val updated = transform(_settingsFlow.value)
        writeSettingsSnapshot(updated)
        _settingsFlow.value = updated
        return updated
    }

    fun setCodecPreference(value: String) = updateSettings { it.copy(codecPreference = normalizeCodec(value)) }
    fun setAudioEffectsEnabled(enabled: Boolean) = updateSettings { it.copy(audioEffectsEnabled = enabled) }
    fun setAutoRecordEnabled(enabled: Boolean) = updateSettings { it.copy(autoRecordEnabled = enabled) }
    fun setIncomingCallsEnabled(enabled: Boolean) = updateSettings { it.copy(incomingCallsEnabled = enabled) }
    fun setStatusNotificationsEnabled(enabled: Boolean) = updateSettings { it.copy(statusNotificationsEnabled = enabled) }
    fun setAutoUpdateEnabled(enabled: Boolean) = updateSettings { it.copy(autoUpdateEnabled = enabled) }
    fun setPreferredAudioDevices(inputId: String?, outputId: String?) = updateSettings {
        it.copy(preferredInputDeviceId = inputId, preferredOutputDeviceId = outputId)
    }
    fun setAmarIpCredentials(enabled: Boolean, serverUrl: String, username: String, password: String) = updateSettings {
        it.copy(
            amarIpEnabled = enabled,
            amarIpServerUrl = serverUrl.trim(),
            amarIpUsername = username.trim(),
            amarIpPassword = password,
        )
    }
    fun setDarkThemeMode(mode: String) = updateSettings { it.copy(darkThemeMode = mode) }
    fun setSystemDialerIntegrationEnabled(enabled: Boolean) = updateSettings {
        it.copy(systemDialerIntegrationEnabled = enabled)
    }

    // --- Scheduled Local Folder Backups ---

    fun getBackupSettings(): BackupSettings = _backupSettingsFlow.value

    fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings): BackupSettings {
        val updated = transform(_backupSettingsFlow.value)
        writeBackupSettings(updated)
        _backupSettingsFlow.value = updated
        return updated
    }

    fun recordBackupStatus(
        timestampMs: Long,
        status: String,
        contentHash: String? = null,
    ): BackupSettings = updateBackupSettings { current ->
        current.copy(
            lastBackupAtMs = timestampMs,
            lastBackupStatus = status,
            lastBackupHash = contentHash ?: current.lastBackupHash,
        )
    }

    // --- JSON Config Export / Import ---

    fun exportBackupJson(nowEpochMs: Long = currentEpochMs()): String {
        val payload = BackupPayload(
            version = 1,
            exportedAt = nowEpochMs,
            activeAccountId = getActiveAccountId(),
            accounts = listAccounts(),
            settings = getSettings(),
        )
        return jsonCodec.encodeToString(payload)
    }

    fun importBackupJson(rawJson: String): ImportResult {
        val payload = try {
            jsonCodec.decodeFromString<BackupPayload>(rawJson)
        } catch (err: Exception) {
            throw IllegalArgumentException("Invalid JSON backup file: ${err.message}", err)
        }
        if (payload.accounts.isEmpty() && payload.settings == null) {
            throw IllegalArgumentException("Backup file contains no accounts or settings")
        }

        payload.settings?.let { importedSettings ->
            val normalizedSettings = importedSettings.copy(
                codecPreference = normalizeCodec(importedSettings.codecPreference),
            )
            writeSettingsSnapshot(normalizedSettings)
            _settingsFlow.value = normalizedSettings
        }

        val existing = listAccounts().toMutableList()
        var importedCount = 0
        var firstImportedId: String? = null

        database.transaction {
            for (rawAccount in payload.accounts) {
                val rawUser = rawAccount.username.trim()
                val rawServer = rawAccount.server.trim()
                if (rawUser.isEmpty() || (rawServer.isEmpty() && !rawUser.contains('@'))) continue

                val normalized = normalizeAccountInput(
                    rawAccount.copy(id = rawAccount.id.ifBlank { generateAccountId() }),
                )
                val match = existing.firstOrNull {
                    it.id == normalized.id ||
                        (it.username == normalized.username &&
                            it.server.equals(normalized.server, ignoreCase = true) &&
                            it.port == normalized.port)
                }
                val finalAccount = if (match != null) {
                    normalized.copy(id = match.id, createdAt = match.createdAt)
                } else {
                    normalized.copy(createdAt = currentEpochMs())
                }
                queries.upsertAccount(
                    id = finalAccount.id,
                    label = finalAccount.label,
                    username = finalAccount.username,
                    password = credentialCipher.encrypt(finalAccount.password),
                    server = finalAccount.server,
                    port = finalAccount.port.toLong(),
                    transport = finalAccount.transport,
                    display_name = finalAccount.displayName,
                    codec_preference = finalAccount.codecPreference,
                    stun_server = finalAccount.stunServer,
                    echo_cancellation = if (finalAccount.echoCancellation) 1L else 0L,
                    created_at = finalAccount.createdAt,
                )
                if (match == null) existing.add(finalAccount)
                if (firstImportedId == null) firstImportedId = finalAccount.id
                importedCount++
            }
        }

        val allAccounts = listAccounts()
        val requestedActive = payload.activeAccountId?.takeIf { req ->
            allAccounts.any { it.id == req }
        }
        val nextActive = requestedActive ?: firstImportedId ?: getActiveAccountId() ?: allAccounts.firstOrNull()?.id
        setActiveAccountId(nextActive)

        return ImportResult(importedAccounts = importedCount, activeAccountId = nextActive)
    }

    // --- Helpers ---

    private fun migratePlaintextCredentials() {
        val rows = queries.selectAllAccounts().executeAsList()
        val plaintextRows = rows.filter { credentialCipher.needsEncryption(it.password) }
        if (plaintextRows.isNotEmpty()) {
            database.transaction {
                for (row in plaintextRows) {
                    val encrypted = credentialCipher.encrypt(row.password)
                    if (encrypted != row.password) {
                        queries.upsertAccount(
                            id = row.id,
                            label = row.label,
                            username = row.username,
                            password = encrypted,
                            server = row.server,
                            port = row.port,
                            transport = row.transport,
                            display_name = row.display_name,
                            codec_preference = row.codec_preference,
                            stun_server = row.stun_server,
                            echo_cancellation = row.echo_cancellation,
                            created_at = row.created_at,
                        )
                    }
                }
            }
        }
        val storedAmarIpPassword = settings.getString(KEY_AMARIP_PASSWORD, "")
        if (credentialCipher.needsEncryption(storedAmarIpPassword)) {
            val encrypted = credentialCipher.encrypt(storedAmarIpPassword)
            if (encrypted != storedAmarIpPassword) {
                settings[KEY_AMARIP_PASSWORD] = encrypted
            }
        }
        val storedBackupPassphrase = settings.getString(KEY_BACKUP_PASSPHRASE, "")
        if (credentialCipher.needsEncryption(storedBackupPassphrase)) {
            val encrypted = credentialCipher.encrypt(storedBackupPassphrase)
            if (encrypted != storedBackupPassphrase) {
                settings[KEY_BACKUP_PASSPHRASE] = encrypted
            }
        }
    }

    private fun readBackupSettings(): BackupSettings = BackupSettings(
        autoBackupEnabled = settings.getBoolean(KEY_BACKUP_AUTO_ENABLED, false),
        frequency = BackupFrequency.fromNameOrDefault(settings.getString(KEY_BACKUP_FREQUENCY, "DAILY")),
        encryptBackups = settings.getBoolean(KEY_BACKUP_ENCRYPT, false),
        passphrase = credentialCipher.decrypt(settings.getString(KEY_BACKUP_PASSPHRASE, "")),
        folderUri = settings.getString(KEY_BACKUP_FOLDER_URI, ""),
        folderLabel = settings.getString(KEY_BACKUP_FOLDER_LABEL, ""),
        lastBackupAtMs = settings.getLong(KEY_BACKUP_LAST_AT_MS, 0L),
        lastBackupStatus = settings.getString(KEY_BACKUP_LAST_STATUS, ""),
        lastBackupHash = settings.getString(KEY_BACKUP_LAST_HASH, ""),
    )

    private fun writeBackupSettings(backup: BackupSettings) {
        settings[KEY_BACKUP_AUTO_ENABLED] = backup.autoBackupEnabled
        settings[KEY_BACKUP_FREQUENCY] = backup.frequency.name
        settings[KEY_BACKUP_ENCRYPT] = backup.encryptBackups
        settings[KEY_BACKUP_PASSPHRASE] = credentialCipher.encrypt(backup.passphrase)
        settings[KEY_BACKUP_FOLDER_URI] = backup.folderUri
        settings[KEY_BACKUP_FOLDER_LABEL] = backup.folderLabel
        settings[KEY_BACKUP_LAST_AT_MS] = backup.lastBackupAtMs
        settings[KEY_BACKUP_LAST_STATUS] = backup.lastBackupStatus
        settings[KEY_BACKUP_LAST_HASH] = backup.lastBackupHash
    }

    private fun readSettingsSnapshot(): AppSettingsSnapshot = AppSettingsSnapshot(
        codecPreference = normalizeCodec(settings.getString(KEY_CODEC, "auto")),
        audioEffectsEnabled = settings.getBoolean(KEY_AUDIO_EFFECTS, true),
        autoRecordEnabled = settings.getBoolean(KEY_AUTO_RECORD, false),
        incomingCallsEnabled = settings.getBoolean(KEY_INCOMING_CALLS, true),
        statusNotificationsEnabled = settings.getBoolean(KEY_STATUS_NOTIFICATIONS, true),
        autoUpdateEnabled = settings.getBoolean(KEY_AUTO_UPDATE, true),
        preferredInputDeviceId = settings.getStringOrNull(KEY_PREFERRED_INPUT_ID),
        preferredOutputDeviceId = settings.getStringOrNull(KEY_PREFERRED_OUTPUT_ID),
        amarIpEnabled = settings.getBoolean(KEY_AMARIP_ENABLED, true),
        amarIpServerUrl = settings.getString(KEY_AMARIP_SERVER_URL, ""),
        amarIpUsername = settings.getString(KEY_AMARIP_USERNAME, ""),
        amarIpPassword = credentialCipher.decrypt(settings.getString(KEY_AMARIP_PASSWORD, "")),
        darkThemeMode = settings.getString(KEY_DARK_THEME_MODE, "system"),
        systemDialerIntegrationEnabled = settings.getBoolean(KEY_SYSTEM_DIALER_INTEGRATION, false),
    )

    private fun writeSettingsSnapshot(snapshot: AppSettingsSnapshot) {
        settings[KEY_CODEC] = normalizeCodec(snapshot.codecPreference)
        settings[KEY_AUDIO_EFFECTS] = snapshot.audioEffectsEnabled
        settings[KEY_AUTO_RECORD] = snapshot.autoRecordEnabled
        settings[KEY_INCOMING_CALLS] = snapshot.incomingCallsEnabled
        settings[KEY_STATUS_NOTIFICATIONS] = snapshot.statusNotificationsEnabled
        settings[KEY_AUTO_UPDATE] = snapshot.autoUpdateEnabled
        if (snapshot.preferredInputDeviceId != null) {
            settings[KEY_PREFERRED_INPUT_ID] = snapshot.preferredInputDeviceId
        } else {
            settings.remove(KEY_PREFERRED_INPUT_ID)
        }
        if (snapshot.preferredOutputDeviceId != null) {
            settings[KEY_PREFERRED_OUTPUT_ID] = snapshot.preferredOutputDeviceId
        } else {
            settings.remove(KEY_PREFERRED_OUTPUT_ID)
        }
        settings[KEY_AMARIP_ENABLED] = snapshot.amarIpEnabled
        settings[KEY_AMARIP_SERVER_URL] = snapshot.amarIpServerUrl
        settings[KEY_AMARIP_USERNAME] = snapshot.amarIpUsername
        settings[KEY_AMARIP_PASSWORD] = credentialCipher.encrypt(snapshot.amarIpPassword)
        settings[KEY_DARK_THEME_MODE] = snapshot.darkThemeMode
        settings[KEY_SYSTEM_DIALER_INTEGRATION] = snapshot.systemDialerIntegrationEnabled
    }

    companion object {
        private const val KEY_ACTIVE_ACCOUNT_ID = "active_account_id"
        private const val KEY_CODEC = "codec_pref"
        private const val KEY_AUDIO_EFFECTS = "audio_effects"
        private const val KEY_AUTO_RECORD = "auto_record"
        private const val KEY_INCOMING_CALLS = "incoming_calls_enabled"
        private const val KEY_STATUS_NOTIFICATIONS = "status_notification"
        private const val KEY_AUTO_UPDATE = "auto_update"
        private const val KEY_PREFERRED_INPUT_ID = "preferred_input_device_id"
        private const val KEY_PREFERRED_OUTPUT_ID = "preferred_output_device_id"
        private const val KEY_AMARIP_ENABLED = "amarip_enabled"
        private const val KEY_AMARIP_SERVER_URL = "amarip_server_url"
        private const val KEY_AMARIP_USERNAME = "amarip_username"
        private const val KEY_AMARIP_PASSWORD = "amarip_password"
        private const val KEY_DARK_THEME_MODE = "dark_theme_mode"
        private const val KEY_SYSTEM_DIALER_INTEGRATION = "system_dialer_integration"
        private const val KEY_BACKUP_AUTO_ENABLED = "backup_auto_enabled"
        private const val KEY_BACKUP_FREQUENCY = "backup_frequency"
        private const val KEY_BACKUP_ENCRYPT = "backup_encrypt"
        private const val KEY_BACKUP_PASSPHRASE = "backup_passphrase"
        private const val KEY_BACKUP_FOLDER_URI = "backup_folder_uri"
        private const val KEY_BACKUP_FOLDER_LABEL = "backup_folder_label"
        private const val KEY_BACKUP_LAST_AT_MS = "backup_last_at_ms"
        private const val KEY_BACKUP_LAST_STATUS = "backup_last_status"
        private const val KEY_BACKUP_LAST_HASH = "backup_last_hash"

        private val jsonCodec = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun generateAccountId(): String {
            val hex = Random.nextBytes(4).joinToString("") { byte ->
                (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
            }
            return "acc_$hex"
        }

        fun cleanSipNumber(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val withoutScheme = when {
                trimmed.startsWith("sips:", ignoreCase = true) -> trimmed.substring(5)
                trimmed.startsWith("sip:", ignoreCase = true) -> trimmed.substring(4)
                else -> trimmed
            }
            val beforeParams = withoutScheme.substringBefore(';').substringBefore('?')
            val user = beforeParams.substringBefore('@').trim()
            return user.ifEmpty { trimmed }
        }

        fun normalizeCodec(raw: String): String = when (raw.trim().lowercase()) {
            "opus_first", "opus" -> "opus_first"
            "pcmu_first" -> "pcmu_first"
            "pcma_only", "pcma" -> "pcma_only"
            "pcmu_only", "pcmu" -> "pcmu_only"
            else -> "auto"
        }

        fun normalizeAccountInput(input: SavedAccount): SavedAccount {
            var cleanUser = input.username.trim()
            var cleanServer = input.server.trim()
                .removePrefix("sip:")
                .removePrefix("sips:")
                .removePrefix("SIP:")
                .removePrefix("SIPS:")
                .substringBefore(';')
                .substringBefore('?')
                .substringBefore('/')
                .trim()
            var cleanPort = if (input.port in 1..65535) input.port else 5060

            if (cleanUser.contains('@') && cleanServer.isEmpty()) {
                cleanServer = cleanUser.substringAfter('@').trim()
                cleanUser = cleanUser.substringBefore('@').trim()
            }
            if (cleanServer.count { it == ':' } == 1 && !cleanServer.startsWith('[')) {
                val hostPart = cleanServer.substringBefore(':').trim()
                val portPart = cleanServer.substringAfter(':').trim().toIntOrNull()
                if (hostPart.isNotEmpty() && portPart != null && portPart in 1..65535) {
                    cleanServer = hostPart
                    if (input.port == 5060 || input.port <= 0) {
                        cleanPort = portPart
                    }
                }
            }
            val cleanTransport = if (input.transport.equals("tcp", ignoreCase = true)) "tcp" else "udp"
            return input.copy(
                label = input.label.trim(),
                username = cleanUser,
                server = cleanServer,
                port = cleanPort,
                transport = cleanTransport,
                displayName = input.displayName.trim(),
                codecPreference = normalizeCodec(input.codecPreference),
                stunServer = input.stunServer.trim(),
            )
        }

        fun computeT9Digits(text: String): String = buildString(text.length) {
            for (ch in text.lowercase()) {
                when (ch) {
                    in '0'..'9' -> append(ch)
                    'a', 'b', 'c' -> append('2')
                    'd', 'e', 'f' -> append('3')
                    'g', 'h', 'i' -> append('4')
                    'j', 'k', 'l' -> append('5')
                    'm', 'n', 'o' -> append('6')
                    'p', 'q', 'r', 's' -> append('7')
                    't', 'u', 'v' -> append('8')
                    'w', 'x', 'y', 'z' -> append('9')
                }
            }
        }
    }
}

private fun SipAccount.toModel(credentialCipher: CredentialCipher): SavedAccount = SavedAccount(
    id = id,
    label = label,
    username = username,
    password = credentialCipher.decrypt(password),
    server = server,
    port = port.toInt(),
    transport = transport,
    displayName = display_name,
    codecPreference = codec_preference,
    stunServer = stun_server,
    echoCancellation = echo_cancellation != 0L,
    createdAt = created_at,
)

private fun CallHistory.toModel(): CallHistoryEntry = CallHistoryEntry(
    id = id,
    number = number,
    displayName = display_name,
    direction = direction.toInt(),
    startedAt = started_at,
    durationSec = duration_sec,
    recordingPath = recording_path,
    accountId = account_id,
)

private fun Contact.toModel(): ContactEntry = ContactEntry(
    id = id,
    displayName = display_name,
    number = number,
    t9Digits = t9_digits,
    source = source,
    updatedAt = updated_at,
)

private fun CallRecording.toModel(): RecordingEntry = RecordingEntry(
    id = id,
    callHistoryId = call_history_id,
    number = number,
    displayName = display_name,
    direction = direction.toInt(),
    startedAt = started_at,
    durationSec = duration_sec,
    filePath = file_path,
    sizeBytes = size_bytes,
)
