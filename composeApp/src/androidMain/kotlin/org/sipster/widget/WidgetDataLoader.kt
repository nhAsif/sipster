package org.sipster.widget

import android.content.Context
import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import org.sipster.db.DatabaseDriverFactory
import org.sipster.db.SipsterDatabase
import org.sipster.domain.CarrierPortalSnapshot
import org.sipster.domain.SipAccountBalanceCache
import org.sipster.storage.AndroidKeystoreCredentialCipher
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BalanceWidgetSnapshot(
    val allItems: List<WidgetBalanceItem>,
    val items: List<WidgetBalanceItem>,
    val lastUpdatedMs: Long,
    val formattedUpdatedAt: String,
)

data class QuickActionsSummary(
    val lastDialedNumber: String?,
    val upcomingScheduledCount: Int,
)

object WidgetDataLoader {
    private const val KEY_SIP_BALANCE_CACHES_JSON = "sip_balance_caches_json"
    private const val KEY_AMARIP_CACHED_BALANCE_BITS = "amarip_cached_balance_bits"
    private const val KEY_AMARIP_CACHED_CURRENCY = "amarip_cached_currency"
    private const val KEY_AMARIP_CACHED_USER = "amarip_cached_user"
    private const val KEY_CARRIER_PORTALS_JSON = "carrier_portals_json"
    private const val KEY_SCHEDULED_CALLS_JSON = "scheduled_calls_json"

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedStorage: SipStorage? = null

    private val credentialCipher by lazy { AndroidKeystoreCredentialCipher() }

    private fun decryptSetting(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return runCatching { credentialCipher.decrypt(trimmed) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: trimmed
    }

    private fun storage(context: Context): SipStorage {
        cachedStorage?.let { return it }
        return synchronized(this) {
            cachedStorage?.let { return@synchronized it }
            val appCtx = context.applicationContext
            val db = SipsterDatabase(DatabaseDriverFactory(appCtx).createDriver())
            SipStorage(
                database = db,
                settings = Settings(),
                credentialCipher = credentialCipher,
            ).also { cachedStorage = it }
        }
    }

    private fun settings(): Settings = Settings()

    fun loadAccounts(context: Context): List<SavedAccount> =
        runCatching { storage(context).listAccounts() }.getOrDefault(emptyList())

    fun loadBalanceSnapshot(
        context: Context,
        config: BalanceWidgetConfig? = null,
    ): BalanceWidgetSnapshot {
        val prefs = settings()
        val accounts = loadAccounts(context)
        val allItems = mutableListOf<WidgetBalanceItem>()

        // 1. Cached SIP balances map/list (sip_balance_caches_json)
        val sipCachesRaw = decryptSetting(prefs.getStringOrNull(KEY_SIP_BALANCE_CACHES_JSON))
        val parsedSipItems = parseSipBalanceCaches(sipCachesRaw, accounts)
        allItems += parsedSipItems

        // 2. AmarIP cached balance fallback (only when not already represented in SIP balance caches)
        val amarIpItem = loadAmarIpCachedItem(prefs)
        val amarIpUser = prefs.getStringOrNull(KEY_AMARIP_CACHED_USER).orEmpty().trim()
        val hasAmarIpInSip = amarIpItem != null && parsedSipItems.any { item ->
            val sameAmount = item.numericAmount != null && amarIpItem.numericAmount != null &&
                kotlin.math.abs(item.numericAmount - amarIpItem.numericAmount) < 0.001
            item.key == amarIpItem.key ||
                sameAmount ||
                item.sourceTitle.contains("amarip", ignoreCase = true) ||
                item.sourceTitle.contains("amrip", ignoreCase = true) ||
                item.subtitle.contains("amarip", ignoreCase = true) ||
                item.subtitle.contains("amrip", ignoreCase = true) ||
                (amarIpUser.isNotEmpty() && (
                    item.sourceTitle.contains(amarIpUser, ignoreCase = true) ||
                        item.subtitle.contains(amarIpUser, ignoreCase = true)
                    )) ||
                item.formattedValue.equals(amarIpItem.formattedValue, ignoreCase = true)
        }
        if (amarIpItem != null && !hasAmarIpInSip) {
            allItems += amarIpItem
        }

        // 3. Opted-in carrier portals / SIM balances (carrier_portals_json)
        val portalsRaw = decryptSetting(prefs.getStringOrNull(KEY_CARRIER_PORTALS_JSON))
        allItems += parseCarrierPortals(portalsRaw)

        // 4. If no cached balances exist yet, show configured SIP accounts as placeholders
        if (allItems.isEmpty() && accounts.isNotEmpty()) {
            accounts.forEach { acc ->
                val title = acc.label.ifBlank { acc.displayName.ifBlank { acc.uriLabel } }
                allItems += WidgetBalanceItem(
                    key = "sip:${acc.id}",
                    shortTag = "SIP",
                    sourceTitle = title,
                    subtitle = acc.server,
                    metricBadge = "ACCT",
                    formattedValue = "—",
                    isMain = true,
                    updatedAtMs = 0L,
                )
            }
        }

        val latestTs = allItems.maxOfOrNull { it.updatedAtMs } ?: 0L
        val filtered = WidgetConfigStore.filterBalanceItemsForWidget(allItems, config)
        val countPrefix = when (filtered.size) {
            0 -> ""
            1 -> "1 source · "
            else -> "${filtered.size} sources · "
        }
        return BalanceWidgetSnapshot(
            allItems = allItems,
            items = filtered,
            lastUpdatedMs = latestTs,
            formattedUpdatedAt = countPrefix + formatUpdatedTimestamp(latestTs),
        )
    }

    fun loadFavoriteContacts(context: Context, limit: Int = 25): List<ContactEntry> =
        runCatching {
            storage(context).listContacts()
                .filter { it.number.isNotBlank() }
                .distinctBy { it.number.trim() }
                .sortedBy { it.displayName.ifBlank { it.number }.lowercase(Locale.ROOT) }
                .take(limit)
        }.getOrDefault(emptyList())

    fun loadAllContactsForPicker(context: Context): List<ContactEntry> =
        runCatching {
            storage(context).listContacts()
                .filter { it.number.isNotBlank() }
                .distinctBy { "${it.displayName.trim()}|${it.number.trim()}" }
                .sortedBy { it.displayName.ifBlank { it.number }.lowercase(Locale.ROOT) }
        }.getOrDefault(emptyList())

    fun loadQuickActionsSummary(context: Context): QuickActionsSummary {
        val lastDialed = runCatching {
            storage(context).getRecentCalls(1).firstOrNull()?.number?.takeIf { it.isNotBlank() }
        }.getOrNull()

        val upcomingCount = runCatching {
            countPendingScheduledCalls(settings().getStringOrNull(KEY_SCHEDULED_CALLS_JSON))
        }.getOrDefault(0)

        return QuickActionsSummary(
            lastDialedNumber = lastDialed,
            upcomingScheduledCount = upcomingCount,
        )
    }

    private fun loadAmarIpCachedItem(prefs: Settings): WidgetBalanceItem? {
        val bits = prefs.getLongOrNull(KEY_AMARIP_CACHED_BALANCE_BITS) ?: return null
        val balance = Double.fromBits(bits)
        if (!balance.isFinite()) return null
        val currency = prefs.getStringOrNull(KEY_AMARIP_CACHED_CURRENCY).orEmpty().trim()
        val user = prefs.getStringOrNull(KEY_AMARIP_CACHED_USER).orEmpty().trim()
        val formatted = if (currency.isNotEmpty()) {
            String.format(Locale.US, "%s %.2f", currency, balance)
        } else {
            String.format(Locale.US, "%.2f", balance)
        }
        return WidgetBalanceItem(
            key = "amarip:main",
            shortTag = "AIP",
            sourceTitle = if (user.isNotBlank()) "AmarIP ($user)" else "AmarIP",
            subtitle = "SIP Balance",
            metricBadge = "MAIN",
            formattedValue = formatted,
            isMain = true,
            updatedAtMs = 0L,
            numericAmount = balance,
        )
    }

    private fun parseSipBalanceCaches(
        raw: String?,
        accounts: List<SavedAccount>,
    ): List<WidgetBalanceItem> {
        if (raw.isNullOrBlank()) return emptyList()
        val accountMap = accounts.associateBy { it.id }

        // Fast path: match BalancePortalStore's exact SipAccountBalanceCache map format
        val typedMap = runCatching { json.decodeFromString<Map<String, SipAccountBalanceCache>>(raw) }.getOrNull()
        if (!typedMap.isNullOrEmpty()) {
            return typedMap.map { (key, cache) ->
                val acc = accountMap[key] ?: accountMap[cache.accountId]
                val title = acc?.let {
                    it.label.ifBlank { it.displayName.ifBlank { it.uriLabel } }
                } ?: key
                WidgetBalanceItem(
                    key = "sip:$key",
                    shortTag = "SIP",
                    sourceTitle = title,
                    subtitle = acc?.server ?: "SIP Account",
                    metricBadge = "MAIN",
                    formattedValue = cache.toParsedBalance().compactText,
                    isMain = true,
                    isSim = false,
                    updatedAtMs = cache.updatedAtMs,
                    numericAmount = cache.amount,
                )
            }
        }

        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<WidgetBalanceItem>()

        when (root) {
            is JsonObject -> {
                root.forEach { (key, value) ->
                    val acc = accountMap[key]
                    val fallbackTitle = acc?.let {
                        it.label.ifBlank { it.displayName.ifBlank { it.uriLabel } }
                    } ?: key
                    when (value) {
                        is JsonPrimitive -> {
                            val text = value.contentOrNull?.trim().orEmpty()
                            if (text.isNotEmpty()) {
                                result += WidgetBalanceItem(
                                    key = "sip:$key",
                                    shortTag = "SIP",
                                    sourceTitle = fallbackTitle,
                                    subtitle = acc?.server ?: "SIP Account",
                                    metricBadge = "MAIN",
                                    formattedValue = text,
                                    isMain = true,
                                )
                            }
                        }
                        is JsonObject -> {
                            val balance = value.firstString("formattedBalance", "balanceText", "balance", "value")
                                ?: return@forEach
                            val title = value.firstString("label", "title", "accountLabel", "name")
                                ?: fallbackTitle
                            val subtitle = value.firstString("subtitle", "server", "currency")
                                ?: (acc?.server ?: "SIP Account")
                            val updatedAt = value.firstLong("updatedAtMs", "fetchedAtMs", "lastFetchedAtMs") ?: 0L
                            val tag = value.firstString("shortTag", "tag") ?: "SIP"
                            val metric = value.firstString("metric", "badge") ?: "MAIN"
                            result += WidgetBalanceItem(
                                key = "sip:$key",
                                shortTag = tag.take(4).uppercase(Locale.ROOT),
                                sourceTitle = title,
                                subtitle = subtitle,
                                metricBadge = metric.take(5).uppercase(Locale.ROOT),
                                formattedValue = balance,
                                isMain = true,
                                updatedAtMs = updatedAt,
                            )
                        }
                        else -> Unit
                    }
                }
            }
            is JsonArray -> {
                root.forEachIndexed { idx, elem ->
                    val obj = elem as? JsonObject ?: return@forEachIndexed
                    val id = obj.firstString("accountId", "id", "key") ?: idx.toString()
                    val acc = accountMap[id]
                    val balance = obj.firstString("formattedBalance", "balanceText", "balance", "value")
                        ?: return@forEachIndexed
                    val title = obj.firstString("label", "title", "accountLabel", "name")
                        ?: acc?.let { it.label.ifBlank { it.uriLabel } }
                        ?: id
                    val subtitle = obj.firstString("subtitle", "server", "currency")
                        ?: (acc?.server ?: "SIP Account")
                    val updatedAt = obj.firstLong("updatedAtMs", "fetchedAtMs", "lastFetchedAtMs") ?: 0L
                    result += WidgetBalanceItem(
                        key = "sip:$id",
                        shortTag = (obj.firstString("shortTag", "tag") ?: "SIP").take(4).uppercase(Locale.ROOT),
                        sourceTitle = title,
                        subtitle = subtitle,
                        metricBadge = (obj.firstString("metric", "badge") ?: "MAIN").take(5).uppercase(Locale.ROOT),
                        formattedValue = balance,
                        isMain = true,
                        updatedAtMs = updatedAt,
                    )
                }
            }
            else -> Unit
        }
        return result
    }

    private fun parseCarrierPortals(raw: String?): List<WidgetBalanceItem> {
        if (raw.isNullOrBlank()) return emptyList()

        // Fast path: match BalancePortalStore's exact CarrierPortalSnapshot list format
        val typedList = runCatching { json.decodeFromString<List<CarrierPortalSnapshot>>(raw) }.getOrNull()
        if (typedList != null) {
            return typedList
                .filter { it.enabled }
                .map { portal ->
                    val subtitle = portal.phoneNumber.trim()
                        .ifBlank { portal.type.displayName }
                    val balance = portal.mainBalanceText.trim().ifEmpty { "—" }
                    WidgetBalanceItem(
                        key = "sim:${portal.id}",
                        shortTag = portal.type.shortTag,
                        sourceTitle = portal.effectiveLabel,
                        subtitle = subtitle,
                        metricBadge = if (portal.requiresReauth) "LOGIN" else "SIM",
                        formattedValue = balance,
                        isMain = true,
                        isSim = true,
                        updatedAtMs = portal.lastUpdatedMs,
                        dataText = portal.dataText.trim(),
                        voiceText = portal.voiceText.trim(),
                        smsText = portal.smsText.trim(),
                        validityText = if (portal.showValidity) portal.validityText.trim() else "",
                        pointsText = portal.pointsText.trim(),
                        requiresReauth = portal.requiresReauth,
                    )
                }
        }

        val array = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return emptyList()
        val items = mutableListOf<WidgetBalanceItem>()

        array.forEachIndexed { idx, elem ->
            val obj = elem as? JsonObject ?: return@forEachIndexed
            val enabled = obj.firstBoolean("enabled", "optedIn", "isEnabled") ?: true
            if (!enabled) return@forEachIndexed

            val id = obj.firstString("id", "key", "provider") ?: "portal_$idx"
            val title = obj.firstString("label", "name", "displayName", "carrier", "provider") ?: "Carrier"
            val balance = obj.firstString("mainBalanceText", "formattedBalance", "balanceText", "balance", "mainBalance")
                ?: "—"
            val subtitle = obj.firstString("subtitle", "msisdn", "phoneNumber", "number", "status") ?: "SIM Balance"
            val tag = (obj.firstString("shortTag", "tag") ?: title.take(2)).take(4).uppercase(Locale.ROOT)
            val updatedAt = obj.firstLong("lastUpdatedMs", "updatedAtMs", "lastFetchedAtMs", "fetchedAtMs") ?: 0L

            items += WidgetBalanceItem(
                key = "sim:$id",
                shortTag = tag,
                sourceTitle = title,
                subtitle = subtitle,
                metricBadge = "SIM",
                formattedValue = balance,
                isMain = true,
                isSim = true,
                updatedAtMs = updatedAt,
                dataText = obj.firstString("dataText", "data", "internet").orEmpty(),
                voiceText = obj.firstString("voiceText", "voice", "minutes").orEmpty(),
                smsText = obj.firstString("smsText", "sms").orEmpty(),
                validityText = obj.firstString("validityText", "validity", "expiry").orEmpty(),
                pointsText = obj.firstString("pointsText", "points").orEmpty(),
                requiresReauth = obj.firstBoolean("requiresReauth") ?: false,
            )
        }
        return items
    }

    internal fun countPendingScheduledCalls(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val arr = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return 0
        return arr.count { elem ->
            val obj = elem as? JsonObject ?: return@count false
            val status = obj.firstString("status")?.uppercase(Locale.ROOT)
            status == null || status == "PENDING" || status == "TRIGGERED" || status == "SCHEDULED"
        }
    }

    private fun JsonObject.firstString(vararg keys: String): String? {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrEmpty()) return v
        }
        return null
    }

    private fun JsonObject.firstLong(vararg keys: String): Long? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.longOrNull?.let { return it }
            p.contentOrNull?.toLongOrNull()?.let { return it }
        }
        return null
    }

    private fun JsonObject.firstBoolean(vararg keys: String): Boolean? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.booleanOrNull?.let { return it }
        }
        return null
    }

    internal fun formatUpdatedTimestamp(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Cached"
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return "Updated ${fmt.format(Date(timestampMs))}"
    }
}
