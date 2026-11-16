package com.bustramnantes.app.presentation.common.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Static palette, the default (Material You is an opt-in switch in Settings, see `BusEtTramTheme`).
 * White cards on a neutral blue-grey ground: `background`/`surface` are the ground, the cards, sheets
 * and search fields are `surfaceContainerLowest`, icon discs and segmented tracks
 * `surfaceContainerHigh`. Colours that have no Material role are in [ExtendedColors]. Seeded around a transit-app blue/teal - Naolib itself has no single fixed brand
 * hue across bus/tram lines, so this is a neutral app identity color, not a line color.
 *
 * Individual line colors always come from the API and are rendered via
 * [com.bustramnantes.app.presentation.common.components.LineBadge], never from this palette.
 */

// Brand seed - "Naolib teal/blue".
internal val BrandPrimaryLight = Color(0xFF00658F)
internal val BrandOnPrimaryLight = Color(0xFFFFFFFF)
internal val BrandPrimaryContainerLight = Color(0xFFC5E7FF)
internal val BrandOnPrimaryContainerLight = Color(0xFF001E2C)

internal val BrandSecondaryLight = Color(0xFF4E616C)
internal val BrandOnSecondaryLight = Color(0xFFFFFFFF)
internal val BrandSecondaryContainerLight = Color(0xFFD1E5F2)
internal val BrandOnSecondaryContainerLight = Color(0xFF0A1D26)

internal val BrandTertiaryLight = Color(0xFF5D5B7D)
internal val BrandOnTertiaryLight = Color(0xFFFFFFFF)
internal val BrandTertiaryContainerLight = Color(0xFFE3DFFF)
internal val BrandOnTertiaryContainerLight = Color(0xFF191837)

internal val BrandErrorLight = Color(0xFFBA1A1A)
internal val BrandOnErrorLight = Color(0xFFFFFFFF)
internal val BrandErrorContainerLight = Color(0xFFFFDAD6)
internal val BrandOnErrorContainerLight = Color(0xFF410002)

internal val BrandBackgroundLight = Color(0xFFF2F5F8)
internal val BrandOnBackgroundLight = Color(0xFF181C1E)
internal val BrandSurfaceLight = Color(0xFFF2F5F8)
internal val BrandOnSurfaceLight = Color(0xFF181C1E)
internal val BrandSurfaceVariantLight = Color(0xFFDCE4E9)
internal val BrandOnSurfaceVariantLight = Color(0xFF40484C)
internal val BrandOutlineLight = Color(0xFF71797D)
internal val BrandOutlineVariantLight = Color(0xFFDCE4E9)

// Surface containers, lightest (cards) to darkest (icon discs, segmented tracks).
internal val BrandSurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val BrandSurfaceContainerLowLight = Color(0xFFF8FAFC)
internal val BrandSurfaceContainerLight = Color(0xFFEDF1F4)
internal val BrandSurfaceContainerHighLight = Color(0xFFE6ECF0)
internal val BrandSurfaceContainerHighestLight = Color(0xFFDFE6EA)
internal val BrandSurfaceBrightLight = Color(0xFFF8FAFC)
internal val BrandSurfaceDimLight = Color(0xFFD8DEE2)
internal val BrandInverseSurfaceLight = Color(0xFF2A3136)
internal val BrandInverseOnSurfaceLight = Color(0xFFEDF1F4)
internal val BrandInversePrimaryLight = Color(0xFF8ECFFF)

internal val BrandPrimaryDark = Color(0xFF8ECFFF)
internal val BrandOnPrimaryDark = Color(0xFF003548)
internal val BrandPrimaryContainerDark = Color(0xFF004C69)
internal val BrandOnPrimaryContainerDark = Color(0xFFC5E7FF)

internal val BrandSecondaryDark = Color(0xFFB5C9D6)
internal val BrandOnSecondaryDark = Color(0xFF20333C)
internal val BrandSecondaryContainerDark = Color(0xFF364A53)
internal val BrandOnSecondaryContainerDark = Color(0xFFD1E5F2)

internal val BrandTertiaryDark = Color(0xFFC6C2EA)
internal val BrandOnTertiaryDark = Color(0xFF2E2D4D)
internal val BrandTertiaryContainerDark = Color(0xFF454364)
internal val BrandOnTertiaryContainerDark = Color(0xFFE3DFFF)

internal val BrandErrorDark = Color(0xFFFFB4AB)
internal val BrandOnErrorDark = Color(0xFF690005)
internal val BrandErrorContainerDark = Color(0xFF93000A)
internal val BrandOnErrorContainerDark = Color(0xFFFFDAD6)

internal val BrandBackgroundDark = Color(0xFF101416)
internal val BrandOnBackgroundDark = Color(0xFFE0E3E5)
internal val BrandSurfaceDark = Color(0xFF101416)
internal val BrandOnSurfaceDark = Color(0xFFE0E3E5)
internal val BrandSurfaceVariantDark = Color(0xFF40484C)
internal val BrandOnSurfaceVariantDark = Color(0xFFC0C8CD)
internal val BrandOutlineDark = Color(0xFF8A9297)
internal val BrandOutlineVariantDark = Color(0xFF40484C)

// In the dark theme the cards are lighter than the ground (#101416), so "lowest" is a raised grey.
internal val BrandSurfaceContainerLowestDark = Color(0xFF1C2124)
internal val BrandSurfaceContainerLowDark = Color(0xFF161B1E)
internal val BrandSurfaceContainerDark = Color(0xFF1F2528)
internal val BrandSurfaceContainerHighDark = Color(0xFF2A3136)
internal val BrandSurfaceContainerHighestDark = Color(0xFF353C41)
internal val BrandSurfaceBrightDark = Color(0xFF363C40)
internal val BrandSurfaceDimDark = Color(0xFF101416)

internal val LightColorScheme = lightColorScheme(
    primary = BrandPrimaryLight,
    onPrimary = BrandOnPrimaryLight,
    primaryContainer = BrandPrimaryContainerLight,
    onPrimaryContainer = BrandOnPrimaryContainerLight,
    secondary = BrandSecondaryLight,
    onSecondary = BrandOnSecondaryLight,
    secondaryContainer = BrandSecondaryContainerLight,
    onSecondaryContainer = BrandOnSecondaryContainerLight,
    tertiary = BrandTertiaryLight,
    onTertiary = BrandOnTertiaryLight,
    tertiaryContainer = BrandTertiaryContainerLight,
    onTertiaryContainer = BrandOnTertiaryContainerLight,
    error = BrandErrorLight,
    onError = BrandOnErrorLight,
    errorContainer = BrandErrorContainerLight,
    onErrorContainer = BrandOnErrorContainerLight,
    background = BrandBackgroundLight,
    onBackground = BrandOnBackgroundLight,
    surface = BrandSurfaceLight,
    onSurface = BrandOnSurfaceLight,
    surfaceVariant = BrandSurfaceVariantLight,
    onSurfaceVariant = BrandOnSurfaceVariantLight,
    outline = BrandOutlineLight,
    outlineVariant = BrandOutlineVariantLight,
    surfaceContainerLowest = BrandSurfaceContainerLowestLight,
    surfaceContainerLow = BrandSurfaceContainerLowLight,
    surfaceContainer = BrandSurfaceContainerLight,
    surfaceContainerHigh = BrandSurfaceContainerHighLight,
    surfaceContainerHighest = BrandSurfaceContainerHighestLight,
    surfaceBright = BrandSurfaceBrightLight,
    surfaceDim = BrandSurfaceDimLight,
    inverseSurface = BrandInverseSurfaceLight,
    inverseOnSurface = BrandInverseOnSurfaceLight,
    inversePrimary = BrandInversePrimaryLight,
)

internal val DarkColorScheme = darkColorScheme(
    primary = BrandPrimaryDark,
    onPrimary = BrandOnPrimaryDark,
    primaryContainer = BrandPrimaryContainerDark,
    onPrimaryContainer = BrandOnPrimaryContainerDark,
    secondary = BrandSecondaryDark,
    onSecondary = BrandOnSecondaryDark,
    secondaryContainer = BrandSecondaryContainerDark,
    onSecondaryContainer = BrandOnSecondaryContainerDark,
    tertiary = BrandTertiaryDark,
    onTertiary = BrandOnTertiaryDark,
    tertiaryContainer = BrandTertiaryContainerDark,
    onTertiaryContainer = BrandOnTertiaryContainerDark,
    error = BrandErrorDark,
    onError = BrandOnErrorDark,
    errorContainer = BrandErrorContainerDark,
    onErrorContainer = BrandOnErrorContainerDark,
    background = BrandBackgroundDark,
    onBackground = BrandOnBackgroundDark,
    surface = BrandSurfaceDark,
    onSurface = BrandOnSurfaceDark,
    surfaceVariant = BrandSurfaceVariantDark,
    onSurfaceVariant = BrandOnSurfaceVariantDark,
    outline = BrandOutlineDark,
    outlineVariant = BrandOutlineVariantDark,
    surfaceContainerLowest = BrandSurfaceContainerLowestDark,
    surfaceContainerLow = BrandSurfaceContainerLowDark,
    surfaceContainer = BrandSurfaceContainerDark,
    surfaceContainerHigh = BrandSurfaceContainerHighDark,
    surfaceContainerHighest = BrandSurfaceContainerHighestDark,
    surfaceBright = BrandSurfaceBrightDark,
    surfaceDim = BrandSurfaceDimDark,
)
