package org.sipster.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.sipster.domain.AudioCodecId
import org.sipster.domain.AudioCodecs
import org.sipster.domain.CodecPreset
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.ui.components.SectionOverline
import org.sipster.ui.icons.SipIcons

/**
 * Dedicated Audio Codecs screen exposing Opus, G.722, G.711 (PCMA/PCMU), G.729, and GSM
 * alongside quick negotiation presets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioCodecScreen(
    selectedCodecPreference: String,
    onSelectCodecPreference: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCodec = AudioCodecs.fromPreferenceKey(selectedCodecPreference)
    val activePreset = AudioCodecs.presetForPreference(selectedCodecPreference)
    val hasFallback = activeCodec == null || activeCodec.isUniversalFallback || activePreset != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SipSpacing.GutterSm, vertical = SipSpacing.GutterSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = SipIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Audio Codecs",
                    style = SipTypeTokens.HeadlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Active: ${AudioCodecs.displayLabel(selectedCodecPreference)}",
                    style = SipTypeTokens.BodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!selectedCodecPreference.equals("auto", ignoreCase = true)) {
                TextButton(onClick = { onSelectCodecPreference("auto") }) {
                    Text(
                        text = "Auto",
                        style = SipTypeTokens.LabelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = SipSpacing.PageMargin,
                end = SipSpacing.PageMargin,
                top = SipSpacing.GutterSm,
                bottom = SipSpacing.GutterXl,
            ),
            verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
        ) {
            item(key = "codec_info") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SipShapeTokens.Large)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                        .padding(SipSpacing.GutterLg),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
                    ) {
                        Icon(
                            imageVector = SipIcons.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Opus and G.722 deliver HD wideband voice when supported by your provider; G.711 (PCMA/PCMU), G.729, and GSM provide reliable fallback across mobile and carrier networks.",
                            style = SipTypeTokens.BodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            item(key = "codec_presets") {
                Column(verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm)) {
                    SectionOverline("Quick presets")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
                    ) {
                        CodecPreset.entries.forEach { preset ->
                            val selected = activePreset == preset
                            Box(
                                modifier = Modifier
                                    .clip(SipShapeTokens.Full)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        onSelectCodecPreference(preset.preferenceKey)
                                    }
                                    .padding(horizontal = SipSpacing.GutterLg, vertical = SipSpacing.GutterSm),
                            ) {
                                Text(
                                    text = preset.title,
                                    style = SipTypeTokens.LabelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                    if (activePreset != null) {
                        Text(
                            text = activePreset.subtitle,
                            style = SipTypeTokens.BodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!hasFallback) {
                item(key = "codec_fallback_warning") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SipShapeTokens.Medium)
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(SipSpacing.GutterMd),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Keep a standard codec (G.711 or G.729) available so providers don't reject calls.",
                            style = SipTypeTokens.BodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onSelectCodecPreference("auto") }) {
                            Text(
                                text = "Fix",
                                style = SipTypeTokens.LabelLarge,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            item(key = "codec_list_header") {
                SectionOverline("Available codecs")
            }

            items(AudioCodecId.entries, key = { it.name }) { codec ->
                val isSelected = activeCodec == codec ||
                    (selectedCodecPreference.equals("pcmu_only", ignoreCase = true) && codec == AudioCodecId.PCMU)
                CodecOptionCard(
                    codec = codec,
                    isSelected = isSelected,
                    onClick = { onSelectCodecPreference(codec.key) },
                )
            }
        }
    }
}

@Composable
private fun CodecOptionCard(
    codec: AudioCodecId,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SipShapeTokens.Medium)
            .background(
                if (isSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(SipSpacing.GutterLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelected) {
                Icon(
                    imageVector = SipIcons.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
            ) {
                Text(
                    text = codec.displayName,
                    style = SipTypeTokens.TitleMedium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (codec.isWideband) {
                    Box(
                        modifier = Modifier
                            .clip(SipShapeTokens.Full)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "HD",
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (codec.isUniversalFallback) {
                    Box(
                        modifier = Modifier
                            .clip(SipShapeTokens.Full)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "Fallback",
                            style = SipTypeTokens.LabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = codec.description,
                style = SipTypeTokens.BodyMedium,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${codec.clockRateHz / 1000} kHz",
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(SipSpacing.GutterMd))
                Text(
                    text = codec.bandwidthKbps,
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(SipSpacing.GutterMd))
                Text(
                    text = "MOS ${codec.estimatedMos}",
                    style = SipTypeTokens.MonoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
