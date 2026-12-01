package com.bustramnantes.app.presentation.common.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.bustramnantes.app.presentation.common.theme.extendedColors
import com.bustramnantes.app.presentation.common.theme.tabular
import com.bustramnantes.app.presentation.common.utils.PHANTOM_DEPARTURE_LABEL

/**
 * One other run of a route or a line ("Puis", "Ensuite"): a 36 dp pill with the clock [time] in
 * 14 sp, inside a 48 dp touch target. Real time = `primary` and bold; a suspected phantom is
 * struck through, italic and greyed (`outline`), its spoken label saying so. With [onClick] the pill
 * is a button (opens that run); without, it is plain text with the same look.
 */
@Composable
fun TimePill(
    time: String,
    isRealtime: Boolean,
    isSuspectedPhantom: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val color = when {
        isSuspectedPhantom -> MaterialTheme.colorScheme.outline
        isRealtime -> MaterialTheme.extendedColors.liveText
        else -> MaterialTheme.colorScheme.onSurface
    }
    val description = when {
        isSuspectedPhantom -> "$time, passage $PHANTOM_DEPARTURE_LABEL"
        isRealtime -> "$time, temps réel"
        else -> "$time, horaire théorique"
    }
    val label: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = time,
                style = MaterialTheme.typography.bodyMedium.tabular(),
                fontWeight = if (isRealtime && !isSuspectedPhantom) FontWeight.Bold else FontWeight.Medium,
                fontStyle = if (isSuspectedPhantom) FontStyle.Italic else FontStyle.Normal,
                textDecoration = if (isSuspectedPhantom) TextDecoration.LineThrough else null,
                color = color,
                maxLines = 1,
            )
        }
    }
    val pillModifier = modifier
        .minimumInteractiveComponentSize()
        .height(36.dp)
        .semantics { contentDescription = description }
    val border = BorderStroke(1.dp, MaterialTheme.extendedColors.fieldBorder)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = border,
            modifier = pillModifier,
        ) { label() }
    } else {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = border,
            modifier = pillModifier,
        ) { label() }
    }
}
