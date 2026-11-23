package com.bustramnantes.app.presentation.itineraryform

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.RecentTrip
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.components.ChoiceChip
import com.bustramnantes.app.presentation.common.components.IconDisc
import com.bustramnantes.app.presentation.common.components.SectionHeader
import com.bustramnantes.app.presentation.common.components.TravelTimeSelector
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.common.utils.DepartureTimeMode
import com.bustramnantes.app.presentation.common.theme.extendedColors
import kotlinx.datetime.LocalDateTime

/**
 * The itinerary form, stateless (also rendered by the screenshot tests): the from / to card (each
 * row opens the search in pick mode, the swap button inside the card), the inline travel time,
 * "Chercher" right under it, then "Trajets récents" and "Vers un favori".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItineraryFormContent(
    state: ItineraryFormUiState,
    onPick: (SearchPrefillTarget) -> Unit,
    onSwap: () -> Unit,
    onTravelTimeChange: (DepartureTimeMode, LocalDateTime?) -> Unit,
    onSearch: () -> Unit,
    onRecentTrip: (RecentTrip) -> Unit,
    onDeleteRecentTrip: (Long) -> Unit,
    onFavoriteDestination: (Stop) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<RecentTrip?>(null) }
    pendingDelete?.let { trip ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer ce trajet ?") },
            text = { Text("${trip.fromLabel} - ${trip.toLabel}") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRecentTrip(trip.id)
                    pendingDelete = null
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Annuler") } },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EndpointsCard(state = state, onPick = onPick, onSwap = onSwap)
        TravelTimeSelector(
            mode = state.departureTimeMode,
            dateTime = state.departureDateTime,
            feedEnd = state.scheduleFeedEnd,
            onChange = onTravelTimeChange,
        )
        Button(
            onClick = onSearch,
            enabled = state.canSearchJourneys && !state.isLocating,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (state.isLocating) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text("Chercher", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (state.recentTrips.isNotEmpty()) {
            Column {
                SectionHeader("Trajets récents", horizontalPadding = 0.dp)
                state.recentTrips.forEach { trip ->
                    RecentTripRow(trip, onClick = { onRecentTrip(trip) }, onLongClick = { pendingDelete = trip })
                }
            }
        }
        if (state.favoriteDestinations.isNotEmpty()) {
            Column {
                SectionHeader("Vers un favori", horizontalPadding = 0.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.favoriteDestinations.forEach { destination ->
                        ChoiceChip(
                            label = destination.stop.name,
                            selected = state.to?.stopId == destination.stop.id,
                            onClick = { onFavoriteDestination(destination.stop) },
                        )
                    }
                }
            }
        }
    }
}

/** Départ and Arrivée in one card, a divider between them, the swap button on the right edge. */
@Composable
private fun EndpointsCard(state: ItineraryFormUiState, onPick: (SearchPrefillTarget) -> Unit, onSwap: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Box {
            Column(modifier = Modifier.padding(start = 16.dp, end = 56.dp, top = 4.dp, bottom = 4.dp)) {
                EndpointRow(target = SearchPrefillTarget.DEPART, endpoint = state.from, onClick = { onPick(SearchPrefillTarget.DEPART) })
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                EndpointRow(target = SearchPrefillTarget.ARRIVE, endpoint = state.to, onClick = { onPick(SearchPrefillTarget.ARRIVE) })
            }
            IconButton(
                onClick = onSwap,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .size(44.dp),
            ) {
                Icon(Icons.Filled.SwapVert, contentDescription = "Inverser départ et arrivée")
            }
        }
    }
}

/** One end: its marker (green dot / dark square), "Départ" / "Arrivée" over the value. */
@Composable
private fun EndpointRow(target: SearchPrefillTarget, endpoint: ItineraryEndpoint?, onClick: () -> Unit) {
    val label = if (target == SearchPrefillTarget.DEPART) "Départ" else "Arrivée"
    val value = endpoint?.label
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .combinedClickableRow(onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$label : ${value ?: "à choisir"}"
            },
    ) {
        if (target == SearchPrefillTarget.DEPART) {
            Box(Modifier.size(10.dp).background(MaterialTheme.extendedColors.startDot, CircleShape))
        } else {
            Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp)))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value ?: "Arrêt ou adresse",
                fontSize = 16.sp,
                fontWeight = if (value != null) FontWeight.Medium else FontWeight.Normal,
                color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Commerce → 12 avenue Camus" (an arrow icon, not a glyph), the history disc on the left. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentTripRow(trip: RecentTrip, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) { contentDescription = "Trajet de ${trip.fromLabel} à ${trip.toLabel}" },
    ) {
        IconDisc(icon = Icons.Filled.History)
        Spacer(Modifier.width(12.dp))
        Text(
            text = trip.fromLabel,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 6.dp).size(16.dp),
        )
        Text(
            text = trip.toLabel,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableRow(onClick: () -> Unit): Modifier = combinedClickable(onClick = onClick)
