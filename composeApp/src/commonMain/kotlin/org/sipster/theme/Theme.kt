package org.sipster.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val SipDarkColorScheme: ColorScheme = darkColorScheme(
    primary = SipColors.DarkPrimary,
    onPrimary = SipColors.DarkOnPrimary,
    primaryContainer = SipColors.DarkPrimaryContainer,
    onPrimaryContainer = SipColors.DarkOnPrimaryContainer,
    secondary = SipColors.DarkSecondary,
    onSecondary = SipColors.DarkOnSecondary,
    secondaryContainer = SipColors.DarkSecondaryContainer,
    onSecondaryContainer = SipColors.DarkOnSecondaryContainer,
    tertiary = SipColors.DarkTertiary,
    onTertiary = SipColors.DarkOnTertiary,
    tertiaryContainer = SipColors.DarkTertiaryContainer,
    onTertiaryContainer = SipColors.DarkOnTertiaryContainer,
    error = SipColors.DarkError,
    onError = SipColors.DarkOnError,
    errorContainer = SipColors.DarkErrorContainer,
    onErrorContainer = SipColors.DarkOnErrorContainer,
    background = SipColors.DarkBackground,
    onBackground = SipColors.DarkOnBackground,
    surface = SipColors.DarkSurface,
    onSurface = SipColors.DarkOnSurface,
    surfaceVariant = SipColors.DarkSurfaceVariant,
    onSurfaceVariant = SipColors.DarkOnSurfaceVariant,
    surfaceDim = SipColors.DarkSurfaceDim,
    surfaceBright = SipColors.DarkSurfaceBright,
    surfaceContainerLowest = SipColors.DarkSurfaceContainerLowest,
    surfaceContainerLow = SipColors.DarkSurfaceContainerLow,
    surfaceContainer = SipColors.DarkSurfaceContainer,
    surfaceContainerHigh = SipColors.DarkSurfaceContainerHigh,
    surfaceContainerHighest = SipColors.DarkSurfaceContainerHighest,
    outline = SipColors.DarkOutline,
    outlineVariant = SipColors.DarkOutlineVariant,
    inverseSurface = SipColors.DarkInverseSurface,
    inverseOnSurface = SipColors.DarkInverseOnSurface,
    inversePrimary = SipColors.DarkInversePrimary,
)

val SipLightColorScheme: ColorScheme = lightColorScheme(
    primary = SipColors.LightPrimary,
    onPrimary = SipColors.LightOnPrimary,
    primaryContainer = SipColors.LightPrimaryContainer,
    onPrimaryContainer = SipColors.LightOnPrimaryContainer,
    secondary = SipColors.LightSecondary,
    onSecondary = SipColors.LightOnSecondary,
    secondaryContainer = SipColors.LightSecondaryContainer,
    onSecondaryContainer = SipColors.LightOnSecondaryContainer,
    tertiary = SipColors.LightTertiary,
    onTertiary = SipColors.LightOnTertiary,
    tertiaryContainer = SipColors.LightTertiaryContainer,
    onTertiaryContainer = SipColors.LightOnTertiaryContainer,
    error = SipColors.LightError,
    onError = SipColors.LightOnError,
    errorContainer = SipColors.LightErrorContainer,
    onErrorContainer = SipColors.LightOnErrorContainer,
    background = SipColors.LightBackground,
    onBackground = SipColors.LightOnBackground,
    surface = SipColors.LightSurface,
    onSurface = SipColors.LightOnSurface,
    surfaceVariant = SipColors.LightSurfaceVariant,
    onSurfaceVariant = SipColors.LightOnSurfaceVariant,
    surfaceDim = SipColors.LightSurfaceDim,
    surfaceBright = SipColors.LightSurfaceBright,
    surfaceContainerLowest = SipColors.LightSurfaceContainerLowest,
    surfaceContainerLow = SipColors.LightSurfaceContainerLow,
    surfaceContainer = SipColors.LightSurfaceContainer,
    surfaceContainerHigh = SipColors.LightSurfaceContainerHigh,
    surfaceContainerHighest = SipColors.LightSurfaceContainerHighest,
    outline = SipColors.LightOutline,
    outlineVariant = SipColors.LightOutlineVariant,
    inverseSurface = SipColors.LightInverseSurface,
    inverseOnSurface = SipColors.LightInverseOnSurface,
    inversePrimary = SipColors.LightInversePrimary,
)

@Immutable
data class SipSemanticColors(
    val isDark: Boolean,
    val statusOnline: Color,
    val statusOffline: Color,
    val signalExcellent: Color,
    val signalGood: Color,
    val signalFair: Color,
    val signalPoor: Color,
    val signalIdle: Color,
)

val LocalSipSemanticColors = staticCompositionLocalOf {
    SipSemanticColors(
        isDark = true,
        statusOnline = SipColors.DarkStatusOnline,
        statusOffline = SipColors.DarkOutline,
        signalExcellent = SipColors.DarkStatusOnline,
        signalGood = SipColors.DarkSignalGood,
        signalFair = SipColors.DarkSignalFair,
        signalPoor = SipColors.DarkSignalPoor,
        signalIdle = SipColors.DarkOutline,
    )
}

@Composable
fun SipsterTheme(
    darkThemeMode: String = "dark",
    content: @Composable () -> Unit,
) {
    val isDark = when (darkThemeMode.lowercase()) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val colorScheme = platformColorScheme(isDark)
        ?: if (isDark) SipDarkColorScheme else SipLightColorScheme
    val semanticColors = if (isDark) {
        SipSemanticColors(
            isDark = true,
            statusOnline = SipColors.DarkStatusOnline,
            statusOffline = colorScheme.outline,
            signalExcellent = SipColors.DarkStatusOnline,
            signalGood = SipColors.DarkSignalGood,
            signalFair = SipColors.DarkSignalFair,
            signalPoor = SipColors.DarkSignalPoor,
            signalIdle = colorScheme.outline,
        )
    } else {
        SipSemanticColors(
            isDark = false,
            statusOnline = SipColors.LightStatusOnline,
            statusOffline = colorScheme.outline,
            signalExcellent = SipColors.LightStatusOnline,
            signalGood = SipColors.LightSignalGood,
            signalFair = SipColors.LightSignalFair,
            signalPoor = SipColors.LightSignalPoor,
            signalIdle = colorScheme.outline,
        )
    }

    CompositionLocalProvider(LocalSipSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SipTypography,
            shapes = SipShapes,
            content = content,
        )
    }
}
