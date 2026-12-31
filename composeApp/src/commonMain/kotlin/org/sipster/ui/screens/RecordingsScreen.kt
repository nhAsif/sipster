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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sipster.domain.CallRates
import org.sipster.domain.RecordingFileNames
import org.sipster.storage.CallDirection
import org.sipster.storage.RecordingEntry
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.icons.SipIcons

/**
 * Dedicated manager screen for saved WAV call recordings with line-name + phone-number
 * filenames, inline play/pause controls, sharing, and confirmed deletion.
 */
@Composable
fun RecordingsScreen(
    recordings: List<RecordingEntry>,
    onBack: () -> Unit,
    onDeleteRecording: (Long) -> Unit,
    onOpenRecording: ((String) -> Unit)? = null,
    onShareRecording: ((String) -> Unit)? = null,
    onPlayPauseRecording: ((path: String, onComplete: () -> Unit) -> Boolean)? = null,
    onStopPlayback: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var playingPath by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<RecordingEntry?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            if (playingPath != null) {
                onStopPlayback?.invoke()
                playingPath = null
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SipSpacing.GutterSm, vertical = SipSpacing.GutterSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            IconButton(onClick = {
                if (playingPath != null) {
                    onStopPlayback?.invoke()
                    playingPath = null
                }
                onBack()
            }) {
                Icon(
                    imageVector = SipIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recordings",
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val totalBytes = remember(recordings) { recordings.sumOf { it.sizeBytes } }
                val countLabel = if (recordings.size == 1) "1 recording" else "${recordings.size} recordings"
                Text(
                    text = if (recordings.isEmpty()) "WAV call archive" else "$countLabel · ${RecordingFileNames.formatFileSize(totalBytes)}",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (recordings.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                ) {
                    Icon(
                        imageVector = SipIcons.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "No recordings yet",
                        style = SipTypeTokens.TitleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Tap Record during a call or enable Auto-record in Settings.",
                        style = SipTypeTokens.BodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = SipSpacing.PageMargin,
                    end = SipSpacing.PageMargin,
                    top = SipSpacing.GutterSm,
                    bottom = SipSpacing.GutterXl,
                ),
                verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            ) {
                items(recordings, key = { it.id }) { entry ->
                    val isPlaying = playingPath == entry.filePath
                    RecordingCard(
                        entry = entry,
                        isPlaying = isPlaying,
                        onPlayToggle = {
                            if (isPlaying) {
                                onStopPlayback?.invoke()
                                playingPath = null
                            } else if (onPlayPauseRecording != null) {
                                val started = onPlayPauseRecording(entry.filePath) {
                                    if (playingPath == entry.filePath) {
                                        playingPath = null
                                    }
                                }
                                playingPath = if (started) entry.filePath else null
                            } else {
                                onOpenRecording?.invoke(entry.filePath)
                            }
                        },
                        onShare = onShareRecording?.let { share -> { share(entry.filePath) } },
                        onDelete = { pendingDelete = entry },
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Recording?") },
            text = {
                Text("Permanently delete ${RecordingFileNames.displayFileName(target)}? This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (playingPath == target.filePath) {
                            onStopPlayback?.invoke()
                            playingPath = null
                        }
                        onDeleteRecording(target.id)
                        pendingDelete = null
                    },
                ) {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun RecordingCard(
    entry: RecordingEntry,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onShare: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val fileName = remember(entry.filePath, entry.number) {
        RecordingFileNames.displayFileName(entry)
    }
    val dirLabel = when (entry.direction) {
        CallDirection.INCOMING -> "Incoming"
        CallDirection.MISSED -> "Missed"
        else -> "Outgoing"
    }
    val metaLine = "$dirLabel · ${CallRates.formatDurationCompact(entry.durationSec)} · ${RecordingFileNames.formatFileSize(entry.sizeBytes)}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.Medium)
            .background(
                if (isPlaying) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(
                role = Role.Button,
                onClickLabel = if (isPlaying) "Pause recording" else "Play recording",
                onClick = onPlayToggle,
            )
            .padding(SipSpacing.GutterMd),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPlaying) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) SipIcons.Pause else SipIcons.GraphicEq,
                    contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                    tint = if (isPlaying) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName.ifBlank { entry.number },
                    style = SipTypeTokens.TitleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = fileName,
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = metaLine,
                style = SipTypeTokens.LabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onPlayToggle) {
                    Text(
                        text = if (isPlaying) "Stop" else "Play",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (onShare != null) {
                    Spacer(modifier = Modifier.width(2.dp))
                    TextButton(onClick = onShare) {
                        Text(
                            text = "Share",
                            style = SipTypeTokens.LabelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(2.dp))
                TextButton(onClick = onDelete) {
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
