package org.sipster.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive Motion Physics System.
 *
 * Follows the Material Design 3 motion specification:
 * - **Spatial** springs move, resize, or morph components and are underdamped (< 1.0)
 *   for natural physical momentum and subtle bounce.
 * - **Effects** springs drive non-spatial properties (opacity, color, tint) and are
 *   critically damped (1.0) so values never overshoot.
 * - **Transitions** (enter/exit/shared-axis screen switches) use M3 emphasized easing
 *   curves with tight durations so full-screen switches complete cleanly in ~260ms
 *   instead of dragging out two overlapping full-screen layers.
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

    // Material Design 3 transition easing curves
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val StandardDecelerateEasing = CubicBezierEasing(0f, 0f, 0f, 1f)

    // Snappy transition durations tuned for 60–120fps screen responsiveness
    const val DurationScreenEnterMs = 260
    const val DurationScreenExitMs = 150
    const val DurationScreenParallaxMs = 240
    const val DurationModalEnterMs = 280
    const val DurationModalExitMs = 180
    const val DurationFadeEnterMs = 200
    const val DurationFadeExitMs = 120
    const val DurationPagerScrollMs = 240
    const val DurationTitleMs = 200
    const val DurationNavMs = 220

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

    // Pre-allocated typed specs with tight visibility thresholds to stop wasted tail frames
    val FastSpatialFloat: SpringSpec<Float> = fastSpatial(visibilityThreshold = 0.002f)
    val DefaultSpatialFloat: SpringSpec<Float> = defaultSpatial(visibilityThreshold = 0.002f)
    val SlowSpatialFloat: SpringSpec<Float> = slowSpatial(visibilityThreshold = 0.002f)

    val FastSpatialDp: SpringSpec<Dp> = fastSpatial(visibilityThreshold = 0.25.dp)
    val DefaultSpatialDp: SpringSpec<Dp> = defaultSpatial(visibilityThreshold = 0.25.dp)

    val FastSpatialIntOffset: SpringSpec<IntOffset> = fastSpatial()
    val DefaultSpatialIntOffset: SpringSpec<IntOffset> = defaultSpatial()
    val SlowSpatialIntOffset: SpringSpec<IntOffset> = slowSpatial()

    val FastEffectsFloat: SpringSpec<Float> = fastEffects(visibilityThreshold = 0.005f)
    val DefaultEffectsFloat: SpringSpec<Float> = defaultEffects(visibilityThreshold = 0.005f)
    val SlowEffectsFloat: SpringSpec<Float> = slowEffects(visibilityThreshold = 0.005f)

    val FastEffectsColor: SpringSpec<Color> = fastEffects()
    val DefaultEffectsColor: SpringSpec<Color> = defaultEffects()
    val SlowEffectsColor: SpringSpec<Color> = slowEffects()

    // Pre-allocated transition tween specs (zero allocations during screen switches)
    val ScreenEnterOffsetSpec: TweenSpec<IntOffset> = tween(
        durationMillis = DurationScreenEnterMs,
        easing = EmphasizedDecelerateEasing,
    )
    val ScreenExitOffsetSpec: TweenSpec<IntOffset> = tween(
        durationMillis = DurationScreenParallaxMs,
        easing = EmphasizedEasing,
    )
    val ScreenEnterFadeSpec: TweenSpec<Float> = tween(
        durationMillis = 180,
        easing = EmphasizedDecelerateEasing,
    )
    val ScreenExitFadeSpec: TweenSpec<Float> = tween(
        durationMillis = DurationScreenExitMs,
        easing = EmphasizedAccelerateEasing,
    )
    val ModalEnterOffsetSpec: TweenSpec<IntOffset> = tween(
        durationMillis = DurationModalEnterMs,
        easing = EmphasizedDecelerateEasing,
    )
    val ModalExitOffsetSpec: TweenSpec<IntOffset> = tween(
        durationMillis = DurationModalExitMs,
        easing = EmphasizedAccelerateEasing,
    )
    val FadeCrossEnterSpec: TweenSpec<Float> = tween(
        durationMillis = DurationFadeEnterMs,
        easing = EmphasizedDecelerateEasing,
    )
    val FadeCrossExitSpec: TweenSpec<Float> = tween(
        durationMillis = DurationFadeExitMs,
        easing = EmphasizedAccelerateEasing,
    )
    val PagerScrollSpec: TweenSpec<Float> = tween(
        durationMillis = DurationPagerScrollMs,
        easing = EmphasizedDecelerateEasing,
    )
    // Critically damped spring for HorizontalPager.animateScrollToPage so tap transitions
    // match native swipe physics, support velocity-preserving interruption, and never overshoot.
    val PagerScrollSpring: SpringSpec<Float> = spring(
        dampingRatio = 1.0f,
        stiffness = 560f,
    )
    val TitleEnterOffsetSpec: TweenSpec<IntOffset> = tween(
        durationMillis = DurationTitleMs,
        easing = EmphasizedDecelerateEasing,
    )
    val TitleExitOffsetSpec: TweenSpec<IntOffset> = tween(
        durationMillis = 110,
        easing = EmphasizedAccelerateEasing,
    )
    val NavPillSpec: TweenSpec<Float> = tween(
        durationMillis = DurationNavMs,
        easing = EmphasizedDecelerateEasing,
    )

    /**
     * Full-screen [ContentTransform] with `sizeTransform = null` to avoid per-frame
     * bounds animation and extra clip layers on `fillMaxSize()` destinations.
     */
    fun screenTransform(
        enter: EnterTransition,
        exit: ExitTransition,
        targetZIndex: Float = 0f,
    ): ContentTransform = ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        targetContentZIndex = targetZIndex,
        sizeTransform = null,
    )

    // Reusable M3E shared-axis transition presets
    fun slideForwardEnter(fractionDivisor: Int = 6): EnterTransition =
        slideInHorizontally(animationSpec = ScreenEnterOffsetSpec) { it / fractionDivisor } +
            fadeIn(animationSpec = ScreenEnterFadeSpec, initialAlpha = 0.2f)

    fun slideForwardExit(fractionDivisor: Int = 10): ExitTransition =
        slideOutHorizontally(animationSpec = ScreenExitOffsetSpec) { -it / fractionDivisor } +
            fadeOut(animationSpec = ScreenExitFadeSpec)

    fun slideBackEnter(fractionDivisor: Int = 10): EnterTransition =
        slideInHorizontally(animationSpec = ScreenEnterOffsetSpec) { -it / fractionDivisor } +
            fadeIn(animationSpec = ScreenEnterFadeSpec, initialAlpha = 0.35f)

    fun slideBackExit(fractionDivisor: Int = 6): ExitTransition =
        slideOutHorizontally(animationSpec = ScreenExitOffsetSpec) { it / fractionDivisor } +
            fadeOut(animationSpec = ScreenExitFadeSpec)

    fun modalVerticalEnter(fractionDivisor: Int = 8): EnterTransition =
        slideInVertically(animationSpec = ModalEnterOffsetSpec) { it / fractionDivisor } +
            scaleIn(initialScale = 0.97f, animationSpec = tween(DurationModalEnterMs, easing = EmphasizedDecelerateEasing)) +
            fadeIn(animationSpec = ScreenEnterFadeSpec)

    fun modalVerticalExit(fractionDivisor: Int = 8): ExitTransition =
        slideOutVertically(animationSpec = ModalExitOffsetSpec) { it / fractionDivisor } +
            fadeOut(animationSpec = ScreenExitFadeSpec)

    fun overlayPopEnter(): EnterTransition =
        scaleIn(initialScale = 0.94f, animationSpec = tween(DurationFadeEnterMs, easing = EmphasizedDecelerateEasing)) +
            fadeIn(animationSpec = FadeCrossEnterSpec)

    fun overlayPopExit(): ExitTransition =
        scaleOut(targetScale = 0.96f, animationSpec = tween(DurationFadeExitMs, easing = EmphasizedAccelerateEasing)) +
            fadeOut(animationSpec = FadeCrossExitSpec)

    fun expandVerticalEnter(): EnterTransition =
        expandVertically(animationSpec = defaultSpatial()) +
            fadeIn(animationSpec = FadeCrossEnterSpec)

    fun shrinkVerticalExit(): ExitTransition =
        shrinkVertically(animationSpec = defaultSpatial()) +
            fadeOut(animationSpec = FadeCrossExitSpec)

    fun expandHorizontalEnter(): EnterTransition =
        expandHorizontally(animationSpec = defaultSpatial()) +
            fadeIn(animationSpec = FadeCrossEnterSpec)

    fun shrinkHorizontalExit(): ExitTransition =
        shrinkHorizontally(animationSpec = defaultSpatial()) +
            fadeOut(animationSpec = FadeCrossExitSpec)

    fun fadeCrossEnter(): EnterTransition = fadeIn(animationSpec = FadeCrossEnterSpec)
    fun fadeCrossExit(): ExitTransition = fadeOut(animationSpec = FadeCrossExitSpec)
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
