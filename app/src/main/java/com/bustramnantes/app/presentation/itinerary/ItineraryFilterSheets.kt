package com.bustramnantes.app.presentation.itinerary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBoatFilled
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.components.AppModalBottomSheet
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.SectionHeader
import com.bustramnantes.app.presentation.common.components.ToggleChip
import com.bustramnantes.app.presentation.common.components.TravelTimeSelector
import kotlinx.datetime.LocalDate

/**
 * How a [TransportMode] is named and drawn in the filters - the one place a new mode needs a branch
 * here. [plural] heads its group of lines.
 */
private data class ModeLook(val label: String, val plural: String, val icon: ImageVector)

private fun TransportMode.look(): ModeLook = when (this) {
    TransportMode.BUS -> ModeLook("Bus", "Bus", Icons.Filled.DirectionsBus)
    TransportMode.TRAM -> ModeLook("Tram", "Tramways", Icons.Filled.Tram)
    TransportMode.FERRY -> ModeLook("Navibus", "Navibus", Icons.Filled.DirectionsBoat)
    TransportMode.BAC -> ModeLook("Bac de Loire", "Bacs de Loire", Icons.Filled.DirectionsBoatFilled)
    TransportMode.TRAIN -> ModeLook("TER / tram-train", "TER et tram-train", Icons.Filled.Train)
}

/** The mode's name in the filters ("Bus", "Navibus", …) - also the active-filter summaries'. */
fun TransportMode.filterLabel(): String = look().label

/**
 * The one "Filtres" sheet (modes, lines, options) of the results. Ticks are a draft: every change
 * asks for a preview count ([onPreview], timetable only) shown on the button, "Voir 4 itinéraires"
 * applies the draft in one re-plan ([onApply]); closing the sheet any other way drops it;
 * "Réinitialiser" allows everything at once.
 *
 * Lines are toggle chips whose content is the line badge itself, grouped by mode, disabled while
 * their mode is excluded; the last allowed mode stays locked ([canExcludeMode]).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FiltersSheet(
    state: ItineraryFilterUiState,
    previewCount: Int?,
    onPreview: (ItineraryFilters?) -> Unit,
    onApply: (ItineraryFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(state.filters) { mutableStateOf(state.filters) }
    LaunchedEffect(draft) { onPreview(draft) }
    AppModalBottomSheet(
        onDismiss = {
            onPreview(null)
            onDismiss()
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp, bottom = 4.dp)) {
            Text("Filtres", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(
                onClick = {
                    onPreview(null)
                    onApply(ItineraryFilters())
                },
                enabled = draft.isActive || state.filters.isActive,
            ) { Text("Réinitialiser", fontWeight = FontWeight.Bold) }
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (state.modes.size > 1) {
                SectionHeader("Modes", horizontalPadding = 0.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.modes.forEach { mode ->
                        val look = mode.look()
                        val allowed = mode !in draft.excludedModes
                        ToggleChip(
                            selected = allowed,
                            onClick = { draft = draft.toggleMode(mode, state.modes) },
                            enabled = !allowed || draft.canExcludeMode(mode, state.modes),
                        ) {
                            Icon(look.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(look.label, fontSize = 14.sp)
                        }
                    }
                }
            }
            if (state.lineGroups.isNotEmpty()) {
                SectionHeader("Lignes des itinéraires proposés", horizontalPadding = 0.dp, modifier = Modifier.padding(top = 8.dp))
                state.lineGroups.forEach { group ->
                    val modeExcluded = group.mode in draft.excludedModes
                    Text(
                        text = group.mode.look().plural + if (modeExcluded) " · mode exclu" else "",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.lines.forEach { line ->
                            ToggleChip(
                                selected = !modeExcluded && line.id !in draft.excludedLineIds,
                                onClick = { draft = draft.toggleLine(line.id) },
                                enabled = !modeExcluded,
                                modifier = Modifier.semantics { contentDescription = "Ligne ${line.shortName}" },
                            ) {
                                LineBadge(line = line, size = LineBadgeSize.Small)
                            }
                        }
                    }
                }
                Text(
                    text = "L'itinéraire est recalculé sans les modes et lignes décochés.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            SectionHeader("Options", horizontalPadding = 0.dp, modifier = Modifier.padding(top = 8.dp))
            OptionRow(
                icon = Icons.AutoMirrored.Filled.Accessible,
                title = "Accessible en fauteuil roulant",
                detail = "Uniquement les arrêts et les véhicules signalés accessibles par le réseau.",
                checked = draft.accessibleOnly,
                onToggle = { draft = draft.copy(accessibleOnly = !draft.accessibleOnly) },
            )
            OptionRow(
                icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                title = "Limiter la marche",
                detail = "Arrêts à moins de 600 m, correspondances à pied de 300 m au plus.",
                checked = draft.lessWalking,
                onToggle = { draft = draft.copy(lessWalking = !draft.lessWalking) },
            )
        }
        Button(
            onClick = {
                onPreview(null)
                onApply(draft)
            },
            enabled = previewCount != 0,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp),
        ) {
            Text(filtersApplyLabel(previewCount), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** "Voir 4 itinéraires" / "Voir 1 itinéraire", "Voir les résultats" while counting, or none found. */
fun filtersApplyLabel(previewCount: Int?): String = when (previewCount) {
    null -> "Voir les résultats"
    0 -> "Aucun itinéraire avec ces filtres"
    1 -> "Voir 1 itinéraire"
    else -> "Voir $previewCount itinéraires"
}

/** A 52 dp checkbox row with its detail text. */
@Composable
private fun OptionRow(icon: ImageVector, title: String, detail: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 6.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(text = detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The time chip's sheet: [TravelTimeSelector] on a draft, then "Voir les itinéraires" (a time takes
 * two picks, date then hour, so this sheet keeps an explicit apply) -> [onApply].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelTimeSheet(
    preference: ItineraryTimePreference,
    feedEnd: LocalDate?,
    onApply: (ItineraryTimePreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val (initialMode, initialAt) = preference.toPickerValue()
    var mode by remember { mutableStateOf(initialMode) }
    var at by remember { mutableStateOf(initialAt) }
    AppModalBottomSheet(onDismiss = onDismiss, title = "Quand ?") {
        TravelTimeSelector(
            mode = mode,
            dateTime = at,
            feedEnd = feedEnd,
            onChange = { newMode, newAt -> mode = newMode; at = newAt },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Button(
            onClick = { onApply(timePreferenceOf(mode, at)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp),
        ) { Text("Voir les itinéraires", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}
