package org.sipster.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioCodecsTest {

    @Test
    fun includesExpandedCodecsAlongsideOpusAndG711() {
        val names = AudioCodecId.entries.toSet()
        assertTrue(AudioCodecId.OPUS in names)
        assertTrue(AudioCodecId.G722 in names)
        assertTrue(AudioCodecId.PCMA in names)
        assertTrue(AudioCodecId.PCMU in names)
        assertTrue(AudioCodecId.G729 in names)
        assertTrue(AudioCodecId.GSM in names)
        assertEquals(6, names.size)
    }

    @Test
    fun displayLabelsCoverAllCodecs() {
        assertEquals("Automatic", AudioCodecs.displayLabel("auto"))
        assertEquals("Opus first", AudioCodecs.displayLabel("opus_first"))
        assertEquals("G.722 HD", AudioCodecs.displayLabel("g722_first"))
        assertEquals("G.729", AudioCodecs.displayLabel("g729_first"))
        assertEquals("GSM", AudioCodecs.displayLabel("gsm_first"))
        assertEquals("PCMU first", AudioCodecs.displayLabel("pcmu_first"))
        assertEquals("PCMA only", AudioCodecs.displayLabel("pcma_only"))
        assertEquals("PCMU only", AudioCodecs.displayLabel("pcmu_only"))
    }

    @Test
    fun resolvesPreferenceKeysToCodecDescriptors() {
        assertEquals(AudioCodecId.OPUS, AudioCodecs.fromPreferenceKey("opus_first"))
        assertEquals(AudioCodecId.G722, AudioCodecs.fromPreferenceKey("g722_first"))
        assertEquals(AudioCodecId.G729, AudioCodecs.fromPreferenceKey("g729_first"))
        assertEquals(AudioCodecId.GSM, AudioCodecs.fromPreferenceKey("gsm_first"))
        assertEquals(AudioCodecId.PCMA, AudioCodecs.fromPreferenceKey("pcma_only"))
        assertEquals(AudioCodecId.PCMU, AudioCodecs.fromPreferenceKey("pcmu_first"))
        assertNull(AudioCodecs.fromPreferenceKey("auto"))
    }

    @Test
    fun detectsUniversalFallbackCodecs() {
        assertTrue(AudioCodecs.hasUniversalFallback(setOf(AudioCodecId.PCMA)))
        assertTrue(AudioCodecs.hasUniversalFallback(setOf(AudioCodecId.PCMU)))
        assertTrue(AudioCodecs.hasUniversalFallback(setOf(AudioCodecId.G729)))
        assertFalse(AudioCodecs.hasUniversalFallback(setOf(AudioCodecId.OPUS, AudioCodecId.G722)))
        assertFalse(AudioCodecs.hasUniversalFallback(setOf(AudioCodecId.GSM)))
    }

    @Test
    fun dialogOptionsExposeAllSixCodecs() {
        val keys = AudioCodecs.dialogOptions.map { it.first }.toSet()
        assertTrue("auto" in keys)
        assertTrue("opus_first" in keys)
        assertTrue("g722_first" in keys)
        assertTrue("g729_first" in keys)
        assertTrue("gsm_first" in keys)
        assertTrue("pcmu_first" in keys)
        assertTrue("pcma_only" in keys)
        assertTrue("pcmu_only" in keys)
        assertNotNull(AudioCodecs.presetForPreference("g722_first"))
        assertNotNull(AudioCodecs.presetForPreference("g729_first"))
    }
}
