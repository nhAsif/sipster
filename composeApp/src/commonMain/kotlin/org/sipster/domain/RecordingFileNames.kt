package org.sipster.domain

import org.sipster.storage.RecordingEntry

/**
 * Pure helper for building and formatting saved WAV recording filenames with
 * SIP line name and phone number context.
 */
object RecordingFileNames {

    private val unsafeChars = Regex("[^A-Za-z0-9_.-]+")
    private val phoneUnsafeChars = Regex("[^A-Za-z0-9_+-]")

    fun sanitizeToken(raw: String, maxLen: Int = 32): String =
        raw.trim()
            .replace(unsafeChars, "_")
            .trim('_')
            .take(maxLen)
            .trim('_')

    fun sanitizePhoneNumber(raw: String): String =
        raw.trim()
            .replace(phoneUnsafeChars, "")
            .ifBlank { "call" }

    fun buildFileName(
        timestamp: String,
        isIncoming: Boolean,
        lineName: String,
        phoneNumber: String,
        contactName: String = "",
    ): String {
        val dirTag = if (isIncoming) "in" else "out"
        val cleanLine = sanitizeToken(lineName, maxLen = 24)
        val cleanNumber = sanitizePhoneNumber(phoneNumber)
        val cleanContact = sanitizeToken(contactName, maxLen = 32)
            .takeIf { it.isNotBlank() && !it.equals(cleanNumber, ignoreCase = true) }

        return buildString {
            append(timestamp)
            append('_').append(dirTag)
            if (cleanLine.isNotBlank()) {
                append('_').append(cleanLine)
            }
            append('_').append(cleanNumber)
            if (cleanContact != null) {
                append('_').append(cleanContact)
            }
            append(".wav")
        }
    }

    fun displayFileName(entry: RecordingEntry): String {
        val normalized = entry.filePath.replace('\\', '/')
        val fileName = normalized.substringAfterLast('/')
        return fileName.ifBlank { "${entry.number}.wav" }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        return if (kb >= 1024.0) {
            val mb = kb / 1024.0
            val rounded = ((mb * 100.0).toInt()) / 100.0
            "$rounded MB"
        } else {
            "${kb.toLong().coerceAtLeast(1L)} KB"
        }
    }
}
