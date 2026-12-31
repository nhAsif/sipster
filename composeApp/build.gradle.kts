import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.sqldelight)
}

kotlin {
    jvmToolchain(21)

    targets.configureEach {
        compilations.configureEach {
            compileTaskProvider.configure {
                compilerOptions {
                    freeCompilerArgs.add("-Xexpect-actual-classes")
                }
            }
        }
    }

    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    jvm("desktop")

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.no.arg)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }

        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                compileOnly(libs.jna)
            }
        }

        androidMain {
            dependsOn(jvmSharedMain)
            dependencies {
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.work.runtime.ktx)
                implementation(libs.androidx.documentfile)
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.sqldelight.android.driver)
                implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")
            }
        }

        val desktopMain by getting {
            dependsOn(jvmSharedMain)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.sqldelight.sqlite.driver)
                implementation(libs.jna)
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.sqldelight.sqlite.driver)
                @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
                implementation(compose.uiTest)
            }
        }
    }
}

val releaseKeystorePath = System.getenv("SIPSTER_KEYSTORE")?.takeIf { it.isNotBlank() } ?: "release.keystore"
val releaseKeystoreFile = rootProject.file(releaseKeystorePath)
val hasReleaseKeystore = releaseKeystoreFile.exists()
val releaseStorePassword = System.getenv("SIPSTER_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias = System.getenv("SIPSTER_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "sipster"
val releaseKeyPassword = System.getenv("SIPSTER_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: releaseStorePassword
val isReleaseBuild = gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }

if (hasReleaseKeystore && isReleaseBuild && releaseStorePassword == null) {
    throw GradleException(
        "Found ${releaseKeystoreFile.name} but SIPSTER_STORE_PASSWORD is not set. " +
            "Set signing env vars (see .github/RELEASE_SIGNING.md) or remove the keystore for debug signing.",
    )
}

val appVersionName = System.getenv("SIPSTER_VERSION_NAME")
    ?.trim()
    ?.removePrefix("v")
    ?.takeIf { it.isNotBlank() }
    ?: "3.0.0"
val appVersionCode = System.getenv("SIPSTER_VERSION_CODE")
    ?.trim()
    ?.toIntOrNull()
    ?: 1

android {
    namespace = "org.sipster"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.sipster"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    signingConfigs {
        if (hasReleaseKeystore && releaseStorePassword != null) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseKeystore && releaseStorePassword != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

compose.desktop {
    application {
        mainClass = "org.sipster.MainKt"

        buildTypes.release.proguard {
            isEnabled.set(true)
            optimize.set(true)
            obfuscate.set(false)
            configurationFiles.from(project.file("proguard-rules-desktop.pro"))
        }

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.AppImage)
            packageName = "SIPster"
            packageVersion = appVersionName.substringBefore('-')
            modules("java.sql", "java.logging", "java.prefs", "jdk.unsupported")

            linux { iconFile.set(project.file("icons/sipster.png")) }
            windows {
                iconFile.set(project.file("icons/sipster.ico"))
                menu = true
                menuGroup = "SIPster"
                perUserInstall = true
                upgradeUuid = "8f4c1c2e-5d7a-4b9c-9a1e-3f6d8b2c4e1a"
            }
            macOS { iconFile.set(project.file("icons/sipster.icns")) }
        }
    }
}

// Strip foreign-platform native binaries from sqlite-jdbc (~13.5 MB saved) and JNA (~1.6 MB saved)
// after ProGuard runs so both release uber-JAR and native installers only bundle the target OS/arch.
tasks.configureEach {
    if (name == "proguardReleaseJars") {
        doLast {
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            val osArch = System.getProperty("os.arch").orEmpty().lowercase()
            val isArm64 = osArch.contains("aarch64") || osArch.contains("arm64")

            val sqliteKeepPrefix = when {
                osName.contains("win") -> "org/sqlite/native/Windows/${if (isArm64) "aarch64" else "x86_64"}/"
                osName.contains("mac") || osName.contains("darwin") -> "org/sqlite/native/Mac/${if (isArm64) "aarch64" else "x86_64"}/"
                else -> "org/sqlite/native/Linux/${if (isArm64) "aarch64" else "x86_64"}/"
            }
            val jnaKeepPrefix = when {
                osName.contains("win") -> "com/sun/jna/win32-${if (isArm64) "aarch64" else "x86-64"}/"
                osName.contains("mac") || osName.contains("darwin") -> "com/sun/jna/darwin-${if (isArm64) "aarch64" else "x86-64"}/"
                else -> "com/sun/jna/linux-${if (isArm64) "aarch64" else "x86-64"}/"
            }
            val nativeExtensions = listOf(".so", ".dll", ".dylib", ".a", ".jnilib")

            val proguardOutDir = layout.buildDirectory.dir("compose/tmp/main-release/proguard").get().asFile
            val jarFiles = proguardOutDir.listFiles { f -> f.isFile && f.extension == "jar" }.orEmpty()
            var removedEntries = 0
            var savedBytes = 0L

            jarFiles.forEach { jarFile ->
                val tempJar = File(jarFile.parentFile, "${jarFile.name}.tmp")
                var modified = false
                ZipFile(jarFile).use { zip ->
                    val entries = zip.entries().toList()
                    val shouldStrip = entries.any { entry ->
                        if (entry.isDirectory) return@any false
                        val name = entry.name
                        (name.startsWith("org/sqlite/native/") && !name.startsWith(sqliteKeepPrefix)) ||
                            (name.startsWith("com/sun/jna/") &&
                                nativeExtensions.any { name.endsWith(it) } &&
                                !name.startsWith(jnaKeepPrefix))
                    }
                    if (!shouldStrip) return@use

                    modified = true
                    ZipOutputStream(tempJar.outputStream().buffered()).use { out ->
                        entries.forEach { entry ->
                            val name = entry.name
                            val drop = !entry.isDirectory && (
                                (name.startsWith("org/sqlite/native/") && !name.startsWith(sqliteKeepPrefix)) ||
                                    (name.startsWith("com/sun/jna/") &&
                                        nativeExtensions.any { name.endsWith(it) } &&
                                        !name.startsWith(jnaKeepPrefix))
                                )
                            if (drop) {
                                removedEntries++
                                savedBytes += entry.compressedSize.coerceAtLeast(0L)
                            } else {
                                out.putNextEntry(ZipEntry(name))
                                if (!entry.isDirectory) {
                                    zip.getInputStream(entry).use { it.copyTo(out) }
                                }
                                out.closeEntry()
                            }
                        }
                    }
                }
                if (modified) {
                    val before = jarFile.length()
                    if (!tempJar.renameTo(jarFile)) {
                        tempJar.copyTo(jarFile, overwrite = true)
                        tempJar.delete()
                    }
                    val after = jarFile.length()
                    logger.lifecycle("Stripped foreign natives from ${jarFile.name}: ${before / 1024} KB -> ${after / 1024} KB")
                } else if (tempJar.exists()) {
                    tempJar.delete()
                }
            }
            if (removedEntries > 0) {
                logger.lifecycle("Total foreign native entries removed: $removedEntries (~${savedBytes / (1024 * 1024)} MB compressed)")
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    testLogging {
        exceptionFormat = TestExceptionFormat.FULL
        showCauses = true
        showStackTraces = true
    }
}

sqldelight {
    databases {
        create("SipsterDatabase") {
            packageName.set("org.sipster.db")
        }
    }
}
