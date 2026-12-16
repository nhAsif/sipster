package org.sipster.sip

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import org.sipster.db.SipsterDatabase
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.storage.SipStorage
import uniffi.sipster_core.AudioDeviceInfo
import uniffi.sipster_core.CallPhase
import uniffi.sipster_core.CallQualityStats
import uniffi.sipster_core.SipAccountConfig
import uniffi.sipster_core.SipCallState
import uniffi.sipster_core.SipCoreInterface
import uniffi.sipster_core.SipEventListener
import uniffi.sipster_core.SipRegistrationState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SipRepositoryTest {

    @Test
    fun placeCallUsesActiveAccountConfigAndRejectsIncomingWhenDisabled() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val storage = SipStorage(
            database = SipsterDatabase(driver),
            settings = RepoMemorySettings(),
            queryContext = Dispatchers.Unconfined,
        )
        storage.saveAccount(
            SavedAccount(id = "a1", username = "alice", password = "pw", server = "sip.example.com"),
            activate = true,
        )
        storage.setIncomingCallsEnabled(false)

        lateinit var listener: SipEventListener
        val fakeCore = FakeSipCore()
        val repo = SipRepository(
            storage = storage,
            ioDispatcher = Dispatchers.Unconfined,
            coreFactory = { l ->
                listener = l
                fakeCore
            },
        )

        // Unregister before core exists updates state offline without creating core
        repo.unregister()
        assertFalse(repo.registrationState.value.registered)
        assertEquals("Offline", repo.registrationState.value.status)

        // Dialing uses placeCallWithConfig so SIP connects on demand
        repo.placeCall("01700000002")
        assertEquals("01700000002", fakeCore.lastPlacedWithConfigTarget)
        assertEquals("alice", fakeCore.lastPlacedConfig?.username)

        // Network change while idle & incoming calls disabled does not trigger core rebind
        repo.onNetworkChanged()
        assertEquals(0, fakeCore.networkChangedCalls)

        // Incoming call while incomingCallsEnabled=false is immediately hung up and never surfaced
        listener.onCallChanged(
            SipCallState(
                phase = CallPhase.INCOMING,
                remoteUri = "sip:bob@sip.example.com",
                displayName = "Bob",
                codecName = "",
                sampleRate = 8000u,
                detail = "Ringing...",
                isHeld = false,
                isMuted = false,
                isRecording = false,
            ),
        )
        assertEquals(CallPhase.IDLE, repo.callState.value.phase)
        assertTrue(fakeCore.hangupCalls >= 1)

        repo.close()
    }

    @Test
    fun deduplicatesRepeatedRegisterCallsUnlessNetworkFailureOccurredAndMapsSignalLevel() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val storage = SipStorage(
            database = SipsterDatabase(driver),
            settings = RepoMemorySettings(),
            queryContext = Dispatchers.Unconfined,
        )
        val account = SavedAccount(
            id = "a1",
            username = "alice",
            password = "pw",
            server = "sip.example.com",
        )
        storage.saveAccount(account, activate = true)
        storage.setIncomingCallsEnabled(true)

        lateinit var listener: SipEventListener
        val fakeCore = FakeSipCore()
        val repo = SipRepository(
            storage = storage,
            ioDispatcher = Dispatchers.Unconfined,
            coreFactory = { l ->
                listener = l
                fakeCore
            },
            hasNetworkConnectivity = { false },
        )

        repo.registerAccount(account)
        repo.registerAccount(account)
        assertEquals(1, fakeCore.configureCalls)

        // After a network failure, a retry inside the 2s dedup window is allowed.
        listener.onError("Network is unreachable")
        repo.registerAccount(account)
        assertEquals(2, fakeCore.configureCalls)

        // Quality stats forward signalLevel through SipGateway.
        val gateway = repo.asGateway()
        listener.onQualityStats(
            CallQualityStats(
                codecName = "opus",
                sampleRate = 48000u,
                packetsRx = 120u,
                packetsLost = 0u,
                jitterMs = 4.2,
                rttMs = 32.0,
                mos = 4.4,
                signalLevel = 4u,
            ),
        )
        assertEquals(4, gateway.qualityStats.value?.signalLevel)

        repo.close()
    }

    @Test
    fun preservesOutgoingAndContactResolvedDisplayNameInCallState() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val storage = SipStorage(
            database = SipsterDatabase(driver),
            settings = RepoMemorySettings(),
            queryContext = Dispatchers.Unconfined,
        )
        storage.upsertContact(ContactEntry("c1", "Alice", "01700000003", ""))
        storage.setIncomingCallsEnabled(true)

        lateinit var listener: SipEventListener
        val fakeCore = FakeSipCore()
        val repo = SipRepository(
            storage = storage,
            ioDispatcher = Dispatchers.Unconfined,
            coreFactory = { l ->
                listener = l
                fakeCore
            },
        )
        val gateway = repo.asGateway()

        // Outgoing call: core emits empty displayName, repo preserves pendingDisplayName in callState.
        repo.placeCall("01700000003", "Alice")
        listener.onCallChanged(
            SipCallState(
                phase = CallPhase.DIALING,
                remoteUri = "sip:01700000003@sip.example.com",
                displayName = "",
                codecName = "PCMU",
                sampleRate = 8000u,
                detail = "Dialing...",
                isHeld = false,
                isMuted = false,
                isRecording = false,
            ),
        )
        assertEquals("Alice", repo.callState.value.displayName)
        assertEquals("Alice", gateway.callState.value.displayName)

        listener.onCallChanged(
            SipCallState(
                phase = CallPhase.RINGING,
                remoteUri = "sip:01700000003@sip.example.com",
                displayName = "01700000003",
                codecName = "PCMU",
                sampleRate = 8000u,
                detail = "Ringing...",
                isHeld = false,
                isMuted = false,
                isRecording = false,
            ),
        )
        assertEquals("Alice", repo.callState.value.displayName)

        listener.onCallChanged(
            SipCallState(
                phase = CallPhase.IDLE,
                remoteUri = "",
                displayName = "",
                codecName = "",
                sampleRate = 8000u,
                detail = "",
                isHeld = false,
                isMuted = false,
                isRecording = false,
            ),
        )
        assertEquals("", repo.callState.value.displayName)

        // Incoming call with only number in displayName resolves contact name into callState.
        listener.onCallChanged(
            SipCallState(
                phase = CallPhase.INCOMING,
                remoteUri = "sip:01700000003@sip.example.com",
                displayName = "01700000003",
                codecName = "",
                sampleRate = 8000u,
                detail = "Incoming...",
                isHeld = false,
                isMuted = false,
                isRecording = false,
            ),
        )
        assertEquals("Alice", repo.callState.value.displayName)
        assertEquals("Alice", gateway.callState.value.displayName)

        repo.close()
    }
}

private class FakeSipCore : SipCoreInterface {
    var lastPlacedConfig: SipAccountConfig? = null
    var lastPlacedWithConfigTarget: String? = null
    var configureCalls: Int = 0
    var networkChangedCalls: Int = 0
    var hangupCalls: Int = 0

    override fun answerCall() {}
    override fun configureAndRegister(config: SipAccountConfig) {
        configureCalls++
    }
    override fun hangupCall() {
        hangupCalls++
    }
    override fun listAudioDevices(): List<AudioDeviceInfo> = emptyList()
    override fun onNetworkChanged() {
        networkChangedCalls++
    }
    override fun placeCall(target: String) {}
    override fun placeCallWithConfig(config: SipAccountConfig, target: String) {
        lastPlacedConfig = config
        lastPlacedWithConfigTarget = target
    }
    override fun popPlaybackPcm(frameSamples: UInt): List<Short> = emptyList()
    override fun pushCapturePcm(samples: List<Short>) {}
    override fun sendDtmf(digits: String) {}
    override fun setAudioDevices(inputId: String?, outputId: String?) {}
    override fun setHold(held: Boolean) {}
    override fun setMuted(muted: Boolean) {}
    override fun startRecording(path: String) {}
    override fun stopRecording() {}
    override fun transferCall(target: String) {}
    override fun unregister() {}
}

private class RepoMemorySettings : Settings {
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
