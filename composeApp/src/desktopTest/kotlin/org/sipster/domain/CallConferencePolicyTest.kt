package org.sipster.domain

import org.sipster.storage.CallDirection
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CallConferencePolicyTest {

    @Test
    fun buildConferenceStateSupportsHoldSwapAndMerge() {
        val leg1 = CallLegInfo(1, "sip:1001@example.com", "Alice", SipCallPhase.ACTIVE, CallDirection.OUTGOING)
        val leg2 = CallLegInfo(2, "sip:1002@example.com", "Bob", SipCallPhase.HOLD, CallDirection.OUTGOING, isOnHold = true)

        val state = CallConferencePolicy.buildSipConferenceState(
            legs = listOf(leg1, leg2),
            focusCallId = 1,
            conferenceCallIds = emptySet(),
        )
        assertEquals(1, state.primaryLeg?.callId)
        assertEquals(2, state.secondaryHeldLeg?.callId)
        assertTrue(state.canSwap)
        assertTrue(state.canMerge)
        assertTrue(state.canAddCall)
        assertFalse(state.isInConference)

        val swapped = CallConferencePolicy.swapToLeg(listOf(leg1, leg2), targetCallId = 2)
        assertEquals(SipCallPhase.HOLD, swapped.first { it.callId == 1 }.phase)
        assertTrue(swapped.first { it.callId == 1 }.isOnHold)
        assertEquals(SipCallPhase.ACTIVE, swapped.first { it.callId == 2 }.phase)
        assertFalse(swapped.first { it.callId == 2 }.isOnHold)
    }

    @Test
    fun buildConferenceStateHandlesMergedConferenceAndCallWaiting() {
        val leg1 = CallLegInfo(1, "sip:1001@example.com", "Alice", SipCallPhase.ACTIVE)
        val leg2 = CallLegInfo(2, "sip:1002@example.com", "Bob", SipCallPhase.ACTIVE)
        val waiting = CallLegInfo(3, "sip:1003@example.com", "Charlie", SipCallPhase.INCOMING, CallDirection.INCOMING)

        val state = CallConferencePolicy.buildSipConferenceState(
            legs = listOf(leg1, leg2, waiting),
            focusCallId = 1,
            conferenceCallIds = setOf(1, 2),
        )
        assertTrue(state.isInConference)
        assertEquals(2, state.conferenceParticipants.size)
        assertNotNull(state.callWaitingLeg)
        assertEquals(3, state.callWaitingLeg?.callId)
        assertEquals("Conference (2)", CallConferencePolicy.formatConferenceTitle(state.conferenceParticipants))
        assertEquals("Alice, Bob", CallConferencePolicy.formatParticipantNamesSummary(state.conferenceParticipants))
    }

    @Test
    fun localConferenceMixerSaturatesAndExcludesCaller() {
        val a = shortArrayOf(20_000, -20_000, 1_000)
        val b = shortArrayOf(20_000, -20_000, 2_000)
        val mixed = LocalConferenceMixer.mixPcm16(listOf(a, b), frameSize = 3)
        assertContentEquals(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE, 3_000), mixed)

        val c = shortArrayOf(100, 200, 300)
        val forA = LocalConferenceMixer.mixExcluding(
            streamsByCallId = mapOf(1 to a, 2 to b, 3 to c),
            excludeCallId = 1,
            frameSize = 3,
        )
        assertContentEquals(shortArrayOf(20_100, -19_800, 2_300), forA)
    }
}
