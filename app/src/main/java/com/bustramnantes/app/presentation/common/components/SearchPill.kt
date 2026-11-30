package com.bustramnantes.app.presentation.common.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.presentation.common.theme.extendedColors

/** The search field's placeholder, everywhere a search opens. */
const val SEARCH_PLACEHOLDER = "Arrêt, adresse, ligne"

/**
 * The read-only search field of Accueil and of the Plan tab: a 48 dp pill in the card colour with a
 * search icon and the placeholder; a tap ([onClick]) opens the full-screen search. [shadow] lifts it
 * over the map.
 */
@Composable
fun SearchPill(onClick: () -> Unit, modifier: Modifier = Modifier, shadow: Dp = 0.dp) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.extendedColors.fieldBorder),
        shadowElevation = shadow,
        modifier = modifier
            .height(48.dp)
            .semantics { role = Role.Button },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                text = SEARCH_PLACEHOLDER,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
