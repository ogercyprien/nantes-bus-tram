package com.bustramnantes.app.presentation.common.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination

/**
 * Switches to one of the 3 bottom-nav tabs (Accueil, Itinéraire, Plan): pops up to the graph's start destination
 * and `launchSingleTop` so repeated taps don't stack duplicates. Tapping a tab therefore always
 * lands on that tab's own screen.
 *
 * Deliberately does NOT use `saveState`/`restoreState`. Those only work cleanly when every
 * destination on a tab's stack belongs to that tab; here cross-tab detours (e.g. Map → Search → Stop
 * Detail) stack on top of whichever tab was active, so `restoreState` would
 * revive that whole sub-stack when you tapped a tab - e.g. tapping "Plan" after that flow restored
 * the search screen instead of the map, which read as "the tab does nothing". Landing on the tab
 * root is predictable; the map camera and lists are cheap to recompute.
 *
 * Used both by [com.bustramnantes.app.presentation.common.components.BottomNavigationBar]'s tap
 * handler (wired in `MainActivity`) and by in-graph destinations that navigate to a tab
 * programmatically.
 */
fun NavController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = false
        }
        launchSingleTop = true
        restoreState = false
    }
}

/**
 * "Voir sur la carte" from a Stop Detail *dialog* sheet (opened over Home/Search/Itinerary): closes
 * that dialog and lands the user on the Map, which then opens its own **in-screen** Stop Detail sheet
 * for [stopId] (preselected marker + search bar prefilled). Because the map's sheet is a non-modal
 * `BottomSheetScaffold`, the map stays interactive beneath it.
 *
 * (1) drops the current dialog sheet, (2) lands on a single fresh Map entry (pops any existing map so
 * we don't stack duplicates), (3) hands that entry the stop id to preselect via its
 * [androidx.lifecycle.SavedStateHandle] (read by `MapViewModel`, which drives the map's sheet).
 */
fun NavController.showStopOnMap(stopId: String) {
    popBackStack()
    navigate(Screen.Map.route) {
        popUpTo(Screen.Map.route) { inclusive = true }
        launchSingleTop = true
    }
    getBackStackEntry(Screen.Map.route).savedStateHandle[Screen.Map.PRESELECT_STOP_ID_KEY] = stopId
}

/**
 * Opens the full-screen search on top of the current screen (Accueil's or Plan's search field);
 * Back returns there. [pick] = the itinerary field the chosen place goes back to (pick mode), or
 * `null` to open the chosen result.
 */
fun NavController.openSearch(pick: SearchPrefillTarget? = null, query: String? = null) {
    navigate(Screen.Search.createRoute(query = query, pick = pick))
}

/**
 * "Départ d'ici" / "Arrivée ici" from a stop sheet: lands on the Itinéraire tab with [route] (a
 * [Screen.Itinerary.createRoute] with its prefill args). Like [navigateToTab] it pops back to the
 * start destination, so the form is a tab root and not a detour stacked on the tab it came from,
 * but it always creates a fresh entry (no `launchSingleTop`): an Itinéraire tab already open must
 * still pick up the new prefill. When the start destination is itself the Itinéraire tab, it is
 * replaced.
 */
fun NavController.openItineraryForm(route: String) {
    val start = graph.findStartDestination()
    navigate(route) {
        popUpTo(start.id) { inclusive = start.route == Screen.Itinerary.ROUTE_PATTERN }
    }
}

/** Last-active-tab names persisted in `AppPreferencesDataStore` ("home" / "itinerary" / "map"). */
object TabNames {
    const val HOME = "home"
    const val ITINERARY = "itinerary"
    const val MAP = "map"
}

/**
 * Start route for a persisted last-active-tab name. The tabs of earlier versions are folded into
 * Accueil: "nearby" (its nearby stops are now a section of Accueil) and "search" (search is no
 * longer a tab), as is a missing or unknown value.
 */
fun resolveStartTab(stored: String?): String = when (stored) {
    TabNames.ITINERARY -> Screen.Itinerary.ROUTE_PATTERN
    TabNames.MAP -> Screen.Map.route
    else -> Screen.Home.route
}

/** The persisted tab name of a destination route pattern, or `null` when it is not a tab. */
fun tabNameOf(destinationRoute: String?): String? = when (destinationRoute) {
    Screen.Home.route -> TabNames.HOME
    Screen.Itinerary.ROUTE_PATTERN -> TabNames.ITINERARY
    Screen.Map.route -> TabNames.MAP
    else -> null
}
