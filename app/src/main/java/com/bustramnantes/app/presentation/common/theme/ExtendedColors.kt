package com.bustramnantes.app.presentation.common.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The app's colours that have no Material 3 role, read through [MaterialTheme.extendedColors].
 * They stay the static ones when Material You is on: the live dot and the warning colours carry a
 * meaning, a wallpaper must not change them.
 *
 * @property fieldBorder idle text field and chip border (1 dp).
 * @property selectedToggleContainer background of a pressed toggle chip (filters, favourite picker).
 * @property selectedToggleBorder border of a pressed toggle chip.
 * @property live the real-time dot, the same green in both themes.
 * @property liveText a real-time time (minutes, clock, pills): the dot's own green, so the dot and
 *   its time read as one cue. About 2.5:1 on white - bold and large where it matters.
 * @property warningContainer disruption banner and one-line disruption rows.
 * @property onWarningContainer text and icons on [warningContainer].
 * @property warningText a one-line disruption text inside a card (on the card colour).
 * @property startDot the green dot of a trip's Départ (form, results, maps), same in both themes.
 */
@Immutable
data class ExtendedColors(
    val fieldBorder: Color,
    val selectedToggleContainer: Color,
    val selectedToggleBorder: Color,
    val live: Color,
    val liveText: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val warningText: Color,
    val startDot: Color = StartGreen,
)

/** Green of the live dot, shared by both themes and by the widget. */
internal val LiveGreen = Color(0xFF10B981)

/** Green of the Départ dot. */
internal val StartGreen = Color(0xFF2F9E44)

internal val LightExtendedColors = ExtendedColors(
    fieldBorder = Color(0xFFC9D2D8),
    selectedToggleContainer = Color(0xFFE3F3FF),
    selectedToggleBorder = BrandPrimaryLight,
    live = LiveGreen,
    liveText = LiveGreen,
    warningContainer = Color(0xFFFFF1D6),
    onWarningContainer = Color(0xFF3D2E00),
    warningText = Color(0xFF6B4100),
)

internal val DarkExtendedColors = ExtendedColors(
    fieldBorder = Color(0xFF596167),
    selectedToggleContainer = Color(0xFF00344A),
    selectedToggleBorder = BrandPrimaryDark,
    live = LiveGreen,
    liveText = LiveGreen,
    warningContainer = Color(0xFF4A3800),
    onWarningContainer = Color(0xFFFFE08A),
    warningText = Color(0xFFFFCF70),
)

/** Provided by [BusEtTramTheme]; the light set outside a theme (previews). */
val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

/** The current theme's [ExtendedColors], next to `MaterialTheme.colorScheme`. */
val MaterialTheme.extendedColors: ExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalExtendedColors.current
