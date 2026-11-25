package com.bustramnantes.app.presentation.itinerary

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.presentation.common.components.SheetHandle
import com.bustramnantes.app.presentation.itinerary.map.JourneyMap
import com.bustramnantes.app.presentation.itinerary.map.journeyMapModel

/**
 * The journey detail view: the journey on a map ([JourneyMap], full size) under a non-modal bottom
 * sheet holding the step-by-step [detail] - opened half-way, drag it up to read every step or down
 * to see the map (the map stays pannable under it, as on the Plan tab). No top bar: a floating 44 dp
 * back button over the map ([onBack]). Without any drawable geometry the detail is shown alone, under
 * the same button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JourneyDetailWithMap(
    journey: Journey,
    onStopClick: (stopId: String) -> Unit,
    onBack: () -> Unit,
    detail: @Composable (Modifier) -> Unit,
) {
    val model = remember(journey) { journeyMapModel(journey) }
    if (model == null) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            FloatingBackButton(onBack, Modifier.padding(12.dp))
            detail(Modifier.fillMaxSize())
        }
        return
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val peek = maxHeight * DETAIL_SHEET_PEEK_FRACTION
        BottomSheetScaffold(
            scaffoldState = rememberBottomSheetScaffoldState(),
            sheetPeekHeight = peek,
            sheetDragHandle = { SheetHandle() },
            sheetContent = {
                // Fill the sheet so the detail's list drives it: collapsing once scrolled to the top.
                detail(Modifier.fillMaxWidth().fillMaxHeight())
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                JourneyMap(
                    model = model,
                    bottomInset = peek,
                    onStopClick = onStopClick,
                    modifier = Modifier.fillMaxSize(),
                )
                FloatingBackButton(
                    onBack,
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
                )
            }
        }
    }
}

/** Share of the screen the detail sheet covers when it opens (the map shows above it). */
private const val DETAIL_SHEET_PEEK_FRACTION = 0.5f

/** A 44 dp card-coloured disc with the back arrow, floating over the map. */
@Composable
private fun FloatingBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onBack,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 3.dp,
        modifier = modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour à la liste")
        }
    }
}
