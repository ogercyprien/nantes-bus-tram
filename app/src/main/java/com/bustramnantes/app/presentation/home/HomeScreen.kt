package com.bustramnantes.app.presentation.home

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.domain.usecase.nearby.NearbyStop
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.EmptyState
import com.bustramnantes.app.presentation.common.components.LineBadgeStrip
import com.bustramnantes.app.presentation.common.components.NameWithLineBadges
import com.bustramnantes.app.presentation.common.components.OfflineAwareContent
import com.bustramnantes.app.presentation.common.components.SectionHeader
import com.bustramnantes.app.presentation.common.theme.extendedColors

/**
 * Accueil: the search field, the notices on the user's lines, the favourites with their next
 * departures, and the nearest stops. One list, pull to refresh.
 *
 * "Modifier" (beside the favourites header, or the card menu's "Réorganiser") switches to the
 * edit mode: compact rows with up / down / edit / delete, "Ajouter un favori" below; Back or
 * "Terminé" leaves it.
 *
 * Navigation is delegated to the callbacks, keeping Accueil free of the nav graph.
 *
 * @param onNavigateToSearch the search field, the empty state's "Rechercher un arrêt", "Ajouter un
 * favori" and "Plus d'arrêts à proximité": the full-screen search.
 * @param onNavigateToStopDetail the stop sheet of a favourite (pre-focused on its line/direction,
 * and on its editor for "Modifier") or of a nearby stop.
 * @param onNavigateToSettings the settings button.
 * @param onNavigateToDisruptions the banner (`true`: "Mes lignes") and "Perturbations du réseau" (`false`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToSearch: () -> Unit,
    onNavigateToStopDetail: (stopId: String, lineId: String?, direction: String?, editFavoriteId: String?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDisruptions: (mine: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val disruptionsState by viewModel.disruptionsState.collectAsStateWithLifecycle()
    val nearbyState by viewModel.nearbyState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Drives the ViewModel's 30 s auto-refresh loop (and the nearby lookup) only while resumed.
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onEvent(HomeEvent.ScreenResumed)
                Lifecycle.Event.ON_PAUSE -> viewModel.onEvent(HomeEvent.ScreenPaused)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        viewModel.onEvent(HomeEvent.LocationPermissionResult(grants.values.any { it }))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                HomeEffect.NavigateToSearch -> onNavigateToSearch()
                is HomeEffect.NavigateToStopDetail ->
                    onNavigateToStopDetail(effect.stopId, effect.lineId, effect.direction, effect.editFavoriteId)
                is HomeEffect.ShowUndoSnackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Favori supprimé : ${effect.stopName}",
                        actionLabel = "Annuler",
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(HomeEvent.UndoDeleteClicked)
                    }
                }
            }
        }
    }

    val editMode = (uiState as? HomeUiState.Content)?.isEditMode == true
    BackHandler(enabled = editMode) { viewModel.onEvent(HomeEvent.EditModeExited) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (editMode) {
                TopAppBar(
                    title = { Text("Modifier les favoris") },
                    actions = {
                        TextButton(onClick = { viewModel.onEvent(HomeEvent.EditModeExited) }) {
                            Text("Terminé", fontWeight = FontWeight.Bold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        OfflineAwareContent(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize(),
        ) {
            val state = uiState
            if (state is HomeUiState.Content && state.isEditMode) {
                EditModeList(state = state, onEvent = viewModel::onEvent)
            } else {
                PullToRefreshBox(
                    isRefreshing = (state as? HomeUiState.Content)?.isRefreshing == true,
                    onRefresh = { viewModel.onEvent(HomeEvent.RefreshRequested) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    HomeList(
                        state = state,
                        disruptions = disruptionsState,
                        nearby = nearbyState,
                        onEvent = viewModel::onEvent,
                        onOpenSettings = onNavigateToSettings,
                        onOpenDisruptions = { onNavigateToDisruptions(true) },
                        onOpenNetworkDisruptions = { onNavigateToDisruptions(false) },
                        onOpenNearbyStop = { stopId -> onNavigateToStopDetail(stopId, null, null, null) },
                        onAllowLocation = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * Accueil's list, stateless (also rendered by the screenshot tests): search field, banner,
 * favourites (or the empty state), nearby stops, and the network's notices at the very bottom.
 */
@Composable
fun HomeList(
    state: HomeUiState,
    disruptions: HomeDisruptionsUiState,
    nearby: HomeNearbyUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDisruptions: () -> Unit,
    onOpenNearbyStop: (stopId: String) -> Unit,
    onOpenNetworkDisruptions: () -> Unit = onOpenDisruptions,
    onAllowLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "search") {
            SearchFieldRow(onSearch = { onEvent(HomeEvent.SearchClicked) }, onOpenSettings = onOpenSettings)
        }
        if (state is HomeUiState.Content && disruptions.count > 0) {
            item(key = "banner") { DisruptionBanner(disruptions, onClick = onOpenDisruptions) }
        }
        when (state) {
            HomeUiState.Loading -> item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            HomeUiState.Empty -> item(key = "empty") {
                EmptyState(
                    icon = Icons.Filled.Favorite,
                    message = "Ajoutez vos arrêts en favori pour voir leurs prochains départs ici",
                    ctaLabel = "Rechercher un arrêt",
                    onCta = { onEvent(HomeEvent.SearchClicked) },
                    modifier = Modifier.heightIn(min = 240.dp),
                )
            }
            is HomeUiState.Content -> {
                item(key = "favorites_header") {
                    SectionHeader(
                        text = favoritesHeader(state.cards),
                        horizontalPadding = 0.dp,
                        trailing = {
                            TextButton(onClick = { onEvent(HomeEvent.EditModeEntered) }) {
                                Text("Modifier", fontWeight = FontWeight.Bold)
                            }
                        },
                    )
                }
                items(state.cards, key = { it.favorite.id }) { card ->
                    FavoriteCard(
                        card = card,
                        isMenuOpen = state.menuOpenFavoriteId == card.favorite.id,
                        onEvent = onEvent,
                    )
                }
            }
        }
        nearbySection(nearby, onOpenNearbyStop, onAllowLocation, onMore = { onEvent(HomeEvent.SearchClicked) })
        item(key = "network_disruptions") {
            TextButton(onClick = onOpenNetworkDisruptions, modifier = Modifier.fillMaxWidth()) {
                Text("Perturbations du réseau")
            }
        }
    }
}

/** Accueil in edit mode: one row per favourite, then "Ajouter un favori" (internal: screenshot tests). */
@Composable
internal fun EditModeList(state: HomeUiState.Content, onEvent: (HomeEvent) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(state.cards, key = { _, card -> card.favorite.id }) { index, card ->
            FavoriteEditRow(
                favorite = card.favorite,
                lineMode = card.lineMode,
                canMoveUp = index > 0,
                canMoveDown = index < state.cards.lastIndex,
                onEvent = onEvent,
            )
        }
        item(key = "add") {
            OutlinedButton(
                onClick = { onEvent(HomeEvent.SearchClicked) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(48.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ajouter un favori")
            }
        }
    }
}

/** The 48 dp read-only search pill (opens the search screen) and the settings button. */
@Composable
private fun SearchFieldRow(onSearch: () -> Unit, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = onSearch,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.extendedColors.fieldBorder),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .semantics { role = Role.Button },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Arrêt, adresse, ligne",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Settings, contentDescription = "Paramètres", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "2 perturbations sur vos lignes" + the lines' badges + a chevron, on the warning colour. */
@Composable
private fun DisruptionBanner(state: HomeDisruptionsUiState, onClick: () -> Unit) {
    val colors = MaterialTheme.extendedColors
    val text = disruptionBannerText(state.count)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.warningContainer,
        contentColor = colors.onWarningContainer,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = text },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = DisruptionAmber, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.lines.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                LineBadgeStrip(lines = state.lines, modifier = Modifier.widthIn(max = 96.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** "À proximité": the nearest stops, or the invitation to allow location; nothing when unknown. */
private fun LazyListScope.nearbySection(
    nearby: HomeNearbyUiState,
    onOpenStop: (String) -> Unit,
    onAllowLocation: () -> Unit,
    onMore: () -> Unit,
) {
    if (nearby == HomeNearbyUiState.Hidden) return
    item(key = "nearby_header") { SectionHeader("À proximité", horizontalPadding = 0.dp) }
    when (nearby) {
        HomeNearbyUiState.Hidden -> Unit
        HomeNearbyUiState.NeedsPermission -> item(key = "nearby_permission") {
            AppCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Autoriser la localisation pour voir les arrêts proches",
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onAllowLocation) { Text("Autoriser") }
                }
            }
        }
        is HomeNearbyUiState.Stops -> {
            item(key = "nearby_stops") {
                AppCard {
                    Column {
                        nearby.stops.forEach { stop -> NearbyStopRow(stop, onClick = { onOpenStop(stop.result.stop.id) }) }
                    }
                }
            }
            item(key = "nearby_more") {
                TextButton(onClick = onMore) { Text("Plus d'arrêts à proximité") }
            }
        }
    }
}

/** A nearby stop: name over "240 m · 4 min à pied", its badges on the right (the name first). */
@Composable
private fun NearbyStopRow(stop: NearbyStop, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            NameWithLineBadges(
                title = {
                    Text(
                        text = stop.result.stop.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                lines = stop.result.lines,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = nearbySubtitle(stop.distanceMeters),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
