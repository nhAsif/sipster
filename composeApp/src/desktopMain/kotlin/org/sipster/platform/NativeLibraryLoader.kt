package org.sipster.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Extracts the bundled `sipster_core` native library (`libsipster_core.so`, `sipster_core.dll`,
 * or `libsipster_core.dylib`) from classpath resources and configures JNA/UniFFI to load it.
 */
object NativeLibraryLoader {
    private const val COMPONENT_NAME = "sipster_core"
    private const val UNIFFI_OVERRIDE_PROP = "uniffi.component.$COMPONENT_NAME.libraryOverride"

    @Volatile
    private var loadedPath: String? = null

    /**
     * Ensures the native Rust library is extracted and registered for UniFFI/JNA.
     * Safe to call multiple times; subsequent calls are no-ops.
     */
    @Synchronized
    fun load(): String? {
        loadedPath?.let { return it }

        val existingOverride = System.getProperty(UNIFFI_OVERRIDE_PROP)?.takeIf { it.isNotBlank() }
        if (existingOverride != null && File(existingOverride).isFile) {
            loadedPath = existingOverride
            return existingOverride
        }

        val spec = resolvePlatformLib()
        val resourceStream = NativeLibraryLoader::class.java.classLoader
            ?.getResourceAsStream(spec.resourcePath)

        if (resourceStream == null) {
            // Fall back to standard JNA / java.library.path resolution if running with an external library.
            return null
        }

        val bytes = resourceStream.use { it.readBytes() }
        val hashPrefix = sha256Prefix(bytes)
        val cacheDir = resolveCacheDir(spec.platformDir, hashPrefix)
        cacheDir.mkdirs()

        val targetFile = File(cacheDir, spec.fileName)
        if (!targetFile.isFile || targetFile.length() != bytes.size.toLong()) {
            val tmpFile = File(cacheDir, "${spec.fileName}.tmp")
            tmpFile.writeBytes(bytes)
            tmpFile.setExecutable(true, false)
            Files.move(
                tmpFile.toPath(),
                targetFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        targetFile.setExecutable(true, false)

        val absPath = targetFile.absolutePath
        System.setProperty(UNIFFI_OVERRIDE_PROP, absPath)

        val existingJnaPath = System.getProperty("jna.library.path").orEmpty()
        val dirPath = cacheDir.absolutePath
        if (!existingJnaPath.split(File.pathSeparatorChar).contains(dirPath)) {
            val nextPath = if (existingJnaPath.isBlank()) dirPath else "$dirPath${File.pathSeparator}$existingJnaPath"
            System.setProperty("jna.library.path", nextPath)
        }

        loadedPath = absPath
        return absPath
    }

    private data class PlatformLibSpec(
        val platformDir: String,
        val fileName: String,
    ) {
        val resourcePath: String get() = "native/$platformDir/$fileName"
    }

    private fun resolvePlatformLib(): PlatformLibSpec {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val arch = System.getProperty("os.arch").orEmpty().lowercase()
        val isArm64 = arch.contains("aarch64") || arch.contains("arm64")

        return when {
            os.contains("win") -> PlatformLibSpec(
                platformDir = if (isArm64) "win32-arm64" else "win32-x64",
                fileName = "sipster_core.dll",
            )
            os.contains("mac") || os.contains("darwin") -> PlatformLibSpec(
                platformDir = "darwin",
                fileName = "libsipster_core.dylib",
            )
            else -> PlatformLibSpec(
                platformDir = if (isArm64) "linux-arm64" else "linux-x64",
                fileName = "libsipster_core.so",
            )
        }
    }

    private fun resolveCacheDir(platformDir: String, hashPrefix: String): File {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val baseDir = when {
            os.contains("win") -> {
                val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                if (localAppData != null) File(localAppData, "SIPster/native")
                else File(System.getProperty("java.io.tmpdir"), "sipster-native")
            }
            os.contains("mac") -> File(
                System.getProperty("user.home"),
                "Library/Caches/SIPster/native",
            )
            else -> {
                val xdgCache = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
                if (xdgCache != null) File(xdgCache, "sipster/native")
                else File(System.getProperty("user.home"), ".cache/sipster/native")
            }
        }
        return File(baseDir, "$platformDir-$hashPrefix")
    }

    private fun sha256Prefix(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
