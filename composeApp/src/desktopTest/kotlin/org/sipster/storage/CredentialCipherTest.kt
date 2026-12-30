package org.sipster.storage

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.russhwolf.settings.Settings
import org.sipster.db.SipsterDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CredentialCipherTest {

    private class InMemoryMasterKeyStore : MasterKeyStore {
        var keyBase64: String? = null
        override fun loadKeyBase64(): String? = keyBase64
        override fun saveKeyBase64(keyBase64: String): Boolean {
            this.keyBase64 = keyBase64
            return true
        }
    }

    private class TestSettings : Settings {
        val map = linkedMapOf<String, Any>()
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

    @Test
    fun aesGcmRoundTripUsesFreshIvAndDetectsTampering() {
        val key = AesGcmCrypto.secretKeyFromBytes(AesGcmCrypto.generateAes256KeyBytes())
        val plain = "s3cr3t-SIP!passw0rd"

        val enc1 = AesGcmCrypto.encryptWithKey(plain, key)
        val enc2 = AesGcmCrypto.encryptWithKey(plain, key)

        assertTrue(enc1.startsWith(AesGcmCrypto.PREFIX))
        assertTrue(enc2.startsWith(AesGcmCrypto.PREFIX))
        assertNotEquals(enc1, enc2, "Each encryption must use a fresh random IV")
        assertEquals(plain, AesGcmCrypto.decryptWithKey(enc1, key))
        assertEquals(plain, AesGcmCrypto.decryptWithKey(enc2, key))
        assertEquals("", AesGcmCrypto.encryptWithKey("", key))
        assertEquals("legacy-plain", AesGcmCrypto.decryptWithKey("legacy-plain", key))
        assertEquals(enc1, AesGcmCrypto.encryptWithKey(enc1, key), "Already-encrypted values must not be double-encrypted")

        val tampered = enc1.dropLast(2) + if (enc1.endsWith("AA")) "BB" else "AA"
        assertFailsWith<Exception> {
            AesGcmCrypto.decryptWithKey(tampered, key)
        }
    }

    @Test
    fun desktopKeyringCipherReusesPersistedKeyAndFailsClosedOnWrongKey() {
        val keyStore = InMemoryMasterKeyStore()
        val cipher1 = DesktopKeyringCredentialCipher(keyStore)
        val encrypted = cipher1.encrypt("turn-secret-123")
        assertTrue(encrypted.startsWith(AesGcmCrypto.PREFIX))
        assertTrue(!keyStore.keyBase64.isNullOrBlank())

        val cipher2 = DesktopKeyringCredentialCipher(keyStore)
        assertEquals("turn-secret-123", cipher2.decrypt(encrypted))

        val otherCipher = DesktopKeyringCredentialCipher(InMemoryMasterKeyStore())
        assertEquals("", otherCipher.decrypt(encrypted))
    }

    @Test
    fun sipStorageEncryptsCredentialsAtRestAndMigratesLegacyPlaintext() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val db = SipsterDatabase(driver)
        val rawSettings = TestSettings()
        val keyStore = InMemoryMasterKeyStore()
        val cipher = DesktopKeyringCredentialCipher(keyStore)

        // Seed legacy plaintext account & AmarIP password before encrypted storage initializes.
        db.sipsterQueries.upsertAccount(
            id = "legacy_acc",
            label = "Legacy",
            username = "1001",
            password = "legacy-sip-password",
            server = "pbx.example.com",
            port = 5060L,
            transport = "udp",
            display_name = "",
            codec_preference = "auto",
            stun_server = "",
            echo_cancellation = 1L,
            created_at = 1L,
        )
        rawSettings.putString("amarip_password", "legacy-amarip-password")

        val storage = SipStorage(
            database = db,
            settings = rawSettings,
            credentialCipher = cipher,
        )

        // Legacy plaintext must be migrated immediately in underlying DB & settings.
        val migratedRawAccount = db.sipsterQueries.selectAccountById("legacy_acc").executeAsOne()
        assertTrue(migratedRawAccount.password.startsWith(AesGcmCrypto.PREFIX))
        assertNotEquals("legacy-sip-password", migratedRawAccount.password)
        assertEquals("legacy-sip-password", storage.listAccounts().first().password)

        val migratedRawAmarIp = rawSettings.getString("amarip_password", "")
        assertTrue(migratedRawAmarIp.startsWith(AesGcmCrypto.PREFIX))
        assertNotEquals("legacy-amarip-password", migratedRawAmarIp)
        assertEquals("legacy-amarip-password", storage.getSettings().amarIpPassword)

        // Newly saved credentials are also encrypted at rest.
        storage.saveAccount(
            SavedAccount(
                id = "new_acc",
                username = "2002",
                password = "new-sip-password",
                server = "sip.example.org",
            ),
        )
        storage.setAmarIpCredentials(true, "https://amarip.net", "2002", "new-amarip-password")

        val newRawAccount = db.sipsterQueries.selectAccountById("new_acc").executeAsOne()
        assertTrue(newRawAccount.password.startsWith(AesGcmCrypto.PREFIX))
        assertEquals("new-sip-password", storage.selectAccount("new_acc")?.password)

        assertTrue(rawSettings.getString("amarip_password", "").startsWith(AesGcmCrypto.PREFIX))
        assertEquals("new-amarip-password", storage.getSettings().amarIpPassword)

        // JSON backup export stays portable (decrypted), and import encrypts in destination DB.
        val exportedJson = storage.exportBackupJson(nowEpochMs = 42L)
        assertTrue(exportedJson.contains("new-sip-password"))
        assertFalse(exportedJson.contains(AesGcmCrypto.PREFIX))

        val destDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(destDriver)
        val destDb = SipsterDatabase(destDriver)
        val destSettings = TestSettings()
        val destCipher = DesktopKeyringCredentialCipher(InMemoryMasterKeyStore())
        val destStorage = SipStorage(
            database = destDb,
            settings = destSettings,
            credentialCipher = destCipher,
        )

        destStorage.importBackupJson(exportedJson)
        val destRaw = destDb.sipsterQueries.selectAccountById("new_acc").executeAsOne()
        assertTrue(destRaw.password.startsWith(AesGcmCrypto.PREFIX))
        assertEquals("new-sip-password", destStorage.selectAccount("new_acc")?.password)
        assertTrue(destSettings.getString("amarip_password", "").startsWith(AesGcmCrypto.PREFIX))
        assertEquals("new-amarip-password", destStorage.getSettings().amarIpPassword)
    }

    @Test
    fun backupCryptoEncryptsAndDecryptsPortableConfig() {
        val sampleJson = """{"version":1,"accounts":[{"username":"1001","password":"secret"}]}"""
        val encrypted = BackupCrypto.encrypt(sampleJson, "correct-horse-battery-staple")
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        assertFalse(encrypted.contains("secret"))

        val decrypted = BackupCrypto.decrypt(encrypted, "correct-horse-battery-staple")
        assertEquals(sampleJson, decrypted)

        assertFailsWith<IllegalArgumentException> {
            BackupCrypto.decrypt(encrypted, "wrong-password")
        }

        // Plain JSON passes through untouched.
        assertFalse(BackupCrypto.isEncryptedBackup(sampleJson))
        assertEquals(sampleJson, BackupCrypto.decrypt(sampleJson, ""))

        // SHA-256 is deterministic.
        assertEquals(BackupCrypto.sha256Hex(sampleJson), BackupCrypto.sha256Hex(sampleJson))
        assertNotEquals(BackupCrypto.sha256Hex(sampleJson), BackupCrypto.sha256Hex("$sampleJson "))
    }

    @Test
    fun backupPassphraseIsEncryptedAtRestInSipStorage() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SipsterDatabase.Schema.create(driver)
        val db = SipsterDatabase(driver)
        val rawSettings = TestSettings()
        val cipher = DesktopKeyringCredentialCipher(InMemoryMasterKeyStore())

        val storage = SipStorage(database = db, settings = rawSettings, credentialCipher = cipher)
        storage.updateBackupSettings {
            it.copy(
                autoBackupEnabled = true,
                frequency = BackupFrequency.WEEKLY,
                encryptBackups = true,
                passphrase = "my-backup-passphrase",
                folderLabel = "SIPsterBackups",
            )
        }

        val rawStored = rawSettings.getString("backup_passphrase", "")
        assertTrue(rawStored.startsWith(AesGcmCrypto.PREFIX))
        assertNotEquals("my-backup-passphrase", rawStored)
        assertEquals("my-backup-passphrase", storage.getBackupSettings().passphrase)
        assertEquals(BackupFrequency.WEEKLY, storage.getBackupSettings().frequency)
    }
}
