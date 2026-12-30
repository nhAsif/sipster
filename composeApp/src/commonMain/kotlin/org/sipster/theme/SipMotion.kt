package org.sipster.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * Material 3 Expressive Motion Physics System.
 *
 * Follows https://m3.material.io/styles/motion/overview/how-it-works:
 * - **Spatial** springs move, resize, or morph elements and are underdamped (< 1.0)
 *   for natural physical momentum and subtle bounce.
 * - **Effects** springs drive non-spatial properties (opacity, color, tint) and are
 *   critically damped (1.0) so values never overshoot.
 *
 * Speed tiers:
 * - **Fast**: small interactive controls (switches, chips, buttons, dialpad keys, icons)
 * - **Default**: partial-screen transitions (sheets, expandable cards, nav panels)
 * - **Slow**: full-screen transitions (navigation destinations, call stages, diagnostics)
 */
object SipMotion {
    // Spatial damping & stiffness tokens (Expressive preset)
    const val FastSpatialDamping = 0.6f
    const val FastSpatialStiffness = 800f

    const val DefaultSpatialDamping = 0.8f
    const val DefaultSpatialStiffness = 380f

    const val SlowSpatialDamping = 0.8f
    const val SlowSpatialStiffness = 200f

    // Effects damping & stiffness tokens (Critically damped — no overshoot)
    const val EffectsDamping = 1.0f
    const val FastEffectsStiffness = 3800f
    const val DefaultEffectsStiffness = 1600f
    const val SlowEffectsStiffness = 800f

    fun <T> fastSpatial(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = FastSpatialDamping,
        stiffness = FastSpatialStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> defaultSpatial(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = DefaultSpatialDamping,
        stiffness = DefaultSpatialStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> slowSpatial(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = SlowSpatialDamping,
        stiffness = SlowSpatialStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> fastEffects(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = EffectsDamping,
        stiffness = FastEffectsStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> defaultEffects(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = EffectsDamping,
        stiffness = DefaultEffectsStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> slowEffects(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = EffectsDamping,
        stiffness = SlowEffectsStiffness,
        visibilityThreshold = visibilityThreshold,
    )

    // Pre-allocated typed specs to avoid per-recomposition SpringSpec allocations
    val FastSpatialFloat: SpringSpec<Float> = fastSpatial()
    val DefaultSpatialFloat: SpringSpec<Float> = defaultSpatial()
    val SlowSpatialFloat: SpringSpec<Float> = slowSpatial()

    val FastSpatialDp: SpringSpec<Dp> = fastSpatial()
    val DefaultSpatialDp: SpringSpec<Dp> = defaultSpatial()

    val FastSpatialIntOffset: SpringSpec<IntOffset> = fastSpatial()
    val DefaultSpatialIntOffset: SpringSpec<IntOffset> = defaultSpatial()
    val SlowSpatialIntOffset: SpringSpec<IntOffset> = slowSpatial()

    val FastEffectsFloat: SpringSpec<Float> = fastEffects()
    val DefaultEffectsFloat: SpringSpec<Float> = defaultEffects()
    val SlowEffectsFloat: SpringSpec<Float> = slowEffects()

    val FastEffectsColor: SpringSpec<Color> = fastEffects()
    val DefaultEffectsColor: SpringSpec<Color> = defaultEffects()
    val SlowEffectsColor: SpringSpec<Color> = slowEffects()

    // Reusable M3E transition presets
    fun slideForwardEnter(fractionDivisor: Int = 5): EnterTransition =
        slideInHorizontally(animationSpec = SlowSpatialIntOffset) { it / fractionDivisor } +
            fadeIn(animationSpec = DefaultEffectsFloat)

    fun slideForwardExit(fractionDivisor: Int = 8): ExitTransition =
        slideOutHorizontally(animationSpec = SlowSpatialIntOffset) { -it / fractionDivisor } +
            fadeOut(animationSpec = FastEffectsFloat)

    fun slideBackEnter(fractionDivisor: Int = 8): EnterTransition =
        slideInHorizontally(animationSpec = SlowSpatialIntOffset) { -it / fractionDivisor } +
            fadeIn(animationSpec = DefaultEffectsFloat)

    fun slideBackExit(fractionDivisor: Int = 5): ExitTransition =
        slideOutHorizontally(animationSpec = SlowSpatialIntOffset) { it / fractionDivisor } +
            fadeOut(animationSpec = FastEffectsFloat)

    fun modalVerticalEnter(fractionDivisor: Int = 6): EnterTransition =
        slideInVertically(animationSpec = SlowSpatialIntOffset) { it / fractionDivisor } +
            scaleIn(initialScale = 0.96f, animationSpec = DefaultSpatialFloat) +
            fadeIn(animationSpec = DefaultEffectsFloat)

    fun modalVerticalExit(fractionDivisor: Int = 6): ExitTransition =
        slideOutVertically(animationSpec = SlowSpatialIntOffset) { it / fractionDivisor } +
            fadeOut(animationSpec = FastEffectsFloat)

    fun overlayPopEnter(): EnterTransition =
        scaleIn(initialScale = 0.92f, animationSpec = DefaultSpatialFloat) +
            fadeIn(animationSpec = DefaultEffectsFloat)

    fun overlayPopExit(): ExitTransition =
        scaleOut(targetScale = 0.94f, animationSpec = FastSpatialFloat) +
            fadeOut(animationSpec = FastEffectsFloat)

    fun expandVerticalEnter(): EnterTransition =
        expandVertically(animationSpec = defaultSpatial()) +
            fadeIn(animationSpec = DefaultEffectsFloat)

    fun shrinkVerticalExit(): ExitTransition =
        shrinkVertically(animationSpec = defaultSpatial()) +
            fadeOut(animationSpec = FastEffectsFloat)

    fun expandHorizontalEnter(): EnterTransition =
        expandHorizontally(animationSpec = defaultSpatial()) +
            fadeIn(animationSpec = DefaultEffectsFloat)

    fun shrinkHorizontalExit(): ExitTransition =
        shrinkHorizontally(animationSpec = defaultSpatial()) +
            fadeOut(animationSpec = FastEffectsFloat)

    fun fadeCrossEnter(): EnterTransition = fadeIn(animationSpec = DefaultEffectsFloat)
    fun fadeCrossExit(): ExitTransition = fadeOut(animationSpec = FastEffectsFloat)
}

/**
 * GPU-accelerated press scale feedback using [SipMotion.FastSpatialFloat].
 *
 * Uses [graphicsLayer] so scale changes execute in the draw/layer phase
 * without triggering layout passes or sibling recompositions.
 */
@Composable
fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = SipMotion.FastSpatialFloat,
        label = "PressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
