package com.bustramnantes.app.presentation.itineraryform

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.presentation.common.components.OfflineAwareContent

/**
 * The Itinéraire tab: the two-field form, the travel time and "Chercher". [onNavigate] receives
 * the `itinerary_results` route built by [ItineraryFormViewModel.buildJourneySearchRoute].
 *
 * [viewModel] is passed in by the graph (`AppNavGraph`), which also feeds it the time shifts and
 * swaps the results screen leaves on this entry's `SavedStateHandle`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItineraryFormScreen(
    onNavigate: (route: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ItineraryFormViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Itinéraire") }) },
    ) { paddingValues ->
        OfflineAwareContent(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            ItineraryFormContent(
                uiState = uiState,
                onQueryChange = viewModel::onItineraryQueryChange,
                onFocusChanged = viewModel::onItineraryFieldFocusChanged,
                onStopSelected = viewModel::onItineraryStopSelected,
                onAddressSelected = viewModel::onItineraryAddressSelected,
                onSwap = viewModel::onSwapItineraryFields,
                onSearch = { viewModel.buildJourneySearchRoute()?.let(onNavigate) },
                onOpenDepartureTimePicker = viewModel::onOpenDepartureTimePicker,
                onDismissDepartureTimePicker = viewModel::onDismissDepartureTimePicker,
                onDepartureTimeSelected = viewModel::onDepartureTimeSelected,
            )
        }
    }
}
