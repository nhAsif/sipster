package org.sipster.domain

import org.sipster.storage.ContactEntry
import org.sipster.storage.SipStorage

/**
 * T9 dialpad and text contact matching ported from `SipContacts.kt`.
 */
object ContactsMatcher {

    fun matchDialpad(
        contacts: List<ContactEntry>,
        typed: String,
        limit: Int = 3,
    ): List<ContactEntry> {
        if (limit <= 0 || contacts.isEmpty()) return emptyList()
        val rawDigits = typed.filter { it.isDigit() || it == '+' }
        val digitsOnly = rawDigits.filter { it.isDigit() }
        if (rawDigits.isEmpty() && digitsOnly.isEmpty()) return emptyList()

        val numberMatches = ArrayList<ContactEntry>()
        val nameMatches = ArrayList<ContactEntry>()
        val seen = HashSet<String>()

        for (contact in contacts) {
            val normalized = CallRates.normalizeForRate(contact.number)
            val contactDigits = normalized.filter { it.isDigit() }
            val key = "${contact.displayName.lowercase()}|$normalized"
            val matchesNumber = (rawDigits.isNotEmpty() && normalized.contains(rawDigits)) ||
                (digitsOnly.isNotEmpty() && contactDigits.contains(digitsOnly))

            if (matchesNumber) {
                if (seen.add(key)) numberMatches.add(contact)
            } else if (digitsOnly.length >= 2) {
                val t9 = contact.t9Digits.ifBlank { SipStorage.computeT9Digits(contact.displayName) }
                if (t9.contains(digitsOnly) && seen.add(key)) {
                    nameMatches.add(contact)
                }
            }
        }

        val combined = ArrayList<ContactEntry>(minOf(limit, numberMatches.size + nameMatches.size))
        for (contact in numberMatches) {
            if (combined.size >= limit) break
            combined.add(contact)
        }
        for (contact in nameMatches) {
            if (combined.size >= limit) break
            combined.add(contact)
        }
        return combined
    }

    fun filter(
        contacts: List<ContactEntry>,
        rawQuery: String,
    ): List<ContactEntry> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return contacts

        val queryLower = query.lowercase()
        val queryDigits = query.filter { it.isDigit() || it == '+' }
        return contacts.filter { contact ->
            val matchesName = contact.displayName.lowercase().contains(queryLower)
            val matchesNumber = contact.number.lowercase().contains(queryLower) ||
                (queryDigits.isNotEmpty() && CallRates.normalizeForRate(contact.number).contains(queryDigits))
            matchesName || matchesNumber
        }
    }

    fun deduplicate(
        contacts: List<ContactEntry>,
        limit: Int = 500,
    ): List<ContactEntry> {
        if (limit <= 0 || contacts.isEmpty()) return emptyList()
        val result = ArrayList<ContactEntry>(minOf(limit, contacts.size))
        val seen = HashSet<String>()
        for (contact in contacts) {
            if (result.size >= limit) break
            val number = contact.number.trim()
            if (number.isEmpty()) continue
            val name = contact.displayName.trim().ifEmpty { number }
            val normalized = CallRates.normalizeForRate(number).ifEmpty { number }
            val key = "${name.lowercase()}|$normalized"
            if (seen.add(key)) {
                result.add(
                    contact.copy(
                        displayName = name,
                        number = number,
                        t9Digits = contact.t9Digits.ifBlank { SipStorage.computeT9Digits(name) },
                    ),
                )
            }
        }
        return result
    }
}
