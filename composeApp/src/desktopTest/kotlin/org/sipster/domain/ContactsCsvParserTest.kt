package org.sipster.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ContactsCsvParserTest {

    @Test
    fun parsesGoogleContactsCsvWithMultiValuesPrefixesUnicodeAndDedup() {
        val csv = "\uFEFF" + """
            First Name,Middle Name,Last Name,Phonetic First Name,Phonetic Middle Name,Phonetic Last Name,Name Prefix,Name Suffix,Nickname,File As,Organization Name,Organization Title,Organization Department,Birthday,Notes,Photo,Labels,Phone 1 - Label,Phone 1 - Value,Phone 2 - Label,Phone 2 - Value
            Alice ,,Example,,,,,,,,,,,,,,* myContacts,Mobile,+880 1700-000001,,
            Short,,,,,,,,,,,,,,,,* myContacts,,*123#,,
            Bob,Middle,Tester,,,,,,,,,,,,,,* myContacts,,01700000002,,
            Charlie,,Demo ,,,,,,,,,,,,,,* myContacts,Mobile,+880 1700-000003 ::: +880 1700-000004,,
            Dana,,Sample,,,,,,,,,,,,,,* myContacts,Mobile,017-000-00005,,01700000005
            Eve,,,,,,,,,,,,,,,,* myContacts,Mobile,017-000-00006 ::: 017-000-00007 ::: 017-000-00007 ::: 017-000-00006,,
            ,,,,,,Dr,,,,,,,,,,* myContacts,,01700000008,,
            Frank,,,,,,,,,,,,,,,,* myContacts,,01700000009,,
            Frank,,,,,,,,,,,,,,,,* myContacts,Mobile,017-000-00009,,
            "Grace, Jr.",,,,,,,,,,,,,,,,* myContacts,Mobile,01700-000010,,
            Heidi,,,,,,,,,,,,,,,,* myContacts,Mobile,01700-000011,Work,01700-000012
            কবির,,উদাহরণ,,,,,,,,,,,,,,* myContacts,,01700000013,,
            Ivy🎉🎉,,,,,,,,,,,,,,,https://example.com/p.jpg,* myContacts,Mobile,01700-000014,,
        """.trimIndent()

        val parsed = ContactsCsvParser.parse(csv)
        val byName = parsed.groupBy { it.displayName }

        assertEquals(listOf("*123#"), byName["Short"]?.map { it.number })
        assertEquals(listOf("+880 1700-000001"), byName["Alice Example"]?.map { it.number })
        assertEquals(listOf("01700000002"), byName["Bob Middle Tester"]?.map { it.number })
        assertEquals(2, byName["Charlie Demo"]?.size)
        // Phone 1 and Phone 2 with same digits deduplicated
        assertEquals(1, byName["Dana Sample"]?.size)
        // Duplicate numbers inside `:::` deduplicated
        assertEquals(2, byName["Eve"]?.size)
        // Prefix fallback
        assertEquals(listOf("01700000008"), byName["Dr"]?.map { it.number })
        // Duplicate rows with different formatting deduplicated
        assertEquals(1, byName["Frank"]?.size)
        // Quoted field with comma preserved
        assertEquals(listOf("01700-000010"), byName["Grace, Jr."]?.map { it.number })
        // Multiple distinct Phone N - Value columns imported
        assertEquals(2, byName["Heidi"]?.size)
        // Unicode / emoji preserved
        assertEquals(listOf("01700000013"), byName["কবির উদাহরণ"]?.map { it.number })
        assertEquals(listOf("01700-000014"), byName["Ivy🎉🎉"]?.map { it.number })
        assertTrue(parsed.all { it.source == ContactsCsvParser.SOURCE_CSV })
    }

    @Test
    fun parsesSimpleNameAndPhoneCsv() {
        val csv = "Name,Phone\nAlice,01700000001\nBob,01700000002\n"
        val parsed = ContactsCsvParser.parse(csv)
        assertEquals(2, parsed.size)
        assertEquals("Alice", parsed[0].displayName)
        assertEquals("01700000001", parsed[0].number)
    }

    @Test
    fun rejectsEmptyOrInvalidCsv() {
        assertFailsWith<IllegalArgumentException> {
            ContactsCsvParser.parse("   ")
        }
        assertFailsWith<IllegalArgumentException> {
            ContactsCsvParser.parse("First Name,Last Name\nAlice,Smith\n")
        }
        assertFailsWith<IllegalArgumentException> {
            ContactsCsvParser.parse("First Name,Phone 1 - Value\nAlice,\n")
        }
    }
}
