package org.sipster.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import org.sipster.storage.SavedAccount
import org.sipster.storage.currentEpochMs

enum class CarrierPortalType(
    val id: String,
    val displayName: String,
    val shortTag: String,
    val portalUrl: String,
    val accentColorHex: Long,
    val ussdCodes: List<String>,
) {
    GP(
        id = "gp",
        displayName = "Grameenphone",
        shortTag = "GP",
        portalUrl = "https://www.grameenphone.com/dashboard",
        accentColorHex = 0xFF0078D4,
        ussdCodes = listOf("*566#"),
    ),
    BANGLALINK(
        id = "banglalink",
        displayName = "Banglalink",
        shortTag = "BL",
        portalUrl = "https://www.banglalink.net/en/personal/mybl",
        accentColorHex = 0xFFEA580C,
        ussdCodes = listOf("*124#"),
    ),
    AIRTEL_CIRKLE(
        id = "airtel_cirkle",
        displayName = "Airtel / Cirkle",
        shortTag = "CK",
        portalUrl = "https://cirkle.digital",
        accentColorHex = 0xFFE11D48,
        ussdCodes = listOf("*778#"),
    ),
    ROBI(
        id = "robi",
        displayName = "Robi",
        shortTag = "RB",
        portalUrl = "https://www.robi.com.bd/en",
        accentColorHex = 0xFFD92D20,
        ussdCodes = listOf("*222#", "*1#"),
    ),
    TELETALK(
        id = "teletalk",
        displayName = "Teletalk",
        shortTag = "TT",
        portalUrl = "https://teletalk.com.bd/en/e-selfcare",
        accentColorHex = 0xFF15803D,
        ussdCodes = listOf("*152#"),
    ),
    ;

    val primaryUssdCode: String
        get() = ussdCodes.firstOrNull().orEmpty()

    companion object {
        fun fromId(id: String): CarrierPortalType? =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
    }
}

@Serializable
data class CarrierPortalSnapshot(
    val id: String,
    val type: CarrierPortalType,
    val label: String = "",
    val phoneNumber: String = "",
    val enabled: Boolean = true,
    val mainBalanceText: String = "",
    val dataText: String = "",
    val voiceText: String = "",
    val smsText: String = "",
    val validityText: String = "",
    val pointsText: String = "",
    val requiresReauth: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val errorMessage: String = "",
    val ussdCode: String = "",
    val subscriptionId: Int? = null,
    val showValidity: Boolean = true,
    val lastUssdResponse: String = "",
) {
    val effectiveLabel: String
        get() = label.trim().ifEmpty {
            phoneNumber.trim().ifEmpty { type.displayName }
        }

    val effectiveUssdCode: String
        get() = ussdCode.trim().ifEmpty { type.primaryUssdCode }
}

@Serializable
data class SipAccountBalanceCache(
    val accountId: String,
    val amount: Double,
    val currency: String = "BDT",
    val rawText: String = "",
    val sourceName: String = MizuBalanceSource.SIP_REGISTER.name,
    val updatedAtMs: Long = 0L,
) {
    val source: MizuBalanceSource
        get() = runCatching { MizuBalanceSource.valueOf(sourceName) }
            .getOrDefault(MizuBalanceSource.SIP_REGISTER)

    fun toParsedBalance(): MizuParsedBalance = MizuParsedBalance(
        amount = amount,
        currency = currency,
        rawText = rawText,
        source = source,
        timestampMs = updatedAtMs,
    )
}

enum class HeaderBalanceMetric(
    val suffix: String,
    val label: String,
) {
    MAIN("main", "Main"),
    DATA("data", "Data"),
    MIN("min", "Minutes"),
    SMS("sms", "SMS"),
    EXPIRY("expiry", "Expiry"),
}

data class HeaderBalanceItem(
    val key: String,
    val sourceId: String,
    val sourceLabel: String,
    val shortTag: String,
    val accentColorHex: Long,
    val metric: HeaderBalanceMetric,
    val valueText: String,
    val condensedText: String,
    val isExpired: Boolean = false,
    val isSim: Boolean = false,
)

data class HeaderBalanceSourceGroup(
    val sourceId: String,
    val label: String,
    val shortTag: String,
    val accentColorHex: Long,
    val isSim: Boolean,
    val isExpired: Boolean,
    val items: List<HeaderBalanceItem>,
)

object HeaderBalanceResolver {
    private const val SIP_PREFIX = "sip:"
    private const val SIM_PREFIX = "sim:"
    private const val DEFAULT_SIP_ACCENT = 0xFF0E7490L

    fun buildSourceGroups(
        accounts: List<SavedAccount>,
        sipBalances: Map<String, SipAccountBalanceCache>,
        carrierPortals: List<CarrierPortalSnapshot>,
    ): List<HeaderBalanceSourceGroup> {
        val groups = ArrayList<HeaderBalanceSourceGroup>()

        for (account in accounts) {
            val sourceId = "$SIP_PREFIX${account.id}"
            val cache = sipBalances[account.id]
            val parsed = cache?.toParsedBalance()
            val label = account.label.ifBlank { account.displayName.ifBlank { account.username } }
            val shortTag = label.take(2).uppercase().ifEmpty { "SI" }
            val valueText = parsed?.compactText ?: "--"
            val item = HeaderBalanceItem(
                key = "$sourceId:${HeaderBalanceMetric.MAIN.suffix}",
                sourceId = sourceId,
                sourceLabel = label,
                shortTag = shortTag,
                accentColorHex = DEFAULT_SIP_ACCENT,
                metric = HeaderBalanceMetric.MAIN,
                valueText = valueText,
                condensedText = condenseForHeader(HeaderBalanceMetric.MAIN, valueText),
                isExpired = false,
                isSim = false,
            )
            groups.add(
                HeaderBalanceSourceGroup(
                    sourceId = sourceId,
                    label = label,
                    shortTag = shortTag,
                    accentColorHex = DEFAULT_SIP_ACCENT,
                    isSim = false,
                    isExpired = false,
                    items = listOf(item),
                ),
            )
        }

        for (portal in carrierPortals) {
            if (!portal.enabled) continue
            val sourceId = "$SIM_PREFIX${portal.id}"
            val items = ArrayList<HeaderBalanceItem>(4)
            fun addMetric(metric: HeaderBalanceMetric, raw: String) {
                val cleaned = raw.trim().ifEmpty { if (metric == HeaderBalanceMetric.MAIN) "--" else "" }
                if (cleaned.isEmpty()) return
                items.add(
                    HeaderBalanceItem(
                        key = "$sourceId:${metric.suffix}",
                        sourceId = sourceId,
                        sourceLabel = portal.effectiveLabel,
                        shortTag = portal.type.shortTag,
                        accentColorHex = portal.type.accentColorHex,
                        metric = metric,
                        valueText = cleaned,
                        condensedText = condenseForHeader(metric, cleaned),
                        isExpired = portal.requiresReauth,
                        isSim = true,
                    ),
                )
            }

            addMetric(HeaderBalanceMetric.MAIN, portal.mainBalanceText)
            addMetric(HeaderBalanceMetric.DATA, portal.dataText)
            addMetric(HeaderBalanceMetric.MIN, portal.voiceText)
            addMetric(HeaderBalanceMetric.SMS, portal.smsText)
            if (portal.showValidity && portal.validityText.isNotBlank()) {
                addMetric(HeaderBalanceMetric.EXPIRY, portal.validityText)
            }

            groups.add(
                HeaderBalanceSourceGroup(
                    sourceId = sourceId,
                    label = portal.effectiveLabel,
                    shortTag = portal.type.shortTag,
                    accentColorHex = portal.type.accentColorHex,
                    isSim = true,
                    isExpired = portal.requiresReauth,
                    items = items,
                ),
            )
        }

        return groups
    }

    fun resolveHeaderItems(
        groups: List<HeaderBalanceSourceGroup>,
        selectedKeys: Set<String>,
        isCustomized: Boolean,
        activeAccountId: String?,
    ): List<HeaderBalanceItem> {
        val allItems = groups.flatMap { it.items }
        if (allItems.isEmpty()) return emptyList()

        if (isCustomized) {
            return allItems.filter { it.key in selectedKeys }
        }

        // Default: active SIP account balance if present, otherwise first available SIP or SIM main item.
        if (!activeAccountId.isNullOrBlank()) {
            val activeKey = "$SIP_PREFIX$activeAccountId:${HeaderBalanceMetric.MAIN.suffix}"
            allItems.firstOrNull { it.key == activeKey }?.let { return listOf(it) }
        }
        return allItems.firstOrNull { !it.isSim && it.metric == HeaderBalanceMetric.MAIN }
            ?.let { listOf(it) }
            ?: allItems.firstOrNull { it.metric == HeaderBalanceMetric.MAIN }
                ?.let { listOf(it) }
            ?: listOf(allItems.first())
    }

    fun hasExpiredSelectedSession(items: List<HeaderBalanceItem>): Boolean =
        items.any { it.isExpired }

    fun condenseForHeader(metric: HeaderBalanceMetric, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "--") return "--"
        val collapsed = trimmed.replace(Regex("\\s+"), " ")
        return when (metric) {
            HeaderBalanceMetric.MAIN -> {
                collapsed
                    .replace(Regex("(?i)\\s*BDT$"), "")
                    .replace(Regex("(?i)^Tk\\.?\\s*"), "\u09F3")
                    .trim()
                    .take(12)
            }
            HeaderBalanceMetric.DATA -> {
                collapsed
                    .replace(Regex("(?i)\\s*remaining$"), "")
                    .replace(Regex("(?i)\\s*MB$"), "MB")
                    .replace(Regex("(?i)\\s*GB$"), "GB")
                    .trim()
                    .take(10)
            }
            HeaderBalanceMetric.MIN -> {
                collapsed
                    .replace(Regex("(?i)\\s*minutes?$"), "m")
                    .replace(Regex("(?i)\\s*mins?$"), "m")
                    .trim()
                    .take(10)
            }
            HeaderBalanceMetric.SMS -> {
                collapsed
                    .replace(Regex("(?i)\\s*sms$"), " SMS")
                    .trim()
                    .take(10)
            }
            HeaderBalanceMetric.EXPIRY -> {
                collapsed
                    .replace(Regex("(?i)^(?:exp(?:iry)?|valid(?:ity)?(?:\\s*till|\\s*until)?)[:\\s-]*"), "")
                    .trim()
                    .take(12)
            }
        }
    }
}

object BalanceGridOrder {
    fun mergeBalanceCardOrder(
        currentKeys: List<String>,
        savedOrder: List<String>,
    ): List<String> {
        if (currentKeys.isEmpty()) return emptyList()
        val currentSet = currentKeys.toSet()
        val result = ArrayList<String>(currentKeys.size)
        val added = HashSet<String>(currentKeys.size)

        for (key in savedOrder) {
            if (key in currentSet && added.add(key)) {
                result.add(key)
            }
        }
        for (key in currentKeys) {
            if (added.add(key)) {
                result.add(key)
            }
        }
        return result
    }

    fun moveCardKey(
        order: List<String>,
        fromKey: String,
        toKey: String,
    ): List<String> {
        if (fromKey == toKey) return order
        val fromIdx = order.indexOf(fromKey)
        val toIdx = order.indexOf(toKey)
        if (fromIdx < 0 || toIdx < 0) return order
        val mutable = order.toMutableList()
        val moved = mutable.removeAt(fromIdx)
        mutable.add(toIdx, moved)
        return mutable
    }
}

object CarrierBalanceParsers {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Normalizes a Bangladeshi mobile number into 11-digit `01XXXXXXXXX` format.
     * Returns null if the input does not represent a valid BD mobile number.
     */
    fun normalizeBdMsisdn(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val normalized = when {
            digits.length == 11 && digits.startsWith("01") -> digits
            digits.length == 13 && digits.startsWith("8801") -> digits.substring(2)
            digits.length == 14 && digits.startsWith("08801") -> digits.substring(3)
            digits.length == 10 && digits.startsWith("1") -> "0$digits"
            else -> return null
        }
        val operatorDigit = normalized.getOrNull(2) ?: return null
        if (operatorDigit !in '3'..'9') return null
        return normalized
    }

    /** Parses a MyBL / Banglalink balance JSON payload into a [CarrierPortalSnapshot]. */
    fun parseMyBlBalanceJson(jsonText: String): CarrierPortalSnapshot? {
        val root = runCatching { json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val dataObj = (root["data"] as? JsonObject) ?: root

        val msisdn = findString(dataObj, "msisdn", "phone", "phoneNumber", "number")
            ?.let { normalizeBdMsisdn(it) ?: it }
            .orEmpty()

        val mainAmount = findDouble(dataObj, "balance", "main_balance", "mainBalance", "accountBalance")
        val mainStr = mainAmount?.let { "\u09F3${MizuBalanceEngine.formatGroupedTwoDecimals(it)}" }
            ?: findString(dataObj, "mainBalanceText", "balance_text").orEmpty()

        val internetMb = findDouble(dataObj, "internet_mb", "data_mb", "internetMb")
        val internetGb = findDouble(dataObj, "internet_gb", "data_gb", "internetGb")
        val dataStr = when {
            internetGb != null -> "${trimDecimal(internetGb)} GB"
            internetMb != null -> formatDataMb(internetMb)
            else -> findString(dataObj, "internet", "data", "dataBalance", "data_balance").orEmpty()
        }

        val voiceMin = findDouble(dataObj, "minutes", "voice_min", "voiceMinutes", "minute_balance")
        val voiceStr = voiceMin?.let { "${trimDecimal(it)} min" }
            ?: findString(dataObj, "voice", "voiceText", "minute_text").orEmpty()

        val smsCount = findDouble(dataObj, "sms", "sms_balance", "smsCount", "sms_count")
        val smsStr = smsCount?.let { "${it.toInt()} SMS" }
            ?: findString(dataObj, "smsText", "sms_text").orEmpty()

        val validity = findString(dataObj, "validity", "expiry", "expireDate", "valid_till").orEmpty()
        val points = findString(dataObj, "points", "loyalty_points", "orange_points").orEmpty()

        if (mainStr.isEmpty() && dataStr.isEmpty() && voiceStr.isEmpty() && smsStr.isEmpty()) {
            return null
        }

        val idSuffix = msisdn.ifEmpty { "default" }
        return CarrierPortalSnapshot(
            id = "bl-$idSuffix",
            type = CarrierPortalType.BANGLALINK,
            label = if (msisdn.isNotEmpty()) "MyBL $msisdn" else "MyBL",
            phoneNumber = msisdn,
            enabled = true,
            mainBalanceText = mainStr,
            dataText = dataStr,
            voiceText = voiceStr,
            smsText = smsStr,
            validityText = validity,
            pointsText = points,
            requiresReauth = false,
            lastUpdatedMs = currentEpochMs(),
        )
    }

    /** Parses an Airtel / Cirkle dashboard JSON payload into a [CarrierPortalSnapshot]. */
    fun parseCirkleDashboardJson(jsonText: String): CarrierPortalSnapshot? {
        val root = runCatching { json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val dataObj = (root["dashboard"] as? JsonObject)
            ?: (root["data"] as? JsonObject)
            ?: root
        val balancesObj = (dataObj["balances"] as? JsonObject) ?: dataObj

        val msisdn = findString(dataObj, "msisdn", "phone", "mobile", "subscriber")
            ?.let { normalizeBdMsisdn(it) ?: it }
            .orEmpty()

        val mainAmount = findDouble(balancesObj, "main", "balance", "main_balance", "core_balance")
        val mainStr = mainAmount?.let { "\u09F3${MizuBalanceEngine.formatGroupedTwoDecimals(it)}" }
            ?: findString(balancesObj, "mainText", "balance_text").orEmpty()

        val dataMb = findDouble(balancesObj, "data_mb", "internet_mb", "dataRemainingMb")
        val dataGb = findDouble(balancesObj, "data_gb", "internet_gb")
        val dataStr = when {
            dataGb != null -> "${trimDecimal(dataGb)} GB"
            dataMb != null -> formatDataMb(dataMb)
            else -> findString(balancesObj, "data", "internet", "dataText").orEmpty()
        }

        val voiceMin = findDouble(balancesObj, "voice_minutes", "minutes", "voice", "mins")
        val voiceStr = voiceMin?.let { "${trimDecimal(it)} min" }
            ?: findString(balancesObj, "voiceText", "minutesText").orEmpty()

        val smsCount = findDouble(balancesObj, "sms", "sms_count", "smsRemaining")
        val smsStr = smsCount?.let { "${it.toInt()} SMS" }
            ?: findString(balancesObj, "smsText").orEmpty()

        val validity = findString(dataObj, "validity", "expiry", "validUntil", "valid_until").orEmpty()
        val points = findString(dataObj, "points", "rewards", "cirkle_points").orEmpty()

        if (mainStr.isEmpty() && dataStr.isEmpty() && voiceStr.isEmpty() && smsStr.isEmpty()) {
            return null
        }

        val idSuffix = msisdn.ifEmpty { "default" }
        return CarrierPortalSnapshot(
            id = "ck-$idSuffix",
            type = CarrierPortalType.AIRTEL_CIRKLE,
            label = if (msisdn.isNotEmpty()) "Cirkle $msisdn" else "Cirkle",
            phoneNumber = msisdn,
            enabled = true,
            mainBalanceText = mainStr,
            dataText = dataStr,
            voiceText = voiceStr,
            smsText = smsStr,
            validityText = validity,
            pointsText = points,
            requiresReauth = false,
            lastUpdatedMs = currentEpochMs(),
        )
    }

    private fun findPrimitive(obj: JsonObject, vararg keys: String): JsonPrimitive? {
        for (key in keys) {
            val match = obj.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            if (match is JsonPrimitive && match.content != "null") return match
        }
        return null
    }

    private fun findString(obj: JsonObject, vararg keys: String): String? =
        findPrimitive(obj, *keys)?.content?.trim()?.takeIf { it.isNotEmpty() }

    private fun findDouble(obj: JsonObject, vararg keys: String): Double? {
        val prim = findPrimitive(obj, *keys) ?: return null
        prim.doubleOrNull?.let { return it }
        return prim.content.replace(",", "").trim().toDoubleOrNull()
    }

    private fun formatDataMb(mb: Double): String = if (mb >= 1024.0) {
        "${trimDecimal(mb / 1024.0)} GB"
    } else {
        "${trimDecimal(mb)} MB"
    }

    private fun trimDecimal(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        val asLong = rounded.toLong()
        return if (rounded == asLong.toDouble()) asLong.toString() else rounded.toString()
    }
}
