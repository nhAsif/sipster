package org.sipster.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.AmarIpJsonParser
import org.sipster.domain.CallRates
import org.sipster.domain.CarrierPortalSnapshot
import org.sipster.domain.CdrEntry
import org.sipster.domain.ProviderStats
import org.sipster.storage.RecordingEntry
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.icons.SipIcons
import org.sipster.viewmodel.PerNumberStatUi
import org.sipster.viewmodel.StatsUiState

/**
 * Responsive Telemetry, Account & Server CDRs screen matching
 * `designs/sipster_m3e_stats/code.html` (mobile) and `designs/sipster_m3e_desktop_stats/code.html` (desktop).
 */
@Composable
fun StatsScreen(
    stats: StatsUiState,
    isDesktop: Boolean,
    onRefreshProvider: () -> Unit,
    onDeleteRecording: (Long) -> Unit,
    onOpenRecording: ((String) -> Unit)? = null,
    onShareRecording: ((String) -> Unit)? = null,
    onManageRecordings: (() -> Unit)? = null,
    carrierPortals: List<CarrierPortalSnapshot> = emptyList(),
    showUssdBalances: Boolean = true,
    fetchingPortalIds: Set<String> = emptySet(),
    onRefreshUssdBalances: (() -> Unit)? = null,
    onOpenBalances: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (isDesktop) {
        DesktopStatsContent(
            stats = stats,
            onRefreshProvider = onRefreshProvider,
            onDeleteRecording = onDeleteRecording,
            onOpenRecording = onOpenRecording,
            onShareRecording = onShareRecording,
            onManageRecordings = onManageRecordings,
            carrierPortals = carrierPortals,
            showUssdBalances = showUssdBalances,
            fetchingPortalIds = fetchingPortalIds,
            onRefreshUssdBalances = onRefreshUssdBalances,
            onOpenBalances = onOpenBalances,
            modifier = modifier,
        )
    } else {
        MobileStatsContent(
            stats = stats,
            onRefreshProvider = onRefreshProvider,
            onDeleteRecording = onDeleteRecording,
            onOpenRecording = onOpenRecording,
            onShareRecording = onShareRecording,
            onManageRecordings = onManageRecordings,
            carrierPortals = carrierPortals,
            showUssdBalances = showUssdBalances,
            fetchingPortalIds = fetchingPortalIds,
            onRefreshUssdBalances = onRefreshUssdBalances,
            onOpenBalances = onOpenBalances,
            modifier = modifier,
        )
    }
}

@Composable
private fun MobileStatsContent(
    stats: StatsUiState,
    onRefreshProvider: () -> Unit,
    onDeleteRecording: (Long) -> Unit,
    onOpenRecording: ((String) -> Unit)?,
    onShareRecording: ((String) -> Unit)?,
    onManageRecordings: (() -> Unit)?,
    carrierPortals: List<CarrierPortalSnapshot>,
    showUssdBalances: Boolean,
    fetchingPortalIds: Set<String>,
    onRefreshUssdBalances: (() -> Unit)?,
    onOpenBalances: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = SipSpacing.PageMargin,
            end = SipSpacing.PageMargin,
            top = SipSpacing.GutterXs,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
    ) {
        item(key = "stats_amarip") {
            AmarIpAccountSection(
                providerStats = stats.providerStats,
                isRefreshing = stats.isRefreshingProviderStats,
                providerError = stats.providerStatsError,
                isDesktop = false,
                onRefresh = onRefreshProvider,
            )
        }
        if (showUssdBalances) {
            item(key = "stats_ussd_balances") {
                UssdBalancesSection(
                    carrierPortals = carrierPortals,
                    fetchingPortalIds = fetchingPortalIds,
                    onRefresh = onRefreshUssdBalances,
                    onOpenBalances = onOpenBalances,
                )
            }
        }
        item(key = "stats_by_number") {
            OutgoingByNumberSection(items = stats.perNumberStats, isDesktop = false)
        }
        item(key = "stats_recordings") {
            RecordingsSection(
                recordings = stats.recordings,
                onDeleteRecording = onDeleteRecording,
                onOpenRecording = onOpenRecording,
                onShareRecording = onShareRecording,
                onManageRecordings = onManageRecordings,
            )
        }
        if (stats.providerStats != null) {
            item(key = "stats_cdrs") {
                ServerCdrsSection(cdrs = stats.providerStats.cdrs)
            }
        }
    }
}

@Composable
private fun DesktopStatsContent(
    stats: StatsUiState,
    onRefreshProvider: () -> Unit,
    onDeleteRecording: (Long) -> Unit,
    onOpenRecording: ((String) -> Unit)?,
    onShareRecording: ((String) -> Unit)?,
    onManageRecordings: (() -> Unit)?,
    carrierPortals: List<CarrierPortalSnapshot>,
    showUssdBalances: Boolean,
    fetchingPortalIds: Set<String>,
    onRefreshUssdBalances: (() -> Unit)?,
    onOpenBalances: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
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
            // Top Row: AmarIP Account
            AmarIpAccountSection(
                providerStats = stats.providerStats,
                isRefreshing = stats.isRefreshingProviderStats,
                providerError = stats.providerStatsError,
                isDesktop = true,
                onRefresh = onRefreshProvider,
                modifier = Modifier.fillMaxWidth(),
            )

            if (showUssdBalances) {
                UssdBalancesSection(
                    carrierPortals = carrierPortals,
                    fetchingPortalIds = fetchingPortalIds,
                    onRefresh = onRefreshUssdBalances,
                    onOpenBalances = onOpenBalances,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Bottom Row: 5:7 Outgoing By Number (+ Recordings) | Server CDRs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXl),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(5f),
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterLg),
                ) {
                    OutgoingByNumberSection(items = stats.perNumberStats, isDesktop = true)
                    RecordingsSection(
                        recordings = stats.recordings,
                        onDeleteRecording = onDeleteRecording,
                        onOpenRecording = onOpenRecording,
                        onShareRecording = onShareRecording,
                        onManageRecordings = onManageRecordings,
                    )
                }

                Column(
                    modifier = Modifier.weight(7f),
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                ) {
                    if (stats.providerStats != null) {
                        ServerCdrsSection(cdrs = stats.providerStats.cdrs)
                    } else {
                        SectionOverline("Server CDRs")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SipShapeTokens.Large)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterXl),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                        ) {
                            Icon(
                                imageVector = SipIcons.BarChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Sign in to an AmarIP account to view server CDRs",
                                style = SipTypeTokens.BodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UssdBalancesSection(
    carrierPortals: List<CarrierPortalSnapshot>,
    fetchingPortalIds: Set<String>,
    onRefresh: (() -> Unit)?,
    onOpenBalances: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val enabledPortals = remember(carrierPortals) { carrierPortals.filter { it.enabled } }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionOverline("SIM & USSD balances")
            Row(horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                if (onRefresh != null) {
                    TextButton(onClick = onRefresh) {
                        Text(
                            text = "Refresh",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (onOpenBalances != null) {
                    TextButton(onClick = onOpenBalances) {
                        Text(
                            text = "Manage",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SipShapeTokens.Card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(SipSpacing.GutterLg),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            if (enabledPortals.isEmpty()) {
                Text(
                    text = "No SIM balances available yet",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                enabledPortals.forEachIndexed { index, portal ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val isFetching = portal.id in fetchingPortalIds
                    val subtitle = buildString {
                        if (portal.phoneNumber.isNotBlank()) append(portal.phoneNumber)
                        if (portal.effectiveUssdCode.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(portal.effectiveUssdCode)
                        }
                        if (isFetching) {
                            if (isNotEmpty()) append(" · ")
                            append("Checking...")
                        } else if (portal.errorMessage.isNotBlank() && portal.mainBalanceText.isBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(portal.errorMessage)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                        ) {
                            MonogramAvatar(label = portal.type.shortTag, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = portal.effectiveLabel,
                                    style = SipTypeTokens.TitleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = SipTypeTokens.BodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.padding(start = SipSpacing.GutterMd),
                        ) {
                            Text(
                                text = portal.mainBalanceText.ifBlank { if (isFetching) "..." else "--" },
                                style = SipTypeTokens.TitleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            if (portal.showValidity && portal.validityText.isNotBlank()) {
                                Text(
                                    text = "Exp ${portal.validityText}",
                                    style = SipTypeTokens.LabelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutgoingByNumberSection(
    items: List<PerNumberStatUi>,
    isDesktop: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Outgoing by number")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SipShapeTokens.Card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(SipSpacing.GutterLg),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            if (items.isEmpty()) {
                Text(
                    text = "No outgoing calls in this range",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                for (item in items) {
                    PerNumberStatRow(item = item, isDesktop = isDesktop)
                }
            }
        }
    }
}

@Composable
private fun PerNumberStatRow(
    item: PerNumberStatUi,
    isDesktop: Boolean,
) {
    val callWord = if (item.callCount == 1L) "call" else "calls"
    val subtitle = buildString {
        append("${item.callCount} $callWord")
        if (item.displayName.isNotBlank() && item.displayName != item.number) {
            append(" · ${item.number}")
        }
        if (!isDesktop || item.displayName.isBlank()) {
            append(" · ${item.rateFormatted}")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                MonogramAvatar(label = item.label, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        style = SipTypeTokens.TitleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(start = SipSpacing.GutterMd),
            ) {
                Text(
                    text = CallRates.formatDurationCompact(item.totalDurationSec),
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = item.costFormatted,
                    style = SipTypeTokens.LabelSmall,
                    color = if (item.costFormatted == "Free") {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        // Proportional duration bar rendered strictly in the draw phase (zero per-frame layout pass)
        val animatedProgress = animateFloatAsState(
            targetValue = item.progressFraction.coerceIn(0f, 1f),
            animationSpec = SipMotion.DefaultSpatialFloat,
            label = "StatBarProgress",
        )
        val barColor = if (item.totalDurationSec > 0L) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        }
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .drawBehind {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = trackColor, cornerRadius = radius)
                    val fraction = animatedProgress.value.coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        drawRoundRect(
                            color = barColor,
                            size = Size(size.width * fraction, size.height),
                            cornerRadius = radius,
                        )
                    }
                },
        )
    }
}

@Composable
private fun RecordingsSection(
    recordings: List<RecordingEntry>,
    onDeleteRecording: (Long) -> Unit,
    onOpenRecording: ((String) -> Unit)?,
    onShareRecording: ((String) -> Unit)?,
    onManageRecordings: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionOverline("Recordings")
            if (onManageRecordings != null) {
                TextButton(onClick = onManageRecordings) {
                    Text(
                        text = "Manage",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        if (recordings.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SipShapeTokens.Large)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                Icon(
                    imageVector = SipIcons.MicOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "No call recordings saved yet",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SipShapeTokens.Large),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                for (rec in recordings) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SipShapeTokens.ExtraSmall)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.displayName.ifBlank { rec.number },
                                style = SipTypeTokens.TitleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${CallRates.formatDurationCompact(rec.durationSec)} · ${formatSizeKb(rec.sizeBytes)}",
                                style = SipTypeTokens.MonoSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (onOpenRecording != null) {
                            TextButton(onClick = { onOpenRecording(rec.filePath) }) {
                                Text(
                                    text = "Play",
                                    style = SipTypeTokens.LabelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (onShareRecording != null) {
                            TextButton(onClick = { onShareRecording(rec.filePath) }) {
                                Text(
                                    text = "Share",
                                    style = SipTypeTokens.LabelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        TextButton(onClick = { onDeleteRecording(rec.id) }) {
                            Text(
                                text = "Delete",
                                style = SipTypeTokens.LabelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSizeKb(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024L
    return if (kb >= 1024L) "${kb / 1024L} MB" else "$kb KB"
}

@Composable
private fun AmarIpAccountSection(
    providerStats: ProviderStats?,
    isRefreshing: Boolean,
    providerError: String?,
    isDesktop: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content: @Composable () -> Unit = {
            Column(
                modifier = (if (isDesktop) modifier else Modifier)
                    .fillMaxWidth()
                    .clip(SipShapeTokens.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SipSpacing.GutterXl),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
            if (providerStats == null) {
                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
                    Text(
                        text = "AmarIP account",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = when {
                            isRefreshing -> "Syncing account telemetry…"
                            providerError != null -> providerError
                            else -> "No provider telemetry cached yet. Sync to fetch balance and CDRs."
                        },
                        style = SipTypeTokens.BodyMedium,
                        color = if (!isRefreshing && providerError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    TextButton(onClick = onRefresh, enabled = !isRefreshing) {
                        Text(
                            text = if (isRefreshing) "Syncing…" else "Retry sync",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                val balanceText = if (isDesktop) {
                    AmarIpJsonParser.formatCompactBalance(providerStats.balance)
                } else {
                    AmarIpJsonParser.formatBalance(providerStats.balance)
                }
                val billingLabel = providerStats.billingType.replaceFirstChar { it.uppercase() }
                val activeLabel = if (providerStats.isActive) "Active" else "Inactive"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs)) {
                        Text(
                            text = if (isDesktop) "AmarIP account" else "Account balance",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = balanceText,
                            style = if (isDesktop) SipTypeTokens.DisplayLarge else SipTypeTokens.DisplayLargeMobile,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(SipShapeTokens.Full)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterXs),
                    ) {
                        Text(
                            text = "$billingLabel · $activeLabel",
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }

                val summaryLine = buildString {
                    append("Plan: ${providerStats.ratePlanName.ifBlank { "Default" }}")
                    append(" · Concurrent: ${providerStats.concurrentLimit}")
                    if (providerStats.callerId.isNotBlank()) {
                        append(" · Caller ID: ${providerStats.callerId}")
                    }
                    if (!isDesktop) {
                        val fwd = if (providerStats.callForwardEnabled) {
                            providerStats.callForwardNumber.ifBlank { "On" }
                        } else {
                            "Off"
                        }
                        append(" · Forward: $fwd")
                    }
                }
                Text(
                    text = summaryLine,
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = SipSpacing.GutterSm),
                )

                val dash = providerStats.dashboard
                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    if (!isDesktop) {
                        SectionOverline("Today on server")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                    ) {
                        ServerTile(
                            value = (dash?.todayCalls ?: 0).toString(),
                            label = "Calls",
                            modifier = Modifier.weight(1f),
                        )
                        ServerTile(
                            value = CallRates.formatDurationCompact(dash?.todayDurationSec ?: 0L),
                            label = "Duration",
                            modifier = Modifier.weight(1f),
                        )
                        ServerTile(
                            value = "${CallRates.formatOneDecimal(dash?.todayAsr ?: 0.0)}%",
                            label = "ASR",
                            modifier = Modifier.weight(1f),
                        )
                        ServerTile(
                            value = CallRates.formatDurationCompact((dash?.todayAcdSec ?: 0.0).toLong()),
                            label = "ACD",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    if (isDesktop) {
        content()
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
            SectionOverline("Amarip account")
            content()
        }
    }
}

@Composable
private fun ServerTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(SipShapeTokens.Small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(SipSpacing.GutterSm),
    ) {
        Text(
            text = value,
            style = SipTypeTokens.TitleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = SipTypeTokens.LabelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ServerCdrsSection(cdrs: List<CdrEntry>) {
    val okCount = cdrs.count { it.status.equals("answered", ignoreCase = true) || it.durationSec > 0L }
    val totalCost = CallRates.formatCost(cdrs.sumOf { it.callCost })
    Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
        SectionOverline("Server CDRs (${cdrs.size} · $okCount OK · $totalCost)")
        if (cdrs.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SipShapeTokens.Large)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
            ) {
                Text(
                    text = "No server CDR records returned",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SipShapeTokens.Large),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                for (cdr in cdrs.take(50)) {
                    CdrItemRow(cdr)
                }
            }
        }
    }
}

@Composable
private fun CdrItemRow(cdr: CdrEntry) {
    val isOk = cdr.status.equals("answered", ignoreCase = true) || cdr.durationSec > 0L
    val badgeBg = if (isOk) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = if (isOk) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val statusLabel = cdr.status.ifBlank { if (isOk) "Answered" else "Failed" }
        .replaceFirstChar { it.uppercase() }
    val meta = buildString {
        append(cdr.startTime.ifBlank { "Recent" })
        if (cdr.sipStatusCode > 0) append(" · ${cdr.sipStatusCode}")
        if (cdr.hangupCause.isNotBlank()) append(" ${cdr.hangupCause}")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.ExtraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = cdr.calleeNumber.ifBlank { "Unknown" },
                style = SipTypeTokens.TitleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = SipTypeTokens.MonoSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            modifier = Modifier.padding(start = SipSpacing.GutterMd),
        ) {
            Box(
                modifier = Modifier
                    .clip(SipShapeTokens.Full)
                    .background(badgeBg)
                    .padding(horizontal = SipSpacing.GutterSm, vertical = 2.dp),
            ) {
                Text(
                    text = statusLabel,
                    style = SipTypeTokens.LabelSmall,
                    color = badgeFg,
                )
            }
            Text(
                text = CallRates.formatDurationCompact(cdr.durationSec),
                style = SipTypeTokens.LabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
