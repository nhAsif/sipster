package org.sipster.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.sipster.domain.AudioCodecs
import org.sipster.domain.AudioDeviceSnapshot
import org.sipster.domain.RecentCallGroup
import org.sipster.storage.BackupCrypto
import org.sipster.storage.BackupFrequency
import org.sipster.storage.BackupSettings
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.icons.SipIcons

private val CODEC_OPTIONS = AudioCodecs.dialogOptions

fun codecDisplayLabel(codecPreference: String): String =
    AudioCodecs.displayLabel(codecPreference)

@Composable
private fun dialogTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = MaterialTheme.colorScheme.primary,
)

/**
 * Create, edit, activate, or delete a SIP account.
 */
@Composable
fun AccountEditDialog(
    initialAccount: SavedAccount?,
    onDismiss: () -> Unit,
    onSave: (SavedAccount) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    var label by remember(initialAccount) { mutableStateOf(initialAccount?.label.orEmpty()) }
    var username by remember(initialAccount) { mutableStateOf(initialAccount?.username.orEmpty()) }
    var password by remember(initialAccount) { mutableStateOf(initialAccount?.password.orEmpty()) }
    var server by remember(initialAccount) { mutableStateOf(initialAccount?.server.orEmpty()) }
    var portText by remember(initialAccount) { mutableStateOf((initialAccount?.port ?: 5060).toString()) }
    var transport by remember(initialAccount) { mutableStateOf(initialAccount?.transport ?: "udp") }
    var displayName by remember(initialAccount) { mutableStateOf(initialAccount?.displayName.orEmpty()) }
    var stunServer by remember(initialAccount) { mutableStateOf(initialAccount?.stunServer.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
            shape = SipShapeTokens.ExtraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Text(
                    text = if (initialAccount == null) "Add SIP account" else "Edit SIP account",
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Account label (optional)") },
                    placeholder = { Text("e.g. amrip") },
                    singleLine = true,
                    colors = dialogTextFieldColors(),
                    shape = SipShapeTokens.Small,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        validationError = null
                    },
                    label = { Text("SIP username / extension") },
                    singleLine = true,
                    colors = dialogTextFieldColors(),
                    shape = SipShapeTokens.Small,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = dialogTextFieldColors(),
                    shape = SipShapeTokens.Small,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    OutlinedTextField(
                        value = server,
                        onValueChange = {
                            server = it
                            validationError = null
                        },
                        label = { Text("SIP server") },
                        placeholder = { Text("sip.example.com") },
                        singleLine = true,
                        colors = dialogTextFieldColors(),
                        shape = SipShapeTokens.Small,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = dialogTextFieldColors(),
                        shape = SipShapeTokens.Small,
                        modifier = Modifier.weight(1f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                    SectionOverline("Transport")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                    ) {
                        for (opt in listOf("udp", "tcp")) {
                            val selected = transport.equals(opt, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { transport = opt },
                                label = {
                                    Text(
                                        text = opt.uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                shape = SipShapeTokens.Full,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Caller display name (optional)") },
                    singleLine = true,
                    colors = dialogTextFieldColors(),
                    shape = SipShapeTokens.Small,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = stunServer,
                    onValueChange = { stunServer = it },
                    label = { Text("STUN server (optional)") },
                    placeholder = { Text("stun.l.google.com:19302") },
                    singleLine = true,
                    colors = dialogTextFieldColors(),
                    shape = SipShapeTokens.Small,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (initialAccount != null && onDelete != null) {
                        TextButton(onClick = { onDelete(initialAccount.id) }) {
                            Text(
                                text = "Delete",
                                style = SipTypeTokens.LabelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        Spacer(Modifier.size(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Cancel",
                                style = SipTypeTokens.LabelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val saveInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                val cleanUser = username.trim()
                                val cleanServer = server.trim()
                                if (cleanUser.isEmpty() || (cleanServer.isEmpty() && !cleanUser.contains('@'))) {
                                    validationError = "Username and server are required"
                                    return@Button
                                }
                                val parsedPort = portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: 5060
                                onSave(
                                    SavedAccount(
                                        id = initialAccount?.id.orEmpty(),
                                        label = label.trim(),
                                        username = cleanUser,
                                        password = password,
                                        server = cleanServer,
                                        port = parsedPort,
                                        transport = transport,
                                        displayName = displayName.trim(),
                                        codecPreference = initialAccount?.codecPreference ?: "auto",
                                        stunServer = stunServer.trim(),
                                        echoCancellation = initialAccount?.echoCancellation ?: true,
                                        createdAt = initialAccount?.createdAt ?: 0L,
                                    ),
                                )
                            },
                            interactionSource = saveInteraction,
                            shape = SipShapeTokens.Full,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .height(40.dp)
                                .expressivePressScale(saveInteraction, pressedScale = 0.94f),
                        ) {
                            Text(
                                text = "Save",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Audio device & codec preference picker used from Settings ("Call audio") and ActiveCall ("Audio").
 */
@Composable
fun AudioPickerDialog(
    devices: List<AudioDeviceSnapshot>,
    selectedInputId: String?,
    selectedOutputId: String?,
    selectedCodec: String,
    isSpeakerOn: Boolean? = null,
    onToggleSpeaker: ((Boolean) -> Unit)? = null,
    onSelectDevices: (inputId: String?, outputId: String?) -> Unit,
    onSelectCodec: ((String) -> Unit)? = null,
    onRefreshDevices: () -> Unit,
    onDismiss: () -> Unit,
) {
    val inputDevices = remember(devices) { devices.filter { it.isInput } }
    val outputDevices = remember(devices) { devices.filter { it.isOutput } }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
            shape = SipShapeTokens.ExtraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Call audio",
                        style = SipTypeTokens.HeadlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(onClick = onRefreshDevices) {
                        Text(
                            text = "Refresh",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (isSpeakerOn != null && onToggleSpeaker != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SipShapeTokens.Medium)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(role = Role.Switch) { onToggleSpeaker(!isSpeakerOn) }
                            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                        ) {
                            Icon(
                                imageVector = SipIcons.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Speakerphone",
                                style = SipTypeTokens.TitleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        M3ESwitch(
                            checked = isSpeakerOn,
                            onCheckedChange = onToggleSpeaker,
                            contentDescription = "Speakerphone",
                        )
                    }
                }

                SectionOverline("Output device")
                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                    AudioOptionRow(
                        title = "Automatic",
                        subtitle = "System default audio route",
                        selected = selectedOutputId == null,
                        onClick = { onSelectDevices(selectedInputId, null) },
                    )
                    for (dev in outputDevices) {
                        AudioOptionRow(
                            title = dev.name,
                            subtitle = buildString {
                                append(dev.backend)
                                if (dev.isDefault) append(" · Default")
                            },
                            selected = selectedOutputId == dev.id,
                            onClick = { onSelectDevices(selectedInputId, dev.id) },
                        )
                    }
                }

                SectionOverline("Input microphone")
                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                    AudioOptionRow(
                        title = "Automatic",
                        subtitle = "System default microphone",
                        selected = selectedInputId == null,
                        onClick = { onSelectDevices(null, selectedOutputId) },
                    )
                    for (dev in inputDevices) {
                        AudioOptionRow(
                            title = dev.name,
                            subtitle = buildString {
                                append(dev.backend)
                                if (dev.isDefault) append(" · Default")
                            },
                            selected = selectedInputId == dev.id,
                            onClick = { onSelectDevices(dev.id, selectedOutputId) },
                        )
                    }
                }

                if (onSelectCodec != null) {
                    SectionOverline("Codec priority")
                    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                        for ((key, label) in CODEC_OPTIONS) {
                            AudioOptionRow(
                                title = label,
                                subtitle = key,
                                selected = selectedCodec.equals(key, ignoreCase = true),
                                onClick = { onSelectCodec(key) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    val doneInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onDismiss,
                        interactionSource = doneInteraction,
                        shape = SipShapeTokens.Full,
                        modifier = Modifier
                            .height(40.dp)
                            .expressivePressScale(doneInteraction, pressedScale = 0.94f),
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rowBg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "AudioOptionBg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "AudioOptionFg",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.97f)
            .clip(SipShapeTokens.Small)
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = SipTypeTokens.BodyLarge,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = SipTypeTokens.MonoSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = SipIcons.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Blind SIP REFER transfer dialog invoked from the Active Call stage.
 */
@Composable
fun TransferDialog(
    contacts: List<ContactEntry>,
    recentGroups: List<RecentCallGroup>,
    onDismiss: () -> Unit,
    onTransfer: (String) -> Unit,
) {
    var target by remember { mutableStateOf("") }
    val quickTargets = remember(contacts, recentGroups) {
        val fromContacts = contacts.take(4).map { it.displayName.ifBlank { it.number } to it.number }
        if (fromContacts.isNotEmpty()) {
            fromContacts
        } else {
            recentGroups.take(4).map { it.label to it.number }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            shape = SipShapeTokens.ExtraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    Icon(
                        imageVector = SipIcons.PhoneForwarded,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Transfer call",
                        style = SipTypeTokens.HeadlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Number or SIP URI") },
                    placeholder = { Text("102 or sip:alice@example.com") },
                    singleLine = true,
                    colors = dialogTextFieldColors(),
                    shape = SipShapeTokens.Small,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (quickTargets.isNotEmpty()) {
                    SectionOverline("Quick pick")
                    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                        for ((label, number) in quickTargets) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(SipShapeTokens.Small)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable { target = number }
                                    .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterSm),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    style = SipTypeTokens.BodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = number,
                                    style = SipTypeTokens.MonoSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Cancel",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(SipSpacing.GutterSm))
                    val transferInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            onTransfer(target.trim())
                            onDismiss()
                        },
                        enabled = target.isNotBlank(),
                        interactionSource = transferInteraction,
                        shape = SipShapeTokens.Full,
                        modifier = Modifier
                            .height(40.dp)
                            .expressivePressScale(transferInteraction, pressedScale = 0.94f),
                    ) {
                        Text(
                            text = "Transfer",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Backup export & JSON import modal for Settings -> Backup & restore.
 */
@Composable
fun BackupDialog(
    exportedJson: String,
    onImportJson: (raw: String, passphrase: String) -> Result<Unit>,
    onSaveJsonFile: ((String) -> Result<String>)? = null,
    onPickJsonFile: (((Result<String>) -> Unit) -> Unit)? = null,
    backupSettings: BackupSettings? = null,
    onUpdateBackupSettings: ((BackupSettings) -> Unit)? = null,
    onSelectBackupFolder: (() -> Unit)? = null,
    onRunFolderBackupNow: (() -> Unit)? = null,
    onRestoreFromFolder: (((Result<String>) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    // LocalClipboard.setClipEntry requires platform-specific ClipEntry constructors in Compose 1.9.3.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val hasFolderBackup = backupSettings != null && onUpdateBackupSettings != null && onSelectBackupFolder != null
    var selectedTab by remember { mutableStateOf(0) } // 0=Export, 1=Import, 2=Schedule
    val importMode = selectedTab == 1
    val scheduleMode = selectedTab == 2
    var importInput by remember { mutableStateOf("") }
    var importPassphrase by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var isErrorNotice by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 500.dp),
            shape = SipShapeTokens.ExtraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Text(
                    text = when (selectedTab) {
                        1 -> "Import SIP configuration"
                        2 -> "Scheduled folder backup"
                        else -> "Export SIP configuration"
                    },
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                val tabs = buildList {
                    add(0 to "Export")
                    add(1 to "Import")
                    if (hasFolderBackup) add(2 to "Schedule")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    tabs.forEach { (tabIdx, title) ->
                        val active = selectedTab == tabIdx
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedTab = tabIdx
                                statusNotice = null
                            },
                            label = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            },
                            shape = if (active) SipShapeTokens.Full else SipShapeTokens.Medium,
                            border = null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (scheduleMode && backupSettings != null && onUpdateBackupSettings != null && onSelectBackupFolder != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto local folder backup",
                                style = SipTypeTokens.TitleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (backupSettings.folderLabel.isNotBlank()) {
                                    "Folder: ${backupSettings.folderLabel}"
                                } else {
                                    "No folder selected yet"
                                },
                                style = SipTypeTokens.LabelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        M3ESwitch(
                            checked = backupSettings.autoBackupEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateBackupSettings(backupSettings.copy(autoBackupEnabled = enabled))
                            },
                            contentDescription = "Auto local folder backup",
                        )
                    }

                    FilledTonalButton(
                        onClick = onSelectBackupFolder,
                        shape = SipShapeTokens.Full,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    ) {
                        Text(
                            text = if (backupSettings.folderLabel.isBlank()) {
                                "Choose backup folder"
                            } else {
                                "Change folder (${backupSettings.folderLabel})"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = "Frequency",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                    ) {
                        BackupFrequency.entries.forEach { freq ->
                            val active = backupSettings.frequency == freq
                            FilterChip(
                                selected = active,
                                onClick = {
                                    onUpdateBackupSettings(backupSettings.copy(frequency = freq))
                                },
                                label = {
                                    Text(
                                        text = freq.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                shape = if (active) SipShapeTokens.Full else SipShapeTokens.Medium,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Encrypt backup file",
                                style = SipTypeTokens.TitleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "AES-256-GCM with password",
                                style = SipTypeTokens.LabelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        M3ESwitch(
                            checked = backupSettings.encryptBackups,
                            onCheckedChange = { encrypt ->
                                onUpdateBackupSettings(backupSettings.copy(encryptBackups = encrypt))
                            },
                            contentDescription = "Encrypt backup file",
                        )
                    }

                    if (backupSettings.encryptBackups) {
                        OutlinedTextField(
                            value = backupSettings.passphrase,
                            onValueChange = { pw ->
                                onUpdateBackupSettings(backupSettings.copy(passphrase = pw))
                            },
                            label = { Text("Backup encryption password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = dialogTextFieldColors(),
                            shape = SipShapeTokens.Small,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (backupSettings.lastBackupStatus.isNotBlank()) {
                        Text(
                            text = "Last: ${backupSettings.lastBackupStatus}",
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                    ) {
                        if (onRunFolderBackupNow != null) {
                            Button(
                                onClick = {
                                    onRunFolderBackupNow()
                                    isErrorNotice = false
                                    statusNotice = "Backup queued to ${backupSettings.folderLabel.ifBlank { "folder" }}"
                                },
                                enabled = backupSettings.folderUri.isNotBlank(),
                                shape = SipShapeTokens.Full,
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Text(
                                    text = "Back up now",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (onRestoreFromFolder != null) {
                            FilledTonalButton(
                                onClick = {
                                    onRestoreFromFolder { result ->
                                        result
                                            .onSuccess { loaded ->
                                                if (BackupCrypto.isEncryptedBackup(loaded) && backupSettings.passphrase.isBlank()) {
                                                    importInput = loaded
                                                    selectedTab = 1
                                                    isErrorNotice = true
                                                    statusNotice = "Enter password to decrypt folder backup"
                                                } else {
                                                    onImportJson(loaded, backupSettings.passphrase)
                                                        .onSuccess { onDismiss() }
                                                        .onFailure { err ->
                                                            isErrorNotice = true
                                                            statusNotice = err.message ?: "Restore failed"
                                                        }
                                                }
                                            }
                                            .onFailure { err ->
                                                isErrorNotice = true
                                                statusNotice = err.message ?: "No backup found in folder"
                                            }
                                    }
                                },
                                enabled = backupSettings.folderUri.isNotBlank(),
                                shape = SipShapeTokens.Full,
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Text(
                                    text = "Restore",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    statusNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = SipTypeTokens.LabelSmall,
                            color = if (isErrorNotice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                } else if (importMode) {
                    if (onPickJsonFile != null) {
                        FilledTonalButton(
                            onClick = {
                                onPickJsonFile { result ->
                                    result
                                        .onSuccess { loadedJson ->
                                            importInput = loadedJson
                                            if (BackupCrypto.isEncryptedBackup(loadedJson) && importPassphrase.isBlank()) {
                                                isErrorNotice = false
                                                statusNotice = "Encrypted backup loaded — enter password below"
                                            } else {
                                                onImportJson(loadedJson, importPassphrase)
                                                    .onSuccess { onDismiss() }
                                                    .onFailure { err ->
                                                        isErrorNotice = true
                                                        statusNotice = err.message ?: "Loaded file is not a valid SIP config backup"
                                                    }
                                            }
                                        }
                                        .onFailure { err ->
                                            isErrorNotice = true
                                            statusNotice = err.message ?: "Failed to read JSON file"
                                        }
                                }
                            },
                            shape = SipShapeTokens.Full,
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                        ) {
                            Text(
                                text = "Import from JSON file",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = importInput,
                        onValueChange = { importInput = it },
                        label = { Text("Paste exported JSON") },
                        minLines = 5,
                        maxLines = 10,
                        colors = dialogTextFieldColors(),
                        shape = SipShapeTokens.Small,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (BackupCrypto.isEncryptedBackup(importInput)) {
                        OutlinedTextField(
                            value = importPassphrase,
                            onValueChange = { importPassphrase = it },
                            label = { Text("Backup decryption password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = dialogTextFieldColors(),
                            shape = SipShapeTokens.Small,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    statusNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = SipTypeTokens.LabelSmall,
                            color = if (isErrorNotice) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                } else {
                    Surface(
                        shape = SipShapeTokens.Small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    ) {
                        Text(
                            text = exportedJson,
                            style = SipTypeTokens.MonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(SipSpacing.GutterMd),
                        )
                    }
                    statusNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = SipTypeTokens.LabelSmall,
                            color = if (isErrorNotice) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    if (onSaveJsonFile != null) {
                        FilledTonalButton(
                            onClick = {
                                onSaveJsonFile(exportedJson)
                                    .onSuccess { savedLocation ->
                                        isErrorNotice = false
                                        statusNotice = "Saved to $savedLocation"
                                    }
                                    .onFailure { err ->
                                        isErrorNotice = true
                                        statusNotice = err.message ?: "Failed to save JSON file"
                                    }
                            },
                            shape = SipShapeTokens.Full,
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                        ) {
                            Text(
                                text = "Save to Downloads",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Close",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(SipSpacing.GutterSm))
                    if (scheduleMode) {
                        // Actions are rendered inside the Schedule pane.
                    } else if (importMode) {
                        Button(
                            onClick = {
                                onImportJson(importInput, importPassphrase)
                                    .onSuccess { onDismiss() }
                                    .onFailure { err ->
                                        isErrorNotice = true
                                        statusNotice = err.message ?: "Failed to import backup"
                                    }
                            },
                            enabled = importInput.isNotBlank(),
                            shape = SipShapeTokens.Full,
                            modifier = Modifier.height(40.dp),
                        ) {
                            Text(
                                text = "Import",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    } else {
                        val saveInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(exportedJson))
                                isErrorNotice = false
                                statusNotice = "Copied JSON to clipboard"
                            },
                            interactionSource = saveInteraction,
                            shape = SipShapeTokens.Full,
                            modifier = Modifier
                                .height(40.dp)
                                .expressivePressScale(saveInteraction, pressedScale = 0.94f),
                        ) {
                            Text(
                                text = "Copy JSON",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Quick decline-with-message picker for IncomingCallScreen's `Message` chip.
 */
@Composable
fun QuickMessageDialog(
    callerTitle: String,
    onDeclineWithMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // LocalClipboard.setClipEntry requires platform-specific ClipEntry constructors in Compose 1.9.3.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val presets = listOf(
        "Can't talk right now. I'll call you back.",
        "I'm in a meeting. Text me?",
        "Call you in 10 minutes.",
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            shape = SipShapeTokens.ExtraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Text(
                    text = "Decline with quick reply",
                    style = SipTypeTokens.TitleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Copies message to clipboard and declines $callerTitle.",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                    for (msg in presets) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SipShapeTokens.Small)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    clipboard.setText(AnnotatedString(msg))
                                    onDeclineWithMessage(msg)
                                    onDismiss()
                                }
                                .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterMd),
                        ) {
                            Text(
                                text = msg,
                                style = SipTypeTokens.BodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", style = SipTypeTokens.LabelLarge)
                    }
                }
            }
        }
    }
}
