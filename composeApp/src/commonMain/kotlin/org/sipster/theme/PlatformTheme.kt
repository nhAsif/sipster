package org.sipster.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/**
 * Returns a platform-native dynamic [ColorScheme] (such as Android 12+ Material You / M3E
 * wallpaper-derived colors) when supported, or `null` to fall back to [SipDarkColorScheme] /
 * [SipLightColorScheme].
 */
@Composable
expect fun platformColorScheme(isDark: Boolean): ColorScheme?
