package com.bustramnantes.app.presentation.itinerary.share

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.presentation.common.components.AppModalBottomSheet
import com.bustramnantes.app.presentation.itinerary.formatClockTime
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * "Partager le trajet", one sheet in place of the icon → menu → dialog chain: three rows,
 * "Envoyer en texte" (system share sheet with [buildJourneyShareText]), "Envoyer en image"
 * (delegated to [onShareImage]: the caller owns the off-screen render, see `JourneyDetailContent`;
 * a spinner and disabled while [isImageBusy]) and "Ajouter au calendrier".
 *
 * Calendar: one `ACTION_INSERT` intent creates exactly one event (no batch without the calendar
 * permission). With one ride or none, the row inserts the whole-trip event at once - there is
 * nothing to choose. With a transfer it expands, inside the sheet, "Trajet complet" then one row per
 * ride, each with "Ajouter" / "Ajouté" (still tappable, in case the user cancelled in the calendar).
 * [calendarFirst] = opened from the header's calendar button: that part is expanded already.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyShareSheet(
    journey: Journey,
    fromLabel: String,
    toLabel: String,
    onShareImage: () -> Unit,
    onDismiss: () -> Unit,
    isImageBusy: Boolean = false,
    calendarFirst: Boolean = false,
) {
    val context = LocalContext.current
    val zone = remember { TimeZone.currentSystemDefault() }
    val rides = remember(journey, fromLabel, toLabel) {
        journey.toShareLegs(fromLabel, toLabel).filterIsInstance<ShareLeg.Ride>()
    }
    var calendarOpen by rememberSaveable { mutableStateOf(calendarFirst) }
    // Index -1 = the whole-trip event, 0..n = rides[i].
    val added = remember(journey) { mutableStateListOf<Int>() }
    val times = "${formatClockTime(journey.departureTime, zone)} - ${formatClockTime(journey.arrivalTime, zone)}"

    AppModalBottomSheet(onDismiss = onDismiss, title = "Partager le trajet") {
        Text(
            text = "${formatClockTime(journey.departureTime, zone)} – ${formatClockTime(journey.arrivalTime, zone)} · de $fromLabel à $toLabel",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
        )
        ShareRow(
            icon = Icons.AutoMirrored.Outlined.Notes,
            title = "Envoyer en texte",
            subtitle = "Les étapes, en quelques lignes",
            onClick = {
                JourneyShareIntents.shareText(
                    context = context,
                    subject = journeyTitle(journey, fromLabel, toLabel),
                    text = buildJourneyShareText(journey = journey, fromLabel = fromLabel, toLabel = toLabel, zone = zone, today = Clock.System.todayIn(zone)),
                )
                onDismiss()
            },
        )
        ShareRow(
            icon = Icons.Outlined.Image,
            title = "Envoyer en image",
            subtitle = "Le trajet tel qu'affiché ici",
            busy = isImageBusy,
            onClick = { onShareImage() },
        )
        ShareRow(
            icon = Icons.Outlined.Event,
            title = "Ajouter au calendrier",
            subtitle = if (rides.size > 1) "Trajet complet ou un événement par ligne" else "1 événement · $times",
            onClick = {
                if (rides.size > 1) {
                    calendarOpen = !calendarOpen
                } else {
                    JourneyShareIntents.addToCalendar(context, buildJourneyCalendarEvent(journey, fromLabel, toLabel, zone))
                    onDismiss()
                }
            },
        )
        if (calendarOpen && rides.size > 1) {
            Column(modifier = Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
                Text(
                    text = "Votre agenda s'ouvre pré-rempli, un événement à la fois.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                CalendarOptionRow(
                    title = "Trajet complet",
                    subtitle = times,
                    isAdded = -1 in added,
                    onAdd = {
                        JourneyShareIntents.addToCalendar(context, buildJourneyCalendarEvent(journey, fromLabel, toLabel, zone))
                        if (-1 !in added) added += -1
                    },
                )
                rides.forEachIndexed { index, ride ->
                    val event = buildLegCalendarEvent(ride, zone)
                    CalendarOptionRow(
                        title = event.title,
                        subtitle = "${formatClockTime(ride.start, zone)} - ${formatClockTime(ride.end, zone)}" +
                            (event.location?.let { " · $it" } ?: ""),
                        isAdded = index in added,
                        onAdd = {
                            JourneyShareIntents.addToCalendar(context, event)
                            if (index !in added) added += index
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** A 64 dp row with a 40 dp icon disc, a title and its subtitle. */
@Composable
private fun ShareRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, busy: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        ) {
            if (busy) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CalendarOptionRow(
    title: String,
    subtitle: String,
    isAdded: Boolean,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (isAdded) {
            OutlinedButton(onClick = onAdd) {
                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ajouté")
            }
        } else {
            FilledTonalButton(onClick = onAdd) { Text("Ajouter") }
        }
    }
}
