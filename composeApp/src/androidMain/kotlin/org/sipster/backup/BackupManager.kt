package org.sipster.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import org.sipster.storage.BackupCrypto
import org.sipster.storage.FolderBackupResult

/**
 * Local folder backup & restore engine backed by Android Storage Access Framework (SAF).
 * Writes `sipster-config.json` (plain) or `sipster-config.enc.json` (AES-256-GCM encrypted)
 * into a user-selected folder and skips redundant writes when the SHA-256 hash is unchanged.
 */
object BackupManager {

    const val FILE_PLAIN = "sipster-config.json"
    const val FILE_ENCRYPTED = "sipster-config.enc.json"

    fun resolveFolderLabel(context: Context, treeUri: Uri): String {
        val docName = runCatching {
            DocumentFile.fromTreeUri(context, treeUri)?.name?.takeIf { it.isNotBlank() }
        }.getOrNull()
        if (docName != null) return docName
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: treeUri.lastPathSegment.orEmpty()
        return docId.substringAfterLast(':').ifBlank { docId }.ifBlank { "Selected folder" }
    }

    fun hasFolderAccess(context: Context, treeUriString: String): Boolean {
        if (treeUriString.isBlank()) return false
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        val hasPersisted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPersisted) return false
        val folder = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull() ?: return false
        return folder.exists() && folder.canWrite()
    }

    fun backupToTreeUri(
        context: Context,
        treeUri: Uri,
        plainJson: String,
        encrypt: Boolean,
        passphrase: String,
        previousHash: String,
    ): FolderBackupResult {
        return try {
            val folder = DocumentFile.fromTreeUri(context, treeUri)
                ?: return FolderBackupResult(
                    success = false,
                    needsFolderPermission = true,
                    errorMessage = "Selected backup folder is no longer accessible",
                )
            if (!folder.exists() || !folder.canWrite()) {
                return FolderBackupResult(
                    success = false,
                    needsFolderPermission = true,
                    errorMessage = "Folder write permission is required",
                )
            }

            val shouldEncrypt = encrypt && passphrase.isNotBlank()
            val targetName = if (shouldEncrypt) FILE_ENCRYPTED else FILE_PLAIN
            val contentHash = BackupCrypto.sha256Hex("${if (shouldEncrypt) "enc:" else "plain:"}$plainJson")

            val existingTarget = folder.findFile(targetName)
            if (existingTarget != null && previousHash.isNotEmpty() && contentHash == previousHash) {
                return FolderBackupResult(
                    success = true,
                    fileName = targetName,
                    skippedNoChanges = true,
                    contentHash = contentHash,
                )
            }

            val payload = if (shouldEncrypt) {
                BackupCrypto.encrypt(plainJson, passphrase)
            } else {
                plainJson
            }
            val bytes = payload.toByteArray(Charsets.UTF_8)

            val docFile = existingTarget
                ?: folder.createFile("application/json", targetName)
                ?: return FolderBackupResult(
                    success = false,
                    errorMessage = "Unable to create $targetName in selected folder",
                )

            context.contentResolver.openOutputStream(docFile.uri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return FolderBackupResult(
                success = false,
                errorMessage = "Unable to open output stream for $targetName",
            )

            FolderBackupResult(
                success = true,
                fileName = targetName,
                contentHash = contentHash,
            )
        } catch (err: SecurityException) {
            FolderBackupResult(
                success = false,
                needsFolderPermission = true,
                errorMessage = err.message ?: "Storage permission required",
            )
        } catch (err: Exception) {
            FolderBackupResult(
                success = false,
                errorMessage = err.message ?: "Backup failed",
            )
        }
    }

    /**
     * Reads the newest recognized SIPster backup file (`sipster-config.enc.json` or
     * `sipster-config.json`) from the user-selected SAF folder.
     */
    fun readLatestBackupFromTreeUri(context: Context, treeUri: Uri): Result<String> = runCatching {
        val folder = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("Unable to open selected backup folder")
        if (!folder.exists() || !folder.canRead()) {
            error("Read permission required for backup folder")
        }
        val candidates = listOfNotNull(
            folder.findFile(FILE_ENCRYPTED),
            folder.findFile(FILE_PLAIN),
        ).filter { it.isFile }
        val chosen = candidates.maxByOrNull { it.lastModified() }
            ?: error("No SIPster backup file found in selected folder")

        context.contentResolver.openInputStream(chosen.uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
        } ?: error("Unable to read ${chosen.name}")
    }
}
