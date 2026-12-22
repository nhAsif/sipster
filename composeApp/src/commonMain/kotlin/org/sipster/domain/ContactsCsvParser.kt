package org.sipster.domain

import org.sipster.storage.ContactEntry
import org.sipster.storage.SipStorage

/**
 * Parses Google Contacts CSV exports (and simple Name/Phone CSV files) into [ContactEntry] rows.
 *
 * Handles UTF-8 BOM, RFC 4180 quoting, multi-number `:::` delimiters, `Phone N - Value` columns,
 * USSD codes, Unicode names/emojis, and duplicate normalization.
 */
object ContactsCsvParser {

    const val SOURCE_CSV = "csv"

    private val PHONE_VALUE_COLUMN_REGEX = Regex("""^phone\s+\d+\s*-\s*value$""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun parse(rawCsv: String, limit: Int = 2000): List<ContactEntry> {
        val cleaned = rawCsv.removePrefix("\uFEFF")
        val rows = parseCsvRows(cleaned)
        if (rows.isEmpty()) {
            throw IllegalArgumentException("CSV file is empty")
        }

        val header = rows.first().map { it.trim() }
        val headerIndex = header.withIndex().associate { (index, name) -> name.lowercase() to index }

        val firstNameIdx = headerIndex["first name"]
        val middleNameIdx = headerIndex["middle name"]
        val lastNameIdx = headerIndex["last name"]
        val prefixIdx = headerIndex["name prefix"]
        val suffixIdx = headerIndex["name suffix"]
        val nicknameIdx = headerIndex["nickname"]
        val fileAsIdx = headerIndex["file as"]
        val orgNameIdx = headerIndex["organization name"]
        val fullNameIndices = listOfNotNull(
            headerIndex["display name"],
            headerIndex["full name"],
            headerIndex["name"],
        )

        val phoneIndices = buildList {
            for ((index, col) in header.withIndex()) {
                if (PHONE_VALUE_COLUMN_REGEX.matches(col)) {
                    add(index)
                }
            }
            if (isEmpty()) {
                listOf("phone", "phone number", "number", "mobile", "telephone", "tel").forEach { key ->
                    headerIndex[key]?.let(::add)
                }
            }
        }

        if (phoneIndices.isEmpty()) {
            throw IllegalArgumentException("CSV file has no phone number columns (expected 'Phone 1 - Value' or 'Phone')")
        }

        val result = ArrayList<ContactEntry>()
        val seen = HashSet<String>()

        for (rowIndex in 1 until rows.size) {
            if (result.size >= limit) break
            val row = rows[rowIndex]
            if (row.all { it.isBlank() }) continue

            val rawName = resolveDisplayName(
                row = row,
                firstNameIdx = firstNameIdx,
                middleNameIdx = middleNameIdx,
                lastNameIdx = lastNameIdx,
                prefixIdx = prefixIdx,
                suffixIdx = suffixIdx,
                nicknameIdx = nicknameIdx,
                fileAsIdx = fileAsIdx,
                orgNameIdx = orgNameIdx,
                fullNameIndices = fullNameIndices,
            )

            for (phoneIdx in phoneIndices) {
                val cell = row.getOrNull(phoneIdx).orEmpty()
                if (cell.isBlank()) continue
                val parts = cell.split(":::")
                for (part in parts) {
                    if (result.size >= limit) break
                    val number = normalizeWhitespace(part)
                    if (number.isEmpty()) continue
                    val displayName = rawName.ifEmpty { number }
                    val dedupKey = "${displayName.lowercase()}|${normalizePhoneKey(number)}"
                    if (!seen.add(dedupKey)) continue

                    result.add(
                        ContactEntry(
                            id = "${SOURCE_CSV}_${stableHash(dedupKey)}",
                            displayName = displayName,
                            number = number,
                            t9Digits = SipStorage.computeT9Digits(displayName),
                            source = SOURCE_CSV,
                        ),
                    )
                }
            }
        }

        if (result.isEmpty()) {
            throw IllegalArgumentException("No contacts with phone numbers were found in the CSV file")
        }

        return result.sortedWith(
            compareBy<ContactEntry>({ it.displayName.lowercase() }, { it.number }),
        )
    }

    private fun resolveDisplayName(
        row: List<String>,
        firstNameIdx: Int?,
        middleNameIdx: Int?,
        lastNameIdx: Int?,
        prefixIdx: Int?,
        suffixIdx: Int?,
        nicknameIdx: Int?,
        fileAsIdx: Int?,
        orgNameIdx: Int?,
        fullNameIndices: List<Int>,
    ): String {
        val structured = listOfNotNull(firstNameIdx, middleNameIdx, lastNameIdx)
            .mapNotNull { idx -> row.getOrNull(idx)?.let(::normalizeWhitespace)?.takeIf { it.isNotEmpty() } }
            .joinToString(" ")
        if (structured.isNotEmpty()) return structured

        for (idx in fullNameIndices) {
            val value = row.getOrNull(idx)?.let(::normalizeWhitespace).orEmpty()
            if (value.isNotEmpty()) return value
        }

        val fallbackParts = listOfNotNull(prefixIdx, suffixIdx)
            .mapNotNull { idx -> row.getOrNull(idx)?.let(::normalizeWhitespace)?.takeIf { it.isNotEmpty() } }
            .joinToString(" ")
        if (fallbackParts.isNotEmpty()) return fallbackParts

        for (idx in listOfNotNull(nicknameIdx, fileAsIdx, orgNameIdx)) {
            val value = row.getOrNull(idx)?.let(::normalizeWhitespace).orEmpty()
            if (value.isNotEmpty()) return value
        }

        return ""
    }

    private fun normalizeWhitespace(value: String): String =
        value.trim().replace(WHITESPACE_REGEX, " ")

    private fun normalizePhoneKey(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (digits.isNotEmpty()) digits else number.trim().lowercase()
    }

    private fun stableHash(value: String): String {
        // 64-bit FNV-1a hash formatted in unsigned hex for deterministic cross-platform IDs
        var hash = -0x340d631b7bdddcdbL
        for (ch in value) {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash.toULong().toString(16)
    }

    internal fun parseCsvRows(input: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        rows.add(row)
                        row = ArrayList()
                        if (i + 1 < input.length && input[i + 1] == '\n') {
                            i++
                        }
                    }
                    '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        rows.add(row)
                        row = ArrayList()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }

        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }

        return rows
    }
}
