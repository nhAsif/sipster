package org.sipster.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SipLoggerTest {

    @Test
    fun logsAppendClearAndCapAtMaxLines() {
        SipLogger.clear()
        SipLogger.log("SIP", "Registered")
        SipLogger.log("CDR", "Failed", isError = true)

        val entries = SipLogger.logs.value
        assertEquals(2, entries.size)
        assertTrue(entries[0].contains("[INFO] [SIP] Registered"))
        assertTrue(entries[1].contains("[ERROR] [CDR] Failed"))
        assertTrue(SipLogger.exportText().contains("Registered"))

        for (i in 0 until SipLogger.MAX_LINES + 50) {
            SipLogger.log("TEST", "line $i")
        }
        assertEquals(SipLogger.MAX_LINES, SipLogger.logs.value.size)
        assertTrue(SipLogger.logs.value.last().contains("line ${SipLogger.MAX_LINES + 49}"))

        SipLogger.clear()
        assertTrue(SipLogger.logs.value.isEmpty())
    }
}
