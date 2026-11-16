package com.bustramnantes.app.presentation.common.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext

/**
 * User-selectable theme preference (Settings > Thème). The Settings feature
 * agent persists the chosen value in DataStore and reads it back into [BusEtTramTheme]; this
 * shared module only defines the enum and the theming logic that consumes it.
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** Whether this preference renders the dark theme right now ([ThemeMode.SYSTEM] follows the OS). */
@Composable
fun ThemeMode.isDarkTheme(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * App-wide Material3 theme. The static [LightColorScheme]/[DarkColorScheme] by default; dynamic
 * color (Material You) on Android 12+ (API 31+) only when [dynamicColor] is true (the user's switch
 * in Settings, off by default: wallpaper tints on every surface competed with the line colours).
 *
 * @param themeMode drives light/dark regardless of dynamic color; SYSTEM follows the OS setting.
 *   The system bars' icons follow it too ([SystemBarsFollowTheme]).
 */
@Composable
fun BusEtTramTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = themeMode.isDarkTheme()
    SystemBarsFollowTheme(darkTheme)

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(LocalExtendedColors provides if (darkTheme) DarkExtendedColors else LightExtendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}
