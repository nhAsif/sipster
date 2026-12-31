package org.sipster.domain

import androidx.compose.runtime.Immutable
import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import org.sipster.storage.CredentialCipher
import org.sipster.storage.NoOpCredentialCipher
import org.sipster.storage.SavedAccount

data class BalanceInfo(
    val balance: Double,
    val currency: String = "BDT",
)

data class DashboardSummary(
    val todayCalls: Int,
    val todayDurationSec: Long,
    val todayAsr: Double,
    val todayAcdSec: Double,
)

data class CdrEntry(
    val calleeNumber: String,
    val status: String,
    val sipStatusCode: Int,
    val hangupCause: String,
    val startTime: String,
    val durationSec: Long,
    val billableDurationSec: Long,
    val callCost: Double,
    val ratePerMinute: Double,
    val network: String,
    val pdd: Double,
)

data class PaymentEntry(
    val amount: Double,
    val type: String,
    val description: String,
    val balanceAfter: Double,
    val createdAt: String,
)

@Immutable
data class ProviderStats(
    val balance: BalanceInfo,
    val billingType: String,
    val creditLimit: Double,
    val isActive: Boolean,
    val ratePlanName: String,
    val concurrentLimit: Int,
    val callerId: String,
    val callForwardEnabled: Boolean,
    val callForwardNumber: String,
    val dashboard: DashboardSummary?,
    val cdrs: List<CdrEntry>,
    val payments: List<PaymentEntry>,
    val rates: List<CallRates.RateEntry>,
)

interface AmarIpGateway {
    fun isSupportedAccount(account: SavedAccount?): Boolean
    fun formatBalance(info: BalanceInfo): String
    fun formatCompactBalance(info: BalanceInfo): String
    fun loadCachedBalance(username: String): BalanceInfo?
    fun loadCachedStats(username: String): ProviderStats?
    suspend fun fetchBalance(account: SavedAccount, serverOverride: String = ""): BalanceInfo?
    suspend fun fetchProviderStats(account: SavedAccount, serverOverride: String = ""): ProviderStats?
}

expect class AmarIpClient(
    settings: Settings = Settings(),
    credentialCipher: CredentialCipher = NoOpCredentialCipher,
) : AmarIpGateway

object AmarIpJsonParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun isSupportedServer(server: String): Boolean {
        val normalized = server.trim().lowercase()
        return normalized == "103.170.231.10" ||
            normalized == "amarip.net" ||
            normalized.endsWith(".amarip.net") ||
            normalized == "semux.io" ||
            normalized.endsWith(".semux.io")
    }

    fun formatBalance(info: BalanceInfo): String {
        val amount = CallRates.formatTwoDecimals(info.balance)
        val currency = info.currency.ifBlank { "BDT" }.uppercase()
        return if (currency == "BDT") "\u09F3$amount BDT" else "$amount $currency"
    }

    fun formatCompactBalance(info: BalanceInfo): String {
        val amount = CallRates.formatTwoDecimals(info.balance)
        val currency = info.currency.ifBlank { "BDT" }.uppercase()
        return if (currency == "BDT") "\u09F3$amount" else "$amount $currency"
    }

    fun parseObjectOrNull(raw: String): JsonObject? = runCatching {
        json.parseToJsonElement(raw).jsonObject
    }.getOrNull()

    fun parseRates(arr: JsonArray?): List<CallRates.RateEntry> {
        if (arr == null) return emptyList()
        val rates = ArrayList<CallRates.RateEntry>(arr.size)
        for (element in arr) {
            val obj = element as? JsonObject ?: continue
            val prefix = obj.str("prefix").trim()
            if (prefix.isEmpty()) continue
            rates.add(
                CallRates.RateEntry(
                    prefix = prefix,
                    ratePerMin = obj.dbl("rate_per_minute", 0.0),
                    description = obj.str("description", prefix),
                ),
            )
        }
        return rates
    }

    fun parseProviderStats(me: JsonObject, dash: JsonObject?): ProviderStats? {
        val balance = me.dblOrNull("balance") ?: return null
        if (balance.isNaN()) return null
        val currency = me.str("currency", "BDT").ifBlank { "BDT" }

        val dashboard = dash?.let {
            DashboardSummary(
                todayCalls = it.intVal("today_calls", 0),
                todayDurationSec = it.longVal("today_duration", 0L),
                todayAsr = it.dbl("today_asr", 0.0),
                todayAcdSec = it.dbl("today_acd", 0.0),
            )
        }

        val cdrs = me.arrOrNull("cdr")?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            CdrEntry(
                calleeNumber = obj.str("callee_number"),
                status = obj.str("status"),
                sipStatusCode = obj.intVal("sip_status_code", 0),
                hangupCause = obj.str("hangup_cause"),
                startTime = obj.str("start_time"),
                durationSec = obj.longVal("duration", 0L),
                billableDurationSec = obj.longVal("billable_duration", 0L),
                callCost = obj.dbl("call_cost", 0.0),
                ratePerMinute = obj.dbl("rate_per_minute", 0.0),
                network = obj.str("network"),
                pdd = obj.dbl("pdd", 0.0),
            )
        }.orEmpty()

        val payments = me.arrOrNull("payments")?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            PaymentEntry(
                amount = obj.dbl("amount", 0.0),
                type = obj.str("type"),
                description = obj.str("description"),
                balanceAfter = obj.dbl("balance_after", 0.0),
                createdAt = obj.str("created_at"),
            )
        }.orEmpty()

        val rates = parseRates(me.arrOrNull("rate_plan_entries"))

        return ProviderStats(
            balance = BalanceInfo(balance, currency),
            billingType = me.str("billing_type", "prepaid"),
            creditLimit = me.dbl("credit_limit", 0.0),
            isActive = me.boolVal("is_active", true),
            ratePlanName = me.str("rate_plan_name"),
            concurrentLimit = me.intVal("concurrent_limit", 0),
            callerId = me.str("callerid"),
            callForwardEnabled = me.boolVal("call_forward_enabled", false),
            callForwardNumber = me.str("call_forward_number"),
            dashboard = dashboard,
            cdrs = cdrs,
            payments = payments,
            rates = rates,
        )
    }

    private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

    internal fun JsonObject.str(key: String, fallback: String = ""): String {
        val prim = primitive(key) ?: return fallback
        if (prim.isString) return prim.content
        return if (prim.content == "null") fallback else prim.content
    }

    internal fun JsonObject.dblOrNull(key: String): Double? = primitive(key)?.doubleOrNull

    internal fun JsonObject.dbl(key: String, fallback: Double = 0.0): Double =
        primitive(key)?.doubleOrNull ?: fallback

    internal fun JsonObject.intVal(key: String, fallback: Int = 0): Int =
        primitive(key)?.intOrNull ?: fallback

    internal fun JsonObject.longVal(key: String, fallback: Long = 0L): Long =
        primitive(key)?.longOrNull ?: fallback

    internal fun JsonObject.boolVal(key: String, fallback: Boolean = false): Boolean =
        primitive(key)?.booleanOrNull ?: fallback

    internal fun JsonObject.arrOrNull(key: String): JsonArray? = runCatching {
        this[key]?.jsonArray
    }.getOrNull()
}
