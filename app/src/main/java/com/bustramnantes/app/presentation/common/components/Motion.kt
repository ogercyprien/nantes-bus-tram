package com.bustramnantes.app.presentation.common.components

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * `false` when the user turned animations off (Accessibility > "Supprimer les animations", or the
 * developer animator scale at 0): looping decorations (the badge marquee, the live dot's rings)
 * then stay still. Read once per composition entry; the setting rarely changes while a screen is up.
 */
@Composable
fun rememberSystemAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f) != 0f
    }
}
