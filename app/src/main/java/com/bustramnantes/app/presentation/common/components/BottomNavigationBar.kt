package com.bustramnantes.app.presentation.common.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.presentation.common.navigation.Screen

/**
 * The 3 bottom-nav tabs: Accueil (favourites and nearby stops) / Itinéraire (the form) / Plan.
 * Search is not a tab: it is a full-screen destination opened from the search field of Accueil
 * and of Plan.
 *
 * [destinationRoute] is the route *pattern* as registered in [androidx.navigation.NavGraphBuilder]
 * (what `NavDestination.route` holds, e.g. [Screen.Itinerary.ROUTE_PATTERN] with its query
 * placeholders) - compare against it for tab-selected highlighting. [navigateRoute] is the
 * concrete string to pass to `navController.navigate(...)` when the tab is tapped.
 */
enum class BottomNavTab(
    val navigateRoute: String,
    val destinationRoute: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(Screen.Home.route, Screen.Home.route, "Accueil", Icons.Filled.Home, Icons.Outlined.Home),
    ITINERARY(
        Screen.Itinerary.BASE_ROUTE,
        Screen.Itinerary.ROUTE_PATTERN,
        "Itinéraire",
        Icons.Filled.Route,
        Icons.Outlined.Route,
    ),
    MAP(Screen.Map.route, Screen.Map.route, "Plan", Icons.Filled.Map, Icons.Outlined.Map),
}

/**
 * Material3 [NavigationBar] hosting the tabs, in the card colour with a 1 dp top divider and no
 * tonal elevation; the selected tab is a primaryContainer pill behind its icon, its label bold.
 * [currentDestinationRoute] should be
 * `navController.currentBackStackEntryAsState().value?.destination?.route` (the *pattern*, not
 * the resolved instance) so that Itinéraire stays highlighted whichever prefill args are present.
 */
@Composable
fun BottomNavigationBar(
    currentDestinationRoute: String?,
    onTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 0.dp,
        ) {
            BottomNavTab.entries.forEach { tab ->
                val selected = currentDestinationRoute == tab.destinationRoute
                NavigationBarItem(
                    selected = selected,
                    onClick = { onTabSelected(tab.navigateRoute) },
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
