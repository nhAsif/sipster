package org.sipster.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.CallActionTile
import org.sipster.ui.components.DialpadGrid
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.components.SignalQualityPill
import org.sipster.ui.icons.SipIcons
import org.sipster.viewmodel.CallUiState

/**
 * Formats the top transport/codec status metadata (`"amrip · UDP · Opus"`).
 */
fun formatActiveCallMetadata(
    call: CallUiState,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
): String {
    val accountName = activeAccount?.label?.ifBlank { activeAccount.username }
        ?: registration.accountName.ifBlank { "SIP" }
    val transport = activeAccount?.transport?.uppercase()
        ?: registration.transport.ifBlank { "UDP" }
    val codec = call.snapshot.codecName.ifBlank { "Opus" }
    return "$accountName · $transport · $codec"
}

/**
 * Responsive Active Call screen matching `designs/sipster_m3e_active_call/code.html` (mobile)
 * and `designs/sipster_m3e_desktop_active_call/code.html` (desktop 7:5 stage).
 */
@Composable
fun ActiveCallScreen(
    call: CallUiState,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    isDesktop: Boolean,
    onMinimize: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAudioPicker: () -> Unit,
    onSendDtmf: (String) -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isDesktop) {
        DesktopActiveCallStage(
            call = call,
            onToggleMute = onToggleMute,
            onToggleSpeaker = onToggleSpeaker,
            onToggleHold = onToggleHold,
            onToggleRecord = onToggleRecord,
            onOpenTransfer = onOpenTransfer,
            onOpenAudioPicker = onOpenAudioPicker,
            onSendDtmf = onSendDtmf,
            onHangup = onHangup,
            modifier = modifier,
        )
    } else {
        MobileActiveCallScreen(
            call = call,
            metadata = formatActiveCallMetadata(call, activeAccount, registration),
            onMinimize = onMinimize,
            onToggleMute = onToggleMute,
            onToggleKeypad = onToggleKeypad,
            onToggleSpeaker = onToggleSpeaker,
            onToggleHold = onToggleHold,
            onToggleRecord = onToggleRecord,
            onOpenTransfer = onOpenTransfer,
            onOpenAudioPicker = onOpenAudioPicker,
            onSendDtmf = onSendDtmf,
            onHangup = onHangup,
            modifier = modifier,
        )
    }
}

@Composable
private fun MobileActiveCallScreen(
    call: CallUiState,
    metadata: String,
    onMinimize: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAudioPicker: () -> Unit,
    onSendDtmf: (String) -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRecording = call.recording.isRecording || call.snapshot.isRecording
    val isHeld = call.snapshot.isHeld || call.snapshot.phase == SipCallPhase.HOLD

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                top = SipSpacing.GutterLg,
                bottom = SipSpacing.GutterXl,
            ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Contextual Bar: Minimize + Lock + Account/Transport/Codec
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val minimizeInteraction = remember { MutableInteractionSource() }
            FilledTonalIconButton(
                onClick = onMinimize,
                interactionSource = minimizeInteraction,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(44.dp)
                    .expressivePressScale(minimizeInteraction, pressedScale = 0.9f),
            ) {
                Icon(
                    imageVector = SipIcons.ExpandMore,
                    contentDescription = "Minimize call",
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                Icon(
                    imageVector = SipIcons.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = metadata,
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.size(44.dp))
        }

        // Center Stage: Either Caller Hero or In-Call DTMF Keypad Sheet
        AnimatedContent(
            targetState = call.isInCallDialpadOpen,
            transitionSpec = {
                (scaleIn(initialScale = 0.94f, animationSpec = SipMotion.DefaultSpatialFloat) +
                    fadeIn(animationSpec = SipMotion.DefaultEffectsFloat)) togetherWith
                    fadeOut(animationSpec = SipMotion.FastEffectsFloat)
            },
            label = "ActiveCallCenterStage",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { dialpadOpen ->
            if (dialpadOpen) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = SipSpacing.GutterMd),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SipShapeTokens.ExtraLarge)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(SipSpacing.GutterLg),
                        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${call.callerTitle} · ${call.timerText}",
                                    style = SipTypeTokens.LabelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = call.dtmfHistory.ifBlank { "Press keys to send" },
                                    style = SipTypeTokens.HeadlineMedium,
                                    color = if (call.dtmfHistory.isBlank()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = onOpenTransfer) {
                                Text(
                                    text = "Transfer",
                                    style = SipTypeTokens.LabelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        DialpadGrid(
                            onKeyPress = onSendDtmf,
                            allowPlusLongPress = false,
                            showSubLabelsOnOne = false,
                        )
                    }
                }
            } else {
                CallerHeroIdentity(
                    call = call,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = SipSpacing.GutterLg),
                )
            }
        }

        // Bottom M3E Call Controls + End Call Pill
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SipShapeTokens.ExtraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SipSpacing.GutterLg),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                ) {
                    CallActionTile(
                        label = "Mute",
                        icon = SipIcons.MicOff,
                        active = call.snapshot.isMuted,
                        onClick = onToggleMute,
                        modifier = Modifier.weight(1f),
                    )
                    CallActionTile(
                        label = "Keypad",
                        icon = SipIcons.Dialpad,
                        active = call.isInCallDialpadOpen,
                        onClick = onToggleKeypad,
                        modifier = Modifier.weight(1f),
                    )
                    CallActionTile(
                        label = "Speaker",
                        icon = SipIcons.VolumeUp,
                        active = call.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                ) {
                    CallActionTile(
                        label = "Hold",
                        icon = SipIcons.Pause,
                        active = isHeld,
                        onClick = onToggleHold,
                        modifier = Modifier.weight(1f),
                    )
                    CallActionTile(
                        label = "Record",
                        icon = SipIcons.RadioButtonChecked,
                        active = isRecording,
                        onClick = onToggleRecord,
                        modifier = Modifier.weight(1f),
                    )
                    CallActionTile(
                        label = "Audio",
                        icon = SipIcons.BluetoothAudio,
                        active = false,
                        onClick = onOpenAudioPicker,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            EndCallPillButton(
                onClick = onHangup,
                minWidthDp = 176,
            )
        }
    }
}

@Composable
private fun DesktopActiveCallStage(
    call: CallUiState,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenAudioPicker: () -> Unit,
    onSendDtmf: (String) -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRecording = call.recording.isRecording || call.snapshot.isRecording
    val isHeld = call.snapshot.isHeld || call.snapshot.phase == SipCallPhase.HOLD

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 1152.dp)
                .fillMaxWidth()
                .padding(SipSpacing.GutterXl),
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Stage (col-span-7): Caller Hero + 3x2 Controls + End Call
            Column(
                modifier = Modifier
                    .weight(7f)
                    .clip(SipShapeTokens.ExtraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SipSpacing.GutterXl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
            ) {
                CallerHeroIdentity(
                    call = call,
                    modifier = Modifier.padding(top = SipSpacing.GutterMd),
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                    ) {
                        CallActionTile(
                            label = "Mute",
                            icon = SipIcons.MicOff,
                            active = call.snapshot.isMuted,
                            onClick = onToggleMute,
                            modifier = Modifier.weight(1f),
                        )
                        CallActionTile(
                            label = "Speaker",
                            icon = SipIcons.VolumeUp,
                            active = call.isSpeakerOn,
                            onClick = onToggleSpeaker,
                            modifier = Modifier.weight(1f),
                        )
                        CallActionTile(
                            label = "Hold",
                            icon = SipIcons.Pause,
                            active = isHeld,
                            onClick = onToggleHold,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                    ) {
                        CallActionTile(
                            label = "Record",
                            icon = SipIcons.RadioButtonChecked,
                            active = isRecording,
                            onClick = onToggleRecord,
                            modifier = Modifier.weight(1f),
                        )
                        CallActionTile(
                            label = "Transfer",
                            icon = SipIcons.PhoneForwarded,
                            active = false,
                            onClick = onOpenTransfer,
                            modifier = Modifier.weight(1f),
                        )
                        CallActionTile(
                            label = "Audio",
                            icon = SipIcons.HeadsetMic,
                            active = false,
                            onClick = onOpenAudioPicker,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                EndCallPillButton(
                    onClick = onHangup,
                    minWidthDp = 208,
                )
            }

            // Right Stage (col-span-5): Persistent In-Call DTMF Keypad
            Column(
                modifier = Modifier
                    .weight(5f)
                    .clip(SipShapeTokens.ExtraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp)
                        .clip(SipShapeTokens.Large)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "DTMF tones",
                        style = SipTypeTokens.LabelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = call.dtmfHistory.ifBlank { "Press keys to send" },
                        style = SipTypeTokens.HeadlineLarge,
                        color = if (call.dtmfHistory.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                DialpadGrid(
                    onKeyPress = onSendDtmf,
                    allowPlusLongPress = false,
                    showSubLabelsOnOne = false,
                )
            }
        }
    }
}

@Composable
private fun CallerHeroIdentity(
    call: CallUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(8.dp),
        ) {
            MonogramAvatar(
                label = call.callerTitle,
                size = 112.dp,
                ringWidth = 4.dp,
                ringColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                largeText = true,
            )
        }

        Spacer(Modifier.height(SipSpacing.GutterLg))

        Text(
            text = call.callerTitle,
            style = SipTypeTokens.HeadlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (call.callerNumber.isNotBlank() && call.callerNumber != call.callerTitle) {
            Text(
                text = call.callerNumber,
                style = SipTypeTokens.BodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Row(
            modifier = Modifier.padding(top = SipSpacing.GutterXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            Text(
                text = call.timerText,
                style = SipTypeTokens.TitleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "· ${call.rateLabel}",
                style = SipTypeTokens.LabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SignalQualityPill(
            quality = call.quality,
            modifier = Modifier.padding(top = SipSpacing.GutterSm),
        )
    }
}

@Composable
private fun EndCallPillButton(
    onClick: () -> Unit,
    minWidthDp: Int,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = SipShapeTokens.Full,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        modifier = Modifier
            .widthIn(min = minWidthDp.dp)
            .height(64.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.94f),
    ) {
        Icon(
            imageVector = SipIcons.CallEnd,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = "End call",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = SipSpacing.GutterSm),
        )
    }
}
