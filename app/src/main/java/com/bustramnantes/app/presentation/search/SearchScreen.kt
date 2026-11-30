package com.bustramnantes.app.presentation.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.itinerary.filterLabel
import com.bustramnantes.app.domain.model.RecentSearchType
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.presentation.common.components.ChoiceChip
import com.bustramnantes.app.presentation.common.components.EmptyState
import com.bustramnantes.app.presentation.common.components.LineBadgeStrip
import com.bustramnantes.app.presentation.common.components.OfflineAwareContent
import com.bustramnantes.app.presentation.common.components.SEARCH_PLACEHOLDER
import com.bustramnantes.app.presentation.common.components.SectionHeader
import com.bustramnantes.app.presentation.common.navigation.PickedEndpoint
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget
import com.bustramnantes.app.presentation.home.formatDistance
import com.bustramnantes.app.presentation.search.components.SearchField
import com.bustramnantes.app.presentation.search.components.SearchResultRow
import com.bustramnantes.app.presentation.search.components.SearchRowSubtitle
import com.bustramnantes.app.presentation.search.components.highlighted
import kotlinx.coroutines.launch

/**
 * The full-screen search, opened from the search field of Accueil and of the Plan tab: one field
 * for stops and addresses, the keyboard up on entry. Back ([onBack]) returns where it was opened.
 *
 * A chosen stop goes to [onStopChosen] (the graph opens its sheet, or selects it on the map when
 * opened from Plan); an address opens the address sheet through [onNavigate]; a row's trailing
 * "Itinéraire vers ce lieu" opens the form with it as Arrivée ([onNavigateToItinerary]).
 *
 * Pick mode (`pick` route arg, from the itinerary form): the placeholder names the field, "Ma
 * position" comes first, there is no trailing button, and a chosen place goes to [onPicked].
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onStopChosen: (stopId: String) -> Unit,
    onNavigate: (route: String) -> Unit,
    onNavigateToItinerary: (route: String) -> Unit,
    onPicked: (PickedEndpoint) -> Unit,
    modifier: Modifier = Modifier,
    onLineChosen: (lineId: String) -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    // Keyboard up on entry: the screen exists to type.
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    // Re-resolve the current location every time the screen is (re)opened (nearby stops, order).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onScreenResumed() }

    val picking = uiState.pick != null
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                }
                Spacer(Modifier.width(4.dp))
                SearchField(
                    value = uiState.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = when (uiState.pick) {
                        SearchPrefillTarget.DEPART -> "Départ"
                        SearchPrefillTarget.ARRIVE -> "Arrivée"
                        null -> SEARCH_PLACEHOLDER
                    },
                    focusRequester = focusRequester,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) { paddingValues ->
        OfflineAwareContent(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            SearchContent(
                state = uiState,
                onScopeChange = viewModel::onScopeChange,
                onStop = { result ->
                    if (picking) {
                        viewModel.pickStop(result)?.let(onPicked)
                    } else {
                        viewModel.onStopResultSelected(result)
                        onStopChosen(result.stop.id)
                    }
                },
                onAddress = { address ->
                    if (picking) viewModel.pickAddress(address)?.let(onPicked) else onNavigate(viewModel.onAddressResultSelected(address))
                },
                onRecent = { entry ->
                    val stop = entry.stop
                    when {
                        stop != null -> if (picking) viewModel.pickStop(stop)?.let(onPicked) else onStopChosen(stop.stop.id)
                        picking -> viewModel.pickRecentAddress(entry.recent)?.let(onPicked)
                        else -> viewModel.onRecentAddressSelected(entry.recent)?.let(onNavigate)
                    }
                },
                onDeleteRecent = viewModel::onDeleteRecentSearch,
                onItineraryToStop = { result -> onNavigateToItinerary(viewModel.itineraryToStopRoute(result)) },
                onItineraryToAddress = { label, lat, lon -> onNavigateToItinerary(viewModel.itineraryToAddressRoute(label, lat, lon)) },
                onMyPosition = { scope.launch { viewModel.pickMyPosition()?.let(onPicked) } },
                onLine = { onLineChosen(it.id) },
            )
        }
    }
}

/**
 * The search screen's list, stateless (also rendered by the screenshot tests). Empty field:
 * "Ma position" (pick mode), "Favoris", "Récents", "À proximité". Typed: the scope chips, then
 * "Arrêts" and "Adresses", or "Aucun arrêt ni adresse trouvé".
 */
@Composable
fun SearchContent(
    state: SearchUiState,
    onScopeChange: (SearchScope) -> Unit,
    onStop: (StopSearchResult) -> Unit,
    onAddress: (AddressResult) -> Unit,
    onRecent: (RecentEntry) -> Unit,
    onDeleteRecent: (Long) -> Unit,
    onItineraryToStop: (StopSearchResult) -> Unit,
    onItineraryToAddress: (label: String, lat: Double, lon: Double) -> Unit,
    onMyPosition: () -> Unit,
    modifier: Modifier = Modifier,
    onLine: (Line) -> Unit = {},
) {
    // A long-press deletes a recent search, with no undo - easy to trigger by accident. Confirm first.
    var pendingDelete by remember { mutableStateOf<RecentEntry?>(null) }
    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer cette recherche ?") },
            text = { Text(entry.recent.query) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRecent(entry.recent.id)
                    pendingDelete = null
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Annuler") } },
        )
    }

    val picking = state.pick != null
    Column(modifier = modifier.fillMaxSize()) {
        if (!state.isBlank) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                SearchScope.entries.filter { !picking || it != SearchScope.LINES }.forEach { scope ->
                    ChoiceChip(label = scope.label, selected = state.scope == scope, onClick = { onScopeChange(scope) })
                }
            }
        }
        if (state.hasNoResult) {
            EmptyState(icon = Icons.Filled.Search, message = "Aucun arrêt ni adresse trouvé", modifier = Modifier.weight(1f))
            return@Column
        }
        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (state.isBlank) {
                if (picking && state.canUseLocation) {
                    item(key = "my_position") {
                        SearchResultRow(
                            icon = Icons.Filled.MyLocation,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = AnnotatedString(MY_POSITION_LABEL),
                            onClick = onMyPosition,
                        )
                    }
                }
                favoritesSection(state, onStop, onItineraryToStop.takeUnless { picking })
                recentsSection(state, onRecent, onLongClick = { pendingDelete = it }, picking, onItineraryToStop, onItineraryToAddress)
                nearbySection(state, onStop, onItineraryToStop.takeUnless { picking })
            } else {
                stopsSection(state, onStop, onItineraryToStop.takeUnless { picking })
                linesSection(state, onLine)
                addressesSection(state, onAddress, onItineraryToAddress.takeUnless { picking })
            }
        }
    }
}

private fun LazyListScope.favoritesSection(
    state: SearchUiState,
    onStop: (StopSearchResult) -> Unit,
    onItinerary: ((StopSearchResult) -> Unit)?,
) {
    if (state.favorites.isEmpty()) return
    item(key = "favorites_header") { SectionHeader("Favoris") }
    items(state.favorites, key = { "fav_${it.stop.id}" }) { result ->
        SearchResultRow(
            icon = Icons.Filled.Star,
            iconTint = MaterialTheme.colorScheme.primary,
            title = AnnotatedString(result.stop.name),
            subtitle = if (result.lines.isNotEmpty()) ({ LineBadgeStrip(lines = result.lines) }) else null,
            onClick = { onStop(result) },
            onItinerary = onItinerary?.let { { it(result) } },
        )
    }
}

private fun LazyListScope.recentsSection(
    state: SearchUiState,
    onRecent: (RecentEntry) -> Unit,
    onLongClick: (RecentEntry) -> Unit,
    picking: Boolean,
    onItineraryToStop: (StopSearchResult) -> Unit,
    onItineraryToAddress: (String, Double, Double) -> Unit,
) {
    if (state.recents.isEmpty()) return
    item(key = "recents_header") { SectionHeader("Récents") }
    items(state.recents, key = { "recent_${it.recent.id}" }) { entry ->
        val stop = entry.stop
        if (stop != null) {
            SearchResultRow(
                icon = Icons.Filled.History,
                title = AnnotatedString(stop.stop.name),
                subtitle = if (stop.lines.isNotEmpty()) ({ LineBadgeStrip(lines = stop.lines) }) else null,
                onClick = { onRecent(entry) },
                onLongClick = { onLongClick(entry) },
                onItinerary = if (picking) null else ({ onItineraryToStop(stop) }),
            )
        } else {
            val (street, city) = splitAddressLabel(entry.recent.query, "")
            val lat = entry.recent.lat
            val lon = entry.recent.lon
            SearchResultRow(
                icon = Icons.Filled.History,
                title = AnnotatedString(street),
                subtitle = city.takeIf { it.isNotBlank() }?.let { { SearchRowSubtitle(it) } },
                onClick = { onRecent(entry) },
                onLongClick = { onLongClick(entry) },
                onItinerary = if (picking || lat == null || lon == null || entry.recent.type != RecentSearchType.ADDRESS) {
                    null
                } else {
                    { onItineraryToAddress(entry.recent.query, lat, lon) }
                },
            )
        }
    }
}

private fun LazyListScope.nearbySection(
    state: SearchUiState,
    onStop: (StopSearchResult) -> Unit,
    onItinerary: ((StopSearchResult) -> Unit)?,
) {
    if (state.nearby.isEmpty()) return
    item(key = "nearby_header") { SectionHeader("À proximité") }
    items(state.nearby, key = { "near_${it.result.stop.id}" }) { nearby ->
        SearchResultRow(
            icon = Icons.Filled.NearMe,
            title = AnnotatedString(nearby.result.stop.name),
            subtitle = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (nearby.result.lines.isNotEmpty()) {
                        LineBadgeStrip(lines = nearby.result.lines, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = formatDistance(nearby.distanceMeters),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            },
            onClick = { onStop(nearby.result) },
            onItinerary = onItinerary?.let { { it(nearby.result) } },
        )
    }
}

private fun LazyListScope.stopsSection(
    state: SearchUiState,
    onStop: (StopSearchResult) -> Unit,
    onItinerary: ((StopSearchResult) -> Unit)?,
) {
    val stops = state.visibleStops
    if (stops.isEmpty()) return
    item(key = "stops_header") { SectionHeader("Arrêts") }
    items(stops, key = { "stop_${it.stop.id}" }) { result ->
        SearchResultRow(
            icon = if (result.isFavorite) Icons.Filled.Star else Icons.Filled.DirectionsBus,
            iconTint = if (result.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            title = highlighted(result.stop.name, state.query),
            subtitle = if (result.lines.isNotEmpty()) ({ LineBadgeStrip(lines = result.lines) }) else null,
            onClick = { onStop(result) },
            onItinerary = onItinerary?.let { { it(result) } },
        )
    }
}

/** Lines: badge, long name (the matched part in bold), mode as subtitle; tap = the line sheet. */
private fun LazyListScope.linesSection(state: SearchUiState, onLine: (Line) -> Unit) {
    val lines = state.visibleLines
    if (lines.isEmpty()) return
    item(key = "lines_header") { SectionHeader("Lignes") }
    items(lines, key = { "line_${it.id}" }) { line ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable { onLine(line) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            LineBadge(line, size = LineBadgeSize.Medium)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlighted(line.longName.ifBlank { "Ligne ${line.shortName}" }, state.query),
                    fontSize = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SearchRowSubtitle(line.mode.filterLabel())
            }
        }
    }
}

private fun LazyListScope.addressesSection(
    state: SearchUiState,
    onAddress: (AddressResult) -> Unit,
    onItinerary: ((String, Double, Double) -> Unit)?,
) {
    if (!state.showsAddressSection) return
    item(key = "addresses_header") {
        SectionHeader(
            text = "Adresses",
            trailing = if (state.isAddressSearching) ({ CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp)) }) else null,
        )
    }
    if (state.addressError) {
        item(key = "addresses_error") {
            Text(
                text = "Recherche d'adresses indisponible hors connexion",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        return
    }
    items(state.visibleAddresses, key = { "address_${it.label}_${it.lat}_${it.lon}" }) { address ->
        val (street, city) = splitAddressLabel(address.label, address.city)
        SearchResultRow(
            icon = Icons.Filled.LocationOn,
            title = highlighted(street, state.query),
            titleMaxLines = 2,
            subtitle = city.takeIf { it.isNotBlank() }?.let { { SearchRowSubtitle(it) } },
            onClick = { onAddress(address) },
            onItinerary = onItinerary?.let { { it(address.label, address.lat, address.lon) } },
        )
    }
}
