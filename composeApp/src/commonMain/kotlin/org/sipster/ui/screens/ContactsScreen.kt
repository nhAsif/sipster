package org.sipster.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.ContactsMatcher
import org.sipster.storage.ContactEntry
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.components.PillSearchBar
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.icons.SipIcons

/**
 * Contacts screen displaying synced/local/imported contacts with search, CSV import, and quick call actions.
 */
@Composable
fun ContactsScreen(
    contacts: List<ContactEntry>,
    onCallTarget: (number: String, displayName: String) -> Unit,
    onSelectContact: (ContactEntry) -> Unit,
    isDesktop: Boolean = false,
    onImportCsv: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredContacts = remember(contacts, searchQuery) {
        ContactsMatcher.filter(contacts, searchQuery)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = if (isDesktop) {
                Modifier.widthIn(max = 1152.dp).fillMaxSize()
            } else {
                Modifier.fillMaxSize()
            },
            contentPadding = if (isDesktop) {
                PaddingValues(SipSpacing.GutterXl)
            } else {
                PaddingValues(
                    start = SipSpacing.PageMargin,
                    end = SipSpacing.PageMargin,
                    top = SipSpacing.GutterXs,
                    bottom = 104.dp,
                )
            },
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
        ) {
            item(key = "contacts_search") {
                PillSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search people or numbers",
                )
                Spacer(modifier = Modifier.height(SipSpacing.GutterMd))
            }

            item(key = "contacts_header") {
                ContactsHeaderRow(
                    count = filteredContacts.size,
                    onImportCsv = onImportCsv,
                )
                Spacer(modifier = Modifier.height(SipSpacing.GutterXs))
            }

            if (filteredContacts.isEmpty()) {
                item(key = "contacts_empty") {
                    EmptyContactsCard(
                        hasQuery = searchQuery.isNotBlank(),
                        canImportCsv = onImportCsv != null,
                    )
                }
            } else {
                itemsIndexed(
                    items = filteredContacts,
                    key = { _, contact -> contact.id },
                ) { index, contact ->
                    val shape = when {
                        filteredContacts.size == 1 -> SipShapeTokens.Large
                        index == 0 -> SipShapeTokens.GroupTop
                        index == filteredContacts.lastIndex -> SipShapeTokens.GroupBottom
                        else -> SipShapeTokens.ExtraSmall
                    }
                    ContactRow(
                        contact = contact,
                        shape = shape,
                        onRowClick = { onSelectContact(contact) },
                        onCallClick = { onCallTarget(contact.number, contact.displayName) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsHeaderRow(
    count: Int,
    onImportCsv: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            SectionOverline("Contacts")
            Text(
                text = if (count == 1) "1 contact" else "$count contacts",
                style = SipTypeTokens.LabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = SipSpacing.GutterXs),
            )
        }
        if (onImportCsv != null) {
            val importInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .expressivePressScale(importInteraction, pressedScale = 0.93f)
                    .clip(SipShapeTokens.Full)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable(
                        interactionSource = importInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Import contacts from CSV",
                        onClick = onImportCsv,
                    )
                    .padding(horizontal = SipSpacing.GutterMd, vertical = SipSpacing.GutterXs + 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
            ) {
                Icon(
                    imageVector = SipIcons.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Import CSV",
                    style = SipTypeTokens.LabelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun EmptyContactsCard(
    hasQuery: Boolean,
    canImportCsv: Boolean = false,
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
            imageVector = SipIcons.Person,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = when {
                hasQuery -> "No matching contacts. Try a different name or number."
                canImportCsv -> "No contacts yet. Import a Google Contacts CSV file to get started."
                else -> "No contacts synced yet. Sync device contacts or place a call to get started."
            },
            style = SipTypeTokens.BodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContactRow(
    contact: ContactEntry,
    shape: Shape,
    onRowClick: () -> Unit,
    onCallClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = contact.displayName.ifBlank { contact.number }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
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
            MonogramAvatar(label = title, size = 40.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (contact.number.isNotBlank() && contact.number != title) {
                    Text(
                        text = contact.number,
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val callInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .padding(start = SipSpacing.GutterMd)
                .size(44.dp)
                .expressivePressScale(callInteraction, pressedScale = 0.88f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(
                    interactionSource = callInteraction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = "Call $title",
                    onClick = onCallClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SipIcons.Call,
                contentDescription = "Call $title",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
