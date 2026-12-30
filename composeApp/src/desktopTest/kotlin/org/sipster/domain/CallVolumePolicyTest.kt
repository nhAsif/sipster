package org.sipster.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CallVolumePolicyTest {

    @Test
    fun recognizesHardwareVolumeKeys() {
        assertTrue(CallVolumePolicy.isVolumeKey(CallVolumePolicy.KEYCODE_VOLUME_UP))
        assertTrue(CallVolumePolicy.isVolumeKey(CallVolumePolicy.KEYCODE_VOLUME_DOWN))
        assertTrue(CallVolumePolicy.isVolumeKey(CallVolumePolicy.KEYCODE_VOLUME_MUTE))
        assertFalse(CallVolumePolicy.isVolumeKey(4)) // KEYCODE_BACK
    }

    @Test
    fun silencesIncomingRingingWithoutAlteringVolume() {
        assertTrue(CallVolumePolicy.shouldSilenceRingerOnVolumeKey(SipCallPhase.INCOMING))
        assertTrue(
            CallVolumePolicy.shouldSilenceRingerOnVolumeKey(
                phase = SipCallPhase.IDLE,
                isRingerPlaying = true,
            ),
        )
        assertFalse(
            CallVolumePolicy.shouldSilenceRingerOnVolumeKey(
                phase = SipCallPhase.INCOMING,
                isIncomingSilenced = true,
            ),
        )
        assertFalse(CallVolumePolicy.shouldSilenceRingerOnVolumeKey(SipCallPhase.ACTIVE))
        assertFalse(CallVolumePolicy.shouldSilenceRingerOnVolumeKey(SipCallPhase.IDLE))
    }

    @Test
    fun resolvesVolumeControlStreamByCallPhase() {
        assertEquals(CallVolumePolicy.STREAM_MUSIC, CallVolumePolicy.resolveVolumeControlStream(SipCallPhase.IDLE))
        assertEquals(CallVolumePolicy.STREAM_RING, CallVolumePolicy.resolveVolumeControlStream(SipCallPhase.INCOMING))
        assertEquals(CallVolumePolicy.STREAM_VOICE_CALL, CallVolumePolicy.resolveVolumeControlStream(SipCallPhase.ACTIVE))
        assertEquals(
            CallVolumePolicy.USE_DEFAULT_STREAM_TYPE,
            CallVolumePolicy.resolveVolumeControlStream(SipCallPhase.ACTIVE, isBluetoothOn = true, sdkInt = 30),
        )
        assertEquals(
            CallVolumePolicy.STREAM_VOICE_CALL,
            CallVolumePolicy.resolveVolumeControlStream(SipCallPhase.ACTIVE, isBluetoothOn = true, sdkInt = 31),
        )
    }

    @Test
    fun detectsSilenceBroadcasts() {
        assertTrue(
            CallVolumePolicy.shouldSilenceOnSystemBroadcast(
                action = CallVolumePolicy.ACTION_VOLUME_CHANGED,
                streamType = CallVolumePolicy.STREAM_RING,
            ),
        )
        assertTrue(
            CallVolumePolicy.shouldSilenceOnSystemBroadcast(
                action = CallVolumePolicy.ACTION_RINGER_MODE_CHANGED,
                newRingerMode = 1,
                initialRingerMode = 2,
            ),
        )
        assertFalse(
            CallVolumePolicy.shouldSilenceOnSystemBroadcast(
                action = CallVolumePolicy.ACTION_RINGER_MODE_CHANGED,
                newRingerMode = 2,
                initialRingerMode = 2,
            ),
        )
    }
}
