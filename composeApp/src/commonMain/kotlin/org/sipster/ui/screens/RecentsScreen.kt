package org.sipster.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.CallRates
import org.sipster.domain.RecentCallGroup
import org.sipster.domain.RecentsGrouper
import org.sipster.storage.CallDirection
import org.sipster.storage.currentEpochMs
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.components.PillSearchBar
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.icons.SipIcons

private enum class RecentsFilter {
    ALL,
    MISSED,
}

private data class DaySection(
    val title: String,
    val items: List<RecentCallGroup>,
)

/**
 * Mobile Recents screen redesigned after the expressive Phone app layout:
 * pill search bar, `All calls` / `Missed` filter chips, and day-grouped rounded cards.
 */
@Composable
fun RecentsScreen(
    recentGroups: List<RecentCallGroup>,
    onCallTarget: (number: String, displayName: String) -> Unit,
    onSelectRecent: (RecentCallGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(RecentsFilter.ALL) }
    var expandedRowKey by remember { mutableStateOf<String?>(null) }
    val nowMillis = remember(recentGroups) { currentEpochMs() }

    val filteredGroups = remember(recentGroups, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        recentGroups.filter { group ->
            val matchesFilter = filter == RecentsFilter.ALL || group.direction == CallDirection.MISSED
            val matchesQuery = q.isEmpty() ||
                group.label.lowercase().contains(q) ||
                group.number.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val sections = remember(filteredGroups, nowMillis) {
        bucketRecentsByDay(filteredGroups, nowMillis)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = SipSpacing.PageMargin,
            end = SipSpacing.PageMargin,
            top = SipSpacing.GutterXs,
            bottom = 104.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        item(key = "recents_search") {
            PillSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Search people or numbers",
            )
            Spacer(modifier = Modifier.height(SipSpacing.GutterMd))
        }

        item(key = "recents_filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecentsFilterChip(
                    label = "All calls",
                    selected = filter == RecentsFilter.ALL,
                    onClick = { filter = RecentsFilter.ALL },
                )
                RecentsFilterChip(
                    label = "Missed",
                    selected = filter == RecentsFilter.MISSED,
                    onClick = { filter = RecentsFilter.MISSED },
                )
            }
            Spacer(modifier = Modifier.height(SipSpacing.GutterMd))
        }

        if (sections.isEmpty()) {
            item(key = "recents_empty") {
                EmptyRecentsCard(
                    message = when {
                        searchQuery.isNotBlank() -> "No matching calls for \"$searchQuery\". Try another name or number."
                        filter == RecentsFilter.MISSED -> "No missed calls recorded yet."
                        else -> "No recent calls yet. Place a call from Keypad or Contacts to see history here."
                    },
                )
            }
        } else {
            sections.forEach { section ->
                item(key = "header_${section.title}") {
                    Text(
                        text = section.title,
                        style = SipTypeTokens.TitleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            start = SipSpacing.GutterXs,
                            top = SipSpacing.GutterSm,
                            bottom = SipSpacing.GutterXs,
                        ),
                    )
                }

                itemsIndexed(
                    items = section.items,
                    key = { idx, group -> "${section.title}_${group.number}_${group.lastStartedAt}_$idx" },
                ) { index, group ->
                    val shape = when {
                        section.items.size == 1 -> SipShapeTokens.Large
                        index == 0 -> SipShapeTokens.GroupTop
                        index == section.items.lastIndex -> SipShapeTokens.GroupBottom
                        else -> SipShapeTokens.ExtraSmall
                    }
                    val rowKey = "${section.title}_${group.number}_${group.lastStartedAt}_$index"
                    RecentCallRow(
                        group = group,
                        shape = shape,
                        nowMillis = nowMillis,
                        expanded = expandedRowKey == rowKey,
                        onToggleExpand = {
                            expandedRowKey = if (expandedRowKey == rowKey) null else rowKey
                        },
                        onRowClick = { onSelectRecent(group) },
                        onCallClick = { onCallTarget(group.number, group.displayName) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentsFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "FilterChipBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "FilterChipFg",
    )

    Row(
        modifier = modifier
            .height(36.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.93f)
            .clip(SipShapeTokens.Full)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = SipSpacing.GutterLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = SipMotion.expandHorizontalEnter(),
            exit = SipMotion.shrinkHorizontalExit(),
        ) {
            Icon(
                imageVector = SipIcons.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = SipTypeTokens.LabelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

private fun bucketRecentsByDay(
    groups: List<RecentCallGroup>,
    nowMillis: Long,
): List<DaySection> {
    if (groups.isEmpty()) return emptyList()
    val dayMs = 86_400_000L
    val currentDay = nowMillis / dayMs
    val today = ArrayList<RecentCallGroup>()
    val yesterday = ArrayList<RecentCallGroup>()
    val earlier = ArrayList<RecentCallGroup>()

    for (group in groups) {
        val groupDay = group.lastStartedAt / dayMs
        when {
            group.lastStartedAt <= 0L || groupDay >= currentDay -> today.add(group)
            groupDay == currentDay - 1L -> yesterday.add(group)
            else -> earlier.add(group)
        }
    }

    return buildList {
        if (today.isNotEmpty()) add(DaySection("Today", today))
        if (yesterday.isNotEmpty()) add(DaySection("Yesterday", yesterday))
        if (earlier.isNotEmpty()) add(DaySection("Earlier", earlier))
    }
}

@Composable
fun RecentsHeaderRow(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionOverline("Today")
        Text(
            text = "$count recent",
            style = SipTypeTokens.LabelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SipSpacing.GutterXs),
        )
    }
}

@Composable
fun EmptyRecentsCard(
    message: String = "No recent calls yet",
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.Large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterXl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        Icon(
            imageVector = SipIcons.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = message,
            style = SipTypeTokens.BodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun RecentCallRow(
    group: RecentCallGroup,
    onRowClick: () -> Unit,
    onCallClick: () -> Unit,
    shape: Shape = SipShapeTokens.ExtraSmall,
    nowMillis: Long = remember(group.lastStartedAt) { currentEpochMs() },
    expanded: Boolean? = null,
    onToggleExpand: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var localExpanded by remember { mutableStateOf(false) }
    val isExpanded = expanded ?: localExpanded
    val toggleExpand = onToggleExpand ?: { localExpanded = !localExpanded }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = SipMotion.FastSpatialFloat,
        label = "RecentChevronRotation",
    )
    val isMissed = group.direction == CallDirection.MISSED
    val dirLabel = RecentsGrouper.directionLabel(group.direction)
    val timeLabel = if (group.lastStartedAt > 0L) {
        RecentsGrouper.relativeTime(group.lastStartedAt, nowMillis)
    } else {
        ""
    }
    val statusText = if (timeLabel.isNotBlank()) "$dirLabel · $timeLabel" else dirLabel
    val metaParts = buildList {
        if (group.displayName.isNotBlank() && group.number != group.displayName) {
            add(group.number)
        }
        if (group.count > 1) {
            add("${group.count} calls")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onRowClick)
                .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            MonogramAvatar(label = group.label, size = 44.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = group.label,
                    style = SipTypeTokens.TitleMedium,
                    color = if (isMissed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaParts.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                    ) {
                        Icon(
                            imageVector = if (isMissed) SipIcons.CallReceived else SipIcons.CallMade,
                            contentDescription = null,
                            tint = if (isMissed) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            modifier = Modifier.padding(start = SipSpacing.GutterSm),
        ) {
            val expandInteraction = remember { MutableInteractionSource() }
            val callInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .expressivePressScale(expandInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = expandInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (isExpanded) "Collapse call details" else "Expand call details",
                        onClick = toggleExpand,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse call details" else "Expand call details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .expressivePressScale(callInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = callInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Call ${group.label}",
                        onClick = onCallClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.Call,
                    contentDescription = "Call ${group.label}",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = SipMotion.expandVerticalEnter(),
            exit = SipMotion.shrinkVerticalExit(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = SipSpacing.GutterLg,
                        end = SipSpacing.GutterLg,
                        bottom = SipSpacing.GutterMd,
                    ),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                val detailSummary = buildString {
                    append(group.number)
                    append(" · ")
                    append(if (group.count == 1) "1 call" else "${group.count} calls")
                    if (group.totalDurationSec > 0L) {
                        append(" · ${CallRates.formatDurationCompact(group.totalDurationSec)}")
                    }
                }
                Text(
                    text = detailSummary,
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    TextButton(
                        onClick = onCallClick,
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Icon(
                            imageVector = SipIcons.Call,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(SipSpacing.GutterXs))
                        Text("Call", style = SipTypeTokens.LabelLarge)
                    }
                    TextButton(
                        onClick = onRowClick,
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Icon(
                            imageVector = SipIcons.Dialpad,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(SipSpacing.GutterXs))
                        Text("Edit in keypad", style = SipTypeTokens.LabelLarge)
                    }
                }
            }
        }
    }
}
