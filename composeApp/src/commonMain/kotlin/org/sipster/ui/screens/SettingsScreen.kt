package org.sipster.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.AppSettingsSnapshot
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.M3ESwitch
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.components.codecDisplayLabel
import org.sipster.ui.icons.SipIcons

/**
 * Responsive Settings screen matching `designs/sipster_m3e_settings/code.html` (mobile)
 * and `designs/sipster_m3e_desktop_settings/code.html` (6:6 desktop grid).
 */
@Composable
fun SettingsScreen(
    isDesktop: Boolean,
    accounts: List<SavedAccount>,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    settings: AppSettingsSnapshot,
    appVersion: String,
    onSelectAccount: (String) -> Unit,
    onEditAccount: (SavedAccount) -> Unit,
    onAddAccount: () -> Unit,
    onOpenAudioPicker: () -> Unit,
    onToggleAudioEffects: (Boolean) -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleIncomingCalls: (Boolean) -> Unit,
    onReRegister: () -> Unit,
    onCheckUpdate: () -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onCycleThemeMode: () -> Unit,
    onToggleStatusNotifications: (Boolean) -> Unit,
    onOpenBackup: () -> Unit,
    onOpenActivityLog: () -> Unit = {},
    onOpenServerInspector: () -> Unit = {},
    onOpenAudioCodecs: () -> Unit = {},
    onOpenRecordings: () -> Unit = {},
    onOpenBalances: () -> Unit = {},
    onOpenCallScheduler: () -> Unit = {},
    showUssdInStats: Boolean = true,
    onToggleShowUssdInStats: (Boolean) -> Unit = {},
    systemCallingAccountEnabled: Boolean = false,
    onToggleSystemDialerIntegration: (Boolean) -> Unit = {},
    onOpenSystemCallingAccounts: (() -> Unit)? = null,
    overlayPermissionEnabled: Boolean = false,
    onOpenOverlayPermissionSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (isDesktop) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 1152.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
                    ) {
                        AccountsSettingsGroup(
                            accounts = accounts,
                            activeAccount = activeAccount,
                            registration = registration,
                            onSelectAccount = onSelectAccount,
                            onEditAccount = onEditAccount,
                            onAddAccount = onAddAccount,
                        )
                        CallingAudioSettingsGroup(
                            settings = settings,
                            onOpenAudioPicker = onOpenAudioPicker,
                            onOpenAudioCodecs = onOpenAudioCodecs,
                            onOpenRecordings = onOpenRecordings,
                            onToggleAudioEffects = onToggleAudioEffects,
                            onToggleAutoRecord = onToggleAutoRecord,
                            onToggleIncomingCalls = onToggleIncomingCalls,
                            systemCallingAccountEnabled = systemCallingAccountEnabled,
                            onToggleSystemDialerIntegration = onToggleSystemDialerIntegration,
                            onOpenSystemCallingAccounts = onOpenSystemCallingAccounts,
                            overlayPermissionEnabled = overlayPermissionEnabled,
                            onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
                    ) {
                        NetworkSystemSettingsGroup(
                            activeAccount = activeAccount,
                            registration = registration,
                            settings = settings,
                            appVersion = appVersion,
                            onReRegister = onReRegister,
                            onCheckUpdate = onCheckUpdate,
                            onToggleAutoUpdate = onToggleAutoUpdate,
                            onCycleThemeMode = onCycleThemeMode,
                        )
                        NotificationsSettingsGroup(
                            enabled = settings.statusNotificationsEnabled,
                            onToggle = onToggleStatusNotifications,
                        )
                        BackupRestoreSettingsGroup(onOpenBackup = onOpenBackup)
                        DiagnosticsSettingsGroup(
                            onOpenActivityLog = onOpenActivityLog,
                            onOpenServerInspector = onOpenServerInspector,
                            onOpenBalances = onOpenBalances,
                            onOpenCallScheduler = onOpenCallScheduler,
                            showUssdInStats = showUssdInStats,
                            onToggleShowUssdInStats = onToggleShowUssdInStats,
                        )
                    }
                }
                DeveloperCreditFooter()
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = SipSpacing.PageMargin,
                    end = SipSpacing.PageMargin,
                    top = SipSpacing.GutterXs,
                    bottom = SipSpacing.GutterXl,
                ),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
        ) {
            AccountsSettingsGroup(
                accounts = accounts,
                activeAccount = activeAccount,
                registration = registration,
                onSelectAccount = onSelectAccount,
                onEditAccount = onEditAccount,
                onAddAccount = onAddAccount,
            )
            CallingAudioSettingsGroup(
                settings = settings,
                onOpenAudioPicker = onOpenAudioPicker,
                onOpenAudioCodecs = onOpenAudioCodecs,
                onOpenRecordings = onOpenRecordings,
                onToggleAudioEffects = onToggleAudioEffects,
                onToggleAutoRecord = onToggleAutoRecord,
                onToggleIncomingCalls = onToggleIncomingCalls,
                systemCallingAccountEnabled = systemCallingAccountEnabled,
                onToggleSystemDialerIntegration = onToggleSystemDialerIntegration,
                onOpenSystemCallingAccounts = onOpenSystemCallingAccounts,
                overlayPermissionEnabled = overlayPermissionEnabled,
                onOpenOverlayPermissionSettings = onOpenOverlayPermissionSettings,
            )
            NetworkSystemSettingsGroup(
                activeAccount = activeAccount,
                registration = registration,
                settings = settings,
                appVersion = appVersion,
                onReRegister = onReRegister,
                onCheckUpdate = onCheckUpdate,
                onToggleAutoUpdate = onToggleAutoUpdate,
                onCycleThemeMode = onCycleThemeMode,
            )
            NotificationsSettingsGroup(
                enabled = settings.statusNotificationsEnabled,
                onToggle = onToggleStatusNotifications,
            )
            BackupRestoreSettingsGroup(onOpenBackup = onOpenBackup)
            DiagnosticsSettingsGroup(
                onOpenActivityLog = onOpenActivityLog,
                onOpenServerInspector = onOpenServerInspector,
                onOpenBalances = onOpenBalances,
                onOpenCallScheduler = onOpenCallScheduler,
                showUssdInStats = showUssdInStats,
                onToggleShowUssdInStats = onToggleShowUssdInStats,
            )
            DeveloperCreditFooter()
        }
    }
}

@Composable
private fun AccountsSettingsGroup(
    accounts: List<SavedAccount>,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    onSelectAccount: (String) -> Unit,
    onEditAccount: (SavedAccount) -> Unit,
    onAddAccount: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Accounts")
        Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
            accounts.forEachIndexed { index, account ->
                val isActive = account.id == activeAccount?.id
                val shape = SipShapeTokens.groupedListShape(index, accounts.size + 1)
                val statusText = when {
                    isActive && registration.registered -> "Connected"
                    isActive -> registration.status.ifBlank { "Connecting…" }
                    else -> "${account.username}@${account.server}"
                }
                val statusColor = if (isActive && registration.registered) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onSelectAccount(account.id) }
                        .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isActive) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SipIcons.Person,
                                contentDescription = null,
                                tint = if (isActive) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.label.ifBlank { account.username },
                                style = SipTypeTokens.TitleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = statusText,
                                style = SipTypeTokens.BodyMedium,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { onEditAccount(account) },
                        shape = SipShapeTokens.Full,
                        contentPadding = PaddingValues(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterSm),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier
                            .padding(start = SipSpacing.GutterSm)
                            .heightIn(min = 40.dp),
                    ) {
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            val addShape = if (accounts.isEmpty()) SipShapeTokens.Large else SipShapeTokens.GroupBottom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(addShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(role = Role.Button, onClick = onAddAccount)
                    .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Icon(
                    imageVector = SipIcons.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Add account",
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun CallingAudioSettingsGroup(
    settings: AppSettingsSnapshot,
    onOpenAudioPicker: () -> Unit,
    onOpenAudioCodecs: () -> Unit = {},
    onOpenRecordings: () -> Unit = {},
    onOpenBalances: () -> Unit = {},
    onOpenCallScheduler: () -> Unit = {},
    showUssdInStats: Boolean = true,
    onToggleShowUssdInStats: (Boolean) -> Unit = {},
    onToggleAudioEffects: (Boolean) -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleIncomingCalls: (Boolean) -> Unit,
    systemCallingAccountEnabled: Boolean = false,
    onToggleSystemDialerIntegration: (Boolean) -> Unit = {},
    onOpenSystemCallingAccounts: (() -> Unit)? = null,
    overlayPermissionEnabled: Boolean = false,
    onOpenOverlayPermissionSettings: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Calling & audio")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SipShapeTokens.Card),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
        ) {
            SettingsActionRow(
                title = "Call audio",
                leadingIcon = SipIcons.GraphicEq,
                trailingText = codecDisplayLabel(settings.codecPreference),
                onClick = onOpenAudioPicker,
            )
            SettingsActionRow(
                title = "Audio codecs",
                description = "Opus, G.722, G.711 (PCMA/PCMU), G.729, and GSM",
                leadingIcon = SipIcons.GraphicEq,
                trailingText = codecDisplayLabel(settings.codecPreference),
                onClick = onOpenAudioCodecs,
            )
            SettingsToggleRow(
                title = "Echo & noise cancellation",
                leadingIcon = SipIcons.Mic,
                checked = settings.audioEffectsEnabled,
                onCheckedChange = onToggleAudioEffects,
            )
            SettingsToggleRow(
                title = "Auto-record calls",
                leadingIcon = SipIcons.RadioButtonChecked,
                checked = settings.autoRecordEnabled,
                onCheckedChange = onToggleAutoRecord,
            )
            SettingsActionRow(
                title = "Recordings",
                description = "Browse, play, share, and delete saved WAV calls",
                leadingIcon = SipIcons.GraphicEq,
                trailingText = "Manage",
                onClick = onOpenRecordings,
            )
            SettingsToggleRow(
                title = "Receive incoming calls",
                description = "Keep connected to SIP server; turn off to connect only when dialing",
                leadingIcon = SipIcons.CallReceived,
                checked = settings.incomingCallsEnabled,
                onCheckedChange = onToggleIncomingCalls,
            )
            if (onOpenSystemCallingAccounts != null) {
                SettingsToggleRow(
                    title = "System dialer integration",
                    description = "Dial via SIPster from your phone's native dialer and SIM picker",
                    leadingIcon = SipIcons.Dialpad,
                    checked = settings.systemDialerIntegrationEnabled,
                    onCheckedChange = onToggleSystemDialerIntegration,
                )
                if (settings.systemDialerIntegrationEnabled) {
                    SettingsActionRow(
                        title = "Calling accounts",
                        leadingIcon = SipIcons.Call,
                        trailingText = if (systemCallingAccountEnabled) "Enabled" else "Enable in system",
                        onClick = onOpenSystemCallingAccounts,
                    )
                    if (onOpenOverlayPermissionSettings != null) {
                        SettingsActionRow(
                            title = "Display over other apps",
                            description = "Required on Android 14+ to show SIPster's call screen and mic from the native dialer. If grayed out, open Settings → Apps → SIPster → ⋮ → Allow restricted settings.",
                            leadingIcon = SipIcons.Call,
                            trailingText = if (overlayPermissionEnabled) "Enabled" else "Enable in system",
                            onClick = onOpenOverlayPermissionSettings,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkSystemSettingsGroup(
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    settings: AppSettingsSnapshot,
    appVersion: String,
    onReRegister: () -> Unit,
    onCheckUpdate: () -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onCycleThemeMode: () -> Unit,
) {
    val transportLabel = activeAccount?.transport?.uppercase()
        ?: registration.transport.ifBlank { "UDP" }
    val themeLabel = when (settings.darkThemeMode.lowercase()) {
        "light" -> "Light"
        "dark" -> "Dark"
        else -> "System"
    }

    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Network & system")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SipShapeTokens.Card),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
        ) {
            SettingsActionRow(
                title = "Re-register",
                leadingIcon = SipIcons.Wifi,
                trailingText = transportLabel,
                trailingMono = true,
                onClick = onReRegister,
            )
            SettingsActionRow(
                title = "Version",
                trailingText = appVersion,
                trailingMono = true,
                onClick = null,
            )
            SettingsActionRow(
                title = "App update",
                trailingText = "Tap to check",
                trailingPrimary = true,
                onClick = onCheckUpdate,
            )
            SettingsToggleRow(
                title = "Auto-download updates",
                checked = settings.autoUpdateEnabled,
                onCheckedChange = onToggleAutoUpdate,
            )
            SettingsActionRow(
                title = "Theme",
                trailingText = themeLabel,
                onClick = onCycleThemeMode,
            )
        }
    }
}

@Composable
private fun NotificationsSettingsGroup(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Notifications")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SipShapeTokens.Card),
        ) {
            SettingsToggleRow(
                title = "Show status notification",
                leadingIcon = if (enabled) SipIcons.Notifications else SipIcons.NotificationsOff,
                checked = enabled,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun DiagnosticsSettingsGroup(
    onOpenActivityLog: () -> Unit,
    onOpenServerInspector: () -> Unit,
    onOpenBalances: () -> Unit,
    onOpenCallScheduler: () -> Unit,
    showUssdInStats: Boolean,
    onToggleShowUssdInStats: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Diagnostics & tools")
        Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
            SettingsActionRow(
                title = "Balances & Carrier Portals",
                leadingIcon = SipIcons.BarChart,
                trailingText = "Open",
                shape = SipShapeTokens.GroupTop,
                onClick = onOpenBalances,
            )
            SettingsToggleRow(
                title = "Show USSD balances in Stats",
                description = "Display SIM balance and expiry date on the Stats screen",
                leadingIcon = SipIcons.BarChart,
                checked = showUssdInStats,
                onCheckedChange = onToggleShowUssdInStats,
            )
            SettingsActionRow(
                title = "Call Scheduler",
                leadingIcon = SipIcons.Schedule,
                trailingText = "Open",
                shape = SipShapeTokens.ExtraSmall,
                onClick = onOpenCallScheduler,
            )
            SettingsActionRow(
                title = "SIP Activity Log",
                leadingIcon = SipIcons.GraphicEq,
                trailingText = "Live",
                shape = SipShapeTokens.ExtraSmall,
                onClick = onOpenActivityLog,
            )
            SettingsActionRow(
                title = "Server Inspector",
                leadingIcon = SipIcons.Wifi,
                trailingText = "Run",
                shape = SipShapeTokens.GroupBottom,
                onClick = onOpenServerInspector,
            )
        }
    }
}

@Composable
private fun BackupRestoreSettingsGroup(
    onOpenBackup: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Backup & restore")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SipShapeTokens.Card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(role = Role.Button, onClick = onOpenBackup)
                .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Icon(
                    imageVector = SipIcons.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Backup & scheduled folder sync",
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Icon(
                imageVector = SipIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    description: String? = null,
    leadingIcon: ImageVector? = null,
    trailingText: String,
    trailingMono: Boolean = false,
    trailingPrimary: Boolean = false,
    shape: Shape = SipShapeTokens.ExtraSmall,
    onClick: (() -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.expressivePressScale(interactionSource, pressedScale = 0.985f) else Modifier)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = if (description != null) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = if (description != null) 2.dp else 0.dp)
                        .size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                Text(
                    text = title,
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (description != null) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (description != null) {
                    Text(
                        text = description,
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            text = trailingText,
            style = if (trailingMono) SipTypeTokens.MonoSmall else SipTypeTokens.BodyMedium,
            color = if (trailingPrimary) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(start = SipSpacing.GutterMd),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    description: String? = null,
    leadingIcon: ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.985f)
            .clip(SipShapeTokens.ExtraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = SipSpacing.GutterMd),
            verticalAlignment = if (description != null) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = if (description != null) 2.dp else 0.dp)
                        .size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                Text(
                    text = title,
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (description != null) {
                    Text(
                        text = description,
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        M3ESwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDescription = title,
        )
    }
}

@Composable
private fun DeveloperCreditFooter(
    modifier: Modifier = Modifier,
) {
    Text(
        text = "Made with ❤️ by nhAsif",
        style = SipTypeTokens.BodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = SipSpacing.GutterSm, bottom = SipSpacing.GutterMd),
    )
}
