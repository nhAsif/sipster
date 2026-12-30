package org.sipster.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sipster.theme.SipShapeTokens
import org.sipster.ui.icons.SipIcons
import org.sipster.util.SipLogger

/**
 * In-app live SIP signaling and diagnostic log viewer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityLogScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val logs by SipLogger.logs.collectAsState()
    val listState = rememberLazyListState()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var query by remember { mutableStateOf("") }
    var errorsOnly by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val filteredLogs = remember(logs, query, errorsOnly) {
        val needle = query.trim()
        logs.filter { line ->
            (!errorsOnly || line.contains("[ERROR]", ignoreCase = true) || line.contains("fail", ignoreCase = true)) &&
                (needle.isEmpty() || line.contains(needle, ignoreCase = true))
        }
    }

    LaunchedEffect(filteredLogs.size) {
        if (filteredLogs.isNotEmpty()) {
            listState.animateScrollToItem(filteredLogs.lastIndex)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Activity Log") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(SipIcons.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(filteredLogs.joinToString("\n")))
                            onMessage("Logs copied to clipboard")
                        },
                        enabled = filteredLogs.isNotEmpty(),
                    ) {
                        Text("Copy")
                    }
                    TextButton(
                        onClick = { showClearDialog = true },
                        enabled = logs.isNotEmpty(),
                    ) {
                        Text("Clear")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter logs…") },
                    singleLine = true,
                    shape = SipShapeTokens.Full,
                    leadingIcon = { Icon(SipIcons.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(SipIcons.Close, contentDescription = "Clear filter")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = errorsOnly,
                    onClick = { errorsOnly = !errorsOnly },
                    label = { Text("Errors") },
                    leadingIcon = if (errorsOnly) {
                        {
                            Icon(
                                imageVector = SipIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    shape = if (errorsOnly) SipShapeTokens.Full else SipShapeTokens.Medium,
                    border = null,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (logs.isEmpty()) "No SIP activity recorded yet" else "No matching log entries",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    val errorColor = MaterialTheme.colorScheme.error
                    val warnColor = MaterialTheme.colorScheme.tertiary
                    val okColor = MaterialTheme.colorScheme.primary
                    val cdrColor = MaterialTheme.colorScheme.secondary
                    val defaultColor = MaterialTheme.colorScheme.onSurface
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                    ) {
                        items(filteredLogs) { logLine ->
                            val color = when {
                                logLine.contains("[ERROR]") || logLine.contains("failed", ignoreCase = true) -> errorColor
                                logLine.contains("Unregistered", ignoreCase = true) || logLine.contains("Offline", ignoreCase = true) -> warnColor
                                logLine.contains("Registered", ignoreCase = true) || logLine.contains("ACTIVE", ignoreCase = true) -> okColor
                                logLine.contains("[CDR]") -> cdrColor
                                else -> defaultColor
                            }
                            Text(
                                text = logLine,
                                color = color,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Activity Logs?") },
            text = { Text("Remove all recorded diagnostic SIP activity logs?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        SipLogger.clear()
                        showClearDialog = false
                    },
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
