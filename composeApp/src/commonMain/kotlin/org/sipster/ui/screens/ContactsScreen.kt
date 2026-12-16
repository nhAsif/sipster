package org.sipster.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.ContactsMatcher
import org.sipster.storage.ContactEntry
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.components.MonogramAvatar
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.icons.SipIcons

/**
 * Mobile Contacts screen displaying synced/local contacts with search and quick call actions.
 */
@Composable
fun ContactsScreen(
    contacts: List<ContactEntry>,
    onCallTarget: (number: String, displayName: String) -> Unit,
    onSelectContact: (ContactEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredContacts = remember(contacts, searchQuery) {
        ContactsMatcher.filter(contacts, searchQuery)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = SipSpacing.PageMargin,
            end = SipSpacing.PageMargin,
            top = SipSpacing.GutterXs,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        item(key = "contacts_header") {
            ContactsHeaderRow(count = filteredContacts.size)
            Spacer(modifier = Modifier.height(SipSpacing.GutterSm))
        }

        item(key = "contacts_search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search contacts") },
                singleLine = true,
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        TextButton(onClick = { searchQuery = "" }) {
                            Text("Clear")
                        }
                    }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                shape = SipShapeTokens.Full,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(SipSpacing.GutterSm))
        }

        if (filteredContacts.isEmpty()) {
            item(key = "contacts_empty") {
                EmptyContactsCard(hasQuery = searchQuery.isNotBlank())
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
                )
            }
        }
    }
}

@Composable
private fun ContactsHeaderRow(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionOverline("Contacts")
        Text(
            text = if (count == 1) "1 contact" else "$count contacts",
            style = SipTypeTokens.LabelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SipSpacing.GutterXs),
        )
    }
}

@Composable
private fun EmptyContactsCard(
    hasQuery: Boolean,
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
            text = if (hasQuery) "No matching contacts" else "No contacts synced yet",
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

        Box(
            modifier = Modifier
                .padding(start = SipSpacing.GutterMd)
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(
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
