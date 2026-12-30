package org.sipster.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.icons.SipIcons
import org.sipster.viewmodel.CallUiState

/**
 * Responsive Incoming Call screen matching `designs/sipster_m3e_incoming_call/code.html` (mobile)
 * and `designs/sipster_m3e_desktop_incoming_call/code.html` (centered card inside desktop shell).
 */
@Composable
fun IncomingCallScreen(
    call: CallUiState,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    isDesktop: Boolean,
    onSilence: () -> Unit,
    onMessage: () -> Unit,
    onDecline: () -> Unit,
    onAnswer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accountName = activeAccount?.label?.ifBlank { activeAccount.username }
        ?: registration.accountName.ifBlank { "SIP" }
    val transport = activeAccount?.transport?.uppercase()
        ?: registration.transport.ifBlank { "UDP" }
    val headerLabel = "Incoming SIP · $accountName ($transport)"

    if (isDesktop) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(SipSpacing.GutterXl),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 512.dp)
                    .fillMaxWidth()
                    .clip(SipShapeTokens.ExtraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SipSpacing.GutterXl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
            ) {
                IncomingSipHeader(label = headerLabel)
                IncomingCallerIdentity(call = call, avatarSize = 112.dp)
                IncomingQuickChips(
                    silenced = call.isIncomingSilenced,
                    onSilence = onSilence,
                    onMessage = onMessage,
                )
                IncomingDecisionButtons(
                    onDecline = onDecline,
                    onAnswer = onAnswer,
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    start = SipSpacing.PageMargin,
                    end = SipSpacing.PageMargin,
                    top = SipSpacing.GutterXl,
                    bottom = SipSpacing.GutterXl,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            IncomingSipHeader(
                label = headerLabel,
                modifier = Modifier.padding(top = SipSpacing.GutterSm),
            )

            IncomingCallerIdentity(
                call = call,
                avatarSize = 128.dp,
                modifier = Modifier.weight(1f),
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IncomingQuickChips(
                    silenced = call.isIncomingSilenced,
                    onSilence = onSilence,
                    onMessage = onMessage,
                )
                IncomingDecisionButtons(
                    onDecline = onDecline,
                    onAnswer = onAnswer,
                )
            }
        }
    }
}

@Composable
private fun IncomingSipHeader(
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        Icon(
            imageVector = SipIcons.CallReceived,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = SipTypeTokens.MonoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IncomingCallerIdentity(
    call: CallUiState,
    avatarSize: Dp,
    modifier: Modifier = Modifier,
) {
    // Gentle breathing pulse only while actively ringing (stops when silenced/answered).
    val pulseScale = if (!call.isIncomingSilenced) {
        val transition = rememberInfiniteTransition(label = "IncomingRingPulse")
        val animated by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "IncomingAvatarScale",
        )
        animated
    } else {
        1f
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MonogramAvatar(
            label = call.callerTitle,
            size = avatarSize,
            ringWidth = 8.dp,
            ringColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            largeText = true,
            modifier = Modifier.graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            },
        )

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
        Text(
            text = if (call.isIncomingSilenced) "Ringer silenced" else "Ringing…",
            style = SipTypeTokens.LabelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = SipSpacing.GutterXs),
        )
    }
}

@Composable
private fun IncomingQuickChips(
    silenced: Boolean,
    onSilence: () -> Unit,
    onMessage: () -> Unit,
) {
    val silenceBg by animateColorAsState(
        targetValue = if (silenced) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "SilenceChipBg",
    )
    val silenceFg by animateColorAsState(
        targetValue = if (silenced) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "SilenceChipFg",
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IncomingChipButton(
            label = "Silence",
            icon = SipIcons.NotificationsOff,
            containerColor = silenceBg,
            contentColor = silenceFg,
            onClick = onSilence,
        )
        IncomingChipButton(
            label = "Message",
            icon = SipIcons.ChatBubbleOutline,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            onClick = onMessage,
        )
    }
}

@Composable
private fun IncomingChipButton(
    label: String,
    icon: ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .expressivePressScale(interactionSource, pressedScale = 0.93f)
            .clip(SipShapeTokens.Full)
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = SipTypeTokens.LabelLarge,
            color = contentColor,
        )
    }
}

@Composable
private fun IncomingDecisionButtons(
    onDecline: () -> Unit,
    onAnswer: () -> Unit,
) {
    val declineInteraction = remember { MutableInteractionSource() }
    val answerInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .expressivePressScale(declineInteraction, pressedScale = 0.94f)
                .clip(SipShapeTokens.Full)
                .background(MaterialTheme.colorScheme.error)
                .clickable(
                    interactionSource = declineInteraction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = "Decline call",
                    onClick = onDecline,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = SipIcons.CallEnd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = "Decline",
                style = SipTypeTokens.LabelLarge,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.padding(start = SipSpacing.GutterSm),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .expressivePressScale(answerInteraction, pressedScale = 0.94f)
                .clip(SipShapeTokens.Full)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(
                    interactionSource = answerInteraction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = "Answer call",
                    onClick = onAnswer,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = SipIcons.Call,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = "Answer",
                style = SipTypeTokens.LabelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(start = SipSpacing.GutterSm),
            )
        }
    }
}
