package org.sipster.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Encrypts sensitive credentials at rest using an AES-256-GCM key managed by the
 * hardware-backed Android Keystore (when available).
 *
 * The key intentionally does not require user authentication so background SIP
 * registration, incoming calls, and Telecom callbacks continue working while locked.
 */
class AndroidKeystoreCredentialCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : CredentialCipher {

    @Volatile
    private var cachedKey: SecretKey? = null

    override fun encrypt(plain: String): String {
        if (plain.isEmpty() || AesGcmCrypto.isEncrypted(plain)) return plain
        return try {
            val key = getOrCreateKey() ?: return plain
            AesGcmCrypto.encryptWithKey(plain, key, providerGeneratesIv = true)
        } catch (err: Throwable) {
            Log.w(TAG, "Failed to encrypt credential with Android Keystore: ${err.message}")
            plain
        }
    }

    override fun decrypt(stored: String): String {
        if (stored.isEmpty() || !AesGcmCrypto.isEncrypted(stored)) return stored
        return try {
            val key = getOrCreateKey() ?: return ""
            AesGcmCrypto.decryptWithKey(stored, key)
        } catch (err: Throwable) {
            Log.w(TAG, "Failed to decrypt credential with Android Keystore: ${err.message}")
            ""
        }
    }

    override fun needsEncryption(stored: String): Boolean =
        stored.isNotEmpty() && !AesGcmCrypto.isEncrypted(stored)

    private fun getOrCreateKey(): SecretKey? {
        cachedKey?.let { return it }
        return synchronized(this) {
            cachedKey?.let { return@synchronized it }
            try {
                val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                val existing = keyStore.getKey(keyAlias, null) as? SecretKey
                if (existing != null) {
                    cachedKey = existing
                    return@synchronized existing
                }

                val generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    KEYSTORE_PROVIDER,
                )
                val spec = KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                generator.init(spec)
                generator.generateKey().also { cachedKey = it }
            } catch (err: Throwable) {
                Log.w(TAG, "Unable to access Android Keystore key '$keyAlias': ${err.message}")
                null
            }
        }
    }

    companion object {
        private const val TAG = "CredentialCipher"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "sipster_credentials_aes_v1"
    }
}
