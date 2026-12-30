package org.sipster.domain

/**
 * Pure PCM-16 local audio mixer for merging concurrent call legs into an on-device conference.
 * Uses saturating addition with optional per-leg exclusion so participants do not hear their
 * own audio echoed back.
 */
object LocalConferenceMixer {

    fun mixPcm16(streams: List<ShortArray>, frameSize: Int): ShortArray {
        val out = ShortArray(frameSize)
        if (streams.isEmpty() || frameSize <= 0) return out
        for (i in 0 until frameSize) {
            var acc = 0
            for (stream in streams) {
                if (i < stream.size) {
                    acc += stream[i].toInt()
                }
            }
            out[i] = acc.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    fun mixExcluding(
        streamsByCallId: Map<Int, ShortArray>,
        excludeCallId: Int,
        frameSize: Int,
    ): ShortArray {
        val included = ArrayList<ShortArray>(streamsByCallId.size)
        for ((callId, samples) in streamsByCallId) {
            if (callId != excludeCallId) {
                included.add(samples)
            }
        }
        return mixPcm16(included, frameSize)
    }
}
