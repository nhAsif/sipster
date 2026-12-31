package org.sipster

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.russhwolf.settings.Settings
import org.sipster.db.DatabaseDriverFactory
import org.sipster.db.SipsterDatabase
import org.sipster.domain.AmarIpClient
import org.sipster.domain.SipCallPhase
import org.sipster.platform.DesktopTray
import org.sipster.platform.NativeLibraryLoader
import org.sipster.sip.SipRepository
import org.sipster.storage.DesktopKeyringCredentialCipher
import org.sipster.storage.SipStorage
import org.sipster.ui.SipsterApp
import org.sipster.viewmodel.SipViewModel
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

fun main() {
    NativeLibraryLoader.load()

    val driver = DatabaseDriverFactory().createDriver()
    val database = SipsterDatabase(driver)
    val settings = Settings()
    val credentialCipher = DesktopKeyringCredentialCipher()
    val storage = SipStorage(
        database = database,
        settings = settings,
        credentialCipher = credentialCipher,
    )
    val amarIpClient = AmarIpClient(
        settings = settings,
        credentialCipher = credentialCipher,
    )
    val sipRepository = SipRepository(
        storage = storage,
        recordingsDirProvider = { desktopRecordingsDir() },
    )
    val viewModel = SipViewModel(
        storage = storage,
        sipGateway = sipRepository.asGateway(),
        amarIpGateway = amarIpClient,
        appVersion = "v3.0.0",
    )
    viewModel.initialize()

    application(exitProcessOnExit = true) {
        var isWindowVisible by remember { mutableStateOf(true) }
        var bringToFrontTrigger by remember { mutableStateOf(0) }
        val windowState = rememberWindowState(width = 1120.dp, height = 760.dp)
        val uiState by viewModel.uiState.collectAsState()

        val shutdownAndExit = remember {
            {
                runCatching { viewModel.close() }
                runCatching { sipRepository.close() }
                runCatching { driver.close() }
                exitApplication()
            }
        }

        val tray = remember {
            DesktopTray(
                onShowWindow = {
                    isWindowVisible = true
                    windowState.isMinimized = false
                    bringToFrontTrigger++
                },
                onReRegister = { viewModel.reRegister() },
                onHangup = { viewModel.hangupCall() },
                onQuit = { shutdownAndExit() },
            ).also { it.install() }
        }

        DisposableEffect(Unit) {
            onDispose {
                tray.close()
                runCatching { viewModel.close() }
                runCatching { sipRepository.close() }
                runCatching { driver.close() }
            }
        }

        LaunchedEffect(uiState.registration, uiState.call.snapshot) {
            tray.updateState(uiState.registration, uiState.call.snapshot)
        }

        var previousPhase by remember { mutableStateOf(SipCallPhase.IDLE) }
        LaunchedEffect(uiState.call.snapshot.phase) {
            val currentPhase = uiState.call.snapshot.phase
            if (currentPhase == SipCallPhase.INCOMING && previousPhase != SipCallPhase.INCOMING) {
                tray.notifyIncomingCall(uiState.call.callerTitle, uiState.call.callerNumber)
                isWindowVisible = true
                windowState.isMinimized = false
                bringToFrontTrigger++
            }
            previousPhase = currentPhase
        }

        val windowIcon = remember { BitmapPainter(loadAppIcon().toComposeImageBitmap()) }

        Window(
            onCloseRequest = {
                if (tray.isInstalled) {
                    isWindowVisible = false
                } else {
                    tray.close()
                    shutdownAndExit()
                }
            },
            visible = isWindowVisible,
            state = windowState,
            title = "SIPster",
            icon = windowIcon,
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(420, 640)
            }

            LaunchedEffect(bringToFrontTrigger) {
                if (bringToFrontTrigger > 0) {
                    window.isVisible = true
                    window.toFront()
                    window.requestFocus()
                }
            }

            SipsterApp(
                viewModel = viewModel,
                onCheckAppUpdate = {
                    viewModel.refreshAudioDevices()
                },
                onExportBackupFile = ::saveDesktopBackupJsonToDownloads,
                onImportBackupFile = { onLoaded -> pickDesktopBackupJsonFile(window, onLoaded) },
                onImportContactsCsvFile = { onLoaded -> pickDesktopContactsCsvFile(window, onLoaded) },
            )
        }
    }
}

private fun saveDesktopBackupJsonToDownloads(json: String): Result<String> = runCatching {
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
    val fileName = "sipster-config-$stamp.json"
    val downloadsDir = File(System.getProperty("user.home"), "Downloads").apply { mkdirs() }
    val target = File(downloadsDir, fileName)
    target.writeText(json, Charsets.UTF_8)
    "Downloads/$fileName"
}

private fun pickDesktopBackupJsonFile(
    owner: Frame?,
    onLoaded: (Result<String>) -> Unit,
) {
    SwingUtilities.invokeLater {
        val dialog = FileDialog(owner, "Import SIP Configuration JSON", FileDialog.LOAD).apply {
            val downloadsDir = File(System.getProperty("user.home"), "Downloads")
            if (downloadsDir.isDirectory) {
                directory = downloadsDir.absolutePath
            }
            filenameFilter = FilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
            file = "*.json"
            isVisible = true
        }
        val selectedDir = dialog.directory
        val selectedFile = dialog.file
        if (selectedDir != null && selectedFile != null) {
            onLoaded(runCatching { File(selectedDir, selectedFile).readText(Charsets.UTF_8) })
        }
    }
}

private fun pickDesktopContactsCsvFile(
    owner: Frame?,
    onLoaded: (Result<String>) -> Unit,
) {
    SwingUtilities.invokeLater {
        val dialog = FileDialog(owner, "Import Contacts CSV", FileDialog.LOAD).apply {
            val downloadsDir = File(System.getProperty("user.home"), "Downloads")
            if (downloadsDir.isDirectory) {
                directory = downloadsDir.absolutePath
            }
            filenameFilter = FilenameFilter { _, name -> name.endsWith(".csv", ignoreCase = true) }
            file = "*.csv"
            isVisible = true
        }
        val selectedDir = dialog.directory
        val selectedFile = dialog.file
        if (selectedDir != null && selectedFile != null) {
            onLoaded(runCatching { File(selectedDir, selectedFile).readText(Charsets.UTF_8) })
        }
    }
}

private fun desktopRecordingsDir(): File {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val base = when {
        os.contains("win") -> {
            val appData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                ?: System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            if (appData != null) File(appData, "SIPster")
            else File(System.getProperty("user.home"), ".sipster")
        }
        os.contains("mac") -> File(System.getProperty("user.home"), "Library/Application Support/SIPster")
        else -> {
            val xdgData = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            if (xdgData != null) File(xdgData, "sipster")
            else File(System.getProperty("user.home"), ".local/share/sipster")
        }
    }
    return File(base, "recordings")
}

private fun loadAppIcon() =
    checkNotNull(DesktopTray::class.java.getResourceAsStream("/icons/sipster.png")) { "Missing app icon" }
        .use { ImageIO.read(it) }
