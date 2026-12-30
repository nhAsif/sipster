package org.sipster.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import javax.crypto.SecretKey

/**
 * Abstraction for storing and retrieving the desktop 256-bit AES master key in the OS keyring.
 */
interface MasterKeyStore {
    fun loadKeyBase64(): String?
    fun saveKeyBase64(keyBase64: String): Boolean
}

/**
 * Encrypts sensitive credentials at rest on desktop using AES-256-GCM with a 256-bit master key
 * stored in the OS keyring (macOS Keychain, Linux Secret Service via `secret-tool`, or Windows
 * DPAPI-protected store), falling back to an owner-only (0600) local key file when no keyring
 * daemon is available.
 */
class DesktopKeyringCredentialCipher(
    private val keyStore: MasterKeyStore = CompositeDesktopMasterKeyStore(),
) : CredentialCipher {

    @Volatile
    private var cachedKey: SecretKey? = null

    override fun encrypt(plain: String): String {
        if (plain.isEmpty() || AesGcmCrypto.isEncrypted(plain)) return plain
        return try {
            val key = getOrCreateKey() ?: return plain
            AesGcmCrypto.encryptWithKey(plain, key, providerGeneratesIv = false)
        } catch (err: Throwable) {
            logger.warning("Failed to encrypt credential: ${err.message}")
            plain
        }
    }

    override fun decrypt(stored: String): String {
        if (stored.isEmpty() || !AesGcmCrypto.isEncrypted(stored)) return stored
        return try {
            val key = getOrCreateKey() ?: return ""
            AesGcmCrypto.decryptWithKey(stored, key)
        } catch (err: Throwable) {
            logger.warning("Failed to decrypt credential: ${err.message}")
            ""
        }
    }

    override fun needsEncryption(stored: String): Boolean =
        stored.isNotEmpty() && !AesGcmCrypto.isEncrypted(stored)

    private fun getOrCreateKey(): SecretKey? {
        cachedKey?.let { return it }
        return synchronized(this) {
            cachedKey?.let { return@synchronized it }
            val existingBase64 = keyStore.loadKeyBase64()?.trim()?.takeIf { it.isNotEmpty() }
            if (existingBase64 != null) {
                val decoded = runCatching { Base64.getDecoder().decode(existingBase64) }.getOrNull()
                if (decoded != null && decoded.size == AesGcmCrypto.KEY_LENGTH_BYTES) {
                    return@synchronized AesGcmCrypto.secretKeyFromBytes(decoded).also { cachedKey = it }
                }
            }

            val freshBytes = AesGcmCrypto.generateAes256KeyBytes()
            val encoded = Base64.getEncoder().encodeToString(freshBytes)
            val saved = keyStore.saveKeyBase64(encoded)
            if (!saved) {
                logger.warning("Unable to persist desktop credential master key; encryption skipped")
                return@synchronized null
            }
            AesGcmCrypto.secretKeyFromBytes(freshBytes).also { cachedKey = it }
        }
    }

    companion object {
        private val logger = Logger.getLogger(DesktopKeyringCredentialCipher::class.java.name)
    }
}

/**
 * Tries the native OS keyring first, then falls back to an owner-only file in the app data directory.
 */
internal class CompositeDesktopMasterKeyStore(
    private val serviceName: String = DEFAULT_SERVICE_NAME,
    private val accountName: String = DEFAULT_ACCOUNT_NAME,
    private val fallbackFile: File = defaultKeyFile(),
) : MasterKeyStore {

    private val osStore: MasterKeyStore? = createOsKeyStore(serviceName, accountName, fallbackFile)
    private val fileStore = OwnerOnlyFileKeyStore(fallbackFile)

    override fun loadKeyBase64(): String? {
        osStore?.loadKeyBase64()?.let { return it }
        return fileStore.loadKeyBase64()
    }

    override fun saveKeyBase64(keyBase64: String): Boolean {
        if (osStore?.saveKeyBase64(keyBase64) == true) {
            return true
        }
        return fileStore.saveKeyBase64(keyBase64)
    }

    companion object {
        const val DEFAULT_SERVICE_NAME = "org.sipster"
        const val DEFAULT_ACCOUNT_NAME = "master-key-v1"

        private fun createOsKeyStore(
            serviceName: String,
            accountName: String,
            fallbackFile: File,
        ): MasterKeyStore? {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                os.contains("mac") || os.contains("darwin") -> MacKeychainKeyStore(serviceName, accountName)
                os.contains("win") -> WindowsDpapiKeyStore(File(fallbackFile.parentFile, ".credential_key.dpapi"))
                else -> LinuxSecretToolKeyStore(serviceName, accountName)
            }
        }

        fun defaultKeyFile(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val baseDir = when {
                os.contains("win") -> {
                    val appData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                        ?: System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                    if (appData != null) File(appData, "SIPster")
                    else File(System.getProperty("user.home"), ".sipster")
                }
                os.contains("mac") -> File(
                    System.getProperty("user.home"),
                    "Library/Application Support/SIPster",
                )
                else -> {
                    val xdgData = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                    if (xdgData != null) File(xdgData, "sipster")
                    else File(System.getProperty("user.home"), ".local/share/sipster")
                }
            }
            return File(baseDir, ".credential_key")
        }
    }
}

private class MacKeychainKeyStore(
    private val serviceName: String,
    private val accountName: String,
) : MasterKeyStore {
    override fun loadKeyBase64(): String? = runProcess(
        command = listOf(
            "/usr/bin/security",
            "find-generic-password",
            "-s", serviceName,
            "-a", accountName,
            "-w",
        ),
    )?.takeIf { it.isNotBlank() }

    override fun saveKeyBase64(keyBase64: String): Boolean {
        val interactiveCmd = "add-generic-password -U -s $serviceName -a $accountName -w $keyBase64\n"
        return runProcess(
            command = listOf("/usr/bin/security", "-i"),
            stdin = interactiveCmd,
        ) != null
    }
}

private class LinuxSecretToolKeyStore(
    private val serviceName: String,
    private val accountName: String,
) : MasterKeyStore {
    override fun loadKeyBase64(): String? = runProcess(
        command = listOf(
            "secret-tool",
            "lookup",
            "service", serviceName,
            "account", accountName,
        ),
    )?.takeIf { it.isNotBlank() }

    override fun saveKeyBase64(keyBase64: String): Boolean = runProcess(
        command = listOf(
            "secret-tool",
            "store",
            "--label=SIPster Credential Key",
            "service", serviceName,
            "account", accountName,
        ),
        stdin = keyBase64,
    ) != null
}

private class WindowsDpapiKeyStore(
    private val file: File,
) : MasterKeyStore {
    override fun loadKeyBase64(): String? {
        if (!file.isFile) return null
        val path = file.absolutePath.replace("'", "''")
        val script = buildString {
            append("Add-Type -AssemblyName System.Security; ")
            append("\$enc = [IO.File]::ReadAllBytes('$path'); ")
            append("\$dec = [Security.Cryptography.ProtectedData]::Unprotect(\$enc, \$null, [Security.Cryptography.DataProtectionScope]::CurrentUser); ")
            append("[Convert]::ToBase64String(\$dec)")
        }
        return runProcess(
            command = listOf("powershell", "-NoProfile", "-NonInteractive", "-Command", script),
        )?.takeIf { it.isNotBlank() }
    }

    override fun saveKeyBase64(keyBase64: String): Boolean {
        file.parentFile?.mkdirs()
        val path = file.absolutePath.replace("'", "''")
        val script = buildString {
            append("Add-Type -AssemblyName System.Security; ")
            append("\$plain = [Convert]::FromBase64String([Console]::In.ReadToEnd().Trim()); ")
            append("\$enc = [Security.Cryptography.ProtectedData]::Protect(\$plain, \$null, [Security.Cryptography.DataProtectionScope]::CurrentUser); ")
            append("[IO.File]::WriteAllBytes('$path', \$enc)")
        }
        return runProcess(
            command = listOf("powershell", "-NoProfile", "-NonInteractive", "-Command", script),
            stdin = keyBase64,
        ) != null && file.isFile
    }
}

private class OwnerOnlyFileKeyStore(
    private val file: File,
) : MasterKeyStore {
    override fun loadKeyBase64(): String? = runCatching {
        if (!file.isFile) return null
        file.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    override fun saveKeyBase64(keyBase64: String): Boolean = runCatching {
        file.parentFile?.mkdirs()
        file.writeText(keyBase64, Charsets.UTF_8)
        // Best-effort POSIX 0600 permissions so other local users cannot read the key file.
        runCatching {
            Files.setPosixFilePermissions(
                file.toPath(),
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        }
        true
    }.getOrDefault(false)
}

private const val PROCESS_TIMEOUT_SECONDS = 3L

private fun runProcess(command: List<String>, stdin: String? = null): String? = runCatching {
    val process = ProcessBuilder(command)
        .redirectErrorStream(false)
        .start()
    if (stdin != null) {
        process.outputStream.use { out ->
            out.write(stdin.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    } else {
        process.outputStream.close()
    }
    val finished = process.waitFor(PROCESS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    if (!finished) {
        process.destroyForcibly()
        return null
    }
    if (process.exitValue() != 0) return null
    process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
}.getOrNull()
