package com.bustramnantes.app.presentation.itinerary

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.LineBadgeWithAlert
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.presentation.common.components.LineBadge
import com.bustramnantes.app.presentation.common.components.LineBadgeSize

/**
 * One row in the itinerary results list: the mode sequence (`🚶4 → C2 → 🚶2`) beside the total
 * duration, the departure/arrival times, the first ride's departures - its own run at its boarding
 * stop and the following ones, "10:35 de Commerce, puis 10:42, 10:51" ([RideDeparturesText]) - then
 * the transfer count and, when the journey involves any walking, the total walking time (see
 * [formatTotalWalkingTime]). Tapping opens the step-by-step detail view via [onClick]. [accentColor]
 * = the journey's route colour on the results map (a bar on the left); [highlighted] = that route is
 * the one standing out on the map (outlined).
 *
 * In the results list a card stands for a whole route ([ResultGroup]): [departures] then carries the
 * group's other journeys as its "puis …" times, and [onDepartureClick] opens the one tapped.
 */
@Composable
fun JourneySummaryCard(
    journey: Journey,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    legDisruptions: Map<JourneySection.Transit, List<Disruption>> = emptyMap(),
    accentColor: Color? = null,
    highlighted: Boolean = false,
    departures: RideDepartures? = firstRideDepartures(journey.sections),
    onDepartureClick: ((journeyIndex: Int) -> Unit)? = null,
) {
    val disrupted = journey.sections.filterIsInstance<JourneySection.Transit>().filter { legDisruptions[it].orEmpty().isNotEmpty() }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        border = if (highlighted && accentColor != null) BorderStroke(2.dp, accentColor) else null,
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // The route's colour on the results map.
            if (accentColor != null) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .background(accentColor),
                )
            }
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModeSequenceRow(
                        sections = journey.sections,
                        disruptedLegs = disrupted.toSet(),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatJourneyDuration(journey.totalDurationSeconds),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Text(
                    text = "${formatClockTime(journey.departureTime)} → ${formatClockTime(journey.arrivalTime)}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                departures?.let {
                    RideDeparturesText(departures = it, onTimeClick = onDepartureClick, modifier = Modifier.padding(top = 4.dp))
                }
                Text(
                    text = listOfNotNull(formatTransferCount(journey.transferCount), formatTotalWalkingTime(journey.sections))
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                // Disruption notices on the lines/stops this journey uses while it runs (details in the
                // journey view).
                disrupted.firstOrNull()?.let { leg ->
                    val count = disrupted.flatMap { legDisruptions[it].orEmpty() }.distinct().size
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = DisruptionAmber, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (count == 1) {
                                "Perturbation : ${legDisruptions.getValue(leg).first().title}"
                            } else {
                                "$count perturbations sur ce trajet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * "10:35 de Commerce, puis 10:42, 10:51" ([withOwn]) or "Ensuite : 10:42, 10:51" (the detail view,
 * whose leg card already says the ride's own time). Real-time times are in the primary colour (the
 * leg cards' real-time dot colour), timetable ones plain; a suspected phantom is struck through and
 * greyed, as on the boards. Nothing when there is nothing to add. A following time that is a journey
 * of the results ([DepartureTimeLabel.journeyIndex]) is underlined and opens it ([onTimeClick]).
 */
@Composable
fun RideDeparturesText(
    departures: RideDepartures,
    modifier: Modifier = Modifier,
    withOwn: Boolean = true,
    onTimeClick: ((journeyIndex: Int) -> Unit)? = null,
) {
    if (!withOwn && departures.following.isEmpty()) return
    val realtime = MaterialTheme.colorScheme.primary
    val phantom = MaterialTheme.colorScheme.outline
    fun AnnotatedString.Builder.time(label: DepartureTimeLabel, bold: Boolean) {
        val style = when {
            label.isSuspectedPhantom -> SpanStyle(color = phantom, textDecoration = TextDecoration.LineThrough, fontStyle = FontStyle.Italic)
            label.isRealtime -> SpanStyle(color = realtime, fontWeight = FontWeight.SemiBold)
            else -> SpanStyle()
        }
        withStyle(if (bold) style.merge(SpanStyle(fontWeight = FontWeight.Bold)) else style) { append(label.time) }
    }
    val text = buildAnnotatedString {
        if (withOwn) {
            time(departures.own, bold = true)
            if (departures.stopName.isNotBlank()) append(" de ${departures.stopName}")
            if (departures.following.isNotEmpty()) append(", puis ")
        } else {
            append("Ensuite\u00A0: ")
        }
        departures.following.forEachIndexed { i, label ->
            if (i > 0) append(", ")
            val index = label.journeyIndex
            if (onTimeClick != null && index != null) {
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "journey-$index",
                        styles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)),
                    ) { onTimeClick(index) },
                ) { time(label, bold = false) }
            } else {
                time(label, bold = false)
            }
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { contentDescription = describeRideDepartures(departures, withOwn) },
    )
}

/** `🚶4 → C2 → 🚶2` style mode sequence (walks with their minutes), scrollable so a long chain never clips. */
@Composable
fun ModeSequenceRow(
    sections: List<JourneySection>,
    modifier: Modifier = Modifier,
    disruptedLegs: Set<JourneySection.Transit> = emptySet(),
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        sections.forEachIndexed { index, section ->
            when (section) {
                is JourneySection.Walking -> Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Marche, ${section.distanceMeters} mètres"
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsWalk,
                        contentDescription = null,
                        modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 2.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // The walk's minutes, small at the icon's foot.
                    walkMinutesLabel(section)?.let { minutes ->
                        Text(
                            text = minutes,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 2.dp),
                        )
                    }
                }

                is JourneySection.Transit -> LineBadgeWithAlert(
                    shortName = section.lineNumber,
                    backgroundColorHex = section.lineColor,
                    textColorHex = section.lineTextColor,
                    mode = section.transportMode,
                    hasDisruption = section in disruptedLegs,
                    size = LineBadgeSize.Small,
                    modifier = Modifier.semantics {
                        contentDescription = "Ligne ${section.lineNumber} direction ${section.directionName}"
                    },
                )
            }
            if (index != sections.lastIndex) {
                Text(
                    text = "→",
                    modifier = Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
