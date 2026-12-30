package org.sipster.domain

import org.sipster.storage.SavedAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SipServiceNotificationPolicyTest {

    private fun account(id: String, label: String, username: String = "100") = SavedAccount(
        id = id,
        label = label,
        username = username,
        server = "sip.example.com",
    )

    @Test
    fun handlesEmptyAccounts() {
        val summary = SipServiceNotificationPolicy.buildSummary(
            accounts = emptyList(),
            activeAccountId = null,
            registration = SipRegistrationSnapshot(),
        )
        assertEquals("No SIP accounts", summary.collapsedText)
        assertTrue(summary.expandedLines.isEmpty())
    }

    @Test
    fun showsGreenAmberRedDotsPerConfiguredLine() {
        val accounts = listOf(
            account("a1", "Office", "101"),
            account("a2", "Home", "102"),
        )
        val online = SipServiceNotificationPolicy.buildSummary(
            accounts = accounts,
            activeAccountId = "a1",
            registration = SipRegistrationSnapshot(registered = true, status = "Registered"),
        )
        assertTrue(online.collapsedText.contains("${SipServiceNotificationPolicy.DOT_ONLINE} Office"))
        assertTrue(online.collapsedText.contains("${SipServiceNotificationPolicy.DOT_OFFLINE} Home"))
        assertEquals(2, online.expandedLines.size)
        assertTrue(online.expandedLines[0].startsWith(SipServiceNotificationPolicy.DOT_ONLINE))
        assertTrue(online.expandedLines[1].startsWith(SipServiceNotificationPolicy.DOT_OFFLINE))

        val registering = SipServiceNotificationPolicy.buildSummary(
            accounts = accounts,
            activeAccountId = "a1",
            registration = SipRegistrationSnapshot(registered = false, status = "Connecting..."),
        )
        assertTrue(registering.collapsedText.contains("${SipServiceNotificationPolicy.DOT_REGISTERING} Office"))
        assertTrue(registering.expandedLines[0].contains("Registering"))
    }

    @Test
    fun formatsErrorStatusAndOfflineState() {
        val accounts = listOf(account("a1", "Main", "201"))
        val authErr = SipServiceNotificationPolicy.buildSummary(
            accounts = accounts,
            activeAccountId = "a1",
            registration = SipRegistrationSnapshot(registered = false, status = "Error 403 Forbidden"),
        )
        assertTrue(authErr.collapsedText.contains(SipServiceNotificationPolicy.DOT_OFFLINE))
        assertTrue(authErr.expandedLines.first().contains("Auth failed (403)"))

        val offline = SipServiceNotificationPolicy.buildSummary(
            accounts = accounts,
            activeAccountId = "a1",
            registration = SipRegistrationSnapshot(registered = true, status = "Registered"),
            isConnected = false,
        )
        assertEquals("${SipServiceNotificationPolicy.DOT_OFFLINE} Offline", offline.collapsedText)
    }
}
