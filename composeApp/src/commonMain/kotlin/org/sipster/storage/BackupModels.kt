package org.sipster.storage

enum class BackupFrequency(
    val label: String,
    val subtitle: String,
    val intervalHours: Long,
) {
    HOURLY("Hourly", "Every 1 hour", 1L),
    DAILY("Daily", "Once every 24 hours", 24L),
    WEEKLY("Weekly", "Once every 7 days", 24L * 7L),
    MONTHLY("Monthly", "Once every 30 days", 24L * 30L),
    ;

    companion object {
        fun fromNameOrDefault(raw: String?): BackupFrequency =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DAILY
    }
}

data class BackupSettings(
    val autoBackupEnabled: Boolean = false,
    val frequency: BackupFrequency = BackupFrequency.DAILY,
    val encryptBackups: Boolean = false,
    val passphrase: String = "",
    val folderUri: String = "",
    val folderLabel: String = "",
    val lastBackupAtMs: Long = 0L,
    val lastBackupStatus: String = "",
    val lastBackupHash: String = "",
)

data class FolderBackupResult(
    val success: Boolean,
    val fileName: String = "",
    val skippedNoChanges: Boolean = false,
    val needsFolderPermission: Boolean = false,
    val contentHash: String = "",
    val errorMessage: String? = null,
) {
    fun humanSummary(): String = when {
        !success -> errorMessage ?: "Backup failed"
        skippedNoChanges -> "Already up to date — no changes"
        else -> "Saved $fileName"
    }
}

/**
 * Passphrase-based portable backup encryption (PBKDF2-HMAC-SHA256 + AES-256-GCM)
 * so encrypted config backups can be restored across devices and platforms.
 */
expect object BackupCrypto {
    fun isEncryptedBackup(rawPayload: String): Boolean
    fun encrypt(plainJson: String, passphrase: String): String
    fun decrypt(rawPayload: String, passphrase: String): String
    fun sha256Hex(text: String): String
}
