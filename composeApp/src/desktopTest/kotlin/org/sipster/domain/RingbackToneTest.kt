package org.sipster.domain

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RingbackToneTest {

    @Test
    fun producesDoubleBeepBoopBoopCadenceAndRepeats() {
        val sampleRate = 8_000
        val frame = ShortArray(160) // 20 ms

        // First "boop" (e.g. 100 ms..120 ms, sample 800)
        RingbackTone.fillFrame(frame, sampleOffset = 800L, sampleRate = sampleRate)
        assertTrue(frame.maxOf { abs(it.toInt()) } > 2_000, "First burst should be audible")

        // Gap between boops (e.g. 460 ms..480 ms, sample 3680)
        RingbackTone.fillFrame(frame, sampleOffset = 3_680L, sampleRate = sampleRate)
        assertEquals(0, frame.maxOf { abs(it.toInt()) }, "Gap between boops should be silent")

        // Second "boop" (e.g. 700 ms..720 ms, sample 5600)
        RingbackTone.fillFrame(frame, sampleOffset = 5_600L, sampleRate = sampleRate)
        assertTrue(frame.maxOf { abs(it.toInt()) } > 2_000, "Second burst should be audible")

        // Long pause (e.g. 1500 ms..1520 ms, sample 12000)
        RingbackTone.fillFrame(frame, sampleOffset = 12_000L, sampleRate = sampleRate)
        assertEquals(0, frame.maxOf { abs(it.toInt()) }, "Pause after double-beep should be silent")

        // Next cycle repeat (3100 ms..3120 ms, sample 24800)
        RingbackTone.fillFrame(frame, sampleOffset = 24_800L, sampleRate = sampleRate)
        assertTrue(frame.maxOf { abs(it.toInt()) } > 2_000, "Next cycle should repeat first burst")
    }
}
