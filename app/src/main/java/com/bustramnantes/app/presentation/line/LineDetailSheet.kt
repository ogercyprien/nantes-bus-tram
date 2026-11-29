package com.bustramnantes.app.presentation.line

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.presentation.common.components.AppModalBottomSheet
import com.bustramnantes.app.presentation.common.components.ChoiceChip
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.DisruptionSheet
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.NameWithLineBadges
import com.bustramnantes.app.presentation.common.theme.extendedColors

/**
 * A line, from the search: badge and long name, its notices in force in one line, the two
 * directions as chips, and the stops of the chosen direction in order (each with the other lines
 * serving it). A stop opens its sheet focused on this line and direction ([onStopClick]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineDetailSheet(
    onStopClick: (stopId: String, lineId: String, direction: String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: LineDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AppModalBottomSheet(onDismiss = onDismiss) {
        LineDetailContent(
            state = state,
            onDirection = viewModel::onDirectionSelected,
            onDisruption = { viewModel.onDisruptionClicked(it) },
            onStopClick = { stopId -> state.line?.let { onStopClick(stopId, it.id, state.directionCode) } },
        )
    }
    state.openDisruption?.let { d ->
        DisruptionSheet(disruption = d, lines = d.lineIds.mapNotNull(state.linesById::get), onDismiss = { viewModel.onDisruptionClicked(null) })
    }
}

/** The sheet's body, stateless (also rendered by the screenshot tests). */
@Composable
fun LineDetailContent(
    state: LineDetailUiState,
    onDirection: (String) -> Unit,
    onDisruption: (com.bustramnantes.app.domain.model.Disruption) -> Unit,
    onStopClick: (String) -> Unit,
) {
    val line = state.line
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
                if (line != null) LineBadge(line, size = LineBadgeSize.Large)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = line?.longName?.ifBlank { null } ?: line?.let { "Ligne ${it.shortName}" } ?: "Ligne",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        state.disruptions.firstOrNull()?.let { first ->
            item(key = "disruption") {
                val colors = MaterialTheme.extendedColors
                Surface(
                    onClick = { onDisruption(first) },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.warningContainer,
                    contentColor = colors.onWarningContainer,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().heightIn(min = 44.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = DisruptionAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(first.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        val others = state.disruptions.size - 1
                        if (others > 0) Text(if (others == 1) "et 1 autre" else "et $others autres", fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
        item(key = "directions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                line?.directions?.forEach { direction ->
                    ChoiceChip(label = "vers ${direction.name}", selected = direction.code == state.directionCode, onClick = { onDirection(direction.code) })
                }
            }
        }
        if (state.isLoading && state.stops.isEmpty()) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
        items(state.stops, key = { "stop_${it.stop.id}" }) { row ->
            Column {
                NameWithLineBadges(
                    title = { Text(row.stop.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    lines = row.otherLines,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onStopClick(row.stop.id) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        item { Spacer(Modifier.heightIn(min = 16.dp)) }
    }
}
