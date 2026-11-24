package com.bustramnantes.app.presentation.itinerary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.common.theme.extendedColors

/**
 * The results header, pinned, in two rows:
 * 1. back + a from / to card (each row opens the search in pick mode, [onPick]; the swap button
 *    inside on the right);
 * 2. `‹` (plus tôt) · the time chip (opens the time sheet) · `›` (plus tard) · "Filtres · n".
 * The two arrows stay usable while loading and on an empty result. The sort is on the list's count
 * line ([ResultsCountLine]), which says the order.
 */
@Composable
fun ResultsHeader(
    endpoints: ItineraryEndpointsUiState,
    timeLabel: String,
    canShiftEarlier: Boolean,
    canShiftLater: Boolean,
    filtersLabel: String,
    filtersActive: Boolean,
    onBack: () -> Unit,
    onSwap: () -> Unit,
    onPick: (SearchPrefillTarget) -> Unit,
    onShiftEarlier: () -> Unit,
    onShiftLater: () -> Unit,
    onTimeClick: () -> Unit,
    onFiltersClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp).size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
            }
            AppCard(modifier = Modifier.weight(1f)) {
                Box {
                    Column(modifier = Modifier.padding(start = 12.dp, end = 48.dp, top = 2.dp, bottom = 2.dp)) {
                        EndpointLine(isStart = true, label = endpoints.fromLabel, onClick = { onPick(SearchPrefillTarget.DEPART) })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        EndpointLine(isStart = false, label = endpoints.toLabel, onClick = { onPick(SearchPrefillTarget.ARRIVE) })
                    }
                    IconButton(onClick = onSwap, modifier = Modifier.align(Alignment.CenterEnd).size(44.dp)) {
                        Icon(Icons.Filled.SwapVert, contentDescription = "Inverser départ et arrivée")
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 8.dp),
        ) {
            IconButton(onClick = onShiftEarlier, enabled = canShiftEarlier, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Plus tôt")
            }
            // The time chip keeps its full width; the filters chip takes what is left.
            HeaderChip(
                icon = null,
                text = timeLabel,
                selected = false,
                description = "$timeLabel, changer l'heure",
                onClick = onTimeClick,
            )
            IconButton(onClick = onShiftLater, enabled = canShiftLater, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Plus tard")
            }
            HeaderChip(
                icon = Icons.Filled.Tune,
                text = filtersLabel,
                selected = filtersActive,
                description = filtersLabel,
                onClick = onFiltersClick,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/**
 * The list's first line, "4 itinéraires · du plus tardif au plus tôt" ([text]): it says the order,
 * and a tap opens the "Tri" menu ([sorts], the current one ticked). [checking] adds a small spinner
 * while the real-time check runs.
 */
@Composable
fun ResultsCountLine(
    text: String,
    checking: Boolean,
    sort: ItinerarySort,
    sorts: List<ItinerarySort>,
    onSort: (ItinerarySort) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clickable { menu = true }
                .semantics(mergeDescendants = true) { contentDescription = "$text, changer le tri" },
        ) {
            Text(text = text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp).size(18.dp),
            )
            if (checking) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(start = 8.dp).size(12.dp))
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            sorts.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label, fontWeight = if (option == sort) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { menu = false; onSort(option) },
                    leadingIcon = {
                        if (option == sort) Icon(Icons.Filled.Check, contentDescription = "Sélectionné") else Spacer(Modifier.size(24.dp))
                    },
                )
            }
        }
    }
}

/** One end in the header card: its marker and its label, 36 dp, tap = pick another place. */
@Composable
private fun EndpointLine(isStart: Boolean, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${if (isStart) "Départ" else "Arrivée"} : $label, changer"
            },
    ) {
        if (isStart) {
            Box(Modifier.size(8.dp).background(MaterialTheme.extendedColors.startDot, CircleShape))
        } else {
            Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp)))
        }
        Spacer(Modifier.width(10.dp))
        Text(text = label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A 40 dp header chip: icon + text; [selected] = something is restricted (filters). */
@Composable
private fun HeaderChip(
    icon: ImageVector?,
    text: String,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.extendedColors.fieldBorder),
        modifier = modifier
            .height(40.dp)
            .semantics { contentDescription = description },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp)) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
