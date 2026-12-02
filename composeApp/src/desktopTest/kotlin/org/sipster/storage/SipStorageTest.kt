package org.sipster.storage

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.russhwolf.settings.Settings
import org.sipster.db.SipsterDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SipStorageTest {

    private fun createStorage(): SipStorage {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        return SipStorage(
            database = SipsterDatabase(driver),
            settings = InMemorySettings(),
        )
    }

    @Test
    fun accountNormalizationAndSelection() {
        val storage = createStorage()
        val saved = storage.saveAccount(
            SavedAccount(
                label = "  Work  ",
                username = "1001@pbx.example.com",
                password = "secret",
                server = "",
                port = 5060,
                transport = "TCP",
            ),
        )
        assertEquals("1001", saved.username)
        assertEquals("pbx.example.com", saved.server)
        assertEquals("tcp", saved.transport)
        assertEquals(saved.id, storage.getActiveAccount()?.id)

        val second = storage.saveAccount(
            SavedAccount(
                label = "Home",
                username = "2002",
                password = "pw",
                server = "sip:home.example.org:5080",
                port = 5060,
                transport = "udp",
            ),
            activate = false,
        )
        assertEquals("home.example.org", second.server)
        assertEquals(5080, second.port)
        assertEquals(saved.id, storage.getActiveAccount()?.id)

        storage.selectAccount(second.id)
        assertEquals(second.id, storage.getActiveAccount()?.id)

        storage.deleteAccount(second.id)
        assertEquals(saved.id, storage.getActiveAccount()?.id)
    }

    @Test
    fun callHistoryStatsAndRecordings() {
        val storage = createStorage()
        storage.recordCall(
            number = "01711000001",
            displayName = "Alice",
            direction = CallDirection.OUTGOING,
            startedAt = 1_000_000L,
            durationSec = 45L,
            recordingPath = "/tmp/rec1.wav",
            recordingSizeBytes = 144_044L,
        )
        storage.recordCall(
            number = "01711000002",
            displayName = "",
            direction = CallDirection.MISSED,
            startedAt = 2_000_000L,
            durationSec = 0L,
        )

        val summary = storage.getOutgoingSummary()
        assertEquals(45L, summary.totalDurationSec)
        assertEquals(1L, summary.totalCalls)
        assertEquals(1L, summary.recordedCalls)

        val recordings = storage.getRecordings()
        assertEquals(1, recordings.size)
        val deletedPath = storage.deleteRecording(recordings.first().id)
        assertEquals("/tmp/rec1.wav", deletedPath)
        assertTrue(storage.getRecordings().isEmpty())
    }

    @Test
    fun contactsAndJsonBackupRoundTrip() {
        val storage = createStorage()
        storage.upsertContact(
            ContactEntry(
                id = "c1",
                displayName = "Alice Rahman",
                number = "+8801711000001",
                t9Digits = "",
            ),
        )
        assertEquals(1, storage.searchContacts("2542").size) // "alic" in T9
        assertEquals("Alice Rahman", storage.resolveContactName("sip:01711000001@pbx.local"))

        storage.saveAccount(
            SavedAccount(
                username = "1001",
                password = "pw",
                server = "sip.amarip.net",
                port = 5060,
                transport = "udp",
            ),
        )
        storage.setAutoRecordEnabled(true)

        val json = storage.exportBackupJson(nowEpochMs = 12345L)
        val fresh = createStorage()
        val result = fresh.importBackupJson(json)
        assertEquals(1, result.importedAccounts)
        assertNotNull(result.activeAccountId)
        assertEquals(true, fresh.getSettings().autoRecordEnabled)
        assertNull(fresh.getRecordings().firstOrNull())
    }
}

private class InMemorySettings : Settings {
    private val map = linkedMapOf<String, Any>()

    override val keys: Set<String> get() = map.keys.toSet()
    override val size: Int get() = map.size

    override fun clear() = map.clear()
    override fun remove(key: String) {
        map.remove(key)
    }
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
