package org.sipster.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.RecentCallGroup
import org.sipster.domain.RecentsGrouper
import org.sipster.storage.CallDirection
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.icons.SipIcons

/**
 * Mobile Recents screen matching `designs/sipster_m3e_recents/code.html`.
 */
@Composable
fun RecentsScreen(
    recentGroups: List<RecentCallGroup>,
    onCallTarget: (number: String, displayName: String) -> Unit,
    onSelectRecent: (RecentCallGroup) -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        item(key = "recents_header") {
            RecentsHeaderRow(count = recentGroups.size)
        }

        if (recentGroups.isEmpty()) {
            item(key = "recents_empty") {
                EmptyRecentsCard()
            }
        } else {
            item(key = "recents_grouped_list") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SipShapeTokens.Large),
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                ) {
                    for (group in recentGroups) {
                        RecentCallRow(
                            group = group,
                            onRowClick = { onSelectRecent(group) },
                            onCallClick = { onCallTarget(group.number, group.displayName) },
                        )
                    }
                }
            }
        }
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
fun EmptyRecentsCard(modifier: Modifier = Modifier) {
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
            text = "No recent calls yet",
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
    modifier: Modifier = Modifier,
) {
    val (dirIcon, dirTint) = when (group.direction) {
        CallDirection.INCOMING -> SipIcons.CallReceived to MaterialTheme.colorScheme.primary
        CallDirection.MISSED -> SipIcons.CallReceived to MaterialTheme.colorScheme.error
        else -> SipIcons.CallMade to MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.ExtraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainer)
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
            MonogramAvatar(label = group.label, size = 40.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = group.formattedTitle,
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
                ) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = null,
                        tint = dirTint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${RecentsGrouper.directionLabel(group.direction)} · ${group.number}",
                        style = SipTypeTokens.BodyMedium,
                        color = if (group.direction == CallDirection.MISSED) {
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

        Box(
            modifier = Modifier
                .padding(start = SipSpacing.GutterMd)
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Call ${group.label}",
                    onClick = onCallClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SipIcons.Call,
                contentDescription = "Call ${group.label}",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
