package org.sipster.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.BalanceGridOrder
import org.sipster.domain.CarrierBalanceParsers
import org.sipster.domain.CarrierPortalSnapshot
import org.sipster.domain.CarrierPortalType
import org.sipster.domain.HeaderBalanceItem
import org.sipster.domain.HeaderBalanceResolver
import org.sipster.domain.HeaderBalanceSourceGroup
import org.sipster.domain.MizuBalanceTone
import org.sipster.domain.SipAccountBalanceCache
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.storage.SavedAccount
import org.sipster.storage.currentEpochMs
import org.sipster.theme.LocalSipSemanticColors
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.icons.SipIcons

private const val CARD_PREFIX_SIP = "sip:"
private const val CARD_PREFIX_SIM = "sim:"

/**
 * Compact red dot / pill badge intended for reuse in `SipChrome.kt` when one or more
 * selected header balance carrier sessions have expired.
 */
@Composable
fun ExpiredSessionHeaderBadge(
    label: String = "Expired",
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = SipShapeTokens.Full,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
            Text(
                text = label,
                style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 1,
            )
        }
    }
}

/**
 * Unified Balance Tab showing:
 * - Active header preview strip with expired-session warning badges
 * - Reorderable 2-column grid of SIP account balance cards (Mizu-parsed) & opted-in BD carrier portals
 * - Editor dialog for adding/updating/re-authenticating carrier portals
 * - Header balance picker dialog
 * - Balance detail dialog
 */
@Composable
fun BalanceScreen(
    accounts: List<SavedAccount>,
    registration: SipRegistrationSnapshot,
    activeAccountId: String?,
    sipBalances: Map<String, SipAccountBalanceCache>,
    carrierPortals: List<CarrierPortalSnapshot>,
    cardOrder: List<String>,
    headerSelections: Set<String>,
    headerCustomized: Boolean,
    onBack: (() -> Unit)? = null,
    onRefreshAll: () -> Unit = {},
    onRefreshAccount: (String) -> Unit = {},
    onOpenPortalUrl: ((String) -> Unit)? = null,
    onSaveCarrierPortal: (CarrierPortalSnapshot) -> Unit = {},
    onDeleteCarrierPortal: (String) -> Unit = {},
    onToggleCarrierEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSaveCardOrder: (List<String>) -> Unit = {},
    onSaveHeaderSelections: (Set<String>) -> Unit = {},
    onResetHeaderSelections: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var reorderMode by remember { mutableStateOf(false) }
    var showAddPortalDialog by remember { mutableStateOf(false) }
    var editingPortal by remember { mutableStateOf<CarrierPortalSnapshot?>(null) }
    var showHeaderPicker by remember { mutableStateOf(false) }
    var detailAccount by remember { mutableStateOf<SavedAccount?>(null) }
    var detailPortal by remember { mutableStateOf<CarrierPortalSnapshot?>(null) }

    val sourceGroups = remember(accounts, sipBalances, carrierPortals) {
        HeaderBalanceResolver.buildSourceGroups(
            accounts = accounts,
            sipBalances = sipBalances,
            carrierPortals = carrierPortals,
        )
    }
    val headerItems = remember(sourceGroups, headerSelections, headerCustomized, activeAccountId) {
        HeaderBalanceResolver.resolveHeaderItems(
            groups = sourceGroups,
            selectedKeys = headerSelections,
            isCustomized = headerCustomized,
            activeAccountId = activeAccountId,
        )
    }
    val hasExpiredHeaderSession = remember(headerItems) {
        HeaderBalanceResolver.hasExpiredSelectedSession(headerItems)
    }

    val currentCardKeys = remember(accounts, carrierPortals) {
        buildList {
            accounts.forEach { add("$CARD_PREFIX_SIP${it.id}") }
            carrierPortals.forEach { add("$CARD_PREFIX_SIM${it.id}") }
        }
    }
    val orderedCardKeys = remember(currentCardKeys, cardOrder) {
        BalanceGridOrder.mergeBalanceCardOrder(currentCardKeys, cardOrder)
    }

    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    val portalsById = remember(carrierPortals) { carrierPortals.associateBy { it.id } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SipSpacing.PageMargin, vertical = SipSpacing.GutterMd),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = SipIcons.ArrowBack,
                        contentDescription = "Back",
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Balance",
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${accounts.size} SIP · ${carrierPortals.count { it.enabled }} SIM portals",
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(onClick = onRefreshAll) {
                Icon(
                    imageVector = SipIcons.Refresh,
                    contentDescription = "Refresh all balances",
                )
            }
            FilledTonalIconButton(onClick = { showAddPortalDialog = true }) {
                Icon(
                    imageVector = SipIcons.Add,
                    contentDescription = "Add carrier portal",
                )
            }
        }

        // Action pills: Customize Header (with expired dot), Reorder toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = SipShapeTokens.Full,
                color = if (hasExpiredHeaderSession) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                onClick = { showHeaderPicker = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hasExpiredHeaderSession) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error),
                        )
                    } else {
                        Icon(
                            imageVector = SipIcons.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Text(
                        text = if (hasExpiredHeaderSession) "Header · Expired" else "Customize Header",
                        style = SipTypeTokens.LabelLarge,
                        color = if (hasExpiredHeaderSession) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                    )
                }
            }

            Surface(
                shape = SipShapeTokens.Full,
                color = if (reorderMode) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                onClick = { reorderMode = !reorderMode },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (reorderMode) {
                        Icon(
                            imageVector = SipIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = if (reorderMode) "Done Reordering" else "Reorder Cards",
                        style = SipTypeTokens.LabelLarge,
                        color = if (reorderMode) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        // Active Header Preview strip
        HeaderPreviewStrip(
            items = headerItems,
            onClick = { showHeaderPicker = true },
        )

        // Empty state or 2-column reorderable grid
        if (orderedCardKeys.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SipShapeTokens.Large,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SipSpacing.GutterXl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    Text(
                        text = "No balance cards yet",
                        style = SipTypeTokens.TitleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Add a SIP account in Settings or opt in to a Bangladeshi carrier portal below.",
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(onClick = { showAddPortalDialog = true }) {
                        Icon(SipIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Carrier Portal")
                    }
                }
            }
        } else {
            if (reorderMode) {
                Text(
                    text = "Long-press and drag any card to rearrange the grid.",
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            BalanceTwoColumnDragGrid(
                keys = orderedCardKeys,
                onReorder = onSaveCardOrder,
                reorderMode = reorderMode,
            ) { key, isDragging ->
                when {
                    key.startsWith(CARD_PREFIX_SIP) -> {
                        val accountId = key.removePrefix(CARD_PREFIX_SIP)
                        val account = accountsById[accountId]
                        if (account != null) {
                            SipBalanceCard(
                                account = account,
                                cache = sipBalances[account.id],
                                isRegistered = registration.registered &&
                                    (account.id == activeAccountId || registration.accountName == account.username),
                                isDragging = isDragging,
                                onClick = { detailAccount = account },
                            )
                        }
                    }
                    key.startsWith(CARD_PREFIX_SIM) -> {
                        val portalId = key.removePrefix(CARD_PREFIX_SIM)
                        val portal = portalsById[portalId]
                        if (portal != null) {
                            CarrierPortalCard(
                                portal = portal,
                                isDragging = isDragging,
                                onClick = { detailPortal = portal },
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(SipSpacing.GutterXl))
    }

    if (showAddPortalDialog || editingPortal != null) {
        CarrierPortalEditorDialog(
            initial = editingPortal,
            onDismiss = {
                showAddPortalDialog = false
                editingPortal = null
            },
            onSave = { snapshot ->
                onSaveCarrierPortal(snapshot)
                showAddPortalDialog = false
                editingPortal = null
            },
            onDelete = editingPortal?.let { existing ->
                {
                    onDeleteCarrierPortal(existing.id)
                    editingPortal = null
                }
            },
        )
    }

    if (showHeaderPicker) {
        HeaderBalancePickerDialog(
            groups = sourceGroups,
            initialSelectedKeys = if (headerCustomized) headerSelections else headerItems.map { it.key }.toSet(),
            onDismiss = { showHeaderPicker = false },
            onSave = { keys ->
                onSaveHeaderSelections(keys)
                showHeaderPicker = false
            },
            onResetDefault = {
                onResetHeaderSelections()
                showHeaderPicker = false
            },
        )
    }

    detailAccount?.let { account ->
        SipBalanceDetailDialog(
            account = account,
            cache = sipBalances[account.id],
            onRefresh = { onRefreshAccount(account.id) },
            onDismiss = { detailAccount = null },
        )
    }

    detailPortal?.let { portal ->
        CarrierPortalDetailDialog(
            portal = portal,
            onEdit = {
                detailPortal = null
                editingPortal = portal
            },
            onOpenPortal = onOpenPortalUrl?.let { opener ->
                { opener(portal.type.portalUrl) }
            },
            onToggleEnabled = { enabled ->
                onToggleCarrierEnabled(portal.id, enabled)
                detailPortal = portal.copy(enabled = enabled)
            },
            onMarkReauth = { expired ->
                val updated = portal.copy(
                    requiresReauth = expired,
                    errorMessage = if (expired) "Session expired" else "",
                )
                onSaveCarrierPortal(updated)
                detailPortal = updated
            },
            onDismiss = { detailPortal = null },
        )
    }
}

@Composable
private fun HeaderPreviewStrip(
    items: List<HeaderBalanceItem>,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = SipShapeTokens.Large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = SipSpacing.GutterMd, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "HEADER PREVIEW",
                    style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = SipIcons.ChevronRight,
                    contentDescription = "Customize header",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (items.isEmpty()) {
                Text(
                    text = "No metrics pinned to header · Tap to select",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { item ->
                        Surface(
                            shape = SipShapeTokens.Full,
                            color = if (item.isExpired) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (item.isExpired) MaterialTheme.colorScheme.error
                                            else Color(item.accentColorHex),
                                        ),
                                )
                                Text(
                                    text = "${item.shortTag} ${item.metric.label}: ${item.condensedText}",
                                    style = SipTypeTokens.MonoSmall,
                                    color = if (item.isExpired) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                )
                                if (item.isExpired) {
                                    Text(
                                        text = "Expired",
                                        style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SipBalanceCard(
    account: SavedAccount,
    cache: SipAccountBalanceCache?,
    isRegistered: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
) {
    val semantic = LocalSipSemanticColors.current
    val parsed = cache?.toParsedBalance()
    val toneColor = when (parsed?.tone) {
        MizuBalanceTone.CRITICAL -> MaterialTheme.colorScheme.error
        MizuBalanceTone.LOW -> MaterialTheme.colorScheme.tertiary
        MizuBalanceTone.NORMAL -> semantic.statusOnline
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isDragging) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = SipShapeTokens.Large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (isDragging) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(SipSpacing.GutterMd),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = SipShapeTokens.Full,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "SIP",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (isRegistered) semantic.statusOnline else semantic.statusOffline),
                )
            }

            Text(
                text = account.label.ifBlank { account.displayName.ifBlank { account.username } },
                style = SipTypeTokens.TitleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = parsed?.compactText ?: "--",
                style = SipTypeTokens.HeadlineMedium.copy(fontWeight = FontWeight.Bold),
                color = toneColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = if (parsed != null) {
                    "${parsed.source.label} · ${formatRelativeTime(parsed.timestampMs)}"
                } else {
                    if (isRegistered) "Online · awaiting balance" else "Offline"
                },
                style = SipTypeTokens.LabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CarrierPortalCard(
    portal: CarrierPortalSnapshot,
    isDragging: Boolean,
    onClick: () -> Unit,
) {
    val accent = Color(portal.type.accentColorHex)
    val borderColor = when {
        isDragging -> MaterialTheme.colorScheme.primary
        portal.requiresReauth -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = SipShapeTokens.Large,
        color = if (!portal.enabled) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(if (isDragging || portal.requiresReauth) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(SipSpacing.GutterMd),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = SipShapeTokens.Full,
                    color = accent.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = portal.type.shortTag,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                }
                if (portal.requiresReauth) {
                    ExpiredSessionHeaderBadge()
                } else if (!portal.enabled) {
                    Text(
                        text = "Paused",
                        style = SipTypeTokens.LabelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = portal.effectiveLabel,
                style = SipTypeTokens.TitleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = portal.mainBalanceText.ifBlank { "--" },
                style = SipTypeTokens.HeadlineMedium.copy(fontWeight = FontWeight.Bold),
                color = if (portal.requiresReauth) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (portal.requiresReauth) {
                Text(
                    text = "Session expired · Tap to re-auth",
                    style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                )
            } else {
                val extras = listOfNotNull(
                    portal.dataText.takeIf { it.isNotBlank() }?.let { "Data $it" },
                    portal.voiceText.takeIf { it.isNotBlank() }?.let { "Min $it" },
                    portal.smsText.takeIf { it.isNotBlank() }?.let { "SMS $it" },
                )
                Text(
                    text = if (extras.isNotEmpty()) extras.joinToString(" · ") else formatRelativeTime(portal.lastUpdatedMs),
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun CarrierPortalEditorDialog(
    initial: CarrierPortalSnapshot?,
    onDismiss: () -> Unit,
    onSave: (CarrierPortalSnapshot) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var selectedType by remember(initial) { mutableStateOf(initial?.type ?: CarrierPortalType.GP) }
    var label by remember(initial) { mutableStateOf(initial?.label.orEmpty()) }
    var phone by remember(initial) { mutableStateOf(initial?.phoneNumber.orEmpty()) }
    var mainBalance by remember(initial) { mutableStateOf(initial?.mainBalanceText.orEmpty()) }
    var dataText by remember(initial) { mutableStateOf(initial?.dataText.orEmpty()) }
    var voiceText by remember(initial) { mutableStateOf(initial?.voiceText.orEmpty()) }
    var smsText by remember(initial) { mutableStateOf(initial?.smsText.orEmpty()) }
    var enabled by remember(initial) { mutableStateOf(initial?.enabled ?: true) }
    var requiresReauth by remember(initial) { mutableStateOf(initial?.requiresReauth ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Add Carrier Portal" else "Edit Carrier Portal")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Operator",
                    style = SipTypeTokens.LabelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CarrierPortalType.entries.forEach { type ->
                        val selected = selectedType == type
                        val accent = Color(type.accentColorHex)
                        Surface(
                            shape = SipShapeTokens.Full,
                            color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(1.5.dp, accent) else null,
                            onClick = { selectedType = type },
                        ) {
                            Text(
                                text = "${type.shortTag} · ${type.displayName}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = SipTypeTokens.LabelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("MSISDN (01XXXXXXXXX)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = mainBalance,
                    onValueChange = { mainBalance = it },
                    label = { Text("Main balance (e.g. ৳45.00)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dataText,
                        onValueChange = { dataText = it },
                        label = { Text("Data") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = voiceText,
                        onValueChange = { voiceText = it },
                        label = { Text("Minutes") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = smsText,
                    onValueChange = { smsText = it },
                    label = { Text("SMS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enabled", style = SipTypeTokens.BodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Requires re-authentication", style = SipTypeTokens.BodyMedium)
                    Switch(checked = requiresReauth, onCheckedChange = { requiresReauth = it })
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("Delete")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalizedPhone = CarrierBalanceParsers.normalizeBdMsisdn(phone) ?: phone.trim()
                    val id = initial?.id ?: "${selectedType.id}-${normalizedPhone.ifEmpty { currentEpochMs().toString() }}"
                    onSave(
                        CarrierPortalSnapshot(
                            id = id,
                            type = selectedType,
                            label = label.trim(),
                            phoneNumber = normalizedPhone,
                            enabled = enabled,
                            mainBalanceText = mainBalance.trim(),
                            dataText = dataText.trim(),
                            voiceText = voiceText.trim(),
                            smsText = smsText.trim(),
                            validityText = initial?.validityText.orEmpty(),
                            pointsText = initial?.pointsText.orEmpty(),
                            requiresReauth = requiresReauth,
                            lastUpdatedMs = currentEpochMs(),
                            errorMessage = if (requiresReauth) "Session expired" else "",
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
    )
}

@Composable
fun HeaderBalancePickerDialog(
    groups: List<HeaderBalanceSourceGroup>,
    initialSelectedKeys: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
    onResetDefault: () -> Unit,
) {
    var selected by remember(initialSelectedKeys) { mutableStateOf(initialSelectedKeys) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Header Balances") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (groups.isEmpty()) {
                    Text(
                        text = "No SIP accounts or enabled carrier portals available.",
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    groups.forEach { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(group.accentColorHex)),
                                )
                                Text(
                                    text = "${group.shortTag} · ${group.label}",
                                    style = SipTypeTokens.LabelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (group.isExpired) {
                                    ExpiredSessionHeaderBadge()
                                }
                            }
                            group.items.forEach { item ->
                                val isChecked = item.key in selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(SipShapeTokens.Small)
                                        .clickable {
                                            selected = if (isChecked) selected - item.key else selected + item.key
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selected = if (checked) selected + item.key else selected - item.key
                                        },
                                    )
                                    Text(
                                        text = item.metric.label,
                                        style = SipTypeTokens.BodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = item.condensedText,
                                        style = SipTypeTokens.MonoSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onResetDefault) {
                    Text("Default")
                }
                TextButton(onClick = { selected = emptySet() }) {
                    Text("Clear")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selected) }) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun SipBalanceDetailDialog(
    account: SavedAccount,
    cache: SipAccountBalanceCache?,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val parsed = cache?.toParsedBalance()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(account.label.ifBlank { account.username }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = account.uriLabel,
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = parsed?.displayText ?: "No balance captured yet",
                    style = SipTypeTokens.HeadlineMedium.copy(fontWeight = FontWeight.Bold),
                )
                if (parsed != null) {
                    Text(
                        text = "Source: ${parsed.source.label}",
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Updated: ${formatRelativeTime(parsed.timestampMs)}",
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (parsed.rawText.isNotBlank()) {
                        Surface(
                            shape = SipShapeTokens.Small,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = parsed.rawText,
                                modifier = Modifier.padding(8.dp),
                                style = SipTypeTokens.MonoSmall,
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        confirmButton = {
            FilledTonalButton(onClick = onRefresh) {
                Icon(SipIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh")
            }
        },
    )
}

@Composable
private fun CarrierPortalDetailDialog(
    portal: CarrierPortalSnapshot,
    onEdit: () -> Unit,
    onOpenPortal: (() -> Unit)?,
    onToggleEnabled: (Boolean) -> Unit,
    onMarkReauth: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(portal.effectiveLabel, modifier = Modifier.weight(1f))
                if (portal.requiresReauth) {
                    ExpiredSessionHeaderBadge()
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${portal.type.displayName}${if (portal.phoneNumber.isNotBlank()) " · ${portal.phoneNumber}" else ""}",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DetailMetricRow("Main", portal.mainBalanceText.ifBlank { "--" })
                if (portal.dataText.isNotBlank()) DetailMetricRow("Data", portal.dataText)
                if (portal.voiceText.isNotBlank()) DetailMetricRow("Minutes", portal.voiceText)
                if (portal.smsText.isNotBlank()) DetailMetricRow("SMS", portal.smsText)
                if (portal.validityText.isNotBlank()) DetailMetricRow("Validity", portal.validityText)
                if (portal.pointsText.isNotBlank()) DetailMetricRow("Points", portal.pointsText)

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enabled in grid", style = SipTypeTokens.BodyMedium)
                    Switch(checked = portal.enabled, onCheckedChange = onToggleEnabled)
                }

                if (onOpenPortal != null) {
                    OutlinedButton(
                        onClick = onOpenPortal,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (portal.requiresReauth) "Open Portal to Re-auth" else "Open Carrier Portal")
                    }
                }
                TextButton(
                    onClick = { onMarkReauth(!portal.requiresReauth) },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(if (portal.requiresReauth) "Clear expired flag" else "Mark session expired")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        confirmButton = {
            Button(onClick = onEdit) { Text("Edit") }
        },
    )
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = SipTypeTokens.BodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = SipTypeTokens.MonoMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun formatRelativeTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never updated"
    val diffSec = ((currentEpochMs() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86_400L}d ago"
    }
}
