package org.sipster.storage

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Shared AES-256-GCM encryption/decryption helpers used by both Android Keystore
 * and Desktop OS keyring credential ciphers.
 *
 * Wire format: `enc:v1:<base64(12-byte IV || ciphertext || 16-byte GCM tag)>`.
 */
object AesGcmCrypto {
    const val PREFIX = "enc:v1:"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_LENGTH_BYTES = 12
    const val TAG_LENGTH_BITS = 128
    const val KEY_LENGTH_BYTES = 32

    private val secureRandom = SecureRandom()

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun generateAes256KeyBytes(): ByteArray =
        ByteArray(KEY_LENGTH_BYTES).also { secureRandom.nextBytes(it) }

    fun secretKeyFromBytes(keyBytes: ByteArray): SecretKey {
        require(keyBytes.size == KEY_LENGTH_BYTES) {
            "Expected $KEY_LENGTH_BYTES-byte AES-256 key, got ${keyBytes.size} bytes"
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Encrypts [plain] using AES-256-GCM with [key].
     * When [providerGeneratesIv] is true (required by AndroidKeyStore), the cipher generates
     * its own random IV during `init`; otherwise a fresh IV is generated via [SecureRandom].
     */
    fun encryptWithKey(
        plain: String,
        key: SecretKey,
        providerGeneratesIv: Boolean = false,
    ): String {
        if (plain.isEmpty()) return plain
        if (isEncrypted(plain)) return plain

        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (providerGeneratesIv) {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } else {
            val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        }
        val actualIv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(actualIv.size + ciphertext.size)
        System.arraycopy(actualIv, 0, combined, 0, actualIv.size)
        System.arraycopy(ciphertext, 0, combined, actualIv.size, ciphertext.size)
        return PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    /**
     * Decrypts a value formatted with [PREFIX].
     * Values without [PREFIX] are returned unchanged so legacy plaintext values remain readable.
     * Throws on malformed or tampered ciphertext so callers can decide fallback handling.
     */
    fun decryptWithKey(stored: String, key: SecretKey): String {
        if (stored.isEmpty() || !isEncrypted(stored)) return stored
        val payload = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
        if (payload.size <= IV_LENGTH_BYTES) return ""
        val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }
}
