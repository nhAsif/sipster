package org.sipster.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.theme.LocalSipSemanticColors
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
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
        animationSpec = tween(durationMillis = 150),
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
                    style = SipTypeTokens.LabelLarge,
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
                                style = SipTypeTokens.LabelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (hasExpiredBalanceSession) {
                            Text(
                                text = "Expired",
                                style = SipTypeTokens.LabelSmall,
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
                    (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 3 } +
                        fadeIn(tween(200))) togetherWith
                        (slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(140)))
                },
                label = "TopBarTitle",
            ) { title ->
                Text(
                    text = title,
                    style = SipTypeTokens.DisplayLargeMobile,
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
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(
                            enabled = !isSyncing,
                            onClickLabel = "Sync server",
                            role = Role.Button,
                            onClick = onSyncServer,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SipIcons.Refresh,
                        contentDescription = if (isSyncing) "Syncing server" else "Sync server",
                        tint = if (isSyncing) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClickLabel = "Open settings", role = Role.Button, onClick = onOpenSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.Settings,
                    contentDescription = "Open settings",
                    tint = MaterialTheme.colorScheme.onSurface,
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
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClickLabel = "Back to SIPster", role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SipIcons.ArrowBack,
                contentDescription = "Back to SIPster",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = "Settings",
            style = SipTypeTokens.HeadlineMedium,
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
        animationSpec = tween(durationMillis = 150),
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
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(
                                    enabled = !isSyncing,
                                    onClickLabel = "Sync server",
                                    role = Role.Button,
                                    onClick = onSyncServer,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SipIcons.Refresh,
                                contentDescription = if (isSyncing) "Syncing server" else "Sync server",
                                tint = if (isSyncing) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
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
    val keypadBg by animateColorAsState(
        targetValue = if (isKeypadSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(durationMillis = 200),
    )
    val keypadTint by animateColorAsState(
        targetValue = if (isKeypadSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = tween(durationMillis = 200),
    )
    val keypadScale by animateFloatAsState(
        targetValue = if (isKeypadSelected) 1.05f else 1f,
        animationSpec = tween(durationMillis = 180),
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
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MobileNavItem(
                    label = "Recents",
                    icon = SipIcons.Schedule,
                    selected = selectedTab == MainTab.RECENTS,
                    onClick = { onSelectTab(MainTab.RECENTS) },
                )
                MobileNavItem(
                    label = "Contacts",
                    icon = SipIcons.Person,
                    selected = selectedTab == MainTab.CONTACTS,
                    onClick = { onSelectTab(MainTab.CONTACTS) },
                )
                MobileNavItem(
                    label = "Stats",
                    icon = SipIcons.BarChart,
                    selected = selectedTab == MainTab.STATS,
                    onClick = { onSelectTab(MainTab.STATS) },
                )
            }
        }

        Surface(
            modifier = Modifier
                .size(56.dp)
                .scale(keypadScale)
                .clip(RoundedCornerShape(18.dp))
                .clickable(
                    role = Role.Tab,
                    onClickLabel = "Keypad",
                    onClick = { onSelectTab(MainTab.KEYPAD) },
                )
                .semantics { contentDescription = "Keypad" },
            shape = RoundedCornerShape(18.dp),
            color = keypadBg,
            shadowElevation = 8.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = SipIcons.Dialpad,
                    contentDescription = null,
                    tint = keypadTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun MobileNavItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 200),
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 180),
    )

    Row(
        modifier = modifier
            .height(44.dp)
            .clip(SipShapeTokens.Full)
            .background(indicatorColor)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (selected) 18.dp else 16.dp),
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
            enter = expandHorizontally(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = shrinkHorizontally(tween(160)) + fadeOut(tween(120)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = SipTypeTokens.LabelLarge,
                    color = contentTint,
                    maxLines = 1,
                )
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

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSettingsOpen) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    )
                    .clickable(onClickLabel = "Settings", role = Role.Button, onClick = onSelectSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.Settings,
                    contentDescription = "Settings",
                    tint = if (isSettingsOpen) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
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
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(durationMillis = 100),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.Small)
            .clickable(role = Role.Tab, onClick = onClick)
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
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SipSpacing.PageMargin, vertical = SipSpacing.GutterXs)
            .clip(SipShapeTokens.Medium)
            .clickable(onClick = onRestore)
            .semantics { contentDescription = "Return to active call with ${call.callerTitle}" },
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = SipShapeTokens.Medium,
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
                        style = SipTypeTokens.TitleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${call.timerText} · Tap to return",
                        style = SipTypeTokens.LabelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
            Spacer(Modifier.width(SipSpacing.GutterSm))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
                    .clickable(onClickLabel = "End call", role = Role.Button, onClick = onHangup),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.CallEnd,
                    contentDescription = "End call",
                    tint = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
