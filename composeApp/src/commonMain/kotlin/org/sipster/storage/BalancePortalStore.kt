package org.sipster.storage

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sipster.domain.CarrierBalanceParsers
import org.sipster.domain.CarrierPortalSnapshot
import org.sipster.domain.CarrierPortalType
import org.sipster.domain.MizuBalanceEngine
import org.sipster.domain.MizuBalanceSource
import org.sipster.domain.MizuParsedBalance
import org.sipster.domain.SimUssdOption
import org.sipster.domain.SipAccountBalanceCache
import org.sipster.domain.UssdBalanceParser
import org.sipster.domain.UssdBalanceResult

/**
 * Persistent store for the Unified Balance tab:
 * - Reorderable 2-column grid card order
 * - Header balance widget metric selections
 * - Opt-in Bangladeshi carrier portal snapshots
 * - Cached Mizu-parsed SIP account balances
 */
class BalancePortalStore(
    private val settings: Settings = Settings(),
    private val cipher: CredentialCipher = NoOpCredentialCipher,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _cardOrder = MutableStateFlow(loadStringList(KEY_CARD_ORDER))
    val cardOrder: StateFlow<List<String>> = _cardOrder.asStateFlow()

    private val _headerSelections = MutableStateFlow(loadStringList(KEY_HEADER_SELECTIONS).toSet())
    val headerSelections: StateFlow<Set<String>> = _headerSelections.asStateFlow()

    private val _headerCustomized = MutableStateFlow(settings.getBoolean(KEY_HEADER_CUSTOMIZED, false))
    val headerCustomized: StateFlow<Boolean> = _headerCustomized.asStateFlow()

    private val _carrierPortals = MutableStateFlow(loadCarrierPortals())
    val carrierPortals: StateFlow<List<CarrierPortalSnapshot>> = _carrierPortals.asStateFlow()

    private val _showUssdInStats = MutableStateFlow(settings.getBoolean(KEY_SHOW_USSD_IN_STATS, true))
    val showUssdInStats: StateFlow<Boolean> = _showUssdInStats.asStateFlow()

    private val _sipBalances = MutableStateFlow(loadSipBalances())
    val sipBalances: StateFlow<Map<String, SipAccountBalanceCache>> = _sipBalances.asStateFlow()

    fun setShowUssdInStats(enabled: Boolean) {
        _showUssdInStats.value = enabled
        settings[KEY_SHOW_USSD_IN_STATS] = enabled
    }

    fun saveCardOrder(order: List<String>) {
        val distinct = order.filter { it.isNotBlank() }.distinct()
        _cardOrder.value = distinct
        settings[KEY_CARD_ORDER] = json.encodeToString(distinct)
    }

    fun saveHeaderSelections(keys: Set<String>) {
        val sorted = keys.filter { it.isNotBlank() }.distinct().sorted()
        _headerSelections.value = sorted.toSet()
        _headerCustomized.value = true
        settings[KEY_HEADER_SELECTIONS] = json.encodeToString(sorted)
        settings[KEY_HEADER_CUSTOMIZED] = true
    }

    fun resetHeaderSelections() {
        _headerSelections.value = emptySet()
        _headerCustomized.value = false
        settings[KEY_HEADER_SELECTIONS] = "[]"
        settings[KEY_HEADER_CUSTOMIZED] = false
    }

    fun upsertCarrierPortal(snapshot: CarrierPortalSnapshot) {
        val current = _carrierPortals.value.toMutableList()
        val idx = current.indexOfFirst { it.id == snapshot.id }
        if (idx >= 0) {
            current[idx] = snapshot
        } else {
            current.add(snapshot)
        }
        persistCarrierPortals(current)
    }

    fun removeCarrierPortal(id: String) {
        val updated = _carrierPortals.value.filterNot { it.id == id }
        persistCarrierPortals(updated)
    }

    fun toggleCarrierPortalEnabled(id: String, enabled: Boolean) {
        val updated = _carrierPortals.value.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        persistCarrierPortals(updated)
    }

    fun markCarrierSessionExpired(id: String, expired: Boolean, errorMessage: String = "") {
        val updated = _carrierPortals.value.map {
            if (it.id == id) {
                it.copy(
                    requiresReauth = expired,
                    errorMessage = if (expired) errorMessage.ifBlank { "Session expired" } else "",
                )
            } else {
                it
            }
        }
        persistCarrierPortals(updated)
    }

    /**
     * Ensures each auto-detected SIM has a corresponding [CarrierPortalSnapshot] entry
     * with its detected name, carrier type, and primary USSD balance code.
     * Existing balances, validity, and user toggles are preserved.
     *
     * Also migrates legacy `sim-slot-*` fallback entries (created before READ_PHONE_STATE
     * was granted or when defaultVoiceSubId was -1) and deduplicates any auto-generated
     * portals that point to the same subscription or slot.
     */
    fun syncDetectedSims(sims: List<SimUssdOption>): List<CarrierPortalSnapshot> {
        if (sims.isEmpty()) return _carrierPortals.value

        val current = _carrierPortals.value.toMutableList()
        var changed = false

        for (sim in sims) {
            val carrier = sim.detectedCarrier
            val autoName = sim.displayName.trim()
                .ifBlank { sim.carrierName.trim() }
                .ifBlank { carrier?.displayName.orEmpty() }
            if (carrier == null && autoName.isBlank()) continue

            val normalizedPhone = sim.phoneNumber
                .takeIf { it.isNotBlank() }
                ?.let { CarrierBalanceParsers.normalizeBdMsisdn(it) ?: it.trim() }
                .orEmpty()
            val canonicalId = autoPortalId(sim)

            val existingIdx = current.indexOfFirst { portal ->
                (sim.subscriptionId >= 0 && portal.subscriptionId == sim.subscriptionId) ||
                    (normalizedPhone.isNotBlank() && portal.phoneNumber == normalizedPhone) ||
                    portal.id == canonicalId ||
                    (portal.id == "sim-slot-${sim.slotIndex}" && portal.subscriptionId == null)
            }

            if (existingIdx >= 0) {
                val existing = current[existingIdx]
                val migratedId = if (
                    sim.subscriptionId >= 0 &&
                    existing.id == "sim-slot-${sim.slotIndex}" &&
                    current.none { it.id == canonicalId }
                ) {
                    canonicalId
                } else {
                    existing.id
                }
                val updated = existing.copy(
                    id = migratedId,
                    type = carrier ?: existing.type,
                    label = if (existing.label.isBlank() || existing.label.equals(existing.type.displayName, ignoreCase = true)) {
                        autoName.ifBlank { existing.label }
                    } else {
                        existing.label
                    },
                    phoneNumber = existing.phoneNumber.ifBlank { normalizedPhone },
                    subscriptionId = sim.subscriptionId.takeIf { it >= 0 } ?: existing.subscriptionId,
                    ussdCode = existing.ussdCode.ifBlank { (carrier ?: existing.type).primaryUssdCode },
                )
                if (updated != existing) {
                    current[existingIdx] = updated
                    changed = true
                }
            } else {
                val resolvedType = carrier ?: CarrierPortalType.GP
                current.add(
                    CarrierPortalSnapshot(
                        id = canonicalId,
                        type = resolvedType,
                        label = autoName.ifBlank { resolvedType.displayName },
                        phoneNumber = normalizedPhone,
                        enabled = true,
                        ussdCode = carrier?.primaryUssdCode.orEmpty(),
                        subscriptionId = sim.subscriptionId.takeIf { it >= 0 },
                        showValidity = true,
                    ),
                )
                changed = true
            }
        }

        // Remove stale legacy `sim-slot-N` fallback duplicates (subscriptionId == null)
        // when a real subscription portal now covers the same slot or carrier.
        val realSubs = sims.filter { it.subscriptionId >= 0 }
        if (realSubs.isNotEmpty()) {
            val realPortals = current.filter { it.subscriptionId != null }
            val slotsCovered = realSubs.map { it.slotIndex }.toSet()
            val iter = current.iterator()
            while (iter.hasNext()) {
                val portal = iter.next()
                if (!portal.id.startsWith("sim-slot-") || portal.subscriptionId != null) continue
                val slotNum = portal.id.removePrefix("sim-slot-").toIntOrNull()
                val coveredBySlot = slotNum != null && slotNum in slotsCovered
                val coveredByCarrier = realPortals.any { it.type == portal.type }
                if (coveredBySlot || coveredByCarrier) {
                    val targetIdx = current.indexOfFirst {
                        it.subscriptionId != null && (
                            (slotNum != null && realSubs.any { s -> s.slotIndex == slotNum && s.subscriptionId == it.subscriptionId }) ||
                                it.type == portal.type
                            )
                    }
                    if (targetIdx >= 0) {
                        val target = current[targetIdx]
                        if (target.mainBalanceText.isBlank() && portal.mainBalanceText.isNotBlank()) {
                            current[targetIdx] = target.copy(
                                mainBalanceText = portal.mainBalanceText,
                                validityText = target.validityText.ifBlank { portal.validityText },
                                lastUssdResponse = target.lastUssdResponse.ifBlank { portal.lastUssdResponse },
                                lastUpdatedMs = maxOf(target.lastUpdatedMs, portal.lastUpdatedMs),
                            )
                        }
                    }
                    iter.remove()
                    changed = true
                }
            }
        }

        // Deduplicate any auto-generated portals sharing the same subscriptionId.
        val seenSubIds = mutableMapOf<Int, Int>()
        var i = 0
        while (i < current.size) {
            val portal = current[i]
            val subId = portal.subscriptionId
            if (subId != null && portal.id.startsWith("sim-")) {
                val prevIdx = seenSubIds[subId]
                if (prevIdx != null) {
                    val prev = current[prevIdx]
                    val keepCurrent =
                        (portal.mainBalanceText.isNotBlank() && prev.mainBalanceText.isBlank()) ||
                            (portal.id == "sim-$subId" && prev.id != "sim-$subId") ||
                            (portal.lastUpdatedMs > prev.lastUpdatedMs && portal.mainBalanceText.isNotBlank())
                    if (keepCurrent) {
                        val merged = if (portal.mainBalanceText.isBlank() && prev.mainBalanceText.isNotBlank()) {
                            portal.copy(
                                mainBalanceText = prev.mainBalanceText,
                                validityText = portal.validityText.ifBlank { prev.validityText },
                                lastUssdResponse = portal.lastUssdResponse.ifBlank { prev.lastUssdResponse },
                                lastUpdatedMs = maxOf(portal.lastUpdatedMs, prev.lastUpdatedMs),
                            )
                        } else {
                            portal
                        }
                        current[prevIdx] = merged
                    } else if (prev.mainBalanceText.isBlank() && portal.mainBalanceText.isNotBlank()) {
                        current[prevIdx] = prev.copy(
                            mainBalanceText = portal.mainBalanceText,
                            validityText = prev.validityText.ifBlank { portal.validityText },
                            lastUssdResponse = prev.lastUssdResponse.ifBlank { portal.lastUssdResponse },
                            lastUpdatedMs = maxOf(prev.lastUpdatedMs, portal.lastUpdatedMs),
                        )
                    }
                    current.removeAt(i)
                    changed = true
                    continue
                } else {
                    seenSubIds[subId] = i
                }
            }
            i++
        }

        if (changed) {
            persistCarrierPortals(current)
        }
        return _carrierPortals.value
    }

    fun applyUssdResult(portalId: String, result: UssdBalanceResult, simOption: SimUssdOption? = null) {
        val current = _carrierPortals.value.toMutableList()
        val idx = current.indexOfFirst { it.id == portalId }
        if (idx < 0) return
        val existing = current[idx]
        current[idx] = if (result.success && result.mainBalanceText.isNotBlank()) {
            UssdBalanceParser.applyToSnapshot(
                existing = existing,
                carrierType = simOption?.detectedCarrier ?: existing.type,
                result = result,
                simOption = simOption,
            )
        } else {
            existing.copy(
                errorMessage = result.errorMessage.ifBlank { "Unable to fetch balance" },
                lastUssdResponse = result.rawResponse.ifBlank { existing.lastUssdResponse },
            )
        }
        persistCarrierPortals(current)
    }

    private fun autoPortalId(sim: SimUssdOption): String =
        if (sim.subscriptionId >= 0) "sim-${sim.subscriptionId}" else "sim-slot-${sim.slotIndex}"

    fun saveSipBalance(accountId: String, parsed: MizuParsedBalance) {
        if (accountId.isBlank()) return
        val cache = SipAccountBalanceCache(
            accountId = accountId,
            amount = parsed.amount,
            currency = parsed.currency,
            rawText = parsed.rawText,
            sourceName = parsed.source.name,
            updatedAtMs = parsed.timestampMs,
        )
        val updated = _sipBalances.value.toMutableMap().apply { put(accountId, cache) }
        persistSipBalances(updated)
    }

    fun getSipBalance(accountId: String): SipAccountBalanceCache? = _sipBalances.value[accountId]

    /**
     * Parses a raw SIP packet with [MizuBalanceEngine], matches it to a [SavedAccount],
     * and stores the parsed balance when both match.
     */
    fun extractAndStoreMizuBalance(
        rawSip: String,
        accounts: List<SavedAccount>,
        source: MizuBalanceSource = MizuBalanceSource.SIP_REGISTER,
        nowMs: Long = currentEpochMs(),
    ): Pair<String, MizuParsedBalance>? {
        val parsed = MizuBalanceEngine.extractFromRawSipMessage(rawSip, source = source, nowMs = nowMs) ?: return null
        val matchedAccountId = MizuBalanceEngine.matchAccountIdForRawSipPacket(rawSip, accounts)
            ?: accounts.singleOrNull()?.id
            ?: return null
        saveSipBalance(matchedAccountId, parsed)
        return matchedAccountId to parsed
    }

    private fun persistCarrierPortals(list: List<CarrierPortalSnapshot>) {
        _carrierPortals.value = list
        val encoded = json.encodeToString(list)
        settings[KEY_CARRIER_PORTALS] = cipher.encrypt(encoded)
    }

    private fun persistSipBalances(map: Map<String, SipAccountBalanceCache>) {
        _sipBalances.value = map
        val encoded = json.encodeToString(map)
        settings[KEY_SIP_BALANCES] = cipher.encrypt(encoded)
    }

    private fun loadStringList(key: String): List<String> {
        val raw = settings.getString(key, "").trim()
        if (raw.isEmpty()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadCarrierPortals(): List<CarrierPortalSnapshot> {
        val stored = settings.getString(KEY_CARRIER_PORTALS, "").trim()
        if (stored.isEmpty()) return emptyList()
        val raw = cipher.decrypt(stored).trim()
        if (raw.isEmpty()) return emptyList()
        return runCatching { json.decodeFromString<List<CarrierPortalSnapshot>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadSipBalances(): Map<String, SipAccountBalanceCache> {
        val stored = settings.getString(KEY_SIP_BALANCES, "").trim()
        if (stored.isEmpty()) return emptyMap()
        val raw = cipher.decrypt(stored).trim()
        if (raw.isEmpty()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, SipAccountBalanceCache>>(raw) }.getOrDefault(emptyMap())
    }

    companion object {
        const val KEY_CARD_ORDER = "balance_card_order_json"
        const val KEY_HEADER_SELECTIONS = "header_balance_selections_json"
        const val KEY_HEADER_CUSTOMIZED = "header_balance_customized"
        const val KEY_CARRIER_PORTALS = "carrier_portals_json"
        const val KEY_SIP_BALANCES = "sip_balance_caches_json"
        const val KEY_SHOW_USSD_IN_STATS = "show_ussd_in_stats"
    }
}
