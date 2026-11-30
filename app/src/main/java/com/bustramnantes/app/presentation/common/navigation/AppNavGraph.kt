package com.bustramnantes.app.presentation.common.navigation

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import com.bustramnantes.app.presentation.disruptions.DisruptionsScreen
import com.bustramnantes.app.presentation.home.HomeScreen
import com.bustramnantes.app.presentation.itinerary.ItineraryResultsEvent
import com.bustramnantes.app.presentation.itinerary.ItineraryResultsScreen
import com.bustramnantes.app.presentation.itinerary.ItineraryViewModel
import com.bustramnantes.app.presentation.line.LineDetailSheet
import com.bustramnantes.app.presentation.map.MapScreen
import com.bustramnantes.app.presentation.itineraryform.ItineraryFormScreen
import com.bustramnantes.app.presentation.itineraryform.ItineraryFormViewModel
import com.bustramnantes.app.presentation.search.SearchScreen
import com.bustramnantes.app.presentation.settings.SettingsScreen
import com.bustramnantes.app.presentation.stop.StopDetailBottomSheet
import com.bustramnantes.app.presentation.timetable.TimetableScreen

/**
 * Structurally-complete navigation graph implementing the fixed contract in [Screen]. Hosts the
 * real screen composable at every destination, including the `stop_detail` modal-sheet-over-dialog
 * overlay reachable from any tab.
 *
 * @param startDestination the route of one of the three tabs, from the last-active-tab preference
 * ([resolveStartTab]); Accueil on first launch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavGraph(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                onNavigateToSearch = { navController.openSearch() },
                onNavigateToStopDetail = { stopId, lineId, direction, editFavoriteId ->
                    navController.navigate(
                        Screen.StopDetail.createRoute(stopId, lineId, direction, editFavoriteId = editFavoriteId),
                    )
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToDisruptions = { mine -> navController.navigate(Screen.Disruptions.createRoute(mine)) },
            )
        }

        composable(Screen.Itinerary.ROUTE_PATTERN, arguments = Screen.Itinerary.arguments) { entry ->
            // Same entry-scoped instance ItineraryFormScreen would get on its own; hoisted so the
            // itinerary results' time shifts and swaps (left on this entry's SavedStateHandle, see
            // Screen.Itinerary.ITINERARY_TIME_MODE_RESULT_KEY) can be applied to the form on return.
            val formViewModel: ItineraryFormViewModel = hiltViewModel()
            val handle = entry.savedStateHandle
            val shiftedAt by handle.getStateFlow<String?>(Screen.Itinerary.ITINERARY_DEPARTURE_AT_RESULT_KEY, null)
                .collectAsStateWithLifecycle()
            LaunchedEffect(shiftedAt) {
                val departureAt = shiftedAt ?: return@LaunchedEffect
                formViewModel.onItineraryTimeShiftedInResults(
                    timeMode = Screen.ItineraryResults.parseTimeMode(
                        handle.get<String>(Screen.Itinerary.ITINERARY_TIME_MODE_RESULT_KEY),
                    ),
                    departureAt = departureAt,
                )
                handle.remove<String>(Screen.Itinerary.ITINERARY_TIME_MODE_RESULT_KEY)
                handle.remove<String>(Screen.Itinerary.ITINERARY_DEPARTURE_AT_RESULT_KEY)
            }
            val swapped by handle.getStateFlow<Boolean?>(Screen.Itinerary.ITINERARY_SWAPPED_RESULT_KEY, null)
                .collectAsStateWithLifecycle()
            LaunchedEffect(swapped) {
                val swap = swapped ?: return@LaunchedEffect
                if (swap) formViewModel.onSwapItineraryFields()
                handle.remove<Boolean>(Screen.Itinerary.ITINERARY_SWAPPED_RESULT_KEY)
            }
            val picked by handle.getStateFlow<PickedEndpoint?>(Screen.Itinerary.PICKED_ENDPOINT_KEY, null)
                .collectAsStateWithLifecycle()
            LaunchedEffect(picked) {
                val endpoint = picked ?: return@LaunchedEffect
                formViewModel.onEndpointPicked(endpoint)
                handle.remove<PickedEndpoint>(Screen.Itinerary.PICKED_ENDPOINT_KEY)
            }
            ItineraryFormScreen(
                onNavigate = navController::navigate,
                onPick = { target -> navController.openSearch(pick = target) },
                viewModel = formViewModel,
            )
        }

        composable(Screen.Search.ROUTE_PATTERN, arguments = Screen.Search.arguments) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                // Pick mode: the place goes back to the form underneath, then the search closes.
                onPicked = { endpoint ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(Screen.Itinerary.PICKED_ENDPOINT_KEY, endpoint)
                    navController.popBackStack()
                },
                onNavigateToItinerary = { route -> navController.openItineraryForm(route) },
                // Opened from Plan: back to the map (camera and tab kept), the stop handed over as a
                // preselection on its entry and selected there (its own sheet); from anywhere else:
                // the Stop Detail sheet over the search, so Back returns to the results.
                onStopChosen = { stopId ->
                    val map = navController.previousBackStackEntry?.takeIf { it.destination.route == Screen.Map.route }
                    if (map != null) {
                        navController.popBackStack()
                        map.savedStateHandle[Screen.Map.PRESELECT_STOP_ID_KEY] = stopId
                    } else {
                        navController.navigate(Screen.StopDetail.createRoute(stopId))
                    }
                },
                onNavigate = navController::navigate,
                onLineChosen = { lineId -> navController.navigate(Screen.LineDetail.createRoute(lineId)) },
            )
        }

        dialog(
            route = Screen.LineDetail.ROUTE_PATTERN,
            arguments = Screen.LineDetail.arguments,
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            LineDetailSheet(
                onStopClick = { stopId, lineId, direction ->
                    navController.popBackStack()
                    navController.navigate(Screen.StopDetail.createRoute(stopId, lineId, direction))
                },
                onDismiss = { navController.popBackStack() },
            )
        }

        composable(Screen.Map.route) {
            MapScreen(navController = navController)
        }

        composable(Screen.Disruptions.ROUTE_PATTERN, arguments = Screen.Disruptions.arguments) {
            DisruptionsScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(Screen.Settings.route) {
            SettingsScreen(onNavigateBack = { navController.popBackStack() })
        }

        // Full-size Dialog (usePlatformDefaultWidth = false) hosting the Stop Detail
        // ModalBottomSheet, so this destination behaves like a bottom-sheet overlay reachable from
        // any tab. StopDetailBottomSheet owns the ModalBottomSheet itself.
        dialog(
            route = Screen.StopDetail.ROUTE_PATTERN,
            arguments = Screen.StopDetail.arguments,
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false),
        ) { entry ->
            StopDetailBottomSheet(
                onNavigateToItinerary = { route -> navController.openItineraryForm(route) },
                onShowOnMap = { stopId, _ -> navController.showStopOnMap(stopId) },
                onOpenTimetable = { effect ->
                    navController.navigate(
                        Screen.Timetable.createRoute(
                            stopId = effect.stopId,
                            lineNumber = effect.lineNumber,
                            directionId = effect.directionId,
                            stopName = effect.stopName,
                        ),
                    )
                },
                onDismiss = { navController.popBackStack() },
                startLowered = Screen.StopDetail.loweredFrom(entry),
            )
        }

        composable(
            Screen.ItineraryResults.ROUTE_PATTERN,
            arguments = Screen.ItineraryResults.arguments,
        ) { entry ->
            // Hoisted so a place picked from the header (search in pick mode, which leaves it on this
            // entry's SavedStateHandle) re-plans in place.
            val resultsViewModel: ItineraryViewModel = hiltViewModel()
            val picked by entry.savedStateHandle.getStateFlow<PickedEndpoint?>(Screen.Itinerary.PICKED_ENDPOINT_KEY, null)
                .collectAsStateWithLifecycle()
            LaunchedEffect(picked) {
                val endpoint = picked ?: return@LaunchedEffect
                resultsViewModel.onEvent(ItineraryResultsEvent.ChangeEndpoint(endpoint))
                entry.savedStateHandle.remove<PickedEndpoint>(Screen.Itinerary.PICKED_ENDPOINT_KEY)
            }
            ItineraryResultsScreen(
                viewModel = resultsViewModel,
                onPickEndpoint = { target -> navController.openSearch(pick = target) },
                // The form underneath takes the new end too, as with a swap.
                onEndpointChanged = { endpoint ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(Screen.Itinerary.PICKED_ENDPOINT_KEY, endpoint)
                },
                onBackClick = { navController.popBackStack() },
                onStopClick = { stopId ->
                    navController.navigate(Screen.StopDetail.createRoute(stopId))
                },
                onOpenTimetable = { route -> navController.navigate(route) },
                // In-place "Arriver plus tôt / plus tard": hand the new time back to the Itinerary
                // entry underneath (consumed when it resumes - see the Itinerary destination above).
                onSearchTimeShifted = { timeMode, departureAt ->
                    navController.previousBackStackEntry?.savedStateHandle?.let { handle ->
                        handle[Screen.Itinerary.ITINERARY_TIME_MODE_RESULT_KEY] = timeMode.name
                        handle[Screen.Itinerary.ITINERARY_DEPARTURE_AT_RESULT_KEY] = departureAt
                    }
                },
                // In-place swap: the form underneath swaps too (two swaps cancel out).
                onEndpointsSwapped = {
                    navController.previousBackStackEntry?.savedStateHandle?.let { handle ->
                        handle[Screen.Itinerary.ITINERARY_SWAPPED_RESULT_KEY] =
                            handle.get<Boolean>(Screen.Itinerary.ITINERARY_SWAPPED_RESULT_KEY) != true
                    }
                },
            )
        }

        composable(Screen.Timetable.ROUTE_PATTERN, arguments = Screen.Timetable.arguments) {
            TimetableScreen(onBackClick = { navController.popBackStack() })
        }
    }
}
