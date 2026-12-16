package org.sipster.theme

import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
actual fun platformColorScheme(isDark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var paletteGeneration by remember { mutableIntStateOf(0) }

    // Re-read system dynamic colors on resume and configuration changes so wallpaper /
    // Material You palette updates in Android 12–17 apply immediately without Activity recreation.
    DisposableEffect(context, lifecycleOwner) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                paletteGeneration++
            }
        }
        val componentCallbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                paletteGeneration++
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onLowMemory() = Unit
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        context.registerComponentCallbacks(componentCallbacks)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            context.unregisterComponentCallbacks(componentCallbacks)
        }
    }

    return remember(isDark, configuration, paletteGeneration) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
}
