package org.sipster.ui

import androidx.compose.runtime.Composable

/**
 * Registers a platform system-back handler (Android hardware/gesture back) when [enabled] is true.
 */
@Composable
expect fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
)
