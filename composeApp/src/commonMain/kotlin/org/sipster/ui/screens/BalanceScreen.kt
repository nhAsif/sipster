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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import org.sipster.ui.components.M3ESwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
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
import org.sipster.domain.SimUssdOption
import org.sipster.domain.SipAccountBalanceCache
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.domain.UssdBalanceParser
import org.sipster.domain.UssdBalanceResult
import org.sipster.storage.SavedAccount
import org.sipster.storage.currentEpochMs
import org.sipster.theme.LocalSipSemanticColors
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.components.SectionOverline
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
    fetchingPortalIds: Set<String> = emptySet(),
    cardOrder: List<String>,
    headerSelections: Set<String>,
    headerCustomized: Boolean,
    onBack: (() -> Unit)? = null,
    onRefreshAll: () -> Unit = {},
    onRefreshAccount: (String) -> Unit = {},
    onOpenPortalUrl: ((String) -> Unit)? = null,
    availableSims: List<SimUssdOption> = emptyList(),
    onDialUssdCode: ((subscriptionId: Int, ussdCode: String) -> Unit)? = null,
    onFetchUssdBalance: ((subscriptionId: Int, ussdCode: String, onResult: (UssdBalanceResult) -> Unit) -> Unit)? = null,
    onSaveCarrierPortal: (CarrierPortalSnapshot) -> Unit = {},
    onDeleteCarrierPortal: (String) -> Unit = {},
    onToggleCarrierEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSaveCardOrder: (List<String>) -> Unit = {},
    onSaveHeaderSelections: (Set<String>) -> Unit = {},
    onResetHeaderSelections: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var reorderMode by remember { mutableStateOf(false) }
    var showUssdDialog by remember { mutableStateOf(false) }
    var ussdTargetPortal by remember { mutableStateOf<CarrierPortalSnapshot?>(null) }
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
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Bar matching AudioCodecScreen / RecordingsScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SipSpacing.GutterSm, vertical = SipSpacing.GutterSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = SipIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(SipSpacing.GutterSm))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Balances",
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val portalCount = carrierPortals.count { it.enabled }
                val fetchingCount = fetchingPortalIds.size
                val subtitle = buildString {
                    append("${accounts.size} SIP")
                    if (portalCount > 0) append(" · $portalCount SIM")
                    if (fetchingCount > 0) append(" · Checking...")
                    else if (hasExpiredHeaderSession) append(" · Session expired")
                }
                Text(
                    text = subtitle,
                    style = SipTypeTokens.BodyMedium,
                    color = if (hasExpiredHeaderSession) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (onFetchUssdBalance != null) {
                IconButton(
                    onClick = {
                        ussdTargetPortal = null
                        showUssdDialog = true
                    },
                ) {
                    Icon(
                        imageVector = SipIcons.Call,
                        contentDescription = "Check balance via USSD",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onRefreshAll) {
                Icon(
                    imageVector = SipIcons.Refresh,
                    contentDescription = "Refresh all balances",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = SipSpacing.PageMargin,
                    end = SipSpacing.PageMargin,
                    top = SipSpacing.GutterXs,
                    bottom = SipSpacing.GutterXl,
                ),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
        ) {
            // Header strip section
            Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionOverline("Top bar summary")
                    if (hasExpiredHeaderSession) {
                        ExpiredSessionHeaderBadge()
                    }
                }
                HeaderPreviewStrip(
                    items = headerItems,
                    onClick = { showHeaderPicker = true },
                )
            }

            // Accounts & Portals section
            Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionOverline("Accounts & portals")
                    if (orderedCardKeys.size > 1) {
                        TextButton(
                            onClick = { reorderMode = !reorderMode },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (reorderMode) "Done" else "Reorder",
                                style = SipTypeTokens.LabelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (orderedCardKeys.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SipShapeTokens.Large)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = SipSpacing.GutterXl, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                    ) {
                        Icon(
                            imageVector = SipIcons.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = "No balances yet",
                            style = SipTypeTokens.TitleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "No SIP accounts or SIM cards detected yet. Insert a SIM and tap Refresh.",
                            style = SipTypeTokens.BodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FilledTonalButton(onClick = onRefreshAll) {
                            Icon(SipIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh")
                        }
                    }
                } else {
                    if (reorderMode) {
                        Text(
                            text = "Long-press and drag any card to rearrange.",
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
                                        isFetching = portal.id in fetchingPortalIds,
                                        isDragging = isDragging,
                                        onClick = { detailPortal = portal },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingPortal?.let { existing ->
        CarrierPortalEditorDialog(
            initial = existing,
            availableSims = availableSims,
            onFetchUssdBalance = onFetchUssdBalance,
            onDismiss = {
                editingPortal = null
            },
            onSave = { snapshot ->
                onSaveCarrierPortal(snapshot)
                editingPortal = null
            },
            onDelete = {
                onDeleteCarrierPortal(existing.id)
                editingPortal = null
            },
        )
    }

    if (showUssdDialog && onFetchUssdBalance != null) {
        UssdCheckDialog(
            initialPortal = ussdTargetPortal,
            availableSims = availableSims,
            onDialNative = onDialUssdCode,
            onFetch = onFetchUssdBalance,
            onSaveSnapshot = { snapshot ->
                onSaveCarrierPortal(snapshot)
                showUssdDialog = false
                ussdTargetPortal = null
            },
            onDismiss = {
                showUssdDialog = false
                ussdTargetPortal = null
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
            onToggleShowValidity = { showValidity ->
                val updated = portal.copy(showValidity = showValidity)
                onSaveCarrierPortal(updated)
                detailPortal = updated
            },
            onDialUssd = onFetchUssdBalance?.let {
                {
                    detailPortal = null
                    ussdTargetPortal = portal
                    showUssdDialog = true
                }
            },
            onDialNativeUssd = onDialUssdCode?.let { dialer ->
                {
                    dialer(portal.subscriptionId ?: -1, portal.effectiveUssdCode)
                }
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
            .clickable(
                role = Role.Button,
                onClickLabel = "Edit top bar balances",
                onClick = onClick,
            ),
        shape = SipShapeTokens.Large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SipSpacing.GutterMd, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            if (items.isEmpty()) {
                Text(
                    text = "Tap to choose balances shown in the top bar",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .clip(SipShapeTokens.Full)
                                .background(
                                    if (item.isExpired) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (item.isExpired) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error),
                                )
                            }
                            Text(
                                text = "${item.shortTag} ${item.condensedText}",
                                style = SipTypeTokens.MonoSmall,
                                color = if (item.isExpired) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Icon(
                imageVector = SipIcons.ChevronRight,
                contentDescription = "Customize header",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
        MizuBalanceTone.NORMAL -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = "Open SIP account balance details",
                onClick = onClick,
            ),
        shape = SipShapeTokens.Large,
        color = if (isDragging) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (isDragging) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            modifier = Modifier.padding(SipSpacing.GutterMd),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "SIP",
                    style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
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
                style = SipTypeTokens.TitleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = toneColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = if (parsed != null) {
                    formatRelativeTime(parsed.timestampMs)
                } else {
                    if (isRegistered) "Awaiting balance" else "Offline"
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
    isFetching: Boolean = false,
    isDragging: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        isDragging -> MaterialTheme.colorScheme.primary
        portal.requiresReauth -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
        else -> null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = "Open carrier portal details",
                onClick = onClick,
            ),
        shape = SipShapeTokens.Large,
        color = when {
            isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
            !portal.enabled -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        border = borderColor?.let { BorderStroke(1.dp, it) },
    ) {
        Column(
            modifier = Modifier.padding(SipSpacing.GutterMd),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = portal.type.shortTag,
                    style = SipTypeTokens.LabelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (portal.requiresReauth) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (isFetching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                    )
                } else if (portal.requiresReauth) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                    )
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
                style = SipTypeTokens.TitleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (portal.requiresReauth) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (isFetching) {
                Text(
                    text = "Checking ${portal.effectiveUssdCode}...",
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            } else if (portal.requiresReauth) {
                Text(
                    text = "Session expired",
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                )
            } else {
                val extras = listOfNotNull(
                    portal.validityText.takeIf { portal.showValidity && it.isNotBlank() }?.let { "Exp $it" },
                    portal.dataText.takeIf { it.isNotBlank() }?.let { "Data $it" },
                    portal.voiceText.takeIf { it.isNotBlank() }?.let { "Min $it" },
                    portal.smsText.takeIf { it.isNotBlank() }?.let { "SMS $it" },
                )
                Text(
                    text = when {
                        extras.isNotEmpty() -> extras.joinToString(" · ")
                        portal.errorMessage.isNotBlank() -> portal.errorMessage
                        else -> formatRelativeTime(portal.lastUpdatedMs)
                    },
                    style = SipTypeTokens.LabelSmall,
                    color = if (extras.isEmpty() && portal.errorMessage.isNotBlank()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
    availableSims: List<SimUssdOption> = emptyList(),
    onDialUssdCode: ((subscriptionId: Int, ussdCode: String) -> Unit)? = null,
    onFetchUssdBalance: ((subscriptionId: Int, ussdCode: String, onResult: (UssdBalanceResult) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (CarrierPortalSnapshot) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var selectedType by remember(initial) { mutableStateOf(initial?.type ?: CarrierPortalType.GP) }
    var label by remember(initial) { mutableStateOf(initial?.label.orEmpty()) }
    var phone by remember(initial) { mutableStateOf(initial?.phoneNumber.orEmpty()) }
    var mainBalance by remember(initial) { mutableStateOf(initial?.mainBalanceText.orEmpty()) }
    var validityText by remember(initial) { mutableStateOf(initial?.validityText.orEmpty()) }
    var ussdCode by remember(initial) {
        mutableStateOf(initial?.ussdCode?.ifBlank { initial.type.primaryUssdCode } ?: CarrierPortalType.GP.primaryUssdCode)
    }
    var selectedSubId by remember(initial, availableSims) {
        mutableStateOf(
            initial?.subscriptionId
                ?: availableSims.firstOrNull { it.detectedCarrier == (initial?.type ?: CarrierPortalType.GP) }?.subscriptionId
                ?: availableSims.firstOrNull()?.subscriptionId,
        )
    }
    var showValidity by remember(initial) { mutableStateOf(initial?.showValidity ?: true) }
    var lastUssdResponse by remember(initial) { mutableStateOf(initial?.lastUssdResponse.orEmpty()) }
    var ussdLoading by remember { mutableStateOf(false) }
    var ussdStatus by remember { mutableStateOf("") }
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
                            onClick = {
                                val previousPrimary = selectedType.primaryUssdCode
                                selectedType = type
                                if (ussdCode.isBlank() || ussdCode == previousPrimary || CarrierPortalType.entries.any { ussdCode in it.ussdCodes }) {
                                    ussdCode = type.primaryUssdCode
                                }
                                availableSims.firstOrNull { it.detectedCarrier == type }?.let {
                                    selectedSubId = it.subscriptionId
                                }
                            },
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
                    value = ussdCode,
                    onValueChange = { ussdCode = it },
                    label = { Text("USSD balance code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selectedType.ussdCodes.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectedType.ussdCodes.forEach { code ->
                            val isChosen = ussdCode.trim() == code
                            Surface(
                                shape = SipShapeTokens.Full,
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                onClick = { ussdCode = code },
                            ) {
                                Text(
                                    text = code,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = SipTypeTokens.MonoSmall,
                                    color = if (isChosen) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                if (availableSims.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableSims.forEach { sim ->
                            val selected = selectedSubId == sim.subscriptionId
                            Surface(
                                shape = SipShapeTokens.Full,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                onClick = { selectedSubId = sim.subscriptionId },
                            ) {
                                Text(
                                    text = sim.label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = SipTypeTokens.LabelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                if (onFetchUssdBalance != null) {
                    FilledTonalButton(
                        enabled = !ussdLoading && ussdCode.isNotBlank(),
                        onClick = {
                            ussdLoading = true
                            ussdStatus = "Dialing ${ussdCode.trim()}..."
                            onFetchUssdBalance(selectedSubId ?: -1, ussdCode.trim()) { result ->
                                ussdLoading = false
                                if (result.success) {
                                    if (result.mainBalanceText.isNotBlank()) mainBalance = result.mainBalanceText
                                    if (result.validityText.isNotBlank()) validityText = result.validityText
                                    lastUssdResponse = result.rawResponse
                                    ussdStatus = buildString {
                                        append("Fetched")
                                        if (result.mainBalanceText.isNotBlank()) append(": ${result.mainBalanceText}")
                                        if (result.validityText.isNotBlank()) append(" · Exp ${result.validityText}")
                                    }
                                } else {
                                    ussdStatus = result.errorMessage.ifBlank { "USSD request failed" }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (ussdLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(SipIcons.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (ussdLoading) "Dialing..." else "Fetch via USSD (${ussdCode.trim().ifBlank { selectedType.primaryUssdCode }})")
                    }
                    if (ussdStatus.isNotBlank()) {
                        Text(
                            text = ussdStatus,
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mainBalance,
                        onValueChange = { mainBalance = it },
                        label = { Text("Main balance") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = validityText,
                        onValueChange = { validityText = it },
                        label = { Text("Expiry / Validity") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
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
                    Text("Show expiry on balance card", style = SipTypeTokens.BodyMedium)
                    M3ESwitch(
                        checked = showValidity,
                        onCheckedChange = { showValidity = it },
                        contentDescription = "Show expiry on balance card",
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enabled", style = SipTypeTokens.BodyMedium)
                    M3ESwitch(checked = enabled, onCheckedChange = { enabled = it }, contentDescription = "Enabled")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Requires re-authentication", style = SipTypeTokens.BodyMedium)
                    M3ESwitch(
                        checked = requiresReauth,
                        onCheckedChange = { requiresReauth = it },
                        contentDescription = "Requires re-authentication",
                    )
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
                            validityText = validityText.trim(),
                            pointsText = initial?.pointsText.orEmpty(),
                            requiresReauth = requiresReauth,
                            lastUpdatedMs = currentEpochMs(),
                            errorMessage = if (requiresReauth) "Session expired" else "",
                            ussdCode = ussdCode.trim(),
                            subscriptionId = selectedSubId,
                            showValidity = showValidity,
                            lastUssdResponse = lastUssdResponse,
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
    onToggleShowValidity: (Boolean) -> Unit,
    onDialUssd: (() -> Unit)?,
    onDialNativeUssd: (() -> Unit)? = null,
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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${portal.type.displayName}${if (portal.phoneNumber.isNotBlank()) " · ${portal.phoneNumber}" else ""}",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DetailMetricRow("Main", portal.mainBalanceText.ifBlank { "--" })
                if (portal.validityText.isNotBlank()) DetailMetricRow("Expiry", portal.validityText)
                if (portal.dataText.isNotBlank()) DetailMetricRow("Data", portal.dataText)
                if (portal.voiceText.isNotBlank()) DetailMetricRow("Minutes", portal.voiceText)
                if (portal.smsText.isNotBlank()) DetailMetricRow("SMS", portal.smsText)
                if (portal.pointsText.isNotBlank()) DetailMetricRow("Points", portal.pointsText)
                if (portal.effectiveUssdCode.isNotBlank()) DetailMetricRow("USSD Code", portal.effectiveUssdCode)

                if (portal.errorMessage.isNotBlank()) {
                    Surface(
                        shape = SipShapeTokens.Small,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = portal.errorMessage,
                            modifier = Modifier.padding(8.dp),
                            style = SipTypeTokens.BodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }

                if (portal.lastUssdResponse.isNotBlank()) {
                    Surface(
                        shape = SipShapeTokens.Small,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = portal.lastUssdResponse,
                            modifier = Modifier.padding(8.dp),
                            style = SipTypeTokens.MonoSmall,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Show expiry on card", style = SipTypeTokens.BodyMedium)
                    M3ESwitch(
                        checked = portal.showValidity,
                        onCheckedChange = onToggleShowValidity,
                        contentDescription = "Show expiry on card",
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enabled in grid", style = SipTypeTokens.BodyMedium)
                    M3ESwitch(
                        checked = portal.enabled,
                        onCheckedChange = onToggleEnabled,
                        contentDescription = "Enabled in grid",
                    )
                }

                if (onDialUssd != null) {
                    FilledTonalButton(
                        onClick = onDialUssd,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(SipIcons.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check via USSD (${portal.effectiveUssdCode})")
                    }
                }

                if (onDialNativeUssd != null) {
                    OutlinedButton(
                        onClick = onDialNativeUssd,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Dial ${portal.effectiveUssdCode} (View Popup)")
                    }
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
private fun UssdCheckDialog(
    initialPortal: CarrierPortalSnapshot?,
    availableSims: List<SimUssdOption>,
    onDialNative: ((subscriptionId: Int, ussdCode: String) -> Unit)? = null,
    onFetch: (subscriptionId: Int, ussdCode: String, onResult: (UssdBalanceResult) -> Unit) -> Unit,
    onSaveSnapshot: (CarrierPortalSnapshot) -> Unit,
    onDismiss: () -> Unit,
) {
    val defaultCarrier = initialPortal?.type
        ?: availableSims.firstOrNull()?.detectedCarrier
        ?: CarrierPortalType.GP
    var selectedType by remember(initialPortal) { mutableStateOf(defaultCarrier) }
    var selectedSimIndex by remember(initialPortal, availableSims) {
        val idx = when {
            initialPortal?.subscriptionId != null ->
                availableSims.indexOfFirst { it.subscriptionId == initialPortal.subscriptionId }
            else -> availableSims.indexOfFirst { it.detectedCarrier == defaultCarrier }
        }
        mutableStateOf(if (idx >= 0) idx else 0)
    }
    var ussdCode by remember(initialPortal) {
        mutableStateOf(initialPortal?.effectiveUssdCode?.ifBlank { defaultCarrier.primaryUssdCode } ?: defaultCarrier.primaryUssdCode)
    }
    var isDialing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UssdBalanceResult?>(null) }

    val selectedSim = availableSims.getOrNull(selectedSimIndex)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Check Balance via USSD") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (availableSims.size > 1) {
                    Text(
                        text = "SIM card",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableSims.forEachIndexed { index, sim ->
                            val selected = index == selectedSimIndex
                            Surface(
                                shape = SipShapeTokens.Full,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                onClick = {
                                    selectedSimIndex = index
                                    sim.detectedCarrier?.let { carrier ->
                                        selectedType = carrier
                                        ussdCode = carrier.primaryUssdCode
                                    }
                                },
                            ) {
                                Text(
                                    text = sim.label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = SipTypeTokens.LabelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Operator code",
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
                            onClick = {
                                selectedType = type
                                ussdCode = type.primaryUssdCode
                            },
                        ) {
                            Text(
                                text = "${type.shortTag} ${type.primaryUssdCode}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = SipTypeTokens.LabelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (selectedType.ussdCodes.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectedType.ussdCodes.forEach { code ->
                            val isChosen = ussdCode.trim() == code
                            Surface(
                                shape = SipShapeTokens.Full,
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                onClick = { ussdCode = code },
                            ) {
                                Text(
                                    text = code,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = SipTypeTokens.MonoSmall,
                                    color = if (isChosen) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = ussdCode,
                    onValueChange = { ussdCode = it },
                    label = { Text("USSD Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                FilledTonalButton(
                    enabled = !isDialing && ussdCode.isNotBlank(),
                    onClick = {
                        isDialing = true
                        result = null
                        onFetch(selectedSim?.subscriptionId ?: initialPortal?.subscriptionId ?: -1, ussdCode.trim()) {
                            isDialing = false
                            result = it
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isDialing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(SipIcons.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isDialing) "Waiting for carrier..." else "Dial & Fetch")
                }

                result?.let { res ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (res.success) {
                        DetailMetricRow("Main", res.mainBalanceText.ifBlank { "Not detected" })
                        DetailMetricRow("Expiry", res.validityText.ifBlank { "Not detected" })
                        if (res.rawResponse.isNotBlank()) {
                            Surface(
                                shape = SipShapeTokens.Small,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = res.rawResponse,
                                    modifier = Modifier.padding(8.dp),
                                    style = SipTypeTokens.MonoSmall,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = res.errorMessage.ifBlank { "USSD request failed" },
                            style = SipTypeTokens.BodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        if (res.rawResponse.isNotBlank()) {
                            Surface(
                                shape = SipShapeTokens.Small,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = res.rawResponse,
                                    modifier = Modifier.padding(8.dp),
                                    style = SipTypeTokens.MonoSmall,
                                )
                            }
                        }
                        if (onDialNative != null) {
                            OutlinedButton(
                                onClick = {
                                    onDialNative(
                                        selectedSim?.subscriptionId ?: initialPortal?.subscriptionId ?: -1,
                                        ussdCode.trim(),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (res.isInteractiveMenu) {
                                        "Dial ${ussdCode.trim()} (View Popup)"
                                    } else {
                                        "Open ${ussdCode.trim()} in Phone"
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        confirmButton = {
            val currentResult = result
            Button(
                enabled = currentResult != null && currentResult.success,
                onClick = {
                    val fetched = currentResult ?: return@Button
                    val updated = UssdBalanceParser.applyToSnapshot(
                        existing = initialPortal,
                        carrierType = selectedType,
                        result = fetched,
                        simOption = selectedSim,
                    )
                    onSaveSnapshot(updated)
                },
            ) {
                Text("Save to Portal")
            }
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
