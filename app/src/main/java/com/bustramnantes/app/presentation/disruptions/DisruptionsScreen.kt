package com.bustramnantes.app.presentation.disruptions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.components.ChoiceChip
import com.bustramnantes.app.presentation.common.components.DisruptionSheet
import com.bustramnantes.app.presentation.common.components.EmptyState
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.LineBadgeStrip
import com.bustramnantes.app.presentation.common.components.SectionHeader
import com.bustramnantes.app.presentation.common.utils.formatDisruptionEndShort
import com.bustramnantes.app.presentation.common.utils.formatDisruptionStartShort
import com.bustramnantes.app.presentation.common.utils.formatDisruptionWhen
import kotlinx.datetime.Clock

/**
 * The network's disruption notices (Okina GTFS-RT Alerts): "Mes lignes · 2" / "Tout le réseau ·
 * 28" / "Par ligne" chips, then "En ce moment" (incidents, one card each), "Travaux et déviations"
 * (compact rows in one card) and "À venir". Tapping a notice opens it in a sheet. Notices that name
 * no line (rare: a city-wide event) only show under "Tout le réseau" unfiltered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisruptionsScreen(
    onNavigateBack: () -> Unit,
    viewModel: DisruptionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Perturbations", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        DisruptionsContent(state = state, onEvent = viewModel::onEvent, modifier = Modifier.padding(padding))
    }
    state.openDisruption?.let { d ->
        DisruptionSheet(
            disruption = d,
            lines = d.lineIds.mapNotNull(state.linesById::get),
            onDismiss = { viewModel.onEvent(DisruptionsEvent.DismissDisruption) },
        )
    }
}

/** The screen's list, stateless (also rendered by the screenshot tests). */
@Composable
fun DisruptionsContent(state: DisruptionsUiState, onEvent: (DisruptionsEvent) -> Unit, modifier: Modifier = Modifier) {
    val now = Clock.System.now()
    val open: (Disruption) -> Unit = { onEvent(DisruptionsEvent.DisruptionClicked(it)) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "scopes") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                if (state.hasFavorites) {
                    ChoiceChip(
                        label = "Mes lignes · ${state.mineCount}",
                        selected = state.scope == DisruptionScope.MINE,
                        onClick = { onEvent(DisruptionsEvent.ScopeSelected(DisruptionScope.MINE)) },
                    )
                }
                ChoiceChip(
                    label = "Tout le réseau · ${state.allCount}",
                    selected = state.scope == DisruptionScope.ALL,
                    onClick = { onEvent(DisruptionsEvent.ScopeSelected(DisruptionScope.ALL)) },
                )
                ChoiceChip(label = "Par ligne", selected = state.byLine, onClick = { onEvent(DisruptionsEvent.ByLineToggled) })
            }
        }
        if (state.byLine && state.lineFilters.isNotEmpty()) {
            item(key = "lines") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    ChoiceChip(label = "Toutes", selected = state.selectedLineId == null, onClick = { onEvent(DisruptionsEvent.LineFilterSelected(null)) })
                    state.lineFilters.forEach { line ->
                        val selected = state.selectedLineId == line.id
                        androidx.compose.material3.Surface(
                            onClick = { onEvent(DisruptionsEvent.LineFilterSelected(line.id)) },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = "Ligne ${line.shortName}" },
                        ) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) { LineBadge(line, size = LineBadgeSize.Small) }
                        }
                    }
                }
            }
        }
        if (state.isEmpty) {
            item(key = "empty") {
                if (state.scope == DisruptionScope.MINE) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        EmptyState(icon = Icons.Filled.CheckCircle, message = "Aucune perturbation sur vos lignes")
                        TextButton(onClick = { onEvent(DisruptionsEvent.ScopeSelected(DisruptionScope.ALL)) }) { Text("Voir tout le réseau") }
                    }
                } else {
                    EmptyState(icon = Icons.Filled.CheckCircle, message = "Aucune perturbation signalée")
                }
            }
        }
        if (state.incidents.isNotEmpty()) {
            item(key = "incidents_header") { SectionHeader("En ce moment · ${state.incidents.size}", horizontalPadding = 0.dp) }
            items(state.incidents, key = { "i|${it.id}" }) { d -> IncidentCard(d, state, now, onClick = { open(d) }) }
        }
        compactSection("works", "Travaux et déviations · ${state.works.size}", state.works, state) { d -> formatDisruptionEndShort(d, now) to open }
        compactSection("upcoming", "À venir · ${state.upcoming.size}", state.upcoming, state) { d -> formatDisruptionStartShort(d, now) to open }
        item(key = "source") {
            Text(
                text = "Source : Naolib / Nantes Métropole, données ouvertes (GTFS-RT).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

/** An incident: alert icon, title on two lines, "Jusqu'à 11:00", its badges. */
@Composable
private fun IncidentCard(d: Disruption, state: DisruptionsUiState, now: kotlinx.datetime.Instant, onClick: () -> Unit) {
    AppCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(d.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(formatDisruptionWhen(d, now), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val lines = d.lineIds.mapNotNull(state.linesById::get)
            if (lines.isNotEmpty()) {
                LineBadgeStrip(lines = lines, modifier = Modifier.padding(start = 30.dp, top = 8.dp).fillMaxWidth())
            }
        }
    }
}

/** One card of compact 52 dp rows: badges (at most 72 dp, scrolling), title, the date on the right. */
private fun LazyListScope.compactSection(
    key: String,
    title: String,
    disruptions: List<Disruption>,
    state: DisruptionsUiState,
    dateAndOpen: (Disruption) -> Pair<String?, (Disruption) -> Unit>,
) {
    if (disruptions.isEmpty()) return
    item(key = "${key}_header") { SectionHeader(title, horizontalPadding = 0.dp) }
    item(key = "${key}_card") {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                disruptions.forEachIndexed { i, d ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val (date, open) = dateAndOpen(d)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { open(d) }
                            .padding(horizontal = 12.dp),
                    ) {
                        val lines = d.lineIds.mapNotNull(state.linesById::get)
                        if (lines.isNotEmpty()) {
                            LineBadgeStrip(lines = lines, modifier = Modifier.widthIn(max = 72.dp))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(d.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        date?.let {
                            Spacer(Modifier.width(8.dp))
                            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
