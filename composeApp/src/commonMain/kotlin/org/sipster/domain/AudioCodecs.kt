package org.sipster.domain

/**
 * Supported audio codec descriptors and preference mappings for SIPster.
 *
 * Includes HD wideband codecs (Opus, G.722), universal telephony fallbacks (G.711 PCMA/PCMU),
 * and low-bandwidth codecs (G.729, GSM).
 */
enum class AudioCodecId(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val clockRateHz: Int,
    val bandwidthKbps: String,
    val description: String,
    val isWideband: Boolean = false,
    val isUniversalFallback: Boolean = false,
    val estimatedMos: Float = 4.0f,
    val nativeBridgeSupported: Boolean = false,
) {
    OPUS(
        key = "opus_first",
        displayName = "Opus",
        shortLabel = "Opus",
        clockRateHz = 48_000,
        bandwidthKbps = "16–40 kbps",
        description = "Adaptive wideband audio · Best quality on modern networks",
        isWideband = true,
        isUniversalFallback = false,
        estimatedMos = 4.5f,
        nativeBridgeSupported = true,
    ),
    G722(
        key = "g722_first",
        displayName = "G.722",
        shortLabel = "G.722",
        clockRateHz = 16_000,
        bandwidthKbps = "64 kbps",
        description = "HD wideband (16 kHz) · Clear voice when provider supports it",
        isWideband = true,
        isUniversalFallback = false,
        estimatedMos = 4.2f,
        nativeBridgeSupported = false,
    ),
    PCMA(
        key = "pcma_only",
        displayName = "G.711A (PCMA)",
        shortLabel = "PCMA",
        clockRateHz = 8_000,
        bandwidthKbps = "64 kbps",
        description = "Standard A-Law · Asia, Europe & global carrier default",
        isWideband = false,
        isUniversalFallback = true,
        estimatedMos = 4.1f,
        nativeBridgeSupported = true,
    ),
    PCMU(
        key = "pcmu_first",
        displayName = "G.711U (PCMU)",
        shortLabel = "PCMU",
        clockRateHz = 8_000,
        bandwidthKbps = "64 kbps",
        description = "Standard μ-Law · North America & universal fallback",
        isWideband = false,
        isUniversalFallback = true,
        estimatedMos = 4.1f,
        nativeBridgeSupported = true,
    ),
    G729(
        key = "g729_first",
        displayName = "G.729",
        shortLabel = "G.729",
        clockRateHz = 8_000,
        bandwidthKbps = "8 kbps",
        description = "Low bandwidth · Ideal for mobile data and constrained links",
        isWideband = false,
        isUniversalFallback = true,
        estimatedMos = 3.8f,
        nativeBridgeSupported = false,
    ),
    GSM(
        key = "gsm_first",
        displayName = "GSM",
        shortLabel = "GSM",
        clockRateHz = 8_000,
        bandwidthKbps = "13 kbps",
        description = "Lightweight fallback · Compact legacy mobile codec",
        isWideband = false,
        isUniversalFallback = false,
        estimatedMos = 3.5f,
        nativeBridgeSupported = false,
    ),
}

enum class CodecPreset(
    val title: String,
    val subtitle: String,
    val preferenceKey: String,
    val codecs: Set<AudioCodecId>,
) {
    AUTO(
        title = "Auto",
        subtitle = "Automatic negotiation (Opus → G.722 → G.711)",
        preferenceKey = "auto",
        codecs = setOf(AudioCodecId.OPUS, AudioCodecId.G722, AudioCodecId.PCMA, AudioCodecId.PCMU),
    ),
    HD_VOICE(
        title = "HD Voice",
        subtitle = "Prioritize wideband clarity (G.722 / Opus)",
        preferenceKey = "g722_first",
        codecs = setOf(AudioCodecId.G722, AudioCodecId.OPUS, AudioCodecId.PCMA, AudioCodecId.PCMU),
    ),
    COMPATIBILITY(
        title = "Standard",
        subtitle = "Maximum compatibility (G.711 PCMA / PCMU)",
        preferenceKey = "pcmu_first",
        codecs = setOf(AudioCodecId.PCMA, AudioCodecId.PCMU, AudioCodecId.G729),
    ),
    LOW_BANDWIDTH(
        title = "Low Data",
        subtitle = "Save mobile data (G.729 / GSM)",
        preferenceKey = "g729_first",
        codecs = setOf(AudioCodecId.G729, AudioCodecId.GSM, AudioCodecId.PCMA),
    ),
}

object AudioCodecs {
    val UNIVERSAL_FALLBACK_CODECS: Set<AudioCodecId> =
        AudioCodecId.entries.filter { it.isUniversalFallback }.toSet()

    val dialogOptions: List<Pair<String, String>> = listOf(
        "auto" to "Automatic (Opus → G.722 → G.711)",
        "opus_first" to "Opus wideband first",
        "g722_first" to "G.722 HD wideband first",
        "g729_first" to "G.729 low bandwidth first",
        "gsm_first" to "GSM lightweight first",
        "pcmu_first" to "G.711 PCMU first",
        "pcma_only" to "G.711 PCMA only",
        "pcmu_only" to "G.711 PCMU only",
    )

    fun displayLabel(codecPreference: String): String = when (codecPreference.lowercase()) {
        "opus_first" -> "Opus first"
        "g722_first", "g722_only", "g722" -> "G.722 HD"
        "g729_first", "g729_only", "g729" -> "G.729"
        "gsm_first", "gsm_only", "gsm" -> "GSM"
        "pcmu_first" -> "PCMU first"
        "pcma_only", "pcma" -> "PCMA only"
        "pcmu_only", "pcmu" -> "PCMU only"
        else -> "Automatic"
    }

    fun fromPreferenceKey(codecPreference: String): AudioCodecId? = when (codecPreference.lowercase()) {
        "opus_first", "opus" -> AudioCodecId.OPUS
        "g722_first", "g722_only", "g722" -> AudioCodecId.G722
        "pcma_only", "pcma_first", "pcma" -> AudioCodecId.PCMA
        "pcmu_first", "pcmu_only", "pcmu" -> AudioCodecId.PCMU
        "g729_first", "g729_only", "g729" -> AudioCodecId.G729
        "gsm_first", "gsm_only", "gsm" -> AudioCodecId.GSM
        else -> null
    }

    fun hasUniversalFallback(enabled: Set<AudioCodecId>): Boolean =
        enabled.any { it.isUniversalFallback }

    fun presetForPreference(codecPreference: String): CodecPreset? =
        CodecPreset.entries.firstOrNull { it.preferenceKey.equals(codecPreference, ignoreCase = true) }

    fun isKnownPreference(codecPreference: String): Boolean {
        val normalized = codecPreference.lowercase()
        return normalized == "auto" ||
            normalized == "pcmu_only" ||
            normalized == "pcma_first" ||
            normalized == "g722_only" ||
            normalized == "g729_only" ||
            normalized == "gsm_only" ||
            dialogOptions.any { it.first == normalized }
    }
}
