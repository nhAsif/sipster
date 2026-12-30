package org.sipster.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.sipster.domain.CallQualitySnapshot
import org.sipster.domain.CallRates
import org.sipster.theme.LocalSipSemanticColors
import org.sipster.theme.SipMotion
import org.sipster.theme.SipShapeTokens
import org.sipster.theme.SipSpacing
import org.sipster.theme.SipTypeTokens

private const val BAR_COUNT = 4

@Composable
private fun signalColor(level: Int): Color {
    val semantics = LocalSipSemanticColors.current
    return when (level.coerceIn(0, 4)) {
        4 -> semantics.signalExcellent
        3 -> semantics.signalGood
        2 -> semantics.signalFair
        1 -> semantics.signalPoor
        else -> semantics.signalIdle
    }
}

fun signalQualityLabel(level: Int): String = when (level.coerceIn(0, 4)) {
    4 -> "Excellent"
    3 -> "Good"
    2 -> "Fair"
    1 -> "Poor"
    else -> "Connecting"
}

/**
 * Four rounded signal bars (like cellular bars) showing call quality `0..=4`.
 *
 * `4` = excellent, `3` = good, `2` = fair, `1` = poor, `0` = connecting.
 */
@Composable
fun SignalBars(
    level: Int,
    modifier: Modifier = Modifier,
) {
    val clamped = level.coerceIn(0, 4)
    val baseColor by animateColorAsState(
        targetValue = signalColor(clamped),
        animationSpec = SipMotion.DefaultEffectsColor,
        label = "SignalColor",
    )
    val animatedLevel by animateFloatAsState(
        targetValue = clamped.toFloat(),
        animationSpec = SipMotion.FastEffectsFloat,
        label = "SignalLevel",
    )
    val label = signalQualityLabel(clamped)

    Canvas(
        modifier = modifier
            .size(width = 18.dp, height = 14.dp)
            .semantics { contentDescription = "Signal quality: $label" },
    ) {
        val gap = size.width * 0.12f
        val barWidth = (size.width - gap * (BAR_COUNT - 1)) / BAR_COUNT
        val cornerRadius = minOf(barWidth, size.height) * 0.28f

        for (index in 0 until BAR_COUNT) {
            val barHeight = size.height * (0.4f + 0.2f * index)
            val left = index * (barWidth + gap)
            val top = size.height - barHeight
            val targetAlpha = when {
                clamped == 0 -> 0.28f
                else -> 0.24f + 0.76f * (animatedLevel - index).coerceIn(0f, 1f)
            }
            drawRoundRect(
                color = baseColor.copy(alpha = targetAlpha),
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            )
        }
    }
}

/**
 * Always-visible call quality pill showing [SignalBars], the quality label
 * (`Excellent`, `Good`, `Fair`, `Poor`, or `Connecting`), and live RTP telemetry
 * when packets have been received.
 */
@Composable
fun SignalQualityPill(
    quality: CallQualitySnapshot?,
    modifier: Modifier = Modifier,
) {
    val level = (quality?.signalLevel ?: 0).coerceIn(0, 4)
    val color by animateColorAsState(
        targetValue = signalColor(level),
        animationSpec = SipMotion.DefaultEffectsColor,
        label = "SignalPillColor",
    )
    val label = signalQualityLabel(level)

    Row(
        modifier = modifier
            .clip(SipShapeTokens.Full)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .animateContentSize(animationSpec = SipMotion.defaultSpatial())
            .padding(horizontal = SipSpacing.GutterMd, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterSm),
    ) {
        SignalBars(level = level)
        Text(
            text = label,
            style = SipTypeTokens.LabelSmall,
            color = color,
        )
        if (quality != null && quality.packetsRx > 0L && quality.mos > 0.0) {
            Text(
                text = "· MOS ${CallRates.formatOneDecimal(quality.mos)} · ${quality.rttMs.toInt()}ms RTT · ${quality.jitterMs.toInt()}ms jitter",
                style = SipTypeTokens.MonoSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
