package org.sipster.domain

/**
 * Pure, JVM-testable rules for mapping active call state and audio output route
 * to hardware volume stream control and volume-button ringer silencing without
 * altering the system ringtone volume.
 */
object CallVolumePolicy {

    // Mirrors android.view.KeyEvent constants so policy logic stays multiplatform-testable.
    const val KEYCODE_VOLUME_UP = 24
    const val KEYCODE_VOLUME_DOWN = 25
    const val KEYCODE_VOLUME_MUTE = 164

    // Mirrors android.media.AudioManager constants.
    const val STREAM_VOICE_CALL = 0
    const val STREAM_RING = 2
    const val STREAM_MUSIC = 3
    const val STREAM_NOTIFICATION = 5
    const val USE_DEFAULT_STREAM_TYPE = Int.MIN_VALUE

    const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    const val ACTION_RINGER_MODE_CHANGED = "android.media.RINGER_MODE_CHANGED"
    const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

    private val SILENCE_TRIGGER_STREAMS = setOf(
        STREAM_RING,
        STREAM_NOTIFICATION,
        STREAM_VOICE_CALL,
        STREAM_MUSIC,
    )

    fun isCallSessionLive(phase: SipCallPhase): Boolean =
        phase != SipCallPhase.IDLE

    fun isIncomingRinging(phase: SipCallPhase): Boolean =
        phase == SipCallPhase.INCOMING

    fun isVolumeKey(keyCode: Int): Boolean =
        keyCode == KEYCODE_VOLUME_UP ||
            keyCode == KEYCODE_VOLUME_DOWN ||
            keyCode == KEYCODE_VOLUME_MUTE

    fun shouldSilenceRingerOnVolumeKey(
        phase: SipCallPhase,
        isIncomingSilenced: Boolean = false,
        isRingerPlaying: Boolean = false,
    ): Boolean {
        if (isIncomingSilenced) return false
        return isIncomingRinging(phase) || isRingerPlaying
    }

    fun shouldSilenceOnSystemBroadcast(
        action: String?,
        streamType: Int = -1,
        newRingerMode: Int = -1,
        initialRingerMode: Int = -1,
    ): Boolean = when (action) {
        ACTION_VOLUME_CHANGED -> streamType in SILENCE_TRIGGER_STREAMS
        ACTION_RINGER_MODE_CHANGED -> newRingerMode >= 0 && newRingerMode != initialRingerMode
        else -> false
    }

    fun resolveVolumeControlStream(
        phase: SipCallPhase,
        isBluetoothOn: Boolean = false,
        sdkInt: Int = 34,
    ): Int {
        if (!isCallSessionLive(phase)) return STREAM_MUSIC
        if (isIncomingRinging(phase)) return STREAM_RING
        if (isBluetoothOn && sdkInt < 31) return USE_DEFAULT_STREAM_TYPE
        return STREAM_VOICE_CALL
    }
}
