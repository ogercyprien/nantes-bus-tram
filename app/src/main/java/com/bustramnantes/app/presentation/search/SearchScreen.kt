package com.bustramnantes.app.presentation.search

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.presentation.common.components.OfflineAwareContent
import com.bustramnantes.app.domain.model.RecentSearchType

/**
 * The full-screen search, opened from the search field of Accueil and of the Plan tab (no longer a
 * tab): stop search and address search. Back ([onBack]) returns where it was opened.
 *
 * A chosen stop (a result or a recent stop) goes to [onStopChosen], which the graph turns into the
 * Stop Detail sheet, or into a selection on the map when the search was opened from Plan. Every
 * other destination [onNavigate] is called with is a concrete route string (the address Stop
 * Detail handoff, [addressStopDetailRoute]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onStopChosen: (stopId: String) -> Unit,
    onNavigate: (route: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // First composition: if location is already granted, kick an immediate proximity research. When
    // it isn't, we intentionally do NOT prompt here - the one-time app-level welcome dialog (see
    // MainActivity) owns the first-run explanation + permission request. Search works fine without
    // location (results fall back to alphabetical).
    LaunchedEffect(Unit) {
        val alreadyGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) viewModel.onLocationPermissionResult(true)
    }

    // Re-resolve the current location every time the screen is (re)opened so the default
    // proximity-sorted stop list follows the user rather than sticking to the location known when
    // this VM was created.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onScreenResumed()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Recherche") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
            )
        },
    ) { paddingValues ->
        OfflineAwareContent(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            StopAddressModeContent(
                uiState = uiState,
                onStopQueryChange = viewModel::onStopQueryChange,
                onAddressQueryChange = viewModel::onAddressQueryChange,
                onOpenAddressSearch = viewModel::onOpenAddressSearch,
                onCloseAddressSearch = viewModel::onCloseAddressSearch,
                onStopSelected = { result ->
                    viewModel.onStopResultSelected(result)
                    onStopChosen(result.stop.id)
                },
                onAddressSelected = { address -> onNavigate(viewModel.onAddressResultSelected(address)) },
                onRecentSearchSelected = { recent ->
                    val stopId = recent.stopId
                    if (recent.type == RecentSearchType.STOP && stopId != null) {
                        onStopChosen(stopId)
                    } else {
                        viewModel.onRecentSearchSelected(recent)?.let(onNavigate)
                    }
                },
                onDeleteRecentSearch = viewModel::onDeleteRecentSearch,
            )
        }
    }
}
