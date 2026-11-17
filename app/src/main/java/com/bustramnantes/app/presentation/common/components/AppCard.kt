package com.bustramnantes.app.presentation.common.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Corner radius of every card of the app. */
val AppCardShape: Shape = RoundedCornerShape(16.dp)

/**
 * The app's card: a white (`surfaceContainerLowest`) surface on the neutral ground, 16 dp corners,
 * a 1 dp `outlineVariant` border and no elevation or tonal tint - cards are told apart from the
 * ground by colour and border, not by shadow. The caller pads its content (14 x 16 dp is the norm)
 * and spaces cards 12 dp apart.
 *
 * @param onClick makes the whole card clickable (ripple clipped to the shape); null = static card.
 * @param border override, e.g. a 2 dp coloured border for a highlighted card.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    content: @Composable () -> Unit,
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = AppCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = border,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = AppCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = border,
            content = content,
        )
    }
}
