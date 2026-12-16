package org.sipster.domain

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates an 8 kHz (or arbitrary rate) dual-tone telephony ringback ("boop-boop") PCM16 signal:
 * 400 Hz + 450 Hz with a 0.4 s ON, 0.2 s OFF, 0.4 s ON, 2.0 s OFF cadence and 10 ms fade edges.
 */
object RingbackTone {
    private const val FREQ_LOW_HZ = 400.0
    private const val FREQ_HIGH_HZ = 450.0
    private const val TONE_AMPLITUDE = 6_500.0

    private const val CYCLE_MS = 3_000
    private const val FIRST_BURST_END_MS = 400
    private const val SECOND_BURST_START_MS = 600
    private const val SECOND_BURST_END_MS = 1_000
    private const val FADE_MS = 10

    fun fillFrame(out: ShortArray, sampleOffset: Long, sampleRate: Int = 8_000) {
        if (out.isEmpty() || sampleRate <= 0) return
        val cycleSamples = (CYCLE_MS.toLong() * sampleRate) / 1_000L
        val firstEnd = (FIRST_BURST_END_MS.toLong() * sampleRate) / 1_000L
        val secondStart = (SECOND_BURST_START_MS.toLong() * sampleRate) / 1_000L
        val secondEnd = (SECOND_BURST_END_MS.toLong() * sampleRate) / 1_000L
        val fadeSamples = ((FADE_MS.toLong() * sampleRate) / 1_000L).coerceAtLeast(1L)

        for (i in out.indices) {
            val globalSample = sampleOffset + i
            val posInCycle = ((globalSample % cycleSamples) + cycleSamples) % cycleSamples
            val envelope = when {
                posInCycle < firstEnd -> burstEnvelope(posInCycle, firstEnd, fadeSamples)
                posInCycle in secondStart until secondEnd ->
                    burstEnvelope(posInCycle - secondStart, secondEnd - secondStart, fadeSamples)
                else -> 0.0
            }
            if (envelope <= 0.0) {
                out[i] = 0
            } else {
                val t = globalSample.toDouble() / sampleRate.toDouble()
                val sample = (sin(2.0 * PI * FREQ_LOW_HZ * t) + sin(2.0 * PI * FREQ_HIGH_HZ * t)) *
                    TONE_AMPLITUDE * envelope
                out[i] = sample.roundToInt().coerceIn(-32_768, 32_767).toShort()
            }
        }
    }

    private fun burstEnvelope(posInBurst: Long, burstLength: Long, fadeSamples: Long): Double {
        val fadeIn = if (posInBurst < fadeSamples) posInBurst.toDouble() / fadeSamples.toDouble() else 1.0
        val remaining = burstLength - 1L - posInBurst
        val fadeOut = if (remaining < fadeSamples) remaining.toDouble() / fadeSamples.toDouble() else 1.0
        return minOf(fadeIn, fadeOut).coerceIn(0.0, 1.0)
    }
}
