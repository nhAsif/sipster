package org.sipster.domain

import org.sipster.storage.ContactEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class ContactsMatcherTest {

    private val contacts = listOf(
        ContactEntry(id = "1", displayName = "Mom1", number = "+8801763680018", t9Digits = "6661"),
        ContactEntry(id = "2", displayName = "Alice Rahman", number = "01711000001", t9Digits = ""),
        ContactEntry(id = "3", displayName = "Bob Sarker", number = "09649513872", t9Digits = ""),
        ContactEntry(id = "4", displayName = "Alice Duplicate", number = "01711-000-001", t9Digits = ""),
    )

    @Test
    fun matchesNumbersBeforeT9NamesAndRespectsLimit() {
        val numberMatch = ContactsMatcher.matchDialpad(contacts, "01763")
        assertEquals(listOf("Mom1"), numberMatch.map { it.displayName })

        // "2542" -> "alic" on T9 keypad
        val t9Match = ContactsMatcher.matchDialpad(contacts, "2542")
        assertEquals(2, t9Match.size)
        assertEquals("Alice Rahman", t9Match.first().displayName)

        // Single digit ("5" -> J/K/L in "Alice") should not trigger T9 name matching
        // when no phone number contains '5'
        val noFiveContacts = listOf(
            ContactEntry(id = "2", displayName = "Alice Rahman", number = "01711000001", t9Digits = ""),
        )
        val singleDigit = ContactsMatcher.matchDialpad(noFiveContacts, "5")
        assertEquals(emptyList(), singleDigit)
    }

    @Test
    fun filterAndDeduplicateWorkAcrossFormats() {
        val filteredByName = ContactsMatcher.filter(contacts, "sarker")
        assertEquals(listOf("Bob Sarker"), filteredByName.map { it.displayName })

        val filteredByDigits = ContactsMatcher.filter(contacts, "01711000001")
        assertEquals(2, filteredByDigits.size)

        val deduped = ContactsMatcher.deduplicate(
            listOf(
                ContactEntry("a", "Mom1", "+8801763680018", ""),
                ContactEntry("b", "mom1", "+880-1763-680018", ""),
                ContactEntry("c", " ", "09649513872", ""),
            ),
        )
        assertEquals(2, deduped.size)
        assertEquals("Mom1", deduped[0].displayName)
        assertEquals("09649513872", deduped[1].displayName)
    }
}
