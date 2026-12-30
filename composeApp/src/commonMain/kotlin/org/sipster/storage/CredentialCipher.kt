package org.sipster.storage

/**
 * Platform-backed cipher used to encrypt sensitive credentials (SIP passwords,
 * AmarIP credentials, JWT tokens, and future TURN passwords) at rest.
 */
interface CredentialCipher {
    /** Encrypts [plain] for persistent storage. Returns empty string unchanged. */
    fun encrypt(plain: String): String

    /**
     * Decrypts [stored] read from persistent storage.
     * Legacy plaintext values (without an encryption prefix) should be returned untouched
     * so upgrades remain non-destructive.
     */
    fun decrypt(stored: String): String

    /** Returns true when [stored] is a non-empty value that is not yet encrypted by this cipher. */
    fun needsEncryption(stored: String): Boolean = false
}

/**
 * Pass-through cipher used as the default in unit tests or environments without key storage.
 */
object NoOpCredentialCipher : CredentialCipher {
    override fun encrypt(plain: String): String = plain
    override fun decrypt(stored: String): String = stored
    override fun needsEncryption(stored: String): Boolean = false
}
