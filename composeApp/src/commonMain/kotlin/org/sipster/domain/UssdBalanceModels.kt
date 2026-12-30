package org.sipster.domain

import kotlinx.serialization.Serializable
import org.sipster.storage.currentEpochMs

@Serializable
data class SimUssdOption(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String = "",
    val displayName: String = "",
    val mccMnc: String = "",
    val phoneNumber: String = "",
    val detectedCarrier: CarrierPortalType? = null,
) {
    val label: String
        get() = buildString {
            append("SIM ${slotIndex + 1}")
            val name = displayName.ifBlank { carrierName }.ifBlank { detectedCarrier?.displayName.orEmpty() }
            if (name.isNotBlank()) append(" · $name")
        }
}

@Serializable
data class UssdBalanceResult(
    val subscriptionId: Int,
    val ussdCode: String,
    val rawResponse: String,
    val mainBalanceText: String = "",
    val balanceAmount: Double? = null,
    val validityText: String = "",
    val fetchedAtMs: Long = currentEpochMs(),
    val success: Boolean = true,
    val errorMessage: String = "",
    val isInteractiveMenu: Boolean = false,
)

object UssdCarrierDetector {
    /**
     * Detects a Bangladesh [CarrierPortalType] from a carrier/display name and optional MCC+MNC string.
     */
    fun detect(carrierName: String, displayName: String = "", mccMnc: String = ""): CarrierPortalType? {
        val combined = "$carrierName $displayName".lowercase()
        when {
            combined.contains("airtel") || combined.contains("cirkle") -> return CarrierPortalType.AIRTEL_CIRKLE
            combined.contains("grameen") || combined.contains("skitto") ||
                Regex("""\bgp\b""").containsMatchIn(combined) -> return CarrierPortalType.GP
            combined.contains("banglalink") || combined.contains("oraskom") ||
                Regex("""\bbl\b""").containsMatchIn(combined) -> return CarrierPortalType.BANGLALINK
            combined.contains("teletalk") -> return CarrierPortalType.TELETALK
            combined.contains("robi") || combined.contains("axiata") -> return CarrierPortalType.ROBI
        }

        val normalizedMccMnc = mccMnc.filter { it.isDigit() }
        if (normalizedMccMnc.startsWith("470") && normalizedMccMnc.length >= 5) {
            return when (normalizedMccMnc.substring(3, 5)) {
                "01" -> CarrierPortalType.GP
                "02" -> CarrierPortalType.ROBI
                "03" -> CarrierPortalType.BANGLALINK
                "04" -> CarrierPortalType.TELETALK
                "07" -> CarrierPortalType.AIRTEL_CIRKLE
                else -> null
            }
        }
        return null
    }
}

object UssdBalanceParser {
    // Prefer explicitly labeled balance matches first so promotional prices (e.g. "29Tk for 1GB")
    // appearing before the actual balance never win.
    private val labeledBalanceRegex = Regex(
        """(?i)(?:(?:main|your|current|core)?\s*(?:acc(?:ount)?\s*)?bal(?:ance)?)\s*(?:is|:|=|-)?\s*(?:(?:Tk\.?|BDT|taka|৳)\s*)?(-?[0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
    )
    private val currencyBeforeAmountRegex = Regex(
        """(?i)(?:Tk\.?|BDT|৳)\s*(-?[0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
    )
    private val amountBeforeCurrencyRegex = Regex(
        """(?i)(-?[0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:Tk\.?|BDT|taka)\b""",
    )
    private val expiryRegex = Regex(
        """(?i)\b(?:validity|valid\s*(?:till|until|up\s*to|thru|date)?|val\.?|expir(?:y|es|e)\s*(?:date|on)?|exp\.?\s*(?:date)?)\s*(?:is|:|=|-)?\s*(\d{1,2}[/\-.]\d{1,2}[/\-.]\d{2,4}|\d{4}[/\-.]\d{1,2}[/\-.]\d{1,2}|\d{1,2}[\s\-/][A-Za-z]{3,9}[\s\-/,]*\d{2,4}|\d{1,2}\s+[A-Za-z]{3,9})""",
    )
    private val nonBalanceErrorHints = listOf(
        "mmi complete",
        "connection problem",
        "invalid mmi",
        "wrong input",
        "invalid input",
        "invalid choice",
        "session expired",
        "session closed",
        "session terminated",
        "system error",
        "unable to process",
        "service unavailable",
        "service not available",
        "try again later",
        "please try again",
    )

    /**
     * Parses a USSD balance response from Grameenphone, Robi, Airtel, Banglalink, or Teletalk
     * into a structured [UssdBalanceResult].
     *
     * A response is only marked `success = true` when a numeric balance amount is actually extracted.
     * Generic carrier/MMI completion or error messages (e.g. `"MMI complete."`,
     * `"Sorry, you have given wrong input"`) return `success = false` so callers preserve any
     * previously cached balance and surface the real error.
     */
    fun parse(
        rawResponse: String,
        ussdCode: String,
        subscriptionId: Int = -1,
        fetchedAtMs: Long = currentEpochMs(),
    ): UssdBalanceResult {
        val rawTrimmed = rawResponse.trim()
        val cleaned = rawTrimmed.replace('\r', ' ').replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) {
            return UssdBalanceResult(
                subscriptionId = subscriptionId,
                ussdCode = ussdCode.trim(),
                rawResponse = rawTrimmed,
                fetchedAtMs = fetchedAtMs,
                success = false,
                errorMessage = "Empty USSD response",
            )
        }

        // Split primary balance segment before ';' promo blurbs so promotional amounts/dates
        // do not shadow the actual account balance or expiry.
        val primarySegment = cleaned.substringBefore(';').trim()
        val amount = extractAmount(primarySegment) ?: extractAmount(cleaned)
        val validity = extractValidity(primarySegment).ifBlank { extractValidity(cleaned) }

        if (amount == null) {
            val lower = cleaned.lowercase()
            val errorMessage = when {
                lower == "mmi complete." || lower == "mmi complete" ->
                    "Carrier closed USSD with no balance"
                nonBalanceErrorHints.any { lower.contains(it) } ->
                    cleaned.take(96)
                else ->
                    "No balance found: ${cleaned.take(72)}"
            }
            return UssdBalanceResult(
                subscriptionId = subscriptionId,
                ussdCode = ussdCode.trim(),
                rawResponse = rawTrimmed,
                validityText = validity,
                fetchedAtMs = fetchedAtMs,
                success = false,
                errorMessage = errorMessage,
            )
        }

        val mainText = "\u09F3${MizuBalanceEngine.formatGroupedTwoDecimals(amount)}"
        return UssdBalanceResult(
            subscriptionId = subscriptionId,
            ussdCode = ussdCode.trim(),
            rawResponse = rawTrimmed,
            mainBalanceText = mainText,
            balanceAmount = amount,
            validityText = validity,
            fetchedAtMs = fetchedAtMs,
            success = true,
            errorMessage = "",
        )
    }

    /** Applies a successful [UssdBalanceResult] onto a [CarrierPortalSnapshot]. */
    fun applyToSnapshot(
        existing: CarrierPortalSnapshot?,
        carrierType: CarrierPortalType,
        result: UssdBalanceResult,
        simOption: SimUssdOption? = null,
    ): CarrierPortalSnapshot {
        val normalizedPhone = simOption?.phoneNumber
            ?.takeIf { it.isNotBlank() }
            ?.let { CarrierBalanceParsers.normalizeBdMsisdn(it) ?: it }
            ?: existing?.phoneNumber.orEmpty()
        val id = existing?.id ?: "${carrierType.id}-${normalizedPhone.ifEmpty { result.subscriptionId.takeIf { it >= 0 }?.let { "sim$it" } ?: result.fetchedAtMs.toString() }}"

        return (existing ?: CarrierPortalSnapshot(
            id = id,
            type = carrierType,
            label = if (normalizedPhone.isNotEmpty()) "${carrierType.displayName} $normalizedPhone" else carrierType.displayName,
            phoneNumber = normalizedPhone,
            enabled = true,
            showValidity = true,
        )).copy(
            type = carrierType,
            phoneNumber = normalizedPhone.ifBlank { existing?.phoneNumber.orEmpty() },
            mainBalanceText = result.mainBalanceText.ifBlank { existing?.mainBalanceText.orEmpty() },
            validityText = result.validityText.ifBlank { existing?.validityText.orEmpty() },
            ussdCode = result.ussdCode.ifBlank { existing?.ussdCode.orEmpty() },
            subscriptionId = result.subscriptionId.takeIf { it >= 0 } ?: existing?.subscriptionId,
            lastUssdResponse = result.rawResponse,
            lastUpdatedMs = result.fetchedAtMs,
            requiresReauth = false,
            errorMessage = "",
        )
    }

    private fun extractAmount(text: String): Double? {
        if (text.isEmpty()) return null
        val match = labeledBalanceRegex.find(text)
            ?: currencyBeforeAmountRegex.find(text)
            ?: amountBeforeCurrencyRegex.find(text)
            ?: return null
        return match.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
    }

    private fun extractValidity(text: String): String {
        if (text.isEmpty()) return ""
        val match = expiryRegex.find(text) ?: return ""
        return match.groupValues.getOrNull(1)?.trim()?.trimEnd('.', ',', ';').orEmpty()
    }
}
