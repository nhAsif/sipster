package org.sipster.storage

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.sipster.domain.CarrierPortalSnapshot
import org.sipster.domain.MizuBalanceEngine
import org.sipster.domain.MizuBalanceSource
import org.sipster.domain.MizuParsedBalance
import org.sipster.domain.SipAccountBalanceCache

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

    private val _sipBalances = MutableStateFlow(loadSipBalances())
    val sipBalances: StateFlow<Map<String, SipAccountBalanceCache>> = _sipBalances.asStateFlow()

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
    }
}
