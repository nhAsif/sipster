package org.sipster.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.theme.LocalSipSemanticColors
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.icons.SipIcons
import org.sipster.viewmodel.CallUiState
import org.sipster.viewmodel.MainTab

/**
 * Expressive mobile top app bar matching the screenshot:
 * Compact `"SIPster"` + live SIP status dot + balance eyebrow above a large colored tab title
 * (`Recents`, `Contacts`, `Keypad`, `Stats`), with circular action buttons on the right.
 */
@Composable
fun SipTopAppBar(
    registration: SipRegistrationSnapshot,
    balanceCompactText: String,
    hasExpiredBalanceSession: Boolean = false,
    onOpenBalances: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    selectedTab: MainTab = MainTab.RECENTS,
    onSyncServer: (() -> Unit)? = null,
    isSyncing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalSipSemanticColors.current
    val statusColor by animateColorAsState(
        targetValue = if (registration.registered) semantics.statusOnline else semantics.statusOffline,
        animationSpec = SipMotion.FastEffectsColor,
        label = "SipStatusColor",
    )
    val statusLabel = if (registration.registered) "SIP Online" else registration.status.ifBlank { "Offline" }
    val tabTitle = when (selectedTab) {
        MainTab.RECENTS -> "Recents"
        MainTab.CONTACTS -> "Contacts"
        MainTab.KEYPAD -> "Keypad"
        MainTab.STATS -> "Stats"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                top = SipSpacing.GutterMd,
                bottom = SipSpacing.GutterSm,
            ),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                Text(
                    text = "SIPster",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = SipIcons.Circle,
                    contentDescription = statusLabel,
                    tint = statusColor,
                    modifier = Modifier.size(8.dp),
                )
                if (balanceCompactText.isNotBlank() || hasExpiredBalanceSession || onOpenBalances != null) {
                    val balanceModifier = if (onOpenBalances != null) {
                        Modifier
                            .clip(SipShapeTokens.Full)
                            .clickable(role = Role.Button, onClickLabel = "Open balances", onClick = onOpenBalances)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    } else {
                        Modifier
                    }
                    Row(
                        modifier = balanceModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (balanceCompactText.isNotBlank()) {
                            Text(
                                text = "· $balanceCompactText",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (hasExpiredBalanceSession) {
                            Text(
                                text = "Expired",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onError,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(SipShapeTokens.Full)
                                    .background(MaterialTheme.colorScheme.error)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = tabTitle,
                transitionSpec = {
                    (slideInVertically(SipMotion.DefaultSpatialIntOffset) { it / 3 } +
                        fadeIn(SipMotion.DefaultEffectsFloat)) togetherWith
                        (slideOutVertically(SipMotion.FastSpatialIntOffset) { -it / 3 } + fadeOut(SipMotion.FastEffectsFloat))
                },
                label = "TopBarTitle",
            ) { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            modifier = Modifier.padding(bottom = 2.dp),
        ) {
            if (onSyncServer != null) {
                SyncIconButton(
                    isSyncing = isSyncing,
                    onClick = onSyncServer,
                )
            }
            val settingsInteraction = remember { MutableInteractionSource() }
            FilledTonalIconButton(
                onClick = onOpenSettings,
                interactionSource = settingsInteraction,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(44.dp)
                    .expressivePressScale(settingsInteraction, pressedScale = 0.9f),
            ) {
                Icon(
                    imageVector = SipIcons.Settings,
                    contentDescription = "Open settings",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Contextual mobile top bar for Settings with `40.dp` circular Back button + `"Settings"`.
 */
@Composable
fun SettingsTopAppBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                top = SipSpacing.GutterLg,
                bottom = SipSpacing.GutterMd,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        val backInteraction = remember { MutableInteractionSource() }
        FilledTonalIconButton(
            onClick = onBack,
            interactionSource = backInteraction,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .size(44.dp)
                .expressivePressScale(backInteraction, pressedScale = 0.9f),
        ) {
            Icon(
                imageVector = SipIcons.ArrowBack,
                contentDescription = "Back to SIPster",
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = "Settings",
            style = SipTypeTokens.HeadlineMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Desktop top bar (`>= 600.dp`) matching `designs/sipster_m3e_desktop_calling_hub/code.html`:
 * Title + status dot on left, mono `"account · transport"` + balance on right.
 */
@Composable
fun DesktopTopAppBar(
    title: String,
    showStatusDot: Boolean,
    registration: SipRegistrationSnapshot,
    accountSummary: String,
    balanceCompactText: String,
    hasExpiredBalanceSession: Boolean = false,
    onOpenBalances: (() -> Unit)? = null,
    trailingLockCodec: String? = null,
    onSyncServer: (() -> Unit)? = null,
    isSyncing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalSipSemanticColors.current
    val statusColor by animateColorAsState(
        targetValue = if (registration.registered) semantics.statusOnline else semantics.statusOffline,
        animationSpec = SipMotion.FastEffectsColor,
        label = "SipStatusColor",
    )
    val statusLabel = if (registration.registered) "SIP Online" else registration.status.ifBlank { "Offline" }

    Column(modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = SipSpacing.GutterXl,
                    end = SipSpacing.GutterXl,
                    top = SipSpacing.GutterXl,
                    bottom = SipSpacing.GutterLg,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            ) {
                Text(
                    text = title,
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (showStatusDot) {
                    Icon(
                        imageVector = SipIcons.Circle,
                        contentDescription = statusLabel,
                        tint = statusColor,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            if (trailingLockCodec != null) {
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
                        text = trailingLockCodec,
                        style = SipTypeTokens.MonoSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
                ) {
                    if (accountSummary.isNotBlank()) {
                        Text(
                            text = accountSummary,
                            style = SipTypeTokens.MonoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (balanceCompactText.isNotBlank() || hasExpiredBalanceSession) {
                        val balanceModifier = if (onOpenBalances != null) {
                            Modifier
                                .clip(SipShapeTokens.Full)
                                .clickable(role = Role.Button, onClickLabel = "Open balances", onClick = onOpenBalances)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        } else {
                            Modifier
                        }
                        Row(
                            modifier = balanceModifier,
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (balanceCompactText.isNotBlank()) {
                                Text(
                                    text = balanceCompactText,
                                    style = SipTypeTokens.TitleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (hasExpiredBalanceSession) {
                                Text(
                                    text = "Expired",
                                    style = SipTypeTokens.LabelSmall,
                                    color = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier
                                        .clip(SipShapeTokens.Full)
                                        .background(MaterialTheme.colorScheme.error)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (onSyncServer != null) {
                        SyncIconButton(
                            isSyncing = isSyncing,
                            onClick = onSyncServer,
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
        )
    }
}

/**
 * Floating M3E pill navigation bar (`Recents`, `Contacts`, `Stats`) + detached squircle `Keypad` FAB
 * matching the expressive Phone app layout.
 */
@Composable
fun MobileBottomNavBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isKeypadSelected = selectedTab == MainTab.KEYPAD
    val keypadInteraction = remember { MutableInteractionSource() }
    val keypadBg by animateColorAsState(
        targetValue = if (isKeypadSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "KeypadFabBg",
    )
    val keypadTint by animateColorAsState(
        targetValue = if (isKeypadSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "KeypadFabTint",
    )
    val keypadScale by animateFloatAsState(
        targetValue = if (isKeypadSelected) 1.06f else 1f,
        animationSpec = SipMotion.FastSpatialFloat,
        label = "KeypadFabScale",
    )

    val recentsWeight by animateFloatAsState(
        targetValue = if (selectedTab == MainTab.RECENTS) 1.8f else 1f,
        animationSpec = SipMotion.DefaultSpatialFloat,
        label = "RecentsNavWeight",
    )
    val contactsWeight by animateFloatAsState(
        targetValue = if (selectedTab == MainTab.CONTACTS) 1.8f else 1f,
        animationSpec = SipMotion.DefaultSpatialFloat,
        label = "ContactsNavWeight",
    )
    val statsWeight by animateFloatAsState(
        targetValue = if (selectedTab == MainTab.STATS) 1.8f else 1f,
        animationSpec = SipMotion.DefaultSpatialFloat,
        label = "StatsNavWeight",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                bottom = SipSpacing.GutterMd,
            ),
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = SipShapeTokens.Full,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MobileNavItem(
                    label = "Recents",
                    icon = SipIcons.Schedule,
                    selected = selectedTab == MainTab.RECENTS,
                    onClick = { onSelectTab(MainTab.RECENTS) },
                    contentPadding = PaddingValues(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 3.dp),
                    modifier = Modifier.weight(recentsWeight.coerceAtLeast(0.5f)),
                )
                MobileNavItem(
                    label = "Contacts",
                    icon = SipIcons.Person,
                    selected = selectedTab == MainTab.CONTACTS,
                    onClick = { onSelectTab(MainTab.CONTACTS) },
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 6.dp),
                    modifier = Modifier.weight(contactsWeight.coerceAtLeast(0.5f)),
                )
                MobileNavItem(
                    label = "Stats",
                    icon = SipIcons.BarChart,
                    selected = selectedTab == MainTab.STATS,
                    onClick = { onSelectTab(MainTab.STATS) },
                    contentPadding = PaddingValues(start = 3.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                    modifier = Modifier.weight(statsWeight.coerceAtLeast(0.5f)),
                )
            }
        }

        val keypadCorner = if (isKeypadSelected) SipShapeTokens.ExtraLarge else SipShapeTokens.LargeIncreased
        FloatingActionButton(
            onClick = { onSelectTab(MainTab.KEYPAD) },
            interactionSource = keypadInteraction,
            shape = keypadCorner,
            containerColor = keypadBg,
            contentColor = keypadTint,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 3.dp,
                pressedElevation = 1.dp,
            ),
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    scaleX = keypadScale
                    scaleY = keypadScale
                }
                .expressivePressScale(keypadInteraction, pressedScale = 0.92f)
                .semantics { contentDescription = "Keypad" },
        ) {
            Icon(
                imageVector = SipIcons.Dialpad,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun MobileNavItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "MobileNavBg",
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "MobileNavTint",
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .expressivePressScale(interactionSource, pressedScale = 0.93f)
                .clip(SipShapeTokens.Full)
                .background(indicatorColor)
                .indication(interactionSource, ripple())
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(20.dp),
            )
            AnimatedVisibility(
                visible = selected,
                enter = SipMotion.expandHorizontalEnter(),
                exit = SipMotion.shrinkHorizontalExit(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = SipTypeTokens.LabelLargeEmphasized,
                        color = contentTint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

/**
 * Desktop `96.dp` NavigationRail matching `designs/sipster_m3e_desktop_*`:
 * Brand `48.dp` `primaryContainer` call squircle, `Calls`, `Contacts` & `Stats` nav items, bottom Settings button.
 */
@Composable
fun DesktopNavigationRail(
    selectedTab: MainTab,
    isSettingsOpen: Boolean,
    onSelectCalls: () -> Unit,
    onSelectContacts: () -> Unit,
    onSelectStats: () -> Unit,
    onSelectSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(96.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(vertical = SipSpacing.GutterXl, horizontal = SipSpacing.GutterSm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(SipShapeTokens.ExtraLarge)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SipIcons.Call,
                        contentDescription = "SIPster",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DesktopRailItem(
                        label = "Calls",
                        icon = SipIcons.Schedule,
                        selected = !isSettingsOpen &&
                            selectedTab != MainTab.CONTACTS &&
                            selectedTab != MainTab.STATS,
                        onClick = onSelectCalls,
                    )
                    DesktopRailItem(
                        label = "Contacts",
                        icon = SipIcons.Person,
                        selected = !isSettingsOpen && selectedTab == MainTab.CONTACTS,
                        onClick = onSelectContacts,
                    )
                    DesktopRailItem(
                        label = "Stats",
                        icon = SipIcons.BarChart,
                        selected = !isSettingsOpen && selectedTab == MainTab.STATS,
                        onClick = onSelectStats,
                    )
                }
            }

            val settingsRailInteraction = remember { MutableInteractionSource() }
            FilledTonalIconButton(
                onClick = onSelectSettings,
                interactionSource = settingsRailInteraction,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isSettingsOpen) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isSettingsOpen) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                ),
                modifier = Modifier
                    .size(44.dp)
                    .expressivePressScale(settingsRailInteraction, pressedScale = 0.9f),
            ) {
                Icon(
                    imageVector = SipIcons.Settings,
                    contentDescription = "Settings",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        VerticalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        )
    }
}

@Composable
private fun DesktopRailItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "DesktopRailBg",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.94f)
            .clip(SipShapeTokens.Medium)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(SipShapeTokens.Full)
                .background(indicatorColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = SipTypeTokens.LabelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun SyncIconButton(
    isSyncing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val iconTint by animateColorAsState(
        targetValue = if (isSyncing) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "SyncIconTint",
    )
    // Only allocate the infinite transition while actively syncing (zero idle GPU work).
    val rotationAngle = if (isSyncing) {
        val transition = rememberInfiniteTransition(label = "SyncSpin")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "SyncRotation",
        )
        animated
    } else {
        0f
    }

    FilledTonalIconButton(
        onClick = onClick,
        enabled = !isSyncing,
        interactionSource = interactionSource,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = iconTint,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = iconTint,
        ),
        modifier = modifier
            .size(44.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.9f),
    ) {
        Icon(
            imageVector = SipIcons.Refresh,
            contentDescription = if (isSyncing) "Syncing server" else "Sync server",
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = rotationAngle },
        )
    }
}

/**
 * Compact banner shown when an active call is minimized so the user can jump back or hang up.
 */
@Composable
fun ReturnToCallBanner(
    call: CallUiState,
    onRestore: () -> Unit,
    onHangup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bannerInteraction = remember { MutableInteractionSource() }
    val hangupInteraction = remember { MutableInteractionSource() }
    Surface(
        onClick = onRestore,
        interactionSource = bannerInteraction,
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(bannerInteraction, pressedScale = 0.98f)
            .padding(horizontal = SipSpacing.PageMargin, vertical = SipSpacing.GutterXs)
            .semantics { contentDescription = "Return to active call with ${call.callerTitle}" },
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = SipShapeTokens.Large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = SipIcons.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = call.callerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${call.timerText} · Tap to return",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
            Spacer(Modifier.width(SipSpacing.GutterSm))
            FilledIconButton(
                onClick = onHangup,
                interactionSource = hangupInteraction,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .size(44.dp)
                    .expressivePressScale(hangupInteraction, pressedScale = 0.9f),
            ) {
                Icon(
                    imageVector = SipIcons.CallEnd,
                    contentDescription = "End call",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
