package com.bustramnantes.app.presentation.common.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.bustramnantes.app.domain.util.lastSchedulableDate
import com.bustramnantes.app.presentation.common.utils.DepartureTimeMode
import com.bustramnantes.app.presentation.common.utils.formatShortFrenchDate
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * When to travel, inline (no dialog, no "Valider"): a segmented control "Maintenant" · "Partir à" ·
 * "Arriver à" on a neutral pill track, and for the two timed modes a row of two buttons, the date
 * ("Aujourd'hui", "jeu. 19 nov.") and the time ("17:57"), opening the Material date and time
 * pickers. Every choice applies at once through [onChange] (the mode with its date-time, `null` for
 * "Maintenant"); picking a timed mode starts from [dateTime] or now.
 *
 * The selectable dates are `[today, lastSchedulableDate(feedEnd)]` - at most
 * [com.bustramnantes.app.domain.util.MAX_SCHEDULE_DAYS_AHEAD] days, and never past the installed
 * timetable's last day. The time of day is not clamped (an earlier time today still plans buses).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelTimeSelector(
    mode: DepartureTimeMode,
    dateTime: LocalDateTime?,
    feedEnd: LocalDate?,
    onChange: (DepartureTimeMode, LocalDateTime?) -> Unit,
    modifier: Modifier = Modifier,
    now: LocalDateTime = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) },
) {
    val today = now.date
    val lastSelectable = remember(today, feedEnd) { today.lastSchedulableDate(feedEnd) }
    // The date-time shown for a timed mode, coerced into the window (a stale one would make the
    // date picker throw).
    val shown = (dateTime ?: now).let { LocalDateTime(it.date.coerceIn(today, lastSelectable), it.time) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .padding(4.dp)
                .selectableGroup(),
        ) {
            DepartureTimeMode.entries.forEach { entry ->
                val selected = entry == mode
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            CircleShape,
                        )
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { if (!selected) onChange(entry, if (entry == DepartureTimeMode.NOW) null else shown) },
                        ),
                ) {
                    Text(
                        text = entry.label,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = mode != DepartureTimeMode.NOW,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerButton(
                    icon = Icons.Filled.CalendarMonth,
                    text = formatShortFrenchDate(shown.date, today),
                    contentDescription = "Date du trajet : ${formatShortFrenchDate(shown.date, today)}",
                    onClick = { showDatePicker = true },
                )
                PickerButton(
                    icon = Icons.Filled.Schedule,
                    text = "${shown.hour.pad2()}:${shown.minute.pad2()}",
                    contentDescription = "Heure du trajet : ${shown.hour} heures ${shown.minute}",
                    onClick = { showTimePicker = true },
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = shown.date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            yearRange = today.year..lastSelectable.year,
            selectableDates = remember(today, lastSelectable) { ScheduleWindow(today, lastSelectable) },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
                        onChange(mode, LocalDateTime(date, shown.time))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(initialHour = shown.hour, initialMinute = shown.minute, is24Hour = true)
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Choisir une heure",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    TimePicker(state = timePickerState)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showTimePicker = false }) { Text("Annuler") }
                        TextButton(onClick = {
                            onChange(mode, LocalDateTime(shown.date, LocalTime(timePickerState.hour, timePickerState.minute)))
                            showTimePicker = false
                        }) { Text("OK") }
                    }
                }
            }
        }
    }
}

/** A 44 dp neutral pill with an icon and a value (the date or the time). */
@Composable
private fun PickerButton(icon: ImageVector, text: String, contentDescription: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .height(44.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Greys out every day outside `[first, last]` in the Material date picker. The picker hands over
 * **UTC-midnight** millis, so both bounds are converted the same way rather than via the device
 * time zone (which would shift the boundary day by a few hours).
 */
@OptIn(ExperimentalMaterial3Api::class)
internal class ScheduleWindow(first: LocalDate, last: LocalDate) : SelectableDates {
    private val firstMillis = first.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    private val lastMillis = last.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    private val years = first.year..last.year

    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis in firstMillis..lastMillis

    override fun isSelectableYear(year: Int): Boolean = year in years
}

private fun Int.pad2() = toString().padStart(2, '0')
