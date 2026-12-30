package org.sipster.backup

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.sipster.platform.SipRuntime

/**
 * WorkManager worker executing scheduled or immediate local folder backups via Android SAF.
 */
class BackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val runtime = SipRuntime.getOrInit(applicationContext)
        val settings = runtime.storage.getBackupSettings()

        if (settings.folderUri.isBlank()) {
            return Result.success()
        }

        val treeUri = runCatching { Uri.parse(settings.folderUri) }.getOrNull()
            ?: return Result.failure()

        val plainJson = runtime.storage.exportBackupJson()
        val result = BackupManager.backupToTreeUri(
            context = applicationContext,
            treeUri = treeUri,
            plainJson = plainJson,
            encrypt = settings.encryptBackups,
            passphrase = settings.passphrase,
            previousHash = settings.lastBackupHash,
        )

        val now = System.currentTimeMillis()
        return if (result.success) {
            runtime.storage.recordBackupStatus(
                timestampMs = now,
                status = result.humanSummary(),
                contentHash = result.contentHash,
            )
            Result.success()
        } else {
            runtime.storage.recordBackupStatus(
                timestampMs = now,
                status = "Backup failed: ${result.errorMessage ?: "Unknown error"}",
            )
            if (result.needsFolderPermission) Result.failure() else Result.retry()
        }
    }
}
