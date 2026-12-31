package org.sipster.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.sipster.ui.screens.sanitizeDialerPasteInput
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.assertTrue
import org.sipster.db.SipsterDatabase
import org.sipster.domain.AmarIpGateway
import org.sipster.domain.AmarIpJsonParser
import org.sipster.domain.AudioDeviceSnapshot
import org.sipster.domain.BalanceInfo
import org.sipster.domain.CallQualitySnapshot
import org.sipster.domain.CallRecordingStatus
import org.sipster.domain.CdrEntry
import org.sipster.domain.DashboardSummary
import org.sipster.domain.ProviderStats
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipCallSnapshot
import org.sipster.domain.SipGateway
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.CallDirection
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import org.sipster.storage.currentEpochMs
import org.sipster.viewmodel.SipViewModel
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SipsterUiTest {

    @Test
    fun mobileNavigationDialingActiveCallStatsAndSettingsFlow() = runComposeUiTest {
        val harness = createTestHarness()
        try {
            setContent {
                Box(modifier = Modifier.size(width = 390.dp, height = 844.dp)) {
                    SipsterApp(viewModel = harness.viewModel)
                }
            }
            waitForIdle()

            // 1. Mobile Recents tab
            onNodeWithText("Today").assertIsDisplayed()
            assertTextDisplayed("Mona")
            onNodeWithText("All calls").assertIsDisplayed()
            onNodeWithText("Missed").assertIsDisplayed()
            onNodeWithText("· ৳8.26").assertIsDisplayed()

            // 1b. Navigate to Contacts tab
            onNodeWithContentDescription("Contacts").performClick()
            waitForIdle()
            onNodeWithText("1 contact").assertIsDisplayed()
            assertTextDisplayed("Mona")

            // 2. Navigate to Keypad tab, dial "66" (T9 matches Mona), place call
            onNodeWithContentDescription("Keypad").performClick()
            waitForIdle()
            onNodeWithText("Enter number").assertIsDisplayed()
            onNode(hasText("6") and hasText("MNO") and hasClickAction()).performClick()
            onNode(hasText("6") and hasText("MNO") and hasClickAction()).performClick()
            waitForIdle()
            onNodeWithText("66").assertIsDisplayed()
            assertTextDisplayed("Mona")

            onNodeWithContentDescription("Place SIP call").performClick()
            waitForIdle()

            // 3. Active Call screen displays caller, controls, and minimize flow
            onNodeWithText("End call").assertIsDisplayed()
            onNodeWithText("Mute").assertIsDisplayed()
            onNodeWithText("Hold").assertIsDisplayed()
            onNodeWithContentDescription("Minimize call").performClick()
            waitForIdle()

            // Minimized banner returns user to call or allows hangup
            onNodeWithText("00:00 · Tap to return").assertIsDisplayed()
            onNodeWithContentDescription("End call").performClick()
            waitForIdle()

            // 4. Navigate to Stats tab
            onNodeWithContentDescription("Stats").performClick()
            waitForIdle()
            onNodeWithText("Account balance").assertIsDisplayed()
            onNodeWithText("Outgoing by number").assertIsDisplayed()
            onNodeWithText("Amarip account").assertIsDisplayed()
            onNodeWithContentDescription("Sync server").assertIsDisplayed()

            // 5. Open Settings and return
            onNodeWithContentDescription("Open settings").performClick()
            waitForIdle()
            onNodeWithText("Settings").assertIsDisplayed()
            onNodeWithText("Accounts").assertIsDisplayed()
            onNodeWithText("Calling & audio").assertIsDisplayed()
            onNodeWithText("Backup & scheduled folder sync").performScrollTo().assertIsDisplayed()
            onNodeWithText("Made with ❤️ by nhAsif").performScrollTo().assertIsDisplayed()

            onNodeWithContentDescription("Back to SIPster").performClick()
            waitForIdle()
            onNodeWithText("Account balance").assertIsDisplayed()
        } finally {
            harness.viewModel.close()
        }
    }

    @Test
    fun backupDialogExportsAndImportsJsonFile() = runComposeUiTest {
        val harness = createTestHarness()
        var savedJson: String? = null
        try {
            setContent {
                Box(modifier = Modifier.size(width = 412.dp, height = 892.dp)) {
                    SipsterApp(
                        viewModel = harness.viewModel,
                        onExportBackupFile = { json ->
                            savedJson = json
                            Result.success("Downloads/sipster-config-test.json")
                        },
                        onImportBackupFile = { onLoaded ->
                            val json = savedJson ?: error("No exported JSON")
                            onLoaded(Result.success(json))
                        },
                    )
                }
            }
            waitForIdle()

            onNodeWithContentDescription("Open settings").performClick()
            waitForIdle()
            onNodeWithText("Backup & scheduled folder sync").performScrollTo().performClick()
            waitForIdle()

            onNodeWithText("Save to Downloads").assertIsDisplayed().performClick()
            waitForIdle()

            assertTrue(!savedJson.isNullOrBlank(), "Expected exported JSON to be passed to onExportBackupFile")
            onNodeWithText("Saved to Downloads/sipster-config-test.json").assertIsDisplayed()

            onNodeWithText("Import").performClick()
            waitForIdle()
            onNodeWithText("Import from JSON file").assertIsDisplayed().performClick()
            waitForIdle()

            onNodeWithText("Import SIP configuration").assertDoesNotExist()
        } finally {
            harness.viewModel.close()
        }
    }

    @Test
    fun desktopCallingHubStatsSettingsAndIncomingToActiveCallFlow() = runComposeUiTest {
        val harness = createTestHarness()
        try {
            setContent {
                Box(modifier = Modifier.size(width = 1280.dp, height = 800.dp)) {
                    SipsterApp(viewModel = harness.viewModel)
                }
            }
            waitForIdle()

            // 1. Desktop Calling Hub shows two-pane Recents + Companion Dialpad
            onNodeWithText("Today").assertIsDisplayed()
            onNodeWithText("Call number").assertIsDisplayed()
            onNodeWithText("amrip · UDP").assertIsDisplayed()

            // 2. Navigate via Desktop NavigationRail to Contacts, Stats & Settings
            onNodeWithText("Contacts").performClick()
            waitForIdle()
            onNodeWithText("1 contact").assertIsDisplayed()
            onNodeWithText("Mona").assertIsDisplayed()

            onNodeWithText("Stats").performClick()
            waitForIdle()
            onNodeWithText("AmarIP account").assertIsDisplayed()
            onNodeWithText("Outgoing by number").assertIsDisplayed()

            onNodeWithContentDescription("Settings").performClick()
            waitForIdle()
            onNodeWithText("Settings").assertIsDisplayed()
            onNodeWithText("Accounts").assertIsDisplayed()
            onNodeWithText("Network & system").assertIsDisplayed()
            onNodeWithText("Made with ❤️ by nhAsif").performScrollTo().assertIsDisplayed()

            // 3. Incoming call overlay inside Desktop shell
            harness.sipGateway.simulateIncoming(uri = "sip:+8801700000002@103.170.231.10", name = "Mona")
            waitForIdle()
            onNodeWithText("Ringing…").assertIsDisplayed()
            onNodeWithText("Silence").performClick()
            waitForIdle()
            onNodeWithText("Ringer silenced").assertIsDisplayed()

            // 4. Answer transitions to Desktop 7:5 Active Call + side-by-side DTMF keypad
            onNodeWithText("Answer").performClick()
            waitForIdle()
            onNodeWithText("DTMF tones").assertIsDisplayed()
            onNodeWithText("Transfer").assertIsDisplayed()

            onNodeWithText("5").performClick()
            onNodeWithText("9").performClick()
            waitForIdle()
            assertEquals("9", harness.sipGateway.lastDtmf)
            onNodeWithText("59").assertIsDisplayed()

            onNodeWithText("End call").performClick()
            waitForIdle()
            assertEquals(SipCallPhase.IDLE, harness.sipGateway.callState.value.phase)
        } finally {
            harness.viewModel.close()
        }
    }

    @Test
    fun desktopContactsImportsCsvFile() = runComposeUiTest {
        val harness = createTestHarness()
        val sampleCsv = """
            First Name,Middle Name,Last Name,Phone 1 - Label,Phone 1 - Value,Phone 2 - Label,Phone 2 - Value
            Alice,,Demo,Mobile,+880 1700-000001 ::: +880 1700-000002,,
            Test,,User,Mobile,01700-000003,Work,01700-000004
        """.trimIndent()
        try {
            setContent {
                Box(modifier = Modifier.size(width = 1280.dp, height = 800.dp)) {
                    SipsterApp(
                        viewModel = harness.viewModel,
                        onImportContactsCsvFile = { onLoaded ->
                            onLoaded(Result.success(sampleCsv))
                        },
                    )
                }
            }
            waitForIdle()

            onNodeWithText("Contacts").performClick()
            waitForIdle()
            onNodeWithText("Import CSV").assertIsDisplayed().performClick()
            waitForIdle()

            // 1 existing local contact (Mona) + 4 imported CSV numbers = 5 contacts
            onNodeWithText("5 contacts").assertIsDisplayed()
            onNodeWithText("01700-000003").assertIsDisplayed()
            onNodeWithText("01700-000004").assertIsDisplayed()
        } finally {
            harness.viewModel.close()
        }
    }

    @Test
    fun sanitizeDialerPasteInputNormalizesNumbersAndPreservesSipUris() {
        assertEquals("+8801700000001", sanitizeDialerPasteInput("  tel:(+880) 1700-000-001  "))
        assertEquals("*123#45,6;", sanitizeDialerPasteInput("*123#45,6;"))
        assertEquals("sip:alice@example.com", sanitizeDialerPasteInput("  sip:alice@example.com\n"))
        assertEquals("alice@example.com", sanitizeDialerPasteInput("alice@example.com"))
        assertEquals("user-1@host.org", sanitizeDialerPasteInput(" user-1@host.org ", isUriMode = true))
        assertEquals("", sanitizeDialerPasteInput("   "))
    }

    @Test
    fun mobileSwipeGesturesAndDialerPasteFlow() = runComposeUiTest {
        val harness = createTestHarness()
        val fakeClipboard = object : ClipboardManager {
            private var text: AnnotatedString? = AnnotatedString("tel:+880 1700-000002")
            override fun setText(annotatedString: AnnotatedString) {
                text = annotatedString
            }
            override fun getText(): AnnotatedString? = text
        }
        try {
            @Suppress("DEPRECATION")
            setContent {
                CompositionLocalProvider(LocalClipboardManager provides fakeClipboard) {
                    Box(modifier = Modifier.size(width = 390.dp, height = 844.dp)) {
                        SipsterApp(viewModel = harness.viewModel)
                    }
                }
            }
            waitForIdle()

            // Start on Recents, swipe left to Contacts -> Stats -> Keypad
            onNodeWithText("Today").assertIsDisplayed()
            onRoot().performTouchInput { swipeLeft() }
            waitForIdle()
            onNodeWithText("1 contact").assertIsDisplayed()

            onRoot().performTouchInput { swipeLeft() }
            waitForIdle()
            onNodeWithText("Account balance").assertIsDisplayed()

            onRoot().performTouchInput { swipeLeft() }
            waitForIdle()
            onNodeWithText("Enter number").assertIsDisplayed()

            // Paste formatted number using the Paste button
            onNodeWithContentDescription("Paste number").performClick()
            waitForIdle()
            onNode(hasText("+8801700000002") and hasText("SIP · amrip (UDP)", substring = true)).assertIsDisplayed()

            // Swipe right back to Stats
            onRoot().performTouchInput { swipeRight() }
            waitForIdle()
            onNodeWithText("Account balance").assertIsDisplayed()
        } finally {
            harness.viewModel.close()
        }
    }

    private fun ComposeUiTest.assertTextDisplayed(text: String) {
        val nodes = onAllNodesWithText(text)
        val count = nodes.fetchSemanticsNodes().size
        val displayedCount = (0 until count).count { index -> nodes[index].isDisplayed() }
        assertTrue(
            displayedCount == 1,
            "Expected 1 displayed node with text '$text', found $displayedCount displayed out of $count total.",
        )
    }

    private data class TestHarness(
        val viewModel: SipViewModel,
        val sipGateway: UiFakeSipGateway,
    )

    private fun createTestHarness(): TestHarness {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val storage = SipStorage(
            database = SipsterDatabase(driver),
            settings = UiMemorySettings(),
            queryContext = Dispatchers.Unconfined,
        )
        val now = currentEpochMs()
        storage.upsertContact(ContactEntry("c1", "Mona", "+8801700000002", ""))
        storage.recordCall("+8801700000002", "Mona", CallDirection.OUTGOING, now - 60_000L, 7L)
        storage.recordCall("+8801700000002", "Mona", CallDirection.OUTGOING, now - 120_000L, 0L)
        storage.saveAccount(
            SavedAccount(
                id = "acc_1",
                label = "amrip",
                username = "amrip",
                password = "secret",
                server = "103.170.231.10",
                transport = "udp",
            ),
            activate = true,
        )

        val sipGateway = UiFakeSipGateway()
        sipGateway.registerActiveAccount()
        val vm = SipViewModel(
            storage = storage,
            sipGateway = sipGateway,
            amarIpGateway = UiFakeAmarIpGateway(),
            mainDispatcher = Dispatchers.Unconfined,
            appVersion = "v3.0.0",
        )
        return TestHarness(vm, sipGateway)
    }
}

private class UiFakeSipGateway : SipGateway {
    override val registrationState = MutableStateFlow(
        SipRegistrationSnapshot(registered = true, status = "Registered", accountName = "amrip", transport = "UDP"),
    )
    override val callState = MutableStateFlow(SipCallSnapshot())
    override val qualityStats = MutableStateFlow<CallQualitySnapshot?>(null)
    override val recordingStatus = MutableStateFlow(CallRecordingStatus())
    override val audioDevices = MutableStateFlow(
        listOf(
            AudioDeviceSnapshot("in_default", "Built-in Mic", isInput = true, isOutput = false, isDefault = true, backend = "ALSA"),
            AudioDeviceSnapshot("out_default", "Speakers", isInput = false, isOutput = true, isDefault = true, backend = "ALSA"),
        ),
    )
    override val callConnectedAtMs = MutableStateFlow<Long?>(null)
    override val errors = MutableSharedFlow<String>(extraBufferCapacity = 8)

    var lastDtmf: String? = null

    fun simulateIncoming(uri: String, name: String) {
        callState.value = SipCallSnapshot(
            phase = SipCallPhase.INCOMING,
            remoteUri = uri,
            displayName = name,
        )
    }

    override fun initialize() {}
    override fun registerAccount(account: SavedAccount) {
        registrationState.value = SipRegistrationSnapshot(true, "Registered", account.label.ifBlank { account.username }, account.transport.uppercase())
    }
    override fun registerActiveAccount() {}
    override fun unregister() {
        registrationState.value = SipRegistrationSnapshot()
    }
    override fun placeCall(target: String, pendingDisplayName: String) {
        callState.value = SipCallSnapshot(
            phase = SipCallPhase.ACTIVE,
            remoteUri = target,
            displayName = pendingDisplayName,
            codecName = "Opus",
            sampleRate = 48000,
        )
    }
    override fun answerCall() {
        callState.value = callState.value.copy(phase = SipCallPhase.ACTIVE, codecName = "Opus", sampleRate = 48000)
    }
    override fun hangupCall() {
        callState.value = SipCallSnapshot(phase = SipCallPhase.IDLE)
    }
    override fun setHold(held: Boolean) {
        callState.value = callState.value.copy(isHeld = held)
    }
    override fun transferCall(target: String) {}
    override fun sendDtmf(digits: String) {
        lastDtmf = digits
    }
    override fun setMuted(muted: Boolean) {
        callState.value = callState.value.copy(isMuted = muted)
    }
    override fun startRecording(customPath: String?) {}
    override fun stopRecording() {}
    override fun refreshAudioDevices() {}
    override fun setAudioDevices(inputId: String?, outputId: String?) {}
    override fun onNetworkChanged() {}
}

private class UiFakeAmarIpGateway : AmarIpGateway {
    private val sample = ProviderStats(
        balance = BalanceInfo(8.26, "BDT"),
        billingType = "prepaid",
        creditLimit = 0.0,
        isActive = true,
        ratePlanName = "SCL_Low",
        concurrentLimit = 2,
        callerId = "09649513872",
        callForwardEnabled = false,
        callForwardNumber = "",
        dashboard = DashboardSummary(todayCalls = 38, todayDurationSec = 0L, todayAsr = 0.0, todayAcdSec = 0.0),
        cdrs = listOf(
            CdrEntry(
                calleeNumber = "+8809649513872",
                status = "failed",
                sipStatusCode = 487,
                hangupCause = "trunk_cancel",
                startTime = "12/2/26 6:36 PM",
                durationSec = 0L,
                billableDurationSec = 0L,
                callCost = 0.0,
                ratePerMinute = 0.0,
                network = "IPTSP",
                pdd = 0.1,
            ),
        ),
        payments = emptyList(),
        rates = emptyList(),
    )

    override fun isSupportedAccount(account: SavedAccount?): Boolean =
        account != null && AmarIpJsonParser.isSupportedServer(account.server)

    override fun formatBalance(info: BalanceInfo): String = AmarIpJsonParser.formatBalance(info)
    override fun formatCompactBalance(info: BalanceInfo): String = AmarIpJsonParser.formatCompactBalance(info)
    override fun loadCachedBalance(username: String): BalanceInfo = sample.balance
    override fun loadCachedStats(username: String): ProviderStats = sample
    override suspend fun fetchBalance(account: SavedAccount, serverOverride: String): BalanceInfo = sample.balance
    override suspend fun fetchProviderStats(account: SavedAccount, serverOverride: String): ProviderStats = sample
}

private class UiMemorySettings : Settings {
    private val map = linkedMapOf<String, Any>()
    override val keys: Set<String> get() = map.keys.toSet()
    override val size: Int get() = map.size
    override fun clear() = map.clear()
    override fun remove(key: String) { map.remove(key) }
    override fun hasKey(key: String): Boolean = map.containsKey(key)
    override fun putInt(key: String, value: Int) { map[key] = value }
    override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
    override fun getIntOrNull(key: String): Int? = map[key] as? Int
    override fun putLong(key: String, value: Long) { map[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
    override fun getLongOrNull(key: String): Long? = map[key] as? Long
    override fun putString(key: String, value: String) { map[key] = value }
    override fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue
    override fun getStringOrNull(key: String): String? = map[key] as? String
    override fun putFloat(key: String, value: Float) { map[key] = value }
    override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
    override fun getFloatOrNull(key: String): Float? = map[key] as? Float
    override fun putDouble(key: String, value: Double) { map[key] = value }
    override fun getDouble(key: String, defaultValue: Double): Double = map[key] as? Double ?: defaultValue
    override fun getDoubleOrNull(key: String): Double? = map[key] as? Double
    override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
    override fun getBooleanOrNull(key: String): Boolean? = map[key] as? Boolean
}
