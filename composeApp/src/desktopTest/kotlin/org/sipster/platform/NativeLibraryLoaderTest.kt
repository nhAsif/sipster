package org.sipster.platform

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.sipster.db.SipsterDatabase
import org.sipster.sip.SipRepository
import org.sipster.storage.SipStorage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NativeLibraryLoaderTest {

    @Test
    fun extractsNativeLibraryAndInitializesSipCoreAudioDevices() = runBlocking {
        val loadedPath = NativeLibraryLoader.load()
        assertNotNull(loadedPath, "Expected NativeLibraryLoader to extract libsipster_core")
        assertTrue(File(loadedPath).isFile, "Extracted library file must exist: $loadedPath")

        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val storage = SipStorage(
            database = SipsterDatabase(driver),
            settings = TestSettings(),
            queryContext = Dispatchers.Unconfined,
        )
        val repo = SipRepository(storage = storage)
        val errors = mutableListOf<String>()
        val collectJob = launch {
            repo.errors.collect { errors.add(it) }
        }
        try {
            repo.initialize()
            var attempts = 0
            while (repo.audioDevices.value.isEmpty() && errors.isEmpty() && attempts < 30) {
                delay(50)
                attempts++
            }
            assertTrue(errors.isEmpty(), "Unexpected SipRepository errors: $errors")
        } finally {
            collectJob.cancel()
            repo.close()
            driver.close()
        }
    }

    private class TestSettings : Settings {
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
}
