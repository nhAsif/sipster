package org.sipster.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sipster.domain.RecentsGrouper
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens
import org.sipster.theme.expressivePressScale
import org.sipster.ui.icons.SipIcons

/**
 * M3E section label used above grouped cards (`Today`, `Accounts`, `Today on server`).
 */
@Composable
fun SectionOverline(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = SipTypeTokens.LabelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = SipSpacing.GutterXs),
    )
}

/**
 * Expressive M3E switch (`52x32dp` pill track, thick `24dp` thumb with check icon when active,
 * `16dp` thumb inside `2dp` outline track when inactive).
 */
@Composable
fun M3ESwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "SwitchTrackColor",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.outline
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "SwitchThumbColor",
    )
    val thumbSize by animateDpAsState(
        targetValue = when {
            pressed -> 28.dp
            checked -> 24.dp
            else -> 16.dp
        },
        animationSpec = SipMotion.FastSpatialDp,
        label = "SwitchThumbSize",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) {
            if (pressed) 20.dp else 24.dp
        } else {
            if (pressed) 2.dp else 6.dp
        },
        animationSpec = SipMotion.FastSpatialDp,
        label = "SwitchThumbOffset",
    )

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 32.dp)
            .clip(SipShapeTokens.Full)
            .background(trackColor)
            .then(
                if (!checked) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.outline, SipShapeTokens.Full)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                stateDescription = if (checked) "On" else "Off"
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = thumbOffset.toPx() }
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = checked,
                enter = scaleIn(animationSpec = SipMotion.FastSpatialFloat) + fadeIn(animationSpec = SipMotion.FastEffectsFloat),
                exit = scaleOut(animationSpec = SipMotion.FastSpatialFloat) + fadeOut(animationSpec = SipMotion.FastEffectsFloat),
            ) {
                Icon(
                    imageVector = SipIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * Circular monogram avatar with deterministic M3E tonal container colors
 * (`secondaryContainer`, `tertiaryContainer`, `primaryContainer`) and optional outer ring.
 */
@Composable
fun MonogramAvatar(
    label: String,
    size: Dp = 40.dp,
    ringWidth: Dp = 0.dp,
    ringColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    largeText: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val initial = RecentsGrouper.initial(label)
    val paletteIndex = remember(label) {
        val trimmed = label.trim()
        when {
            trimmed.startsWith("+") -> 0
            trimmed.firstOrNull()?.isLetter() == true -> 1
            else -> kotlin.math.abs(trimmed.hashCode()) % 3
        }
    }
    val (bg, fg) = when (paletteIndex) {
        0 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        1 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (ringWidth > 0.dp) {
                    Modifier.border(ringWidth, ringColor, CircleShape)
                } else {
                    Modifier
                },
            )
            .padding(ringWidth)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = if (largeText) SipTypeTokens.DisplayLarge else SipTypeTokens.TitleMedium,
            color = fg,
            maxLines = 1,
        )
    }
}

private data class DialpadKeySpec(
    val digit: String,
    val letters: String,
    val longPressDigit: String? = null,
)

private val DIALPAD_ROWS: List<List<DialpadKeySpec>> = listOf(
    listOf(
        DialpadKeySpec("1", " "),
        DialpadKeySpec("2", "ABC"),
        DialpadKeySpec("3", "DEF"),
    ),
    listOf(
        DialpadKeySpec("4", "GHI"),
        DialpadKeySpec("5", "JKL"),
        DialpadKeySpec("6", "MNO"),
    ),
    listOf(
        DialpadKeySpec("7", "PQRS"),
        DialpadKeySpec("8", "TUV"),
        DialpadKeySpec("9", "WXYZ"),
    ),
    listOf(
        DialpadKeySpec("*", ""),
        DialpadKeySpec("0", "+", longPressDigit = "+"),
        DialpadKeySpec("#", ""),
    ),
)

/**
 * 3x4 M3E squircle keypad (`28.dp` resting -> `16.dp` + `0.95f` scale on press).
 */
@Composable
fun DialpadGrid(
    onKeyPress: (String) -> Unit,
    allowPlusLongPress: Boolean = true,
    showSubLabelsOnOne: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        for (row in DIALPAD_ROWS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                for (key in row) {
                    DialpadKeyButton(
                        spec = key,
                        showOneSpacer = showSubLabelsOnOne,
                        onPress = { onKeyPress(key.digit) },
                        onLongPress = if (allowPlusLongPress && key.longPressDigit != null) {
                            { onKeyPress(key.longPressDigit) }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialpadKeyButton(
    spec: DialpadKeySpec,
    showOneSpacer: Boolean,
    onPress: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 16.dp else 28.dp,
        animationSpec = SipMotion.FastSpatialDp,
        label = "DialpadKeyCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = SipMotion.FastSpatialFloat,
        label = "DialpadKeyScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "DialpadKeyBg",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Column(
        modifier = modifier
            .height(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Dial ${spec.digit}",
                onClick = onPress,
                onLongClick = onLongPress,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = spec.digit,
            style = SipTypeTokens.HeadlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when {
            spec.letters.isNotEmpty() && spec.letters != " " -> {
                Text(
                    text = spec.letters,
                    style = SipTypeTokens.LabelSmall.copy(
                        letterSpacing = if (spec.letters == "+") 0.sp else 1.2.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            spec.letters == " " && showOneSpacer -> {
                Text(
                    text = " ",
                    style = SipTypeTokens.LabelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

/**
 * Active-call 3x2 grid tile that morphs from `28.dp` `surfaceContainerHigh` squircle
 * to `CircleShape` `primary` pill when active.
 */
@Composable
fun CallActionTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "CallTileBg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = SipMotion.FastEffectsColor,
        label = "CallTileFg",
    )
    val corner by animateDpAsState(
        targetValue = if (active) 999.dp else 28.dp,
        animationSpec = SipMotion.FastSpatialDp,
        label = "CallTileCorner",
    )

    Column(
        modifier = modifier
            .expressivePressScale(interactionSource, pressedScale = 0.93f)
            .clip(RoundedCornerShape(corner))
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                stateDescription = if (active) "Active" else "Inactive"
            }
            .padding(vertical = SipSpacing.GutterMd, horizontal = SipSpacing.GutterSm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterXs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = SipTypeTokens.LabelSmall,
            color = fgColor,
            maxLines = 1,
        )
    }
}

/**
 * Full-pill expressive search bar matching the Phone app screenshot (`surfaceContainerHigh`,
 * leading magnifying glass, clear button when non-empty).
 */
@Composable
fun PillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(SipShapeTokens.Full)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = SipSpacing.GutterLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        Icon(
            imageVector = SipIcons.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = SipTypeTokens.BodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = SipTypeTokens.BodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = scaleIn(animationSpec = SipMotion.FastSpatialFloat) + fadeIn(animationSpec = SipMotion.FastEffectsFloat),
            exit = scaleOut(animationSpec = SipMotion.FastSpatialFloat) + fadeOut(animationSpec = SipMotion.FastEffectsFloat),
        ) {
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .expressivePressScale(clearInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Clear search",
                        onClick = { onQueryChange("") },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SipIcons.Close,
                    contentDescription = "Clear search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
