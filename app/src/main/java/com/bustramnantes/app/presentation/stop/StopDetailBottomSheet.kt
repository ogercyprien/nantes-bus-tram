package com.bustramnantes.app.presentation.stop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.util.LineDisplayOrder
import com.bustramnantes.app.presentation.common.components.AppModalBottomSheet
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.LineBadgeStrip
import com.bustramnantes.app.presentation.common.components.LIVE_DOT_GAP
import com.bustramnantes.app.presentation.common.components.LiveDot
import com.bustramnantes.app.presentation.common.components.NextDepartureBlock
import com.bustramnantes.app.presentation.common.components.NextDepartureSize
import com.bustramnantes.app.presentation.common.components.ShortRunLabel
import com.bustramnantes.app.presentation.common.theme.extendedColors
import com.bustramnantes.app.presentation.common.theme.tabular
import com.bustramnantes.app.presentation.common.utils.NANTES_TIME_ZONE
import com.bustramnantes.app.presentation.common.utils.PHANTOM_DEPARTURE_LABEL
import com.bustramnantes.app.presentation.common.utils.describeDepartureSummary
import com.bustramnantes.app.presentation.common.utils.destinationLabel
import com.bustramnantes.app.presentation.common.utils.summarizeDepartures
import kotlin.math.roundToLong
import kotlinx.datetime.Clock
import com.bustramnantes.app.domain.util.DepartureGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.presentation.common.components.DisruptionBox
import com.bustramnantes.app.presentation.common.components.DisruptionSheet
import com.bustramnantes.app.presentation.common.components.LineBadgeWithAlert
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.SheetHandle
import com.bustramnantes.app.presentation.common.utils.END_OF_SERVICE_LABEL
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Minimum sheet-content height as a fraction of the available height. Kept high (and paired with
 * `skipPartiallyExpanded = true` below) so the sheet opens tall enough to show the next departures
 * immediately - the previous ~60% partial peek opened too low and had to be dragged up, made worse
 * by the (now-removed) map thumbnail eating vertical space.
 */
private const val STOP_DETAIL_MIN_HEIGHT_FRACTION = 0.9f

/**
 * Stop Detail bottom sheet: stop header, an actions row (favorite granularity
 * picker, plan from/to here) and departures grouped by line/direction with 30s auto-refresh. There
 * is intentionally no map thumbnail - it added no value and pushed the departures below the fold.
 *
 * This composable owns the [ModalBottomSheet] itself and is called from the
 * `dialog(Screen.StopDetail.ROUTE_PATTERN, …)` destination in `AppNavGraph`:
 *
 * ```
 * dialog(route = Screen.StopDetail.ROUTE_PATTERN, arguments = Screen.StopDetail.arguments, …) {
 *     StopDetailBottomSheet(
 *         onNavigateToItinerary = { route -> navController.openItineraryForm(route) },
 *         onDismiss = { navController.popBackStack() },
 *     )
 * }
 * ```
 *
 * The `stopId`/`lineId`/`direction` route args are read by [StopDetailViewModel] itself via
 * `SavedStateHandle` (Hilt's `hiltViewModel()` scopes it to this back-stack entry) - no args need
 * to be passed into this composable directly.
 *
 * The sheet opens straight to its expanded height (`skipPartiallyExpanded = true`) with a content
 * min-height of [STOP_DETAIL_MIN_HEIGHT_FRACTION] of the available space (via [BoxWithConstraints]),
 * so the next departures are visible immediately without dragging.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopDetailBottomSheet(
    onNavigateToItinerary: (String) -> Unit,
    onShowOnMap: (stopId: String, stopName: String) -> Unit,
    onOpenTimetable: (StopDetailEffect.OpenTimetable) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    startLowered: Boolean = false,
    viewModel: StopDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Normally open straight to the expanded height so departures are visible at once. When opened
    // via "Voir sur la carte" ([startLowered]), allow a partial detent so the sheet settles at a low
    // peek over the map (draggable up); a transparent scrim then keeps the map behind it visible.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = !startLowered)
    // Snackbar host lives *inside* the sheet: the sheet is a Dialog overlay, so a snackbar shown by
    // the underlying screen's scaffold would be drawn behind it and never seen.
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is StopDetailEffect.NavigateToItinerary -> onNavigateToItinerary(effect.route)
                is StopDetailEffect.ShowOnMap -> onShowOnMap(effect.stopId, effect.stopName)
                is StopDetailEffect.OpenTimetable -> onOpenTimetable(effect)
                is StopDetailEffect.LocateOnMap -> Unit // Only the Plan tab's sheet offers it.
                is StopDetailEffect.ShowMessage -> {
                    val result = snackbarHostState.showSnackbar(effect.message, actionLabel = effect.actionLabel)
                    if (result == SnackbarResult.ActionPerformed) effect.action?.let(viewModel::onEvent)
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        scrimColor = if (startLowered) Color.Transparent else BottomSheetDefaults.ScrimColor,
        dragHandle = { SheetHandle() },
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val minHeight = maxHeight * STOP_DETAIL_MIN_HEIGHT_FRACTION
                StopDetailSheetInner(
                    uiState = uiState,
                    onEvent = viewModel::onEvent,
                    showMapAction = true,
                    modifier = Modifier.heightIn(min = minHeight),
                )
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * The Stop Detail sheet *body* (header + actions + departures + the favorite-granularity dialog),
 * with no sheet container of its own - so it can be hosted either inside the [ModalBottomSheet]
 * dialog overlay (from Home/Search/Itinerary) or inside the Map screen's non-modal
 * `BottomSheetScaffold` (which keeps the map interactive behind it).
 *
 * [showMapAction] adds the "Voir sur la carte" action; the Map host passes `false` (you are already
 * there).
 */
@Composable
fun StopDetailSheetInner(
    uiState: StopDetailUiState,
    onEvent: (StopDetailEvent) -> Unit,
    showMapAction: Boolean,
    modifier: Modifier = Modifier,
) {
    StopDetailSheetContent(uiState = uiState, onEvent = onEvent, showMapAction = showMapAction, modifier = modifier)

    uiState.openDisruption?.let { disruption ->
        DisruptionSheet(
            disruption = disruption,
            lines = disruption.lineIds.mapNotNull(uiState.linesById::get),
            onDismiss = { onEvent(StopDetailEvent.DismissDisruption) },
        )
    }

    FavoriteDialogs(uiState = uiState, onEvent = onEvent)
}

/** Whichever favorite dialog [StopDetailUiState.favoriteDialog] asks for (see [FavoriteDialog]). */
@Composable
private fun FavoriteDialogs(uiState: StopDetailUiState, onEvent: (StopDetailEvent) -> Unit) {
    val dismiss = { onEvent(StopDetailEvent.DismissFavoriteDialog) }
    when (val dialog = uiState.favoriteDialog) {
        null -> Unit
        FavoriteDialog.Manage -> StopFavoritesDialog(
            stopName = uiState.displayName,
            favorites = uiState.favoritesForStop,
            departureGroups = uiState.departureGroups,
            onEdit = { onEvent(StopDetailEvent.EditFavoriteClicked(it.id)) },
            onRemove = { onEvent(StopDetailEvent.RemoveFavoriteClicked(it)) },
            onAdd = { onEvent(StopDetailEvent.AddFavoriteClicked) },
            onDismiss = dismiss,
        )
        is FavoriteDialog.Add, is FavoriteDialog.Edit -> {
            val mode = when (dialog) {
                is FavoriteDialog.Edit ->
                    uiState.favoritesForStop.find { it.id == dialog.favoriteId }?.let(FavoritePickerMode::Edit)
                else -> FavoritePickerMode.Add
            } ?: return // The edited favorite isn't loaded (yet) - nothing to show.
            // Keyed so moving between pickers starts each one afresh (its selection is `remember`ed).
            key(dialog) {
                FavoriteGranularityDialog(
                    mode = mode,
                    stopName = uiState.displayName,
                    departureGroups = uiState.departureGroups,
                    initialLineId = uiState.focusedLineId,
                    initialDirection = uiState.focusedDirection,
                    existingFavorites = uiState.favoritesForStop,
                    isSaving = uiState.isSavingFavorite,
                    onConfirm = { onEvent(it) },
                    onRemove = { onEvent(StopDetailEvent.RemoveFavoriteClicked(it)) },
                    onDismiss = dismiss,
                )
            }
        }
    }
}

@Composable
private fun StopDetailSheetContent(
    uiState: StopDetailUiState,
    onEvent: (StopDetailEvent) -> Unit,
    showMapAction: Boolean,
    modifier: Modifier = Modifier,
) {
    var disruptionsListOpen by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 16.dp),
    ) {
        item(key = "header") { StopDetailHeader(uiState, showMapAction, onEvent) }
        item(key = "actions") {
            Spacer(Modifier.height(12.dp))
            StopDetailActionsRow(onEvent = onEvent)
        }
        disruptionLine(uiState.disruptions)?.let { line ->
            item(key = "disruptions") {
                Spacer(Modifier.height(12.dp))
                StopDisruptionLine(
                    line = line,
                    lines = line.all.flatMap { it.lineIds }.distinct().mapNotNull(uiState.linesById::get),
                    onClick = {
                        if (line.all.size == 1) onEvent(StopDetailEvent.DisruptionClicked(line.first)) else disruptionsListOpen = true
                    },
                )
            }
        }

        if (uiState.showDeparturesSection) {
            // On the map ("Voir sur la carte" hidden), each direction can show where it boards.
            departuresSection(
                uiState = uiState,
                onEvent = onEvent,
                locateOnMap = !showMapAction && uiState.stop != null,
                expanded = expanded,
                onToggle = { key -> expanded = if (key in expanded) expanded - key else expanded + key },
            )
        } else {
            item {
                Text(
                    text = "Aucun horaire pour cette position",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
    }

    if (disruptionsListOpen) {
        StopDisruptionsSheet(uiState = uiState, onEvent = onEvent, onDismiss = { disruptionsListOpen = false })
    }
}

/**
 * Stop name (24 sp, two lines at most), the focused side of a split stop as a subtitle
 * ([focusSubtitle]), the badges; at the top right the star disc (outline: "Mettre en favori";
 * filled: favourites exist, opens their list) and, off the map, the map disc ("Voir sur la carte").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopDetailHeader(uiState: StopDetailUiState, showMapAction: Boolean, onEvent: (StopDetailEvent) -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiState.displayName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            focusSubtitle(uiState.focusedDirectionNames)?.let { subtitle ->
                Text(text = subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (uiState.stopLines.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    uiState.stopLines.sortedWith(LineDisplayOrder).forEach { line ->
                        LineBadgeWithAlert(line = line, hasDisruption = line.id in uiState.disruptedLineIds, size = LineBadgeSize.Small)
                    }
                }
            }
            if (uiState.stopNotFound) {
                Text(
                    text = "Arrêt introuvable",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (uiState.stop != null) {
            Spacer(Modifier.width(8.dp))
            HeaderDisc(
                icon = if (uiState.hasAnyFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                tint = if (uiState.hasAnyFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                description = if (uiState.hasAnyFavorite) "Favoris à cet arrêt (${uiState.favoritesForStop.size})" else "Mettre en favori",
                onClick = { onEvent(StopDetailEvent.FavoriteActionClicked) },
            )
            if (showMapAction) {
                Spacer(Modifier.width(8.dp))
                HeaderDisc(
                    icon = Icons.Filled.Map,
                    tint = MaterialTheme.colorScheme.onSurface,
                    description = "Voir sur la carte",
                    onClick = { onEvent(StopDetailEvent.ShowOnMapClicked) },
                )
            }
        }
    }
}

/** A 44 dp neutral disc icon button of the header. */
@Composable
private fun HeaderDisc(icon: ImageVector, tint: Color, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
        Icon(icon, contentDescription = description, tint = tint)
    }
}

/** "Partir d'ici" and "Y aller", two labelled tonal buttons side by side. */
@Composable
private fun StopDetailActionsRow(onEvent: (StopDetailEvent) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
            onClick = { onEvent(StopDetailEvent.PlanFromHereClicked) },
            modifier = Modifier.weight(1f).height(44.dp),
        ) {
            Icon(Icons.Filled.TripOrigin, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Partir d'ici", fontWeight = FontWeight.Bold)
        }
        FilledTonalButton(
            onClick = { onEvent(StopDetailEvent.PlanToHereClicked) },
            modifier = Modifier.weight(1f).height(44.dp),
        ) {
            Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Y aller", fontWeight = FontWeight.Bold)
        }
    }
}

/** One 44 dp warning row: the lines concerned, the most relevant notice, "et 2 autres". */
@Composable
private fun StopDisruptionLine(line: DisruptionLine, lines: List<Line>, onClick: () -> Unit) {
    val colors = MaterialTheme.extendedColors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.warningContainer,
        contentColor = colors.onWarningContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = DisruptionAmber, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            if (lines.isNotEmpty()) {
                LineBadgeStrip(lines = lines, modifier = Modifier.widthIn(max = 64.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = line.first.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            line.othersText?.let {
                Text(it, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Several notices: a sheet listing them under "À cet arrêt" and "Sur les lignes de cet arrêt". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StopDisruptionsSheet(uiState: StopDetailUiState, onEvent: (StopDetailEvent) -> Unit, onDismiss: () -> Unit) {
    val linesOf: (Disruption) -> List<Line> = { d -> d.lineIds.mapNotNull(uiState.linesById::get) }
    val open: (Disruption) -> Unit = { onDismiss(); onEvent(StopDetailEvent.DisruptionClicked(it)) }
    AppModalBottomSheet(onDismiss = onDismiss, title = "Perturbations") {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DisruptionBox(disruptions = uiState.disruptions.atStop, linesOf = linesOf, onOpen = open, header = "À cet arrêt")
            DisruptionBox(disruptions = uiState.disruptions.onLines, linesOf = linesOf, onOpen = open, header = "Sur les lignes de cet arrêt")
        }
    }
}

/** [locateOnMap]: an expanded row offers "Où monter", showing its quay on the map (Plan tab only). */
private fun LazyListScope.departuresSection(
    uiState: StopDetailUiState,
    onEvent: (StopDetailEvent) -> Unit,
    locateOnMap: Boolean,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
) {
    item(key = "board_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Prochains départs", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            uiState.realtimeStatus?.let { RealtimeStatusLabel(it) }
        }
    }

    // A connectivity/other error shows a banner + retry ABOVE the rows; the rows stay visible below
    // (they come from the local network) so the user still sees what serves the stop.
    if (uiState.departuresErrorMessage != null) {
        item { DeparturesErrorBanner(message = uiState.departuresErrorMessage, onEvent = onEvent) }
    }

    when {
        // The map's focus (a stop split by direction) puts the tapped side's rows first.
        uiState.departureGroups.isNotEmpty() -> items(
            if (uiState.focusedDirections.isEmpty()) uiState.departureGroups else uiState.departureGroups.sortedByDescending(uiState::isFocused),
            key = { it.groupKey },
        ) { group ->
            // The theoretical-timetable button needs a loaded stop and a numeric direction code.
            val canOpenTimetable = uiState.stop != null && group.direction.code.toIntOrNull() != null
            StopDirectionRow(
                group = group,
                isFocused = uiState.isFocused(group),
                isExpanded = group.groupKey in expanded,
                isFavorite = isCoveredByFavorite(group, uiState.favoritesForStop),
                isLoadingTimes = uiState.isLoadingDepartures,
                hasError = uiState.departuresErrorMessage != null,
                hasDisruption = group.lineId in uiState.disruptedLineIds,
                onToggle = { onToggle(group.groupKey) },
                onTimetableClick = if (canOpenTimetable) ({ onEvent(StopDetailEvent.TimetableClicked(group)) }) else null,
                onLocateClick = if (locateOnMap) ({ onEvent(StopDetailEvent.LocateDirectionClicked(group)) }) else null,
            )
        }

        // No rows known yet and still loading (e.g. cold cache) - a single spinner.
        uiState.isLoadingDepartures -> item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        // No rows, done loading, no error -> genuinely nothing serves this stop right now.
        uiState.departuresErrorMessage == null -> item {
            Text(
                text = END_OF_SERVICE_LABEL,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

/**
 * Where the board's times come from, in a few words, with the live dot when they are live and a
 * small spinner while real-time data is on its way (the shared SIRI slot can be up to 30 s away).
 */
@Composable
private fun RealtimeStatusLabel(status: RealtimeStatus) {
    val (text, spinning) = when (status) {
        is RealtimeStatus.Live -> "Temps réel · ${formatClockTime(status.fetchedAtMs)}" to false
        is RealtimeStatus.Cached ->
            "Temps réel de ${formatClockTime(status.fetchedAtMs)}" + (if (status.refreshing) " · actualisation…" else "") to status.refreshing
        RealtimeStatus.Fetching -> "Récupération du temps réel…" to true
        RealtimeStatus.Unavailable -> "Temps réel indisponible · horaires théoriques" to false
        RealtimeStatus.TimetableOnly -> "Horaires théoriques" to false
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (status is RealtimeStatus.Live) {
            LiveDot()
            Spacer(Modifier.width(LIVE_DOT_GAP))
        }
        if (spinning) {
            CircularProgressIndicator(
                modifier = Modifier.padding(end = 6.dp).size(12.dp),
                strokeWidth = 1.5.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(text = text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Formats an epoch-millis wall-clock instant as "HH:mm" in the device timezone (this is the local
 * time the data was fetched, so device tz is correct - unlike departure clock times). */
private fun formatClockTime(epochMs: Long): String {
    val local = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
}

@Composable
private fun DeparturesErrorBanner(message: String, onEvent: (StopDetailEvent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Button(
            onClick = { onEvent(StopDetailEvent.RetryDeparturesClicked) },
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Réessayer", modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/**
 * One line + direction of the board in one 58 dp row: badge, the direction (a star when a favourite
 * follows it), the next departure large and "puis 16, 27 min", a chevron. Tapped, it expands in
 * place: the line's long name, the next departures as "17:43 · 5 min" lines, and "Où monter" (Plan
 * tab) / "Horaires". Focused rows (the tapped side of a split stop) sit on primaryContainer.
 */
@Composable
internal fun StopDirectionRow(
    group: DepartureGroup,
    isFocused: Boolean,
    isExpanded: Boolean,
    isFavorite: Boolean,
    isLoadingTimes: Boolean,
    hasError: Boolean,
    hasDisruption: Boolean,
    onToggle: () -> Unit,
    onTimetableClick: (() -> Unit)?,
    onLocateClick: (() -> Unit)?,
    now: kotlinx.datetime.Instant = Clock.System.now(),
) {
    val summary = summarizeDepartures(group.departures, now, directionName = group.direction.name)
    val background = if (isFocused) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clickable(onClick = onToggle)
                .semantics(mergeDescendants = true) {
                    contentDescription = describeDepartureSummary(summary, group.lineNumber, group.direction.name) +
                        if (isFavorite) ", en favori" else ""
                }
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            LineBadgeWithAlert(
                shortName = group.lineNumber,
                backgroundColorHex = group.lineColor,
                textColorHex = group.lineTextColor,
                mode = group.transportMode,
                hasDisruption = hasDisruption,
                size = LineBadgeSize.Medium,
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.direction.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isFavorite) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp).size(16.dp),
                        )
                    }
                }
                summary.nextShortRun?.let { ShortRunLabel(it) }
            }
            when {
                group.departures.isNotEmpty() -> NextDepartureBlock(summary = summary, size = NextDepartureSize.Medium)
                isLoadingTimes -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                hasError -> Text("Horaires indisponibles", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Text(END_OF_SERVICE_LABEL, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp).size(20.dp),
            )
        }
        if (isExpanded) {
            Column(modifier = Modifier.padding(start = 46.dp, end = 8.dp, bottom = 8.dp)) {
                if (group.lineName.isNotBlank()) {
                    Text(group.lineName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                group.departures.forEach { departure -> DepartureLine(departure, group.direction.name, now) }
                Row {
                    if (onLocateClick != null) {
                        TextButton(onClick = onLocateClick) {
                            Icon(Icons.Outlined.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Où monter")
                        }
                    }
                    if (onTimetableClick != null) {
                        TextButton(onClick = onTimetableClick) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Horaires")
                        }
                    }
                }
            }
        }
    }
}

/** "17:43 · 5 min" (real time in primary, a suspected phantom struck through and said), and a short run's end. */
@Composable
private fun DepartureLine(departure: Departure, directionName: String, now: kotlinx.datetime.Instant) {
    val clock = formatHourMinute(departure.nextDepartedTime)
    val minutes = ((departure.nextDepartedTime - now).inWholeSeconds / 60.0).roundToLong().coerceAtLeast(0)
    val phantom = departure.isSuspectedPhantom
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 28.dp)) {
        Text(
            text = if (minutes <= 60) "$clock · $minutes min" else clock,
            style = MaterialTheme.typography.bodyMedium.tabular(),
            fontWeight = if (departure.isRealtime && !phantom) FontWeight.Bold else FontWeight.Normal,
            color = when {
                phantom -> MaterialTheme.colorScheme.outline
                departure.isRealtime -> MaterialTheme.extendedColors.liveText
                else -> MaterialTheme.colorScheme.onSurface
            },
            textDecoration = if (phantom) TextDecoration.LineThrough else null,
        )
        if (phantom) {
            Text(
                " · $PHANTOM_DEPARTURE_LABEL",
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        departure.destinationLabel(directionName)?.let {
            Spacer(Modifier.width(8.dp))
            ShortRunLabel(it)
        }
    }
}

private fun formatHourMinute(instant: kotlinx.datetime.Instant): String {
    val local = instant.toLocalDateTime(NANTES_TIME_ZONE)
    return "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
}
