package com.bustramnantes.app.presentation.search.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.presentation.common.components.IconDisc
import com.bustramnantes.app.presentation.search.highlightRanges

/**
 * One row of the search screen: a 36 dp [icon] disc, the [title] (the matched part in bold, see
 * [highlighted]) over an optional [subtitle] (badges, a city, a distance), and the optional
 * trailing tonal "Itinéraire vers ce lieu" button ([onItinerary]). The whole row is the target;
 * [onLongClick] is for the recents (delete).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchResultRow(
    icon: ImageVector,
    title: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleMaxLines: Int = 1,
    subtitle: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onItinerary: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = if (onItinerary != null) 12.dp else 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        IconDisc(icon = icon, tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Spacer(Modifier.size(2.dp))
                it()
            }
        }
        if (onItinerary != null) {
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(
                onClick = onItinerary,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Filled.Directions, contentDescription = "Itinéraire vers ce lieu", modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** [text] with the parts matching [query] in bold ([highlightRanges]); plain for a blank query. */
fun highlighted(text: String, query: String): AnnotatedString = buildAnnotatedString {
    append(text)
    highlightRanges(text, query).forEach { range ->
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), range.first, range.last + 1)
    }
}

/** The secondary line of a row: 13 sp, onSurfaceVariant, one line. */
@Composable
fun SearchRowSubtitle(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
