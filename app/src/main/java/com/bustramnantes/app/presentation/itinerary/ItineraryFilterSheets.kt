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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.presentation.search.components.DepartureTimePickerDialog
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBoatFilled
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.SheetHandle

/**
 * How a [TransportMode] is named and drawn in the filters - the one place a new mode needs a branch
 * here. [plural] heads its group in the "Lignes" sheet.
 */
private data class ModeLook(val label: String, val plural: String, val icon: ImageVector)

private fun TransportMode.look(): ModeLook = when (this) {
    TransportMode.BUS -> ModeLook("Bus", "Bus", Icons.Filled.DirectionsBus)
    TransportMode.TRAM -> ModeLook("Tram", "Tramways", Icons.Filled.Tram)
    TransportMode.FERRY -> ModeLook("Navibus", "Navibus", Icons.Filled.DirectionsBoat)
    TransportMode.BAC -> ModeLook("Bac de Loire", "Bacs de Loire", Icons.Filled.DirectionsBoatFilled)
    TransportMode.TRAIN -> ModeLook("TER / tram-train", "TER et tram-train", Icons.Filled.Train)
}

/** The mode's name in the filters ("Bus", "Navibus", …) - also the "Filtres actifs" chips'. */
fun TransportMode.filterLabel(): String = look().label

/** Which filter sheet is open. */
private enum class FilterSheet { MODES, LINES, OPTIONS }

/**
 * The results' chips row, scrolling sideways: the searched time (opens the "Maintenant / Partir à /
 * Arriver à" picker in place, [onTimeChange]), "Tri" (a menu, [onSort]), then "Modes", "Lignes" and
 * "Options" (selected while they restrict something, with the count), each opening its sheet. Ticks
 * in a sheet are a draft: "Voir les résultats" applies them in one re-plan ([onApply]), closing the
 * sheet any other way drops them; "Réinitialiser" allows everything again. "Lignes" is disabled
 * until a search has used some line.
 */
@Composable
fun ItineraryFilterChips(
    state: ItineraryFilterUiState,
    time: ItineraryTimeShiftUiState,
    onApply: (ItineraryFilters) -> Unit,
    onSort: (ItinerarySort) -> Unit,
    onTimeChange: (ItineraryTimePreference) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf<FilterSheet?>(null) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = time.preference != ItineraryTimePreference.Now,
            onClick = { pickingTime = true },
            label = { Text(time.timeLabel, maxLines = 1) },
            leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            modifier = Modifier.semantics { contentDescription = "${time.timeLabel}, changer l'heure" },
        )
        Box {
            FilterChip(
                selected = state.sort != ItinerarySort.DEPARTURE,
                onClick = { sortMenu = true },
                label = { Text("Tri : ${state.sort.label}", maxLines = 1) },
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            )
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                ItinerarySort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = { sortMenu = false; onSort(option) },
                        leadingIcon = { RadioButton(selected = option == state.sort, onClick = null) },
                    )
                }
            }
        }
        FilterDropdownChip(
            label = "Modes",
            count = state.excludedModeCount,
            enabled = state.modes.size > 1,
            onClick = { open = FilterSheet.MODES },
        )
        FilterDropdownChip(
            label = "Lignes",
            count = state.excludedLineCount,
            enabled = state.lineGroups.isNotEmpty(),
            onClick = { open = FilterSheet.LINES },
        )
        FilterDropdownChip(
            label = "Options",
            count = state.optionCount,
            enabled = true,
            onClick = { open = FilterSheet.OPTIONS },
        )
    }
    if (pickingTime) {
        val (mode, at) = time.preference.toPickerValue()
        DepartureTimePickerDialog(
            initialMode = mode,
            initialDateTime = at,
            feedEnd = time.feedEnd,
            onConfirm = { newMode, newAt -> pickingTime = false; onTimeChange(timePreferenceOf(newMode, newAt)) },
            onDismiss = { pickingTime = false },
        )
    }
    when (open) {
        FilterSheet.OPTIONS -> FilterSheetScaffold(
            title = "Options",
            subtitle = "L'itinéraire est recalculé avec ces options.",
            initial = state.filters,
            onDismiss = { open = null },
            onApply = { open = null; onApply(it) },
        ) { draft, update ->
            OptionRow(
                icon = Icons.Filled.Accessible,
                title = "Accessible en fauteuil roulant",
                detail = "Uniquement les arrêts et les véhicules signalés accessibles par le réseau.",
                checked = draft.accessibleOnly,
                onToggle = { update(draft.copy(accessibleOnly = !draft.accessibleOnly)) },
            )
            OptionRow(
                icon = Icons.Filled.DirectionsWalk,
                title = "Limiter la marche",
                detail = "Arrêts à moins de 600 m, correspondances à pied de 300 m au plus.",
                checked = draft.lessWalking,
                onToggle = { update(draft.copy(lessWalking = !draft.lessWalking)) },
            )
        }
        FilterSheet.MODES -> FilterSheetScaffold(
            title = "Modes de transport",
            subtitle = "L'itinéraire est recalculé sans les modes décochés.",
            initial = state.filters,
            onDismiss = { open = null },
            onApply = { open = null; onApply(it) },
        ) { draft, update ->
            state.modes.forEach { mode ->
                val look = mode.look()
                val allowed = mode !in draft.excludedModes
                ModeRow(
                    look = look,
                    checked = allowed,
                    // The last mode still ticked can't be unticked (nothing left but walking).
                    enabled = !allowed || draft.canExcludeMode(mode, state.modes),
                    onToggle = { update(draft.toggleMode(mode, state.modes)) },
                )
            }
        }
        FilterSheet.LINES -> FilterSheetScaffold(
            title = "Lignes",
            subtitle = "Lignes des itinéraires proposés : l'itinéraire est recalculé sans les lignes décochées.",
            initial = state.filters,
            onDismiss = { open = null },
            onApply = { open = null; onApply(it) },
        ) { draft, update ->
            state.lineGroups.forEachIndexed { index, group ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                LineGroup(
                    group = group,
                    modeExcluded = group.mode in draft.excludedModes,
                    excludedLineIds = draft.excludedLineIds,
                    onToggle = { update(draft.toggleLine(it)) },
                )
            }
        }
        null -> Unit
    }
}

@Composable
private fun FilterDropdownChip(label: String, count: Int, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = count > 0,
        onClick = onClick,
        enabled = enabled,
        label = { Text(if (count > 0) "$label · $count" else label, maxLines = 1) },
        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
        modifier = Modifier.semantics {
            contentDescription = if (count > 0) "$label, $count exclus" else label
        },
    )
}

/**
 * A filter sheet: title, a scrolling body ticking a draft copy of [initial], then "Voir les
 * résultats" (applies the draft) and "Réinitialiser" (everything ticked, applied at once).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheetScaffold(
    title: String,
    subtitle: String,
    initial: ItineraryFilters,
    onDismiss: () -> Unit,
    onApply: (ItineraryFilters) -> Unit,
    body: @Composable (draft: ItineraryFilters, update: (ItineraryFilters) -> Unit) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { SheetHandle() },
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Column(modifier = Modifier.weight(1f, fill = false).heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                body(draft) { draft = it }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = { onApply(draft) }, modifier = Modifier.fillMaxWidth()) { Text("Voir les résultats") }
            TextButton(
                onClick = { onApply(ItineraryFilters()) },
                enabled = draft.isActive || initial.isActive,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) { Text("Réinitialiser") }
        }
    }
}

@Composable
private fun OptionRow(icon: ImageVector, title: String, detail: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(vertical = 8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * "Filtres actifs" above the results: one removable chip per restriction ([activeFilterChips]) - a
 * tap on one re-plans without it. Nothing when no filter is set.
 */
@Composable
fun ActiveFiltersRow(
    state: ItineraryFilterUiState,
    onApply: (ItineraryFilters) -> Unit,
    modifier: Modifier = Modifier,
) {
    val linesById = remember(state.lineGroups) { state.lineGroups.flatMap { it.lines }.associateBy { it.id } }
    val chips = activeFilterChips(
        filters = state.filters,
        modeLabel = { it.filterLabel() },
        lineName = { id -> linesById[id]?.let { "Ligne ${it.shortName}" } },
    )
    if (chips.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Filtres actifs",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        chips.forEach { chip ->
            InputChip(
                selected = true,
                onClick = { onApply(chip.without) },
                label = { Text(chip.label, maxLines = 1) },
                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Retirer", modifier = Modifier.size(InputChipDefaults.IconSize)) },
            )
        }
    }
}

@Composable
private fun ModeRow(look: ModeLook, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(modifier = Modifier.width(12.dp))
        Icon(look.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = look.label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A mode's header then its lines, a checkbox + badge each, flowing in rows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineGroup(
    group: FilterLineGroup,
    modeExcluded: Boolean,
    excludedLineIds: Set<String>,
    onToggle: (lineId: String) -> Unit,
) {
    val look = group.mode.look()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Icon(look.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = look.plural, style = MaterialTheme.typography.titleMedium)
    }
    if (modeExcluded) {
        // Off through "Modes": shown, not tickable - tick the mode back there.
        Text(
            text = "Mode exclu dans « Modes »",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        group.lines.forEach { line ->
            val checked = !modeExcluded && line.id !in excludedLineIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(enabled = !modeExcluded, role = Role.Checkbox) { onToggle(line.id) }
                    .padding(end = 8.dp)
                    .semantics { contentDescription = "Ligne ${line.shortName}" },
            ) {
                Checkbox(checked = checked, onCheckedChange = null, enabled = !modeExcluded)
                Spacer(modifier = Modifier.width(6.dp))
                LineBadge(line = line, size = LineBadgeSize.Medium)
            }
        }
    }
}
