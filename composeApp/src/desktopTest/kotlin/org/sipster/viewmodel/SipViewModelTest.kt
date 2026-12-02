package org.sipster.viewmodel

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.sipster.db.SipsterDatabase
import org.sipster.domain.AmarIpGateway
import org.sipster.domain.AmarIpJsonParser
import org.sipster.domain.AudioDeviceSnapshot
import org.sipster.domain.BalanceInfo
import org.sipster.domain.CallQualitySnapshot
import org.sipster.domain.CallRecordingStatus
import org.sipster.domain.ProviderStats
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipCallSnapshot
import org.sipster.domain.SipGateway
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.CallDirection
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SipViewModelTest {

    @Test
    fun dialpadNavigationCallingAndStatsFlowWorkTogether() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val storage = SipStorage(
            database = SipsterDatabase(driver),
            settings = VmMemorySettings(),
            queryContext = Dispatchers.Unconfined,
        )
        storage.upsertContact(ContactEntry("c1", "Mom1", "+8801763680018", ""))
        storage.recordCall("+8801763680018", "Mom1", CallDirection.OUTGOING, 1_000_000L, 7L)

        val sipGateway = FakeSipGateway()
        val amarIp = FakeAmarIpGateway()
        val vm = SipViewModel(
            storage = storage,
            sipGateway = sipGateway,
            amarIpGateway = amarIp,
            mainDispatcher = Dispatchers.Unconfined,
        )

        vm.saveAccount(SavedAccount(username = "amrip", password = "pw", server = "103.170.231.10"))
        assertEquals("৳8.26", vm.uiState.value.balanceCompactText)

        // Keypad input & T9 match
        vm.selectTab(MainTab.KEYPAD)
        assertEquals(MainTab.KEYPAD, vm.uiState.value.selectedTab)
        vm.appendDialChar('6')
        vm.appendDialChar('6')
        assertEquals("66", vm.uiState.value.dialedInput)
        assertEquals(listOf("Mom1"), vm.uiState.value.dialpadMatches.map { it.displayName })

        vm.placeCall("01763680018")
        assertEquals("01763680018", sipGateway.lastPlacedTarget)
        assertTrue(vm.uiState.value.call.isInCall)

        vm.sendDtmf("5")
        assertEquals("5", vm.uiState.value.call.dtmfHistory)
        vm.toggleMute()
        assertTrue(vm.uiState.value.call.snapshot.isMuted)

        vm.hangupCall()
        assertFalse(vm.uiState.value.call.isInCall)
        assertEquals("", vm.uiState.value.call.dtmfHistory)

        vm.close()
    }
}

private class FakeSipGateway : SipGateway {
    override val registrationState = MutableStateFlow(SipRegistrationSnapshot())
    override val callState = MutableStateFlow(SipCallSnapshot())
    override val qualityStats = MutableStateFlow<CallQualitySnapshot?>(null)
    override val recordingStatus = MutableStateFlow(CallRecordingStatus())
    override val audioDevices = MutableStateFlow<List<AudioDeviceSnapshot>>(emptyList())
    override val callConnectedAtMs = MutableStateFlow<Long?>(null)
    override val errors = MutableSharedFlow<String>(extraBufferCapacity = 8)

    var lastPlacedTarget: String? = null

    override fun initialize() {}
    override fun registerAccount(account: SavedAccount) {
        registrationState.value = SipRegistrationSnapshot(true, "Registered", account.username, account.transport.uppercase())
    }
    override fun registerActiveAccount() {}
    override fun unregister() {
        registrationState.value = SipRegistrationSnapshot()
    }
    override fun placeCall(target: String, pendingDisplayName: String) {
        lastPlacedTarget = target
        callState.value = SipCallSnapshot(
            phase = SipCallPhase.ACTIVE,
            remoteUri = target,
            displayName = pendingDisplayName,
            codecName = "Opus",
            sampleRate = 48000,
        )
    }
    override fun answerCall() {}
    override fun hangupCall() {
        callState.value = SipCallSnapshot(phase = SipCallPhase.IDLE)
    }
    override fun setHold(held: Boolean) {
        callState.value = callState.value.copy(isHeld = held)
    }
    override fun transferCall(target: String) {}
    override fun sendDtmf(digits: String) {}
    override fun setMuted(muted: Boolean) {
        callState.value = callState.value.copy(isMuted = muted)
    }
    override fun startRecording(customPath: String?) {}
    override fun stopRecording() {}
    override fun refreshAudioDevices() {}
    override fun setAudioDevices(inputId: String?, outputId: String?) {}
    override fun onNetworkChanged() {}
}

private class FakeAmarIpGateway : AmarIpGateway {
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
        dashboard = null,
        cdrs = emptyList(),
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

private class VmMemorySettings : Settings {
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
