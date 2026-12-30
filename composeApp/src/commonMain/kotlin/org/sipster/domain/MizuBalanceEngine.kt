package org.sipster.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import org.sipster.storage.SavedAccount
import org.sipster.storage.currentEpochMs
import kotlin.math.abs
import kotlin.math.roundToLong

enum class MizuBalanceSource(val label: String) {
    SIP_REGISTER("SIP REGISTER"),
    SIP_SUBSCRIBE_NOTIFY("SIP NOTIFY"),
    SIP_MESSAGE("SIP MESSAGE"),
    SIP_INFO("SIP INFO"),
    SIP_CALL("SIP Call"),
    SIP_RAW_LOG("SIP Log"),
    HTTPS_URL("HTTPS URL"),
    BILLING_API("Billing API"),
}

enum class MizuBalanceTone {
    NEUTRAL,
    CRITICAL,
    LOW,
    NORMAL,
}

data class MizuParsedBalance(
    val amount: Double,
    val currency: String,
    val rawText: String,
    val source: MizuBalanceSource,
    val timestampMs: Long = currentEpochMs(),
) {
    val displayText: String
        get() = MizuBalanceEngine.formatDisplay(amount, currency)

    val compactText: String
        get() = MizuBalanceEngine.formatCompact(amount, currency)

    val tone: MizuBalanceTone
        get() = when {
            amount.isNaN() || amount.isInfinite() -> MizuBalanceTone.NEUTRAL
            amount <= 1.0 -> MizuBalanceTone.CRITICAL
            amount <= 5.0 -> MizuBalanceTone.LOW
            else -> MizuBalanceTone.NORMAL
        }
}

/**
 * Pure-Kotlin balance parser and template engine inspired by MizuDroid / softphone SIP billing conventions.
 *
 * Extracts balance and currency values from SIP signaling packets (status lines, custom headers,
 * Warning headers, Contact parameters, and bodies), raw RX SIP logs, HTTPS balance endpoints,
 * and billing REST APIs.
 */
object MizuBalanceEngine {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Priority-ordered SIP header names commonly used to carry account credit/balance. */
    val SIP_BALANCE_HEADER_NAMES: List<String> = listOf(
        "X-Balance",
        "X-Account-Balance",
        "X-Credit",
        "X-Credits",
        "X-Credit-Balance",
        "X-User-Balance",
        "X-Available-Balance",
        "X-Prepaid-Balance",
        "X-Mizu-Balance",
        "Balance",
        "Account-Balance",
        "Credit",
        "P-Balance",
        "P-Account-Balance",
        "P-Credit",
        "P-Available-Balance",
    )

    /** Priority-ordered SIP header names commonly used to carry currency codes or symbols. */
    val SIP_CURRENCY_HEADER_NAMES: List<String> = listOf(
        "X-Currency",
        "X-Balance-Currency",
        "X-Account-Currency",
        "X-Credit-Currency",
        "Currency",
        "P-Currency",
        "P-Balance-Currency",
    )

    private val BILLING_PROVIDER_TOKENS = listOf(
        "amarip",
        "webvoice",
        "banglacall",
        "103.170.231.10",
        "103.129.202.202",
    )

    private val LABELED_BALANCE_REGEX = Regex(
        pattern = """(?i)\b(?:balance|bal|credit|credits|amount|funds|available|account[\s_-]*balance)\b\s*[:=is\-]*\s*([৳$€£¥₹]|BDT|USD|EUR|GBP|INR|JPY|TK\.?|TAKA)?\s*(-?\d[\d,]*(?:\.\d{1,6})?)\s*([৳$€£¥₹]|BDT|USD|EUR|GBP|INR|JPY|TK\.?|TAKA)?""",
    )

    private val BARE_AMOUNT_REGEX = Regex(
        pattern = """^\s*([৳$€£¥₹]|BDT|USD|EUR|GBP|INR|JPY|TK\.?|TAKA)?\s*(-?\d[\d,]*(?:\.\d{1,6})?)\s*([৳$€£¥₹]|BDT|USD|EUR|GBP|INR|JPY|TK\.?|TAKA)?\s*$""",
        option = RegexOption.IGNORE_CASE,
    )

    private val VALUE_WITH_OPTIONAL_CURRENCY_REGEX = Regex(
        pattern = """([৳$€£¥₹]|BDT|USD|EUR|GBP|INR|JPY|TK\.?|TAKA)?\s*(-?\d[\d,]*(?:\.\d{1,6})?)\s*([৳$€£¥₹]|BDT|USD|EUR|GBP|INR|JPY|TK\.?|TAKA)?""",
        option = RegexOption.IGNORE_CASE,
    )

    private val KV_PAIR_REGEX = Regex(
        pattern = """(?i)\b(balance|bal|credit|credits|amount|available_balance|account_balance|currency|curr)\b\s*[:=]\s*["']?([^"'\r\n;,}&]+)["']?""",
    )

    private val XML_TAG_REGEX = Regex(
        pattern = """(?i)<([a-z0-9_:-]+)>\s*([^<]+?)\s*</\1>""",
    )

    private val CONTACT_PARAM_REGEX = Regex(
        pattern = """(?i);\s*(balance|credit|credits|amount|x-balance|currency|curr)\s*=\s*"?([^";,\s>]+)"?""",
    )

    private val WARNING_QUOTED_REGEX = Regex(
        pattern = """"([^"]+)"""",
    )

    private val TX_LOG_PREFIX_REGEX = Regex(
        pattern = """(?i)^\s*(?:\[[^\]]*]\s*)*(?:TX|SENT|OUT|OUTGOING|-->|>>>|send)\b""",
    )

    private val RX_LOG_PREFIX_REGEX = Regex(
        pattern = """(?i)^\s*(?:\[[^\]]*]\s*)*(?:RX|RECV|RECEIVED|IN|INCOMING|<--|<<<|receive)\b[:\s-]*""",
    )

    private val TEMPLATE_PERCENT_REGEX = Regex("""%([A-Za-z0-9_]+)%""")
    private val TEMPLATE_BRACE_REGEX = Regex("""\{([A-Za-z0-9_]+)\}""")
    private val TEMPLATE_WORD_REGEX = Regex("""\b(USERNAME|PASSWORD|AUTHUSER|DOMAIN|MD5CHECKSUM)\b""")

    private val BALANCE_KEYS_PRIORITY = listOf(
        "balance",
        "account_balance",
        "available_balance",
        "credit",
        "credits",
        "credit_balance",
        "bal",
        "amount",
        "main_balance",
        "user_balance",
        "wallet_balance",
    )

    private val CURRENCY_KEYS_PRIORITY = listOf(
        "currency",
        "currency_code",
        "balance_currency",
        "curr",
    )

    /** Normalizes currency symbols/aliases to standard ISO-like 3-letter codes. */
    fun normalizeCurrency(raw: String?, fallback: String = "BDT"): String {
        val cleaned = raw
            ?.trim()
            ?.trimEnd('.')
            ?.uppercase()
            .orEmpty()
        if (cleaned.isEmpty()) return fallback.uppercase()
        return when (cleaned) {
            "৳", "BDT", "TK", "TAKA", "BANGLADESH TAKA" -> "BDT"
            "$", "USD", "US$", "US DOLLAR" -> "USD"
            "€", "EUR", "EURO" -> "EUR"
            "£", "GBP", "POUND" -> "GBP"
            "₹", "INR", "RS", "RUPEE" -> "INR"
            "¥", "JPY", "YEN" -> "JPY"
            else -> if (cleaned.length in 2..5 && cleaned.all { it.isLetter() }) cleaned else fallback.uppercase()
        }
    }

    /** Returns the currency symbol for display when available. */
    fun currencySymbol(currency: String): String = when (normalizeCurrency(currency)) {
        "BDT" -> "\u09F3"
        "USD" -> "$"
        "EUR" -> "\u20AC"
        "GBP" -> "\u00A3"
        "INR" -> "\u20B9"
        "JPY" -> "\u00A5"
        else -> ""
    }

    /** Formats a numeric amount with grouping commas and two decimals (e.g. `1,234.50`). */
    fun formatGroupedTwoDecimals(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "0.00"
        val negative = value < 0.0
        val scaled = (abs(value) * 100.0).roundToLong()
        val whole = scaled / 100L
        val frac = (scaled % 100L).toString().padStart(2, '0')
        val wholeStr = whole.toString()
        val grouped = buildString(wholeStr.length + wholeStr.length / 3) {
            for (i in wholeStr.indices) {
                if (i > 0 && (wholeStr.length - i) % 3 == 0) append(',')
                append(wholeStr[i])
            }
        }
        return if (negative) "-$grouped.$frac" else "$grouped.$frac"
    }

    /** Formats a balance for detail views (e.g. `৳1,234.50 BDT` or `$12.50 USD`). */
    fun formatDisplay(amount: Double, currency: String): String {
        val code = normalizeCurrency(currency)
        val sym = currencySymbol(code)
        val num = formatGroupedTwoDecimals(amount)
        return if (sym.isNotEmpty()) "$sym$num $code" else "$num $code"
    }

    /**
     * Formats a balance compactly for chips and headers:
     * - `>= 1,000,000` -> `XM`
     * - `>= 100,000` -> `XK`
     * - otherwise -> `#,##0.00`
     */
    fun formatCompact(amount: Double, currency: String): String {
        val code = normalizeCurrency(currency)
        val sym = currencySymbol(code)
        val prefix = if (sym.isNotEmpty()) sym else ""
        val suffix = if (sym.isEmpty()) " $code" else ""
        val absVal = abs(amount)
        val sign = if (amount < 0.0) "-" else ""

        val numberPart = when {
            absVal >= 1_000_000.0 -> "${formatCompactDecimal(absVal / 1_000_000.0)}M"
            absVal >= 100_000.0 -> "${formatCompactDecimal(absVal / 1_000.0)}K"
            else -> formatGroupedTwoDecimals(absVal)
        }
        return "$sign$prefix$numberPart$suffix"
    }

    private fun formatCompactDecimal(value: Double): String {
        val roundedTenths = (value * 10.0).roundToLong()
        val whole = roundedTenths / 10L
        val tenth = roundedTenths % 10L
        return if (tenth == 0L) "$whole" else "$whole.$tenth"
    }

    /**
     * Extracts balance information from a raw SIP message, HTTPS response body, or billing API payload.
     */
    fun extractFromRawSipMessage(
        raw: String,
        source: MizuBalanceSource = MizuBalanceSource.SIP_REGISTER,
        nowMs: Long = currentEpochMs(),
    ): MizuParsedBalance? {
        if (raw.isBlank()) return null

        val normalized = raw.replace("\r\n", "\n")
        val isHttpLike = source == MizuBalanceSource.HTTPS_URL || source == MizuBalanceSource.BILLING_API

        // If it's a direct HTTPS/API response body without SIP headers, parse body immediately.
        if (isHttpLike && !normalized.trimStart().startsWith("SIP/2.0", ignoreCase = true)) {
            return parseBody(normalized, fallbackCurrency = "BDT", source = source, nowMs = nowMs, allowBareNumber = true)
        }

        val splitIdx = normalized.indexOf("\n\n")
        val headerSection = if (splitIdx >= 0) normalized.substring(0, splitIdx) else normalized
        val bodySection = if (splitIdx >= 0) normalized.substring(splitIdx + 2) else ""
        val headerLines = unfoldHeaderLines(headerSection)
        val headers = parseHeadersMap(headerLines)

        // 1. Determine currency from dedicated currency headers first.
        var detectedCurrency: String? = null
        for (name in SIP_CURRENCY_HEADER_NAMES) {
            val valStr = headers[name.lowercase()]?.firstOrNull()?.trim()
            if (!valStr.isNullOrEmpty()) {
                detectedCurrency = normalizeCurrency(valStr)
                break
            }
        }
        val fallbackCurrency = detectedCurrency ?: "BDT"

        // 2. Status line reason phrase (e.g. `SIP/2.0 200 OK (Balance: ৳12.50)`).
        val firstLine = headerLines.firstOrNull().orEmpty()
        if (firstLine.startsWith("SIP/", ignoreCase = true)) {
            val parts = firstLine.split(Regex("\\s+"), limit = 3)
            if (parts.size >= 3) {
                parseLabeledText(parts[2], fallbackCurrency, source, nowMs)?.let { return it }
            }
        }

        // 3. Dedicated SIP balance headers in priority order.
        for (name in SIP_BALANCE_HEADER_NAMES) {
            val values = headers[name.lowercase()].orEmpty()
            for (value in values) {
                parseHeaderValue(value, fallbackCurrency, source, nowMs)?.let { return it }
            }
        }

        // 4. Warning headers (e.g. `Warning: 399 sip.host "Balance: 10.25 USD"`).
        for (warning in headers["warning"].orEmpty()) {
            val quoted = WARNING_QUOTED_REGEX.findAll(warning).map { it.groupValues[1] }.toList()
            val candidates = if (quoted.isNotEmpty()) quoted else listOf(warning)
            for (candidate in candidates) {
                parseLabeledText(candidate, fallbackCurrency, source, nowMs)?.let { return it }
            }
        }

        // 5. Contact header parameters (e.g. `<sip:user@host>;balance=12.50;currency=BDT`).
        for (contact in headers["contact"].orEmpty()) {
            var paramAmount: Double? = null
            var paramCurrency: String? = detectedCurrency
            var paramRaw = ""
            for (match in CONTACT_PARAM_REGEX.findAll(contact)) {
                val key = match.groupValues[1].lowercase()
                val rawVal = match.groupValues[2].trim()
                if (key == "currency" || key == "curr") {
                    paramCurrency = normalizeCurrency(rawVal)
                } else if (paramAmount == null) {
                    val parsed = parseAmountAndCurrency(rawVal, paramCurrency ?: fallbackCurrency)
                    if (parsed != null) {
                        paramAmount = parsed.first
                        if (parsed.second != null) paramCurrency = parsed.second
                        paramRaw = match.value.trimStart(';', ' ')
                    }
                }
            }
            if (paramAmount != null) {
                return MizuParsedBalance(
                    amount = paramAmount,
                    currency = normalizeCurrency(paramCurrency ?: fallbackCurrency),
                    rawText = paramRaw,
                    source = source,
                    timestampMs = nowMs,
                )
            }
        }

        // 6. Message body (JSON, XML, KV, labeled text, or bare number for HTTPS/BILLING_API).
        if (bodySection.isNotBlank()) {
            parseBody(
                body = bodySection,
                fallbackCurrency = fallbackCurrency,
                source = source,
                nowMs = nowMs,
                allowBareNumber = isHttpLike,
            )?.let { return it }
        }

        return null
    }

    /**
     * Parses a raw SIP log line, ignoring outgoing (TX) entries and extracting balance from RX entries.
     */
    fun extractFromRawSipLogMessage(
        logLine: String,
        nowMs: Long = currentEpochMs(),
    ): MizuParsedBalance? {
        if (logLine.isBlank()) return null
        if (TX_LOG_PREFIX_REGEX.containsMatchIn(logLine)) return null
        val cleaned = RX_LOG_PREFIX_REGEX.replaceFirst(logLine, "")
        return extractFromRawSipMessage(
            raw = cleaned,
            source = MizuBalanceSource.SIP_RAW_LOG,
            nowMs = nowMs,
        )
    }

    /**
     * Attempts to match a raw SIP packet's `To`, `From`, or `Contact` URI against saved accounts.
     */
    fun matchAccountIdForRawSipPacket(raw: String, accounts: List<SavedAccount>): String? {
        if (raw.isBlank() || accounts.isEmpty()) return null
        val normalized = raw.replace("\r\n", "\n")
        val headerSection = normalized.substringBefore("\n\n")
        val headers = parseHeadersMap(unfoldHeaderLines(headerSection))

        val candidateValues = buildList {
            addAll(headers["to"].orEmpty())
            addAll(headers["from"].orEmpty())
            addAll(headers["contact"].orEmpty())
            addAll(headers["p-asserted-identity"].orEmpty())
            addAll(headers["authorization"].orEmpty())
            addAll(headers["via"].orEmpty())
        }.joinToString("\n").lowercase()

        // Prefer exact username@server match first.
        accounts.firstOrNull { account ->
            val user = account.username.trim().lowercase()
            val server = account.server.trim().lowercase()
            user.isNotEmpty() && server.isNotEmpty() && candidateValues.contains("$user@$server")
        }?.let { return it.id }

        // Next match username + server independently inside SIP headers.
        accounts.firstOrNull { account ->
            val user = account.username.trim().lowercase()
            val server = account.server.trim().lowercase()
            user.isNotEmpty() && server.isNotEmpty() &&
                candidateValues.contains(user) && candidateValues.contains(server)
        }?.let { return it.id }

        // Finally match sip:<username> or user="<username>" in headers.
        accounts.firstOrNull { account ->
            val user = account.username.trim().lowercase()
            if (user.isEmpty()) return@firstOrNull false
            val escaped = Regex.escape(user)
            Regex("""(?:sip:|username=")$escaped(?:@|;|>|:|"|\b)""").containsMatchIn(candidateValues)
        }?.let { return it.id }

        return null
    }

    /**
     * Returns true when [serverOrDomain] belongs to a known REST billing provider supported by SIPster.
     */
    fun isBillingRestProvider(serverOrDomain: String): Boolean {
        val normalized = serverOrDomain.trim().lowercase()
        if (normalized.isEmpty()) return false
        return BILLING_PROVIDER_TOKENS.any { normalized.contains(it) }
    }

    /**
     * Expands placeholders in a balance endpoint URL template.
     * Supports `%TOKEN%`, `{TOKEN}`, and word-boundary `TOKEN` for:
     * `USERNAME`, `PASSWORD`, `AUTHUSER`, `DOMAIN`, and `MD5CHECKSUM`.
     *
     * `MD5CHECKSUM` is computed as lowercase hex MD5 of `username:password` (or `authUser:password` if `domain` blank).
     */
    fun expandUrlTemplate(
        template: String,
        username: String,
        password: String,
        authUser: String = username,
        domain: String = "",
    ): String {
        if (template.isBlank()) return template
        val md5Seed = if (domain.isNotBlank()) "$authUser:$domain:$password" else "$username:$password"
        val md5Hex = md5Hex(md5Seed)
        val tokens = mapOf(
            "USERNAME" to urlEncode(username),
            "PASSWORD" to urlEncode(password),
            "AUTHUSER" to urlEncode(authUser),
            "DOMAIN" to urlEncode(domain),
            "MD5CHECKSUM" to md5Hex,
        )

        var result = TEMPLATE_PERCENT_REGEX.replace(template) { match ->
            tokens[match.groupValues[1].uppercase()] ?: match.value
        }
        result = TEMPLATE_BRACE_REGEX.replace(result) { match ->
            tokens[match.groupValues[1].uppercase()] ?: match.value
        }
        result = TEMPLATE_WORD_REGEX.replace(result) { match ->
            tokens[match.groupValues[1].uppercase()] ?: match.value
        }
        return result
    }

    /** Pure-Kotlin RFC 3986 percent-encoder for URL query/path template values. */
    fun urlEncode(value: String): String {
        val bytes = value.encodeToByteArray()
        val hex = "0123456789ABCDEF"
        return buildString(bytes.size * 2) {
            for (b in bytes) {
                val c = b.toInt() and 0xFF
                val isUnreserved =
                    (c in 'A'.code..'Z'.code) ||
                        (c in 'a'.code..'z'.code) ||
                        (c in '0'.code..'9'.code) ||
                        c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
                if (isUnreserved) {
                    append(c.toChar())
                } else {
                    append('%')
                    append(hex[c ushr 4])
                    append(hex[c and 0x0F])
                }
            }
        }
    }

    /** Pure-Kotlin RFC 1321 MD5 lowercase hex digest for `commonMain`. */
    fun md5Hex(input: String): String {
        val message = input.encodeToByteArray()
        val msgLenBytes = message.size
        val numBlocks = ((msgLenBytes + 8) ushr 6) + 1
        val totalLen = numBlocks shl 6
        val padded = ByteArray(totalLen)
        message.copyInto(padded)
        padded[msgLenBytes] = 0x80.toByte()

        val bitLen = msgLenBytes.toLong() * 8L
        for (i in 0 until 8) {
            padded[totalLen - 8 + i] = ((bitLen ushr (8 * i)) and 0xFFL).toByte()
        }

        val shiftAmts = intArrayOf(
            7, 12, 17, 22,
            5, 9, 14, 20,
            4, 11, 16, 23,
            6, 10, 15, 21,
        )
        val tableT = IntArray(64) { i ->
            ((kotlin.math.abs(kotlin.math.sin((i + 1).toDouble())) * 4294967296.0).toLong() and 0xFFFFFFFFL).toInt()
        }

        var a0 = 0x67452301
        var b0 = 0xefcdab89.toInt()
        var c0 = 0x98badcfe.toInt()
        var d0 = 0x10325476

        val buffer = IntArray(16)
        for (i in 0 until numBlocks) {
            val blockOffset = i shl 6
            for (j in 0 until 16) {
                val idx = blockOffset + (j shl 2)
                buffer[j] = (padded[idx].toInt() and 0xFF) or
                    ((padded[idx + 1].toInt() and 0xFF) shl 8) or
                    ((padded[idx + 2].toInt() and 0xFF) shl 16) or
                    ((padded[idx + 3].toInt() and 0xFF) shl 24)
            }

            var a = a0
            var b = b0
            var c = c0
            var d = d0

            for (j in 0 until 64) {
                val div16 = j ushr 4
                val f: Int
                val g: Int
                when (div16) {
                    0 -> {
                        f = (b and c) or (b.inv() and d)
                        g = j
                    }
                    1 -> {
                        f = (d and b) or (d.inv() and c)
                        g = (5 * j + 1) and 0x0F
                    }
                    2 -> {
                        f = b xor c xor d
                        g = (3 * j + 5) and 0x0F
                    }
                    else -> {
                        f = c xor (b or d.inv())
                        g = (7 * j) and 0x0F
                    }
                }
                val temp = d
                d = c
                c = b
                val shift = shiftAmts[(div16 shl 2) or (j and 3)]
                val sum = a + f + buffer[g] + tableT[j]
                b += sum.rotateLeft(shift)
                a = temp
            }

            a0 += a
            b0 += b
            c0 += c
            d0 += d
        }

        val digest = ByteArray(16)
        val state = intArrayOf(a0, b0, c0, d0)
        for (i in 0 until 4) {
            val word = state[i]
            digest[i * 4] = (word and 0xFF).toByte()
            digest[i * 4 + 1] = ((word ushr 8) and 0xFF).toByte()
            digest[i * 4 + 2] = ((word ushr 16) and 0xFF).toByte()
            digest[i * 4 + 3] = ((word ushr 24) and 0xFF).toByte()
        }

        val hex = "0123456789abcdef"
        return buildString(32) {
            for (b in digest) {
                val v = b.toInt() and 0xFF
                append(hex[v ushr 4])
                append(hex[v and 0x0F])
            }
        }
    }

    private fun Int.rotateLeft(bits: Int): Int = (this shl bits) or (this ushr (32 - bits))

    private fun unfoldHeaderLines(headerSection: String): List<String> {
        val rawLines = headerSection.split('\n')
        val out = ArrayList<String>(rawLines.size)
        for (line in rawLines) {
            if (line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t') && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + " " + line.trim()
            } else {
                out.add(line)
            }
        }
        return out
    }

    private fun parseHeadersMap(lines: List<String>): Map<String, MutableList<String>> {
        val map = LinkedHashMap<String, MutableList<String>>()
        for (line in lines) {
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val name = line.substring(0, colonIdx).trim().lowercase()
            val value = line.substring(colonIdx + 1).trim()
            map.getOrPut(name) { mutableListOf() }.add(value)
        }
        return map
    }

    private fun parseHeaderValue(
        rawValue: String,
        fallbackCurrency: String,
        source: MizuBalanceSource,
        nowMs: Long,
    ): MizuParsedBalance? {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return null
        val parsed = parseAmountAndCurrency(trimmed, fallbackCurrency) ?: return null
        return MizuParsedBalance(
            amount = parsed.first,
            currency = normalizeCurrency(parsed.second ?: fallbackCurrency),
            rawText = trimmed,
            source = source,
            timestampMs = nowMs,
        )
    }

    private fun parseBody(
        body: String,
        fallbackCurrency: String,
        source: MizuBalanceSource,
        nowMs: Long,
        allowBareNumber: Boolean,
    ): MizuParsedBalance? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null

        // JSON object
        if (trimmed.startsWith("{")) {
            parseJsonBody(trimmed, fallbackCurrency, source, nowMs)?.let { return it }
        }

        // XML snippet
        if (trimmed.contains('<') && trimmed.contains('>')) {
            parseXmlBody(trimmed, fallbackCurrency, source, nowMs)?.let { return it }
        }

        // Key-value pairs
        parseKvBody(trimmed, fallbackCurrency, source, nowMs)?.let { return it }

        // Labeled text
        parseLabeledText(trimmed, fallbackCurrency, source, nowMs)?.let { return it }

        // Bare number (only for HTTPS URL / Billing API responses)
        if (allowBareNumber) {
            val match = BARE_AMOUNT_REGEX.matchEntire(trimmed)
            if (match != null) {
                val curBefore = match.groupValues[1].takeIf { it.isNotBlank() }
                val numStr = match.groupValues[2].replace(",", "")
                val curAfter = match.groupValues[3].takeIf { it.isNotBlank() }
                val amount = numStr.toDoubleOrNull()
                if (amount != null) {
                    val currency = normalizeCurrency(curBefore ?: curAfter ?: fallbackCurrency)
                    return MizuParsedBalance(
                        amount = amount,
                        currency = currency,
                        rawText = trimmed,
                        source = source,
                        timestampMs = nowMs,
                    )
                }
            }
        }

        return null
    }

    private fun parseJsonBody(
        body: String,
        fallbackCurrency: String,
        source: MizuBalanceSource,
        nowMs: Long,
    ): MizuParsedBalance? {
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        var currency: String? = null
        var amount: Double? = null
        var rawText = ""

        fun inspect(current: JsonObject) {
            if (currency == null) {
                for (key in CURRENCY_KEYS_PRIORITY) {
                    val entry = current.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value as? JsonPrimitive
                    if (entry != null && entry.content.isNotBlank() && entry.content != "null") {
                        currency = normalizeCurrency(entry.content)
                        break
                    }
                }
            }
            if (amount == null) {
                for (key in BALANCE_KEYS_PRIORITY) {
                    val entry = current.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value as? JsonPrimitive
                    if (entry != null) {
                        val dbl = entry.doubleOrNull ?: parseAmountAndCurrency(entry.content, currency ?: fallbackCurrency)?.first
                        if (dbl != null) {
                            amount = dbl
                            val parsedCur = parseAmountAndCurrency(entry.content, null)?.second
                            if (parsedCur != null && currency == null) currency = parsedCur
                            rawText = "$key=${entry.content}"
                            break
                        }
                    }
                }
            }
            if (amount == null) {
                for (nested in current.values) {
                    if (nested is JsonObject) inspect(nested)
                    if (amount != null) break
                }
            }
        }

        inspect(obj)
        val finalAmount = amount ?: return null
        return MizuParsedBalance(
            amount = finalAmount,
            currency = normalizeCurrency(currency ?: fallbackCurrency),
            rawText = rawText,
            source = source,
            timestampMs = nowMs,
        )
    }

    private fun parseXmlBody(
        body: String,
        fallbackCurrency: String,
        source: MizuBalanceSource,
        nowMs: Long,
    ): MizuParsedBalance? {
        val tags = LinkedHashMap<String, String>()
        for (match in XML_TAG_REGEX.findAll(body)) {
            val tag = match.groupValues[1].substringAfter(':').lowercase()
            tags[tag] = match.groupValues[2].trim()
        }
        val currency = CURRENCY_KEYS_PRIORITY.firstNotNullOfOrNull { key ->
            tags[key]?.takeIf { it.isNotBlank() }?.let { normalizeCurrency(it) }
        }
        for (key in BALANCE_KEYS_PRIORITY) {
            val rawVal = tags[key] ?: continue
            val parsed = parseAmountAndCurrency(rawVal, currency ?: fallbackCurrency) ?: continue
            return MizuParsedBalance(
                amount = parsed.first,
                currency = normalizeCurrency(parsed.second ?: currency ?: fallbackCurrency),
                rawText = "<$key>$rawVal</$key>",
                source = source,
                timestampMs = nowMs,
            )
        }
        return null
    }

    private fun parseKvBody(
        body: String,
        fallbackCurrency: String,
        source: MizuBalanceSource,
        nowMs: Long,
    ): MizuParsedBalance? {
        val pairs = LinkedHashMap<String, String>()
        for (match in KV_PAIR_REGEX.findAll(body)) {
            pairs[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
        }
        val currency = CURRENCY_KEYS_PRIORITY.firstNotNullOfOrNull { key ->
            pairs[key]?.takeIf { it.isNotBlank() }?.let { normalizeCurrency(it) }
        }
        for (key in BALANCE_KEYS_PRIORITY) {
            val rawVal = pairs[key] ?: continue
            val parsed = parseAmountAndCurrency(rawVal, currency ?: fallbackCurrency) ?: continue
            return MizuParsedBalance(
                amount = parsed.first,
                currency = normalizeCurrency(parsed.second ?: currency ?: fallbackCurrency),
                rawText = "$key=$rawVal",
                source = source,
                timestampMs = nowMs,
            )
        }
        return null
    }

    private fun parseLabeledText(
        text: String,
        fallbackCurrency: String,
        source: MizuBalanceSource,
        nowMs: Long,
    ): MizuParsedBalance? {
        val match = LABELED_BALANCE_REGEX.find(text) ?: return null
        val curBefore = match.groupValues[1].takeIf { it.isNotBlank() }
        val amount = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: return null
        val curAfter = match.groupValues[3].takeIf { it.isNotBlank() }
        return MizuParsedBalance(
            amount = amount,
            currency = normalizeCurrency(curBefore ?: curAfter ?: fallbackCurrency),
            rawText = match.value.trim(),
            source = source,
            timestampMs = nowMs,
        )
    }

    private fun parseAmountAndCurrency(raw: String, fallbackCurrency: String?): Pair<Double, String?>? {
        val match = VALUE_WITH_OPTIONAL_CURRENCY_REGEX.find(raw) ?: return null
        val curBefore = match.groupValues[1].takeIf { it.isNotBlank() }
        val amount = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: return null
        val curAfter = match.groupValues[3].takeIf { it.isNotBlank() }
        val cur = (curBefore ?: curAfter)?.let { normalizeCurrency(it) } ?: fallbackCurrency
        return amount to cur
    }
}
