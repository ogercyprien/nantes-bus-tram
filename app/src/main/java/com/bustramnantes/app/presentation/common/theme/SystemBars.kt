package com.bustramnantes.app.presentation.common.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity

/**
 * Keeps the activity edge to edge with transparent system bars whose icons follow the **app's**
 * theme ([darkTheme], from Settings > Thème), not the system's: a phone in dark mode with the app set
 * to Clair gets dark icons on the light ground. The activity calls `enableEdgeToEdge()` once before
 * `setContent`; this re-applies the bar styles whenever [darkTheme] changes.
 *
 * Content draws under the bars: screens pad themselves (a `TopAppBar` / `Scaffold` does it, the map
 * screens pad their overlays with the status or safe-drawing insets).
 */
@Composable
fun SystemBarsFollowTheme(darkTheme: Boolean) {
    val activity = LocalContext.current as? ComponentActivity ?: return
    DisposableEffect(activity, darkTheme) {
        val style = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        onDispose { }
    }
}

/**
 * Caps the height of a non-modal sheet's content (a `BottomSheetScaffold` over a map drawn under
 * the status bar) so that, fully expanded, the sheet stops under the status bar instead of sliding
 * its handle beneath the clock and icons. Put it before `fillMaxHeight()`.
 */
fun Modifier.maxHeightBelowStatusBar(): Modifier = composed {
    val topInset = WindowInsets.statusBars.getTop(LocalDensity.current)
    layout { measurable, constraints ->
        if (!constraints.hasBoundedHeight) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val maxHeight = (constraints.maxHeight - topInset).coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(minHeight = minOf(constraints.minHeight, maxHeight), maxHeight = maxHeight),
        )
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}
