package com.bustramnantes.app.presentation.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.bustramnantes.app.domain.model.BoardingQuay
import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.presentation.common.components.OfflineAwareContent
import com.bustramnantes.app.presentation.common.components.SheetHandle
import com.bustramnantes.app.presentation.common.map.MapBubble
import com.bustramnantes.app.presentation.common.map.MapBubbleLayers
import com.bustramnantes.app.presentation.common.map.BubbleSide
import com.bustramnantes.app.presentation.common.map.MapBubbles
import com.bustramnantes.app.presentation.common.map.NaolibMapView
import com.bustramnantes.app.presentation.common.navigation.Screen
import com.bustramnantes.app.presentation.common.navigation.openItineraryForm
import com.bustramnantes.app.presentation.common.theme.maxHeightBelowStatusBar
import com.bustramnantes.app.presentation.stop.StopDetailEffect
import com.bustramnantes.app.presentation.stop.StopDetailSheetInner
import com.bustramnantes.app.presentation.stop.StopDetailViewModel
import com.bustramnantes.app.presentation.common.utils.NANTES_LATITUDE
import com.bustramnantes.app.presentation.common.utils.NANTES_LONGITUDE
import com.bustramnantes.app.presentation.common.utils.isWithinNantesArea
import com.bustramnantes.app.presentation.map.components.MapSearchBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.bustramnantes.transit.lines.LineMap
import com.bustramnantes.transit.lines.MapRoute
import com.bustramnantes.transit.lines.WebMercator
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponent
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/**
 * What the map's ring marks: [stop], on the marker of StopPlace [stopPlaceId] (any member's when
 * null) nearest ([x], [y]) (Web Mercator) - the tapped marker, found again in each zoom's layout.
 * [focus]: the directions the tap focused (a side of a stop split by direction), whose quays the
 * camera shows. A new object per selection: the camera goes to the stop's quays on each one.
 */
private class MapSelection(
    val stop: Stop,
    val stopPlaceId: String?,
    val x: Double,
    val y: Double,
    val focus: Set<LineDirection> = emptySet(),
)

private const val DEFAULT_ZOOM = 12.0
private const val FOCUSED_ZOOM = 16.0
private const val CAMERA_ANIM_MS = 800
private const val USER_LOCATION_EASE_MS = 1000
private const val LOCATION_POLL_ATTEMPTS = 6
private const val LOCATION_POLL_DELAY_MS = 500L
/** Half-size (dp) of the padded box used to make tapping a stop marker forgiving. */
private const val TAP_TOLERANCE_DP = 20f
/**
 * Peek height of the in-screen Stop Detail sheet: the header, the actions, the disruption line, the
 * board's first line and two departure rows - at most this, and never more than
 * [STOP_SHEET_PEEK_FRACTION] of the screen.
 */
private val STOP_SHEET_MAX_PEEK = 380.dp
private const val STOP_SHEET_PEEK_FRACTION = 0.55f
/** Zooms the camera keeps to when it shows a stop's quays: close enough to tell the pavements apart. */
private const val QUAYS_MIN_ZOOM = 15.5
private const val QUAYS_MAX_ZOOM = 18.0
/** Quay bubbles: from this zoom (below, the stop is a dot among many), full (directions) from 17. */
private const val QUAY_BUBBLES_MIN_ZOOM = 14.5f
private const val QUAY_BUBBLES_FULL_ZOOM = 17f

/**
 * Full-screen Naolib network map, on the shared [NaolibMapView] (base style + lifecycle forwarding)
 * with our own line map on top ([LineMapLayers]: lines side by side, line numbers, stop dots on the
 * lines, station dashes), redrawn every half zoom.
 *
 * Unlike the Home/Search/Itinerary entry points (which open Stop Detail as a `ModalBottomSheet` over
 * a `dialog()` destination), the map hosts the **same sheet body** ([StopDetailSheetInner]) itself,
 * inside a **non-modal [BottomSheetScaffold]**. There is deliberately no scrim, so the map stays
 * pan/zoom-interactive beneath the sheet - the user can drag the sheet to a peek, move the map, and
 * drag it back up. Tapping a stop marker / a search result / a "Voir sur la carte" preselect calls
 * [selectStopOnMap], which re-points the single reused [StopDetailViewModel] at that stop, moves the
 * highlight ring, animates the camera, and raises the sheet from `Hidden` to its peek. Tapping away
 * from the stops unselects the stop: the ring goes and the sheet is hidden (polling stops). Dragging
 * the sheet to `Hidden` (or Back) only dismisses it: the ring stays, to show what was looked up.
 * The map stays full-screen under the sheet (no split layout).
 *
 * **Where to board.** The open stop's quays are shown at their exact GTFS positions (the stop's marker
 * sits on the drawn lines, not on the pavement) with a bubble each: the lines boarding there and where
 * they go ([MapBubbles.forQuays], "[C6] → Hôtel de Ville"), compact (badges only) below zoom 17,
 * giving way to each other on a collision (their dots stay). The camera fits the quays above the
 * sheet. Map and sheet are linked through the sheet's focus ([StopDetailUiState.focusedDirections]):
 * tapping a bubble focuses its directions in the sheet (highlighted, listed first); "Où monter" on a
 * direction block focuses it and brings the camera to its quay; focused quays' bubbles are outlined,
 * always full and never hidden.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    viewModel: MapViewModel = hiltViewModel(),
    stopDetailViewModel: StopDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stopDetailUiState by stopDetailViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    val stopSheetPeek = minOf(STOP_SHEET_MAX_PEEK, screenHeight * STOP_SHEET_PEEK_FRACTION)

    // "Voir sur la carte" delivers the stop id to preselect on THIS Map back-stack entry's own
    // SavedStateHandle (see NavController.showStopOnMap). It must be read from the entry's handle -
    // a different instance than the one Hilt injects into MapViewModel, which never sees that write
    // (that mismatch was the "map opens but the sheet doesn't" bug). We observe it here and clear it
    // once consumed so it fires exactly once.
    val mapBackStackEntry = remember(navController) { navController.getBackStackEntry(Screen.Map.route) }
    val preselectStopId by mapBackStackEntry.savedStateHandle
        .getStateFlow<String?>(Screen.Map.PRESELECT_STOP_ID_KEY, null)
        .collectAsStateWithLifecycle()

    // The Stop Detail sheet is hosted *inside* this screen via a non-modal BottomSheetScaffold (no
    // scrim), so the map stays pan/zoom-interactive while the sheet is up - the user can drag the
    // sheet down to a peek, move the map, and drag it back up. Starts Hidden until a stop is picked.
    val sheetState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(
            initialValue = SheetValue.Hidden,
            skipHiddenState = false,
        ),
    )

    var hasLocationPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }
    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    // Kept fresh across recomposition so the (long-lived, created-once) MapLibre click listener
    // below always reads the latest stops rather than closing over a stale list.
    val latestStops by rememberUpdatedState(uiState.stops)
    // The camera's zoom, rounded to half a level when the camera settles: the line map is redrawn for it.
    var zoomBucket by remember { mutableStateOf(DEFAULT_ZOOM) }
    // What the line map currently shows: the routes its layers were built for, and its stop markers.
    var lineMapRoutes by remember { mutableStateOf<List<MapRoute>?>(null) }
    var markerStops by remember { mutableStateOf<Set<String>>(emptySet()) }
    // The layout on screen: its markers answer taps and carry the ring.
    var shownLayout by remember { mutableStateOf<LineMap?>(null) }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var hasCenteredOnUser by remember { mutableStateOf(false) }
    var locationComponentActivated by remember { mutableStateOf(false) }
    // The last stop the user opened, kept highlighted on the map (a colored ring) even after the
    // sheet is dismissed, so it's easy to see which one was just looked up - until a tap away from
    // the stops unselects it.
    var selection by remember { mutableStateOf<MapSelection?>(null) }
    // The selected stop's boarding points and their bubbles (see "Where to board" above).
    var quays by remember { mutableStateOf<List<BoardingQuay>>(emptyList()) }
    var bubbles by remember { mutableStateOf<List<MapBubble>>(emptyList()) }
    // The drawn size of each bubble (side, width, height px) and the padding the camera last used.
    var bubbleSizes by remember { mutableStateOf<List<Triple<BubbleSide, Int, Int>>>(emptyList()) }
    var lastQuaysPadding by remember { mutableStateOf(IntArray(4)) }
    val latestBubbles by rememberUpdatedState(bubbles)
    val bubbleLayers = remember { MapBubbleLayers(fullFromZoom = QUAY_BUBBLES_FULL_ZOOM, minZoom = QUAY_BUBBLES_MIN_ZOOM) }

    // Selects a stop: highlight ring + center camera + re-point the in-screen Stop Detail sheet at it.
    // No navigation - the sheet lives in this screen. The sheet is *raised* by a separate effect keyed
    // on the selected stop id (so it animates only once the sheet content actually exists - see below).
    // [marker]: the line-map marker tapped, when the stop has several (see [StopMarkerPick]); the ring
    // and [focus] lists the directions boarding there. The camera follows once the stop's quays are
    // known (the effect keyed on the selection): it shows them, the focused ones when there are some.
    fun selectStopOnMap(stop: Stop, marker: LineMap.StopMarker? = null, focus: Set<LineDirection> = emptySet()) {
        val lat = marker?.let { WebMercator.lat(it.y) } ?: stop.lat
        val lon = marker?.let { WebMercator.lon(it.x) } ?: stop.lon
        selection = MapSelection(stop, marker?.stopId, WebMercator.x(lon), WebMercator.y(lat), focus)
        stopDetailViewModel.selectStop(stop.id, focus)
    }

    // The camera on [points] (quays), above the sheet's peek and below the search bar.
    // The padding leaves room for the bubbles as drawn ([bubbleSizes], MapBubbles.paddingFor), so a
    // bubble beside its quay is never cut by the screen edge, the search bar or the sheet.
    fun quaysPadding(): IntArray {
        val density = context.resources.displayMetrics.density
        val base = intArrayOf(
            (16 * density).toInt(), (88 * density).toInt(), (16 * density).toInt(),
            ((stopSheetPeek.value + 16) * density).toInt(),
        )
        return MapBubbles.paddingFor(bubbleSizes, base, (16 * density).toInt())
    }

    fun showQuays(points: List<LatLng>) {
        val map = mapLibreMap ?: return
        val padding = quaysPadding()
        lastQuaysPadding = padding
        cameraForQuays(map, points, padding, QUAYS_MIN_ZOOM, QUAYS_MAX_ZOOM)?.let {
            map.animateCamera(CameraUpdateFactory.newCameraPosition(it), CAMERA_ANIM_MS)
        }
    }

    // The quays boarding one of [directions] (all of them when none does).
    fun quayPoints(directions: Set<LineDirection>): List<LatLng> {
        val focused = quays.filter { q -> q.lines.any { it.lineDirection in directions } }
        return focused.ifEmpty { quays }.map { LatLng(it.lat, it.lon) }
    }

    // Recenter the camera on the user's last known fix. If permission is missing, request it (the
    // location effect below then activates the component); if the fix isn't available yet, tell the
    // user rather than silently doing nothing.
    fun recenterOnUser() {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            return
        }
        val location = if (locationComponentActivated) mapLibreMap?.locationComponent?.lastKnownLocation else null
        if (location != null) {
            mapLibreMap?.easeCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), FOCUSED_ZOOM),
                USER_LOCATION_EASE_MS,
            )
        } else {
            scope.launch { snackbarHostState.showSnackbar("Position introuvable pour le moment") }
        }
    }

    // Adds this screen's layers on top of the shared base style (backdrop + OSM, see NaolibMapView)
    // once per map instance, then wires the click listener.
    fun onStyleLoaded(map: MapLibreMap, loadedStyle: Style) {
        val density = context.resources.displayMetrics.density
        // Bottom-LEFT: the top edge is under the search bar, and the bottom-right holds the
        // "recenter on me" FAB, so the compass would collide with it there.
        map.uiSettings.setCompassGravity(android.view.Gravity.BOTTOM or android.view.Gravity.START)
        map.uiSettings.setCompassMargins((12 * density).toInt(), 0, 0, (16 * density).toInt())
        // The lines go below these two layers: see the effect keyed on the line map further down.
        // Selected-stop halo is added BEFORE the stops layer so the white stop dot draws on top
        // of its highlight ring (the ring surrounds the dot rather than covering it).
        loadedStyle.addSource(MapStyleIds.selectedStopSource(selection?.stop))
        loadedStyle.addLayer(MapStyleIds.selectedStopLayer())
        loadedStyle.addSource(MapStyleIds.stopsGeoJsonSource(latestStops))
        loadedStyle.addLayer(MapStyleIds.stopsCircleLayer())
        // The quay bubbles on top of everything (the line map goes below the ring, further down).
        bubbleLayers.addTo(loadedStyle)

        map.moveCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(NANTES_LATITUDE, NANTES_LONGITUDE), DEFAULT_ZOOM),
        )
        map.addOnCameraIdleListener { zoomBucket = (map.cameraPosition.zoom * 2).roundToInt() / 2.0 }

        val tapTolerancePx = TAP_TOLERANCE_DP * density
        map.addOnMapClickListener { latLng ->
            val screenPoint = map.projection.toScreenLocation(latLng)
            // A quay bubble (or its dot) first: it focuses its directions in the sheet (raised again
            // if it was dismissed) and brings the camera onto it.
            val bubble = MapBubbleLayers.keyAt(map, screenPoint, 10 * density)
                ?.let { key -> latestBubbles.firstOrNull { it.key == key } }
            val selected = selection
            if (bubble != null && selected != null) {
                stopDetailViewModel.selectStop(selected.stop.id, bubble.lineDirections)
                showQuays(listOf(LatLng(bubble.lat, bubble.lon)))
                return@addOnMapClickListener true
            }
            // Query a padded box (not the exact pixel) so small stop dots are forgiving to tap.
            val tapBox = android.graphics.RectF(
                screenPoint.x - tapTolerancePx,
                screenPoint.y - tapTolerancePx,
                screenPoint.x + tapTolerancePx,
                screenPoint.y + tapTolerancePx,
            )
            // Both the line map's markers and the fallback dots carry a StopPlace id; a merged stop
            // answers to any of its members' ids. A stop can have several markers (a StopPlace split
            // across streets, merged same-name StopPlaces): the one nearest the finger is the one meant.
            val tappedIds = map.queryRenderedFeatures(
                tapBox, MapStyleIds.LAYER_STOPS, LineMapLayers.LAYER_DOTS, LineMapLayers.LAYER_DASH,
            ).mapNotNullTo(LinkedHashSet()) { it.getStringProperty(MapStyleIds.STOP_PROPERTY_ID) }
            val layout = shownLayout
            val marker = layout?.let {
                StopMarkerPick.nearest(it.stops, tappedIds, WebMercator.x(latLng.longitude), WebMercator.y(latLng.latitude))
            }
            val tappedStopId = marker?.stopId ?: tappedIds.firstOrNull()
            val tappedStop = tappedStopId?.let { id -> latestStops.firstOrNull { it.id == id || id in it.memberIds } }
            if (tappedStop != null && marker != null && layout != null) {
                scope.launch { selectStopOnMap(tappedStop, marker, viewModel.directionsAtMarker(marker, layout.stops)) }
            } else if (tappedStop != null) {
                selectStopOnMap(tappedStop)
            } else {
                // Tap away from the stops -> unselect: no ring, sheet hidden (reveals the whole map;
                // hiding it clears the selection, see the snapshotFlow effect below).
                selection = null
                scope.launch { sheetState.bottomSheetState.hide() }
            }
            true
        }

        mapLibreMap = map
        style = loadedStyle
    }

    // Our line map: the layout for the current zoom, redrawn off the main thread for each half zoom.
    LaunchedEffect(style, uiState.lineMaps, zoomBucket) {
        val s = style ?: return@LaunchedEffect
        val maps = uiState.lineMaps ?: return@LaunchedEffect
        val zoom = zoomBucket
        val layout = maps.layoutFor(zoom)
        val rendered = withContext(Dispatchers.Default) { LineMapLayers.render(layout, zoom) }
        if (lineMapRoutes !== layout.routes) {
            LineMapLayers.install(s, layout.routes, MapStyleIds.LAYER_SELECTED_STOP)
            lineMapRoutes = layout.routes
        }
        LineMapLayers.show(s, rendered)
        markerStops = rendered.markerStops
        shownLayout = layout
    }

    // Stop dots for the stops the line map has no marker for (served only by lines it doesn't draw:
    // school runs, night lines), at their GTFS position, so every stop can still be tapped (every
    // stop until the line map is on screen).
    LaunchedEffect(style, uiState.stops, markerStops) {
        val shown = if (markerStops.isEmpty()) uiState.stops else uiState.stops.filter { stop -> stop.memberIds.none { it in markerStops } }
        style?.getSourceAs<GeoJsonSource>(MapStyleIds.SOURCE_STOPS)
            ?.setGeoJson(MapStyleIds.stopsToFeatureCollection(shown))
    }

    // Move the highlight ring to whichever stop was last opened (persists after the sheet closes): on
    // its marker on the lines when the line map has one, else at the stop's position. Of a stop's
    // markers, the one nearest the selection's point (the tapped marker, at this zoom's layout).
    LaunchedEffect(style, selection, shownLayout) {
        val sel = selection
        val markers = shownLayout?.stops.orEmpty()
        val marker = sel?.let {
            StopMarkerPick.nearest(markers, setOfNotNull(it.stopPlaceId), it.x, it.y)
                ?: StopMarkerPick.nearest(markers, it.stop.memberIds.toSet(), it.x, it.y)
        }
        val stop = sel?.stop
        val ring = if (stop != null && marker != null) stop.copy(lat = WebMercator.lat(marker.y), lon = WebMercator.lon(marker.x)) else stop
        style?.getSourceAs<GeoJsonSource>(MapStyleIds.SOURCE_SELECTED_STOP)
            ?.setGeoJson(MapStyleIds.stopsToFeatureCollection(listOfNotNull(ring)))
    }

    // The selected stop's quays, and the camera on them: on the focused ones (a side of a stop split by
    // direction) or all of them; on the marker when the network knows no quay to board at.
    LaunchedEffect(selection, mapLibreMap) {
        val sel = selection
        quays = if (sel == null) emptyList() else viewModel.boardingQuays(sel.stop.id)
        if (sel == null || mapLibreMap == null) return@LaunchedEffect
        if (quays.isNotEmpty()) {
            showQuays(quayPoints(sel.focus))
        } else {
            mapLibreMap?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(WebMercator.lat(sel.y), WebMercator.lon(sel.x)), FOCUSED_ZOOM),
                CAMERA_ANIM_MS,
            )
        }
    }

    // The quay bubbles, emphasised where the sheet focuses (drawn off the main thread).
    LaunchedEffect(style, quays, stopDetailUiState.focusedDirections) {
        val s = style ?: return@LaunchedEffect
        bubbles = MapBubbles.forQuays(quays, stopDetailUiState.focusedDirections, selection?.stop?.id)
        val density = context.resources.displayMetrics.density
        val rendered = withContext(Dispatchers.Default) { MapBubbleLayers.render(bubbles, density) }
        bubbleLayers.show(s, rendered)
        bubbleSizes = bubbles.mapNotNull { b ->
            rendered.images["bubble-${b.key}-full"]?.let { Triple(b.side, it.width, it.height) }
        }
        // The camera was placed before the bubbles were drawn: place it again when they need more room.
        val sel = selection
        if (sel != null && quays.isNotEmpty()) {
            val wanted = quaysPadding()
            if (wanted.indices.any { kotlin.math.abs(wanted[it] - lastQuaysPadding[it]) > 8 }) showQuays(quayPoints(sel.focus))
        }
    }

    // "Voir sur la carte": preselect + open the sheet for the stop the dialog handed us (via this
    // entry's SavedStateHandle, read above). Re-runs once the stops list / map are ready, then clears
    // the key so a recomposition/restore doesn't reopen it.
    LaunchedEffect(preselectStopId, uiState.stops, mapLibreMap) {
        val id = preselectStopId ?: return@LaunchedEffect
        val stop = uiState.stops.firstOrNull { it.id == id } ?: return@LaunchedEffect
        viewModel.onPreselectStop(id)
        selectStopOnMap(stop)
        mapBackStackEntry.savedStateHandle[Screen.Map.PRESELECT_STOP_ID_KEY] = null
    }

    // Back from a process killed in the background: the sheet's state is saved with the activity, so it
    // comes back open, and so does the stop it showed (StopDetailViewModel keeps it in its
    // SavedStateHandle) - but not this screen's ring and camera. Put them back on that stop once it
    // is loaded and the map is up (no selection here yet = nothing was tapped since the restore; a
    // sheet on its way down = a tap away just unselected it).
    LaunchedEffect(stopDetailUiState.stop, mapLibreMap) {
        val stop = stopDetailUiState.stop ?: return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        if (selection != null || sheetState.bottomSheetState.targetValue == SheetValue.Hidden) return@LaunchedEffect
        selection = MapSelection(stop, null, WebMercator.x(stop.lon), WebMercator.y(stop.lat), stopDetailUiState.focusedDirections)
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(stop.lat, stop.lon), FOCUSED_ZOOM))
    }

    // Never leave an empty sheet up: an open sheet with no stop behind it (restored open while its
    // stop was not, or the stop gone from a newer network) is hidden, which clears the selection.
    LaunchedEffect(stopDetailUiState.stopId, stopDetailUiState.stopNotFound, sheetState.bottomSheetState.currentValue) {
        val noStop = stopDetailUiState.stopId.isBlank() || stopDetailUiState.stopNotFound
        if (noStop && sheetState.bottomSheetState.currentValue != SheetValue.Hidden) {
            sheetState.bottomSheetState.hide()
        }
    }

    // Raise the sheet to its peek whenever a stop becomes selected. Keyed on the stop id so it runs
    // *after* the sheet content for that stop has been composed (its anchors exist), which the earlier
    // imperative call raced ahead of - leaving the sheet stuck Hidden (a blank map).
    LaunchedEffect(stopDetailUiState.stopId) {
        if (stopDetailUiState.stopId.isNotBlank()) {
            sheetState.bottomSheetState.partialExpand()
        }
    }

    // Stop polling only when the user actually dismisses the sheet (it returns to Hidden *after*
    // having been shown). Guarding on `wasVisible` avoids the initial-Hidden emission racing with an
    // incoming selection and clearing it (which would blank the panel).
    LaunchedEffect(sheetState.bottomSheetState) {
        var wasVisible = false
        snapshotFlow { sheetState.bottomSheetState.currentValue }.collect { value ->
            if (value != SheetValue.Hidden) {
                wasVisible = true
            } else if (wasVisible) {
                wasVisible = false
                stopDetailViewModel.clearSelection()
            }
        }
    }

    // Stop Detail effects raised from inside the in-screen sheet (e.g. "Départ d'ici" -> the Itinéraire tab).
    LaunchedEffect(stopDetailViewModel) {
        stopDetailViewModel.effects.collect { effect ->
            when (effect) {
                is StopDetailEffect.NavigateToItinerary -> navController.openItineraryForm(effect.route)
                is StopDetailEffect.ShowOnMap -> Unit // Already on the map; the action is hidden here.
                // "Où monter": the sheet down to its peek and the camera on that direction's quay.
                is StopDetailEffect.LocateOnMap -> {
                    scope.launch { sheetState.bottomSheetState.partialExpand() }
                    showQuays(quayPoints(setOf(effect.direction)))
                }
                is StopDetailEffect.OpenTimetable -> navController.navigate(
                    Screen.Timetable.createRoute(
                        stopId = effect.stopId,
                        lineNumber = effect.lineNumber,
                        directionId = effect.directionId,
                        stopName = effect.stopName,
                    ),
                )
                is StopDetailEffect.ShowMessage -> scope.launch {
                    val result = snackbarHostState.showSnackbar(effect.message, actionLabel = effect.actionLabel)
                    if (result == SnackbarResult.ActionPerformed) effect.action?.let(stopDetailViewModel::onEvent)
                }
            }
        }
    }

    // Enable the user-location dot once permission is granted and the style is ready; also uses
    // the location to recenter the default camera if the user is within the Nantes area.
    // MapLibre's LocationComponent doesn't expose a simple one-shot "first fix"
    // callback in this SDK surface, so this polls `lastKnownLocation` briefly after activation.
    LaunchedEffect(style, hasLocationPermission) {
        val map = mapLibreMap
        val currentStyle = style
        if (map == null || currentStyle == null || !hasLocationPermission || locationComponentActivated) {
            return@LaunchedEffect
        }
        val locationComponent = enableLocationComponent(map, currentStyle, context) ?: return@LaunchedEffect
        locationComponentActivated = true

        var attempts = 0
        while (attempts < LOCATION_POLL_ATTEMPTS && !hasCenteredOnUser) {
            val location = locationComponent.lastKnownLocation
            if (location != null) {
                viewModel.onEvent(MapEvent.UserLocationKnown(location.latitude, location.longitude))
                if (isWithinNantesArea(location.latitude, location.longitude)) {
                    hasCenteredOnUser = true
                    map.easeCamera(
                        CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), DEFAULT_ZOOM),
                        USER_LOCATION_EASE_MS,
                    )
                }
                break
            }
            attempts++
            delay(LOCATION_POLL_DELAY_MS)
        }
    }

    // Back should dismiss the in-screen Stop Detail sheet (like closing the Stop Detail modal on the
    // other tabs) rather than leaving the Map / exiting the app. Enabled only while the sheet is up;
    // hiding it triggers the snapshotFlow effect above, which clears the selection and stops polling.
    BackHandler(enabled = sheetState.bottomSheetState.currentValue != SheetValue.Hidden) {
        scope.launch { sheetState.bottomSheetState.hide() }
    }

    BottomSheetScaffold(
        scaffoldState = sheetState,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        sheetPeekHeight = stopSheetPeek,
        sheetDragHandle = { SheetHandle() },
        sheetContent = {
            // Rendered only while a stop is targeted; the sheet is Hidden otherwise. "Voir sur la
            // carte" is omitted here (showMapAction = false) - you are already on the map.
            if (stopDetailUiState.stopId.isNotBlank()) {
                // Fill the sheet's height so the departures list is the sheet's scroll driver: at the
                // peek it stays put, and only once expanded-and-scrolled-to-top does a further downward
                // swipe collapse the sheet (Material3 sheet <-> list nested scroll). The drag handle
                // always collapses it too.
                StopDetailSheetInner(
                    uiState = stopDetailUiState,
                    onEvent = stopDetailViewModel::onEvent,
                    showMapAction = false,
                    // The map draws under the status bar (edge to edge); the expanded sheet doesn't.
                    modifier = Modifier
                        .fillMaxWidth()
                        .maxHeightBelowStatusBar()
                        .fillMaxHeight(),
                )
            }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            OfflineAwareContent(modifier = Modifier.fillMaxSize()) {
                NaolibMapView(onStyleLoaded = ::onStyleLoaded, modifier = Modifier.fillMaxSize())
            }

            MapSearchBar(
                query = uiState.searchQuery,
                isExpanded = uiState.isSearchExpanded,
                results = uiState.searchResults,
                isSearching = uiState.isSearching,
                showNoResults = uiState.showNoResults,
                onQueryChange = { viewModel.onEvent(MapEvent.SearchQueryChanged(it)) },
                onExpandedChange = { viewModel.onEvent(MapEvent.SearchExpandedChanged(it)) },
                onResultSelected = { stop ->
                    viewModel.onEvent(MapEvent.SearchExpandedChanged(false))
                    selectStopOnMap(stop)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .padding(16.dp),
            )

            // "Recenter on me" - hidden while the sheet is up (the peek would cover it anyway).
            if (sheetState.bottomSheetState.currentValue == SheetValue.Hidden) {
                FloatingActionButton(
                    onClick = { recenterOnUser() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "Recentrer sur ma position")
                }
            }
        }
    }
}

private fun Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private fun enableLocationComponent(map: MapLibreMap, style: Style, context: Context): LocationComponent? {
    if (!context.hasLocationPermission()) return null
    return try {
        val locationComponent = map.locationComponent
        // The puck (with its accuracy circle and pulse) above the stops and bubbles, so it is never
        // buried under markers at city zoom.
        val above = listOf(
            com.bustramnantes.app.presentation.common.map.MapBubbleLayers.LAYER_EMPHASISED,
            com.bustramnantes.app.presentation.common.map.MapBubbleLayers.LAYER_BUBBLES,
            MapStyleIds.LAYER_SELECTED_STOP,
            LineMapLayers.LAYER_DOTS,
            MapStyleIds.LAYER_STOPS,
        ).firstOrNull { style.getLayer(it) != null }
        val options = LocationComponentOptions.builder(context)
            .pulseEnabled(true)
            .apply { if (above != null) layerAbove(above) }
            .build()
        locationComponent.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).locationComponentOptions(options).build(),
        )
        locationComponent.isLocationComponentEnabled = true
        locationComponent.cameraMode = CameraMode.NONE
        locationComponent.renderMode = RenderMode.COMPASS
        locationComponent
    } catch (_: SecurityException) {
        null
    }
}

/**
 * A camera showing every one of [points] inside the map minus [padding] (left, top, right, bottom,
 * px), its zoom kept within [minZoom]..[maxZoom] (two quays 5 m apart don't need zoom 21; a stop
 * spread over 200 m is still shown close up). A clamped zoom keeps the points where the padding puts
 * them: the target's offset from the points' centre (the padding's doing) is scaled to the new zoom.
 * Null when the map can't tell yet (not laid out, padding larger than the view).
 */
private fun cameraForQuays(map: MapLibreMap, points: List<LatLng>, padding: IntArray, minZoom: Double, maxZoom: Double): CameraPosition? {
    if (points.isEmpty()) return null
    // A single point (or quays on one spot): a small box around it, the zoom clamp does the rest.
    val pad = 0.0002
    val bounds = LatLngBounds.Builder()
        .include(LatLng(points.minOf { it.latitude } - pad, points.minOf { it.longitude } - pad))
        .include(LatLng(points.maxOf { it.latitude } + pad, points.maxOf { it.longitude } + pad))
        .build()
    val fitted = runCatching { map.getCameraForLatLngBounds(bounds, padding) }.getOrNull() ?: return null
    val target = fitted.target ?: return null
    val zoom = fitted.zoom.coerceIn(minZoom, maxZoom)
    val centre = bounds.center
    val scale = Math.pow(2.0, fitted.zoom - zoom)
    return CameraPosition.Builder()
        .target(LatLng(centre.latitude + (target.latitude - centre.latitude) * scale, centre.longitude + (target.longitude - centre.longitude) * scale))
        .zoom(zoom)
        .build()
}
