package org.sipster.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.sipster.domain.RecentCallGroup
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.ContactEntry
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.DialpadGrid
import org.sipster.ui.icons.SipIcons

/**
 * Desktop Calling Hub (`>= 600.dp`) matching `designs/sipster_m3e_desktop_calling_hub/code.html`:
 * 7:5 two-pane workspace with Recents list on left and Companion Dialpad Card on right.
 */
@Composable
fun DesktopCallingHubScreen(
    recentGroups: List<RecentCallGroup>,
    dialedInput: String,
    isUriMode: Boolean,
    dialpadMatches: List<ContactEntry>,
    dialedRatePreview: String,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    onCallTarget: (number: String, displayName: String) -> Unit,
    onSelectRecent: (RecentCallGroup) -> Unit,
    onAppendChar: (Char) -> Unit,
    onSetInput: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearDial: () -> Unit,
    onToggleUriMode: () -> Unit,
    onSelectContact: (ContactEntry) -> Unit,
    onPlaceCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 1152.dp)
                .fillMaxSize()
                .padding(SipSpacing.GutterXl),
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
            verticalAlignment = Alignment.Top,
        ) {
            // Left Pane (col-span-7): Recent Calls (virtualized for smooth scrolling)
            LazyColumn(
                modifier = Modifier
                    .weight(7f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(bottom = SipSpacing.GutterLg),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                item(key = "desktop_recents_header") {
                    RecentsHeaderRow(
                        count = recentGroups.size,
                        modifier = Modifier.padding(bottom = SipSpacing.GutterSm),
                    )
                }
                if (recentGroups.isEmpty()) {
                    item(key = "desktop_recents_empty") {
                        EmptyRecentsCard()
                    }
                } else {
                    itemsIndexed(
                        items = recentGroups,
                        key = { idx, group -> "desktop_${group.number}_${group.lastStartedAt}_$idx" },
                    ) { index, group ->
                        RecentCallRow(
                            group = group,
                            shape = SipShapeTokens.groupedListShape(index, recentGroups.size),
                            onRowClick = { onSelectRecent(group) },
                            onCallClick = { onCallTarget(group.number, group.displayName) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            // Right Pane (col-span-5): Companion Dialpad Card
            Column(
                modifier = Modifier
                    .weight(5f)
                    .verticalScroll(rememberScrollState())
                    .clip(SipShapeTokens.ExtraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
            ) {
                DialerDisplayCard(
                    dialedInput = dialedInput,
                    isUriMode = isUriMode,
                    dialedRatePreview = dialedRatePreview,
                    activeAccount = activeAccount,
                    registration = registration,
                    displayStyle = SipTypeTokens.HeadlineLarge,
                    onSetInput = onSetInput,
                    onBackspace = onBackspace,
                    onClearDial = onClearDial,
                    onSubmitCall = onPlaceCall,
                    trailingPrefixAction = {
                        val toggleInteraction = remember { MutableInteractionSource() }
                        val toggleBg by animateColorAsState(
                            targetValue = if (isUriMode) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = SipMotion.FastEffectsColor,
                            label = "DesktopUriToggleBg",
                        )
                        FilledTonalIconButton(
                            onClick = onToggleUriMode,
                            interactionSource = toggleInteraction,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = toggleBg,
                                contentColor = if (isUriMode) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ),
                            modifier = Modifier
                                .size(44.dp)
                                .expressivePressScale(toggleInteraction, pressedScale = 0.9f),
                        ) {
                            Icon(
                                imageVector = SipIcons.Keyboard,
                                contentDescription = "Toggle SIP URI input",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )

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

                DialpadGrid(
                    onKeyPress = { digit ->
                        digit.firstOrNull()?.let(onAppendChar)
                    },
                )

                val callButtonInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onPlaceCall,
                    interactionSource = callButtonInteraction,
                    shape = SipShapeTokens.Full,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .expressivePressScale(callButtonInteraction, pressedScale = 0.96f),
                ) {
                    Icon(
                        imageVector = SipIcons.Call,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Call number",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = SipSpacing.GutterSm),
                    )
                }
            }
        }
    }
}
