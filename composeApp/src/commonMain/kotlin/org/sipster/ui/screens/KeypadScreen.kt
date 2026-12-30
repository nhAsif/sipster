package org.sipster.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.DialpadGrid
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.icons.SipIcons

/**
 * Mobile Keypad screen matching `designs/sipster_m3e_keypad/code.html`.
 */
@Composable
fun KeypadScreen(
    dialedInput: String,
    isUriMode: Boolean,
    dialpadMatches: List<ContactEntry>,
    dialedRatePreview: String,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    onAppendChar: (Char) -> Unit,
    onSetInput: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearDial: () -> Unit,
    onToggleUriMode: () -> Unit,
    onSelectContact: (ContactEntry) -> Unit,
    onPlaceCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                top = SipSpacing.GutterSm,
                bottom = 112.dp,
            ),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
        ) {
            AnimatedVisibility(
                visible = dialpadMatches.isNotEmpty() && dialedInput.isNotBlank(),
                enter = SipMotion.expandVerticalEnter(),
                exit = SipMotion.shrinkVerticalExit(),
            ) {
                DialpadMatchesStrip(
                    matches = dialpadMatches,
                    onSelectContact = onSelectContact,
                )
            }

            DialerDisplayCard(
                dialedInput = dialedInput,
                isUriMode = isUriMode,
                dialedRatePreview = dialedRatePreview,
                activeAccount = activeAccount,
                registration = registration,
                displayStyle = SipTypeTokens.DisplayLargeMobile,
                onSetInput = onSetInput,
                onBackspace = onBackspace,
                onClearDial = onClearDial,
                onSubmitCall = onPlaceCall,
            )

            DialpadGrid(
                onKeyPress = { digit ->
                    digit.firstOrNull()?.let(onAppendChar)
                },
                modifier = Modifier.padding(horizontal = SipSpacing.GutterSm),
            )

            // Action Row: URI keyboard toggle | 80x64dp primary Call FAB | spacer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SipSpacing.GutterSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    val toggleInteraction = remember { MutableInteractionSource() }
                    val toggleBg by animateColorAsState(
                        targetValue = if (isUriMode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = SipMotion.FastEffectsColor,
                        label = "UriToggleBg",
                    )
                    val toggleFg by animateColorAsState(
                        targetValue = if (isUriMode) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        animationSpec = SipMotion.FastEffectsColor,
                        label = "UriToggleFg",
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .expressivePressScale(toggleInteraction, pressedScale = 0.9f)
                            .clip(CircleShape)
                            .background(toggleBg)
                            .clickable(
                                interactionSource = toggleInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Toggle SIP URI keyboard",
                                onClick = onToggleUriMode,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SipIcons.Keyboard,
                            contentDescription = "Open SIP URI keyboard",
                            tint = toggleFg,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    val callFabInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(width = 80.dp, height = 64.dp)
                            .expressivePressScale(callFabInteraction, pressedScale = 0.92f)
                            .clip(SipShapeTokens.ExtraLarge)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(
                                interactionSource = callFabInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Place SIP call",
                                onClick = onPlaceCall,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SipIcons.Call,
                            contentDescription = "Place SIP call",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun DialpadMatchesStrip(
    matches: List<ContactEntry>,
    onSelectContact: (ContactEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.Large),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        for (contact in matches) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SipShapeTokens.ExtraSmall)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onSelectContact(contact) }
                    .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                ) {
                    MonogramAvatar(label = contact.displayName, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = contact.displayName,
                            style = SipTypeTokens.TitleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = contact.number,
                            style = SipTypeTokens.MonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = SipIcons.Call,
                    contentDescription = "Select ${contact.displayName}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Shared dialed-number / SIP URI display card used in both Mobile Keypad and Desktop Companion Dialer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerDisplayCard(
    dialedInput: String,
    isUriMode: Boolean,
    dialedRatePreview: String,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    displayStyle: TextStyle,
    onSetInput: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearDial: () -> Unit,
    onSubmitCall: () -> Unit,
    trailingPrefixAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accountLabel = activeAccount?.let { acc ->
        val name = acc.label.ifBlank { acc.username }
        val transport = acc.transport.uppercase()
        "SIP · $name ($transport)"
    } ?: if (registration.accountName.isNotBlank()) {
        "SIP · ${registration.accountName} (${registration.transport.ifBlank { "UDP" }})"
    } else {
        "SIP · No active account"
    }

    val overline = if (dialedRatePreview.isNotBlank()) {
        "$accountLabel · $dialedRatePreview"
    } else {
        accountLabel
    }

    // LocalClipboard.getClipEntry requires platform-specific ClipEntry APIs in Compose 1.9.3.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val pasteFromClipboard: () -> Unit = {
        val raw = clipboard.getText()?.text.orEmpty()
        val sanitized = sanitizeDialerPasteInput(raw, isUriMode = isUriMode)
        if (sanitized.isNotEmpty()) {
            onSetInput(sanitized)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .clip(SipShapeTokens.Large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (!isUriMode) {
                        Modifier.combinedClickable(
                            onClick = {},
                            onLongClickLabel = "Paste number",
                            onLongClick = pasteFromClipboard,
                        )
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = overline,
                style = SipTypeTokens.LabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (isUriMode) {
                BasicTextField(
                    value = dialedInput,
                    onValueChange = onSetInput,
                    singleLine = true,
                    textStyle = SipTypeTokens.TitleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSubmitCall() }),
                    decorationBox = { inner ->
                        if (dialedInput.isEmpty()) {
                            Text(
                                text = "user@domain or number",
                                style = SipTypeTokens.TitleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            )
                        }
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            } else {
                Text(
                    text = dialedInput.ifBlank { "Enter number" },
                    style = displayStyle,
                    color = if (dialedInput.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            modifier = Modifier.padding(start = SipSpacing.GutterSm),
        ) {
            if (trailingPrefixAction != null) {
                trailingPrefixAction()
            }
            AnimatedContent(
                targetState = dialedInput.isBlank(),
                transitionSpec = {
                    (scaleIn(initialScale = 0.8f, animationSpec = SipMotion.FastSpatialFloat) +
                        fadeIn(animationSpec = SipMotion.FastEffectsFloat)) togetherWith
                        (scaleOut(targetScale = 0.8f, animationSpec = SipMotion.FastSpatialFloat) +
                            fadeOut(animationSpec = SipMotion.FastEffectsFloat))
                },
                label = "DialerTrailingAction",
            ) { isEmpty ->
                val actionInteraction = remember { MutableInteractionSource() }
                if (isEmpty) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .expressivePressScale(actionInteraction, pressedScale = 0.9f)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(
                                interactionSource = actionInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Paste number",
                                onClick = pasteFromClipboard,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SipIcons.ContentPaste,
                            contentDescription = "Paste number",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .expressivePressScale(actionInteraction, pressedScale = 0.9f)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(
                                interactionSource = actionInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Delete last digit",
                                onClick = onBackspace,
                                onLongClick = onClearDial,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SipIcons.Backspace,
                            contentDescription = "Delete last digit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Normalizes clipboard text before inserting it into the dialer input.
 * Preserves SIP URIs when in URI mode or when pasting a `sip:`/`sips:`/`user@host` address;
 * otherwise strips formatting characters (spaces, dashes, parens, `tel:` prefix) down to
 * dialable DTMF/E.164 characters.
 */
fun sanitizeDialerPasteInput(raw: String, isUriMode: Boolean = false): String {
    val trimmed = raw.trim().replace("\r", "").replace("\n", "")
    if (trimmed.isEmpty()) return ""

    val lower = trimmed.lowercase()
    val looksLikeSipUri = lower.startsWith("sip:") || lower.startsWith("sips:") || '@' in trimmed
    if (isUriMode || looksLikeSipUri) {
        return trimmed
    }

    val withoutScheme = if (lower.startsWith("tel:")) trimmed.substring(4) else trimmed
    return buildString(withoutScheme.length) {
        for (ch in withoutScheme) {
            if (ch in '0'..'9' || ch == '+' || ch == '*' || ch == '#' ||
                ch == ',' || ch == ';' || ch == 'p' || ch == 'P' || ch == 'w' || ch == 'W'
            ) {
                append(ch)
            }
        }
    }
}
