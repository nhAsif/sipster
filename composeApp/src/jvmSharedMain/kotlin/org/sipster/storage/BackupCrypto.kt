package org.sipster.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
private data class EncryptedBackupEnvelope(
    val format: String,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int,
    val salt: String,
    val iv: String,
    val ciphertext: String,
)

actual object BackupCrypto {
    private const val FORMAT_V1 = "sipster_encrypted_backup_v1"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 100_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    private val secureRandom = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    actual fun isEncryptedBackup(rawPayload: String): Boolean {
        val trimmed = rawPayload.trim()
        if (!trimmed.startsWith("{")) return false
        return trimmed.contains("\"$FORMAT_V1\"")
    }

    actual fun encrypt(plainJson: String, passphrase: String): String {
        require(passphrase.isNotBlank()) { "Encryption passphrase must not be blank" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveKey(passphrase, salt, ITERATIONS)

        val cipher = Cipher.getInstance(AesGcmCrypto.TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val encoder = Base64.getEncoder()
        val envelope = EncryptedBackupEnvelope(
            format = FORMAT_V1,
            kdf = KDF_ALGORITHM,
            iterations = ITERATIONS,
            salt = encoder.encodeToString(salt),
            iv = encoder.encodeToString(iv),
            ciphertext = encoder.encodeToString(ciphertext),
        )
        return json.encodeToString(envelope)
    }

    actual fun decrypt(rawPayload: String, passphrase: String): String {
        if (!isEncryptedBackup(rawPayload)) return rawPayload
        require(passphrase.isNotBlank()) { "Passphrase is required to decrypt this backup" }

        val envelope = try {
            json.decodeFromString<EncryptedBackupEnvelope>(rawPayload)
        } catch (err: Exception) {
            throw IllegalArgumentException("Malformed encrypted backup file", err)
        }
        require(envelope.format == FORMAT_V1) { "Unsupported encrypted backup format" }
        require(envelope.iterations in 10_000..1_000_000) { "Invalid key derivation iteration count" }

        val decoder = Base64.getDecoder()
        val salt = decoder.decode(envelope.salt)
        val iv = decoder.decode(envelope.iv)
        val ciphertext = decoder.decode(envelope.ciphertext)
        val key = deriveKey(passphrase, salt, envelope.iterations)

        val cipher = Cipher.getInstance(AesGcmCrypto.TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val plainBytes = try {
            cipher.doFinal(ciphertext)
        } catch (err: Exception) {
            throw IllegalArgumentException("Incorrect passphrase or corrupted encrypted backup", err)
        }
        return String(plainBytes, Charsets.UTF_8)
    }

    actual fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val bytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(bytes, "AES")
    }
}
