package org.sipster.domain

import org.sipster.storage.CallDirection

/**
 * Snapshot of a single concurrent SIP call leg participating in multi-call or conference control.
 */
data class CallLegInfo(
    val callId: Int,
    val remoteUri: String,
    val remoteDisplayName: String = "",
    val phase: SipCallPhase = SipCallPhase.IDLE,
    val direction: Int = CallDirection.OUTGOING,
    val isOnHold: Boolean = false,
    val isMuted: Boolean = false,
    val inConference: Boolean = false,
    val canSplit: Boolean = false,
    val canDrop: Boolean = true,
)

/**
 * Resolved UI and action-availability state for concurrent calls, hold/swap, call waiting,
 * and local audio-mixed conferencing.
 */
data class ConferenceUiState(
    val legs: List<CallLegInfo> = emptyList(),
    val primaryLeg: CallLegInfo? = null,
    val secondaryHeldLeg: CallLegInfo? = null,
    val callWaitingLeg: CallLegInfo? = null,
    val conferenceParticipants: List<CallLegInfo> = emptyList(),
    val isInConference: Boolean = false,
    val isConferenceOnHold: Boolean = false,
    val canAddCall: Boolean = false,
    val canMerge: Boolean = false,
    val canSwap: Boolean = false,
    val canManageParticipants: Boolean = false,
    val conferenceSplitSupported: Boolean = false,
    val conferenceDropSupported: Boolean = false,
)

/**
 * Pure, JVM-testable rules for resolving multi-call, hold/swap, call-waiting, and conference
 * presentation states.
 */
object CallConferencePolicy {

    const val MAX_SIP_CALLS = 5

    fun isLegLive(leg: CallLegInfo): Boolean = leg.phase != SipCallPhase.IDLE

    fun isIncomingRingingLeg(leg: CallLegInfo): Boolean =
        leg.direction == CallDirection.INCOMING &&
            (leg.phase == SipCallPhase.INCOMING || leg.phase == SipCallPhase.RINGING)

    fun isLegConfirmed(leg: CallLegInfo): Boolean =
        leg.phase == SipCallPhase.ACTIVE || leg.phase == SipCallPhase.HOLD

    fun buildSipConferenceState(
        legs: List<CallLegInfo>,
        focusCallId: Int?,
        conferenceCallIds: Set<Int>,
    ): ConferenceUiState {
        val liveLegs = legs.filter(::isLegLive)
        if (liveLegs.isEmpty()) return ConferenceUiState()

        val waitingCandidates = liveLegs.filter(::isIncomingRingingLeg)
        val hasEstablishedOrOutgoing = liveLegs.any { !isIncomingRingingLeg(it) }
        val callWaitingLeg = if (hasEstablishedOrOutgoing) {
            waitingCandidates.lastOrNull()
        } else {
            null
        }

        val nonWaitingLegs = liveLegs.filter { it.callId != callWaitingLeg?.callId }
        val normalizedLegs = nonWaitingLegs.map { leg ->
            val inConf = leg.callId in conferenceCallIds && conferenceCallIds.count { id ->
                nonWaitingLegs.any { it.callId == id }
            } >= 2
            leg.copy(
                inConference = inConf,
                canSplit = inConf,
                canDrop = true,
            )
        }

        val confParticipants = normalizedLegs.filter { it.inConference }
        val isInConference = confParticipants.size >= 2

        val primaryLeg = when {
            focusCallId != null && normalizedLegs.any { it.callId == focusCallId } ->
                normalizedLegs.first { it.callId == focusCallId }
            else ->
                normalizedLegs.firstOrNull { !it.isOnHold && it.phase == SipCallPhase.ACTIVE }
                    ?: normalizedLegs.firstOrNull { !it.isOnHold }
                    ?: normalizedLegs.firstOrNull()
        }

        val secondaryHeldLeg = when {
            isInConference && primaryLeg != null && !primaryLeg.inConference ->
                confParticipants.firstOrNull()
            else -> {
                val otherNonConf = normalizedLegs.filter {
                    it.callId != primaryLeg?.callId && !it.inConference
                }
                otherNonConf.firstOrNull { it.isOnHold } ?: otherNonConf.firstOrNull()
            }
        }

        val isConferenceOnHold = isInConference && confParticipants.all { it.isOnHold }
        val anyConfirmed = normalizedLegs.any(::isLegConfirmed)
        val canAddCall = anyConfirmed && liveLegs.size < MAX_SIP_CALLS && callWaitingLeg == null

        val hasNonConfConfirmed = normalizedLegs.any { !it.inConference && isLegConfirmed(it) }
        val canMerge = if (isInConference) {
            hasNonConfConfirmed && normalizedLegs.any { !it.inConference }
        } else {
            normalizedLegs.count(::isLegConfirmed) >= 2
        }

        val canSwap = secondaryHeldLeg != null && primaryLeg != null &&
            (!isInConference || !primaryLeg.inConference) &&
            (isLegConfirmed(primaryLeg) || isLegConfirmed(secondaryHeldLeg))

        val allAnnotatedLegs = buildList {
            addAll(normalizedLegs)
            if (callWaitingLeg != null) {
                add(callWaitingLeg.copy(inConference = false, canSplit = false, canDrop = true))
            }
        }

        return ConferenceUiState(
            legs = allAnnotatedLegs,
            primaryLeg = primaryLeg,
            secondaryHeldLeg = secondaryHeldLeg,
            callWaitingLeg = callWaitingLeg,
            conferenceParticipants = confParticipants,
            isInConference = isInConference,
            isConferenceOnHold = isConferenceOnHold,
            canAddCall = canAddCall,
            canMerge = canMerge,
            canSwap = canSwap,
            canManageParticipants = isInConference,
            conferenceSplitSupported = true,
            conferenceDropSupported = true,
        )
    }

    /**
     * Returns updated legs where [targetCallId] becomes the active (unheld) leg and all other
     * confirmed legs are placed on hold.
     */
    fun swapToLeg(legs: List<CallLegInfo>, targetCallId: Int): List<CallLegInfo> =
        legs.map { leg ->
            when {
                leg.callId == targetCallId -> leg.copy(
                    isOnHold = false,
                    phase = if (leg.phase == SipCallPhase.HOLD) SipCallPhase.ACTIVE else leg.phase,
                )
                isLegConfirmed(leg) -> leg.copy(
                    isOnHold = true,
                    phase = SipCallPhase.HOLD,
                )
                else -> leg
            }
        }

    fun formatConferenceTitle(participants: List<CallLegInfo>): String {
        val count = participants.size
        return if (count >= 2) "Conference ($count)" else "Conference Call"
    }

    fun formatParticipantNamesSummary(participants: List<CallLegInfo>): String {
        val names = participants.map { leg ->
            leg.remoteDisplayName.ifBlank {
                leg.remoteUri.removePrefix("sip:").removePrefix("sips:").substringBefore("@")
            }.ifBlank { "Participant" }
        }
        return when {
            names.isEmpty() -> ""
            names.size <= 2 -> names.joinToString(", ")
            else -> "${names[0]}, ${names[1]} +${names.size - 2}"
        }
    }
}
