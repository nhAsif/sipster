package org.sipster.domain

import org.sipster.storage.CallDirection
import org.sipster.storage.RecordingEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordingFileNamesTest {

    @Test
    fun buildsFilenameWithLineNameAndPhoneNumber() {
        val name = RecordingFileNames.buildFileName(
            timestamp = "20261230_141543",
            isIncoming = false,
            lineName = "AmarIP Office",
            phoneNumber = "+880 1712-345678",
            contactName = "John Doe",
        )
        assertEquals("20261230_141543_out_AmarIP_Office_+8801712-345678_John_Doe.wav", name)
    }

    @Test
    fun omitsDuplicateContactAndHandlesBlankLineName() {
        val name = RecordingFileNames.buildFileName(
            timestamp = "20261230_141543",
            isIncoming = true,
            lineName = "",
            phoneNumber = "1001",
            contactName = "1001",
        )
        assertEquals("20261230_141543_in_1001.wav", name)
    }

    @Test
    fun extractsDisplayFilenameAndFormatsFileSize() {
        val entry = RecordingEntry(
            id = 1L,
            callHistoryId = null,
            number = "+8801712345678",
            displayName = "John Doe",
            direction = CallDirection.OUTGOING,
            startedAt = 1000L,
            durationSec = 45L,
            filePath = "/data/user/0/org.sipster/files/recordings/20261230_141543_out_Main_+8801712345678.wav",
            sizeBytes = 1_572_864L,
        )
        assertEquals("20261230_141543_out_Main_+8801712345678.wav", RecordingFileNames.displayFileName(entry))
        assertEquals("1.5 MB", RecordingFileNames.formatFileSize(entry.sizeBytes))
        assertTrue(RecordingFileNames.formatFileSize(2048L).endsWith("KB"))
    }
}
