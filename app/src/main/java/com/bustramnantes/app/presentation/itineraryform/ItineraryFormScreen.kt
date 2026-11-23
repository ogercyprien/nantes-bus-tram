package com.bustramnantes.app.presentation.itineraryform

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.presentation.common.components.OfflineAwareContent
import com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget

/**
 * The Itinéraire tab (the form): title "Itinéraire" (a tab, no back button), then
 * [ItineraryFormContent]. [onPick] opens the search screen in pick mode for one end; [onNavigate]
 * receives the `itinerary_results` route.
 *
 * [viewModel] is passed in by the graph (`AppNavGraph`), which also feeds it the picked places, the
 * time shifts and the swaps the other screens leave on this entry's `SavedStateHandle`.
 */
@Composable
fun ItineraryFormScreen(
    onNavigate: (route: String) -> Unit,
    onPick: (SearchPrefillTarget) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ItineraryFormViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ItineraryFormEffect.OpenResults -> onNavigate(effect.route)
                is ItineraryFormEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Text(
                text = "Itinéraire",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        OfflineAwareContent(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            ItineraryFormContent(
                state = uiState,
                onPick = onPick,
                onSwap = viewModel::onSwapItineraryFields,
                onTravelTimeChange = viewModel::onTravelTimeChange,
                onSearch = viewModel::onSearch,
                onRecentTrip = viewModel::onRecentTripSelected,
                onDeleteRecentTrip = viewModel::onDeleteRecentTrip,
                onFavoriteDestination = viewModel::onFavoriteDestination,
            )
        }
    }
}
