package org.sipster.platform

import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipCallSnapshot
import org.sipster.domain.SipRegistrationSnapshot
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GraphicsEnvironment
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities

/**
 * Desktop AWT system tray integration providing live SIP registration/call status icons,
 * context menu controls, incoming call desktop notifications, and close-to-tray behavior.
 */
class DesktopTray(
    private val onShowWindow: () -> Unit,
    private val onReRegister: () -> Unit,
    private val onHangup: () -> Unit,
    private val onQuit: () -> Unit,
) : AutoCloseable {

    private var trayIcon: TrayIcon? = null
    private var statusItem: MenuItem? = null
    private var hangupItem: MenuItem? = null

    @Volatile
    private var lastRegistered: Boolean? = null

    @Volatile
    private var lastInCall: Boolean? = null

    val isInstalled: Boolean
        get() = trayIcon != null

    /**
     * Installs the system tray icon when supported by the host desktop environment.
     * Returns `true` if the tray icon was installed successfully.
     */
    fun install(): Boolean {
        if (trayIcon != null) return true
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
            return false
        }

        val installed = runCatching {
            val statusMenuItem = MenuItem("SIPster · Offline").apply { isEnabled = false }
            val openItem = MenuItem("Open SIPster").apply {
                addActionListener { onShowWindow() }
            }
            val reRegisterItem = MenuItem("Re-register SIP").apply {
                addActionListener { onReRegister() }
            }
            val hangupMenuItem = MenuItem("Hang up call").apply {
                isEnabled = false
                addActionListener { onHangup() }
            }
            val quitItem = MenuItem("Quit SIPster").apply {
                addActionListener { onQuit() }
            }

            val popup = PopupMenu().apply {
                add(statusMenuItem)
                addSeparator()
                add(openItem)
                add(reRegisterItem)
                add(hangupMenuItem)
                addSeparator()
                add(quitItem)
            }

            val icon = TrayIcon(renderTrayImage(registered = false, inCall = false), "SIPster", popup).apply {
                isImageAutoSize = true
                addActionListener { onShowWindow() }
            }

            SystemTray.getSystemTray().add(icon)
            statusItem = statusMenuItem
            hangupItem = hangupMenuItem
            trayIcon = icon
            true
        }.getOrDefault(false)

        return installed
    }

    fun updateState(registration: SipRegistrationSnapshot, call: SipCallSnapshot) {
        val icon = trayIcon ?: return
        val inCall = call.phase != SipCallPhase.IDLE
        val statusText = when {
            call.phase == SipCallPhase.INCOMING -> "Incoming: ${call.displayName.ifBlank { call.remoteUri }}"
            inCall -> "In call: ${call.displayName.ifBlank { call.remoteUri }}"
            registration.registered -> "Connected · ${registration.accountName.ifBlank { "SIP" }}"
            else -> registration.status.ifBlank { "Offline" }
        }
        val tooltip = "SIPster — $statusText"
        val shouldUpdateIcon = lastRegistered != registration.registered || lastInCall != inCall
        lastRegistered = registration.registered
        lastInCall = inCall

        SwingUtilities.invokeLater {
            runCatching {
                icon.toolTip = tooltip
                statusItem?.label = statusText
                hangupItem?.isEnabled = inCall
                if (shouldUpdateIcon) {
                    icon.image = renderTrayImage(registration.registered, inCall)
                }
            }
        }
    }

    fun notifyIncomingCall(callerTitle: String, callerNumber: String) {
        val icon = trayIcon ?: return
        val body = if (callerNumber.isNotBlank() && callerNumber != callerTitle) {
            "$callerTitle ($callerNumber)"
        } else {
            callerTitle.ifBlank { "Unknown caller" }
        }
        SwingUtilities.invokeLater {
            runCatching {
                icon.displayMessage("Incoming SIP call", body, TrayIcon.MessageType.INFO)
            }
        }
    }

    override fun close() {
        val icon = trayIcon ?: return
        trayIcon = null
        SwingUtilities.invokeLater {
            runCatching {
                SystemTray.getSystemTray().remove(icon)
            }
        }
    }

    private fun renderTrayImage(registered: Boolean, inCall: Boolean): BufferedImage {
        val size = 32
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

            // Dark squircle container matching M3E surfaceContainerHigh (#252A38)
            g.color = Color(0x1E, 0x22, 0x2F)
            g.fill(RoundRectangle2D.Float(1f, 1f, size - 2f, size - 2f, 10f, 10f))

            // Inner blue/indigo accent ring
            g.color = Color(0x4F, 0x9E, 0xFF)
            g.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            // Minimal handset arc silhouette
            g.drawArc(8, 8, 16, 16, 135, 180)
            g.fillOval(8, 17, 5, 5)
            g.fillOval(13, 7, 5, 5)

            // Status indicator dot (bottom-right)
            val dotColor = when {
                inCall -> Color(0x4F, 0x9E, 0xFF)
                registered -> Color(0x30, 0xD1, 0x58)
                else -> Color(0x8E, 0x93, 0xA6)
            }
            g.color = Color(0x1E, 0x22, 0x2F)
            g.fillOval(19, 19, 11, 11)
            g.color = dotColor
            g.fillOval(21, 21, 7, 7)
        } finally {
            g.dispose()
        }
        return image
    }
}
