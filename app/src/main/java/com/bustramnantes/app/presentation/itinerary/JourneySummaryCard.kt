package com.bustramnantes.app.presentation.itinerary

import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.LineBadgeWithAlert
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.components.TimePill
import com.bustramnantes.app.presentation.common.theme.extendedColors
import com.bustramnantes.app.presentation.common.theme.tabular
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.bustramnantes.app.domain.util.formatFare
import com.bustramnantes.app.domain.util.journeyFare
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
 * One card of the results list (a whole route, [ResultGroup]), on an [AppCard] with a 2 dp border in
 * the primary colour when that route is highlighted on the results map:
 * 1. "17:41 → 17:51" in large, the duration on the right;
 * 2. the legs: badges, walk icons with their minutes, chevrons between them ([ModeSequenceRow]);
 * 3. "De Commerce · direct · 3 min de marche · 1,80 €" ([cardSummaryLine]: the price for a ticket
 *    buyer, [journeyFare]), plus the arrive-by margin ([arrivalNote]); a stop name too long for the
 *    two lines is shortened so the price stays visible;
 * 4. the most relevant disruption, one line;
 * 5. the route's other runs as [TimePill]s after "Puis" ("Plus tôt" in arrive-by): a pill that is
 *    a journey of the list opens it ([onDepartureClick]), the others are plain.
 */
@Composable
fun JourneySummaryCard(
    journey: Journey,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    legDisruptions: Map<JourneySection.Transit, List<Disruption>> = emptyMap(),
    highlighted: Boolean = false,
    departures: RideDepartures? = firstRideDepartures(journey.sections),
    onDepartureClick: ((journeyIndex: Int) -> Unit)? = null,
    arrivalNote: String? = null,
    arriveBy: Boolean = false,
) {
    val disrupted = journey.sections.filterIsInstance<JourneySection.Transit>().filter { legDisruptions[it].orEmpty().isNotEmpty() }
    AppCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        border = if (highlighted) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = formatClockTime(journey.departureTime),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "à",
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 6.dp).size(18.dp),
                    )
                    Text(
                        text = formatClockTime(journey.arrivalTime),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatJourneyDuration(journey.totalDurationSeconds),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ModeSequenceRow(
                    sections = journey.sections,
                    disruptedLegs = disrupted.toSet(),
                    modifier = Modifier.padding(top = 8.dp),
                )
                val stopName = departures?.stopName
                val fare = remember(journey) { journeyFare(journey)?.let(::formatFare) }
                // Lowered while the line overflows its two lines, so the price is never cut off.
                var stopMaxChars by remember(journey, stopName, arrivalNote) { mutableStateOf<Int?>(null) }
                Text(
                    text = cardSummaryLine(
                        boardingStop = stopName,
                        transferCount = journey.transferCount,
                        walkingMinutes = totalWalkingMinutes(journey.sections),
                        margin = arrivalNote,
                        fare = fare,
                        stopMaxChars = stopMaxChars,
                    ),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        val current = stopMaxChars ?: stopName?.length ?: 0
                        if (layout.hasVisualOverflow && current > MIN_STOP_CHARS) {
                            stopMaxChars = (current - 3).coerceAtLeast(MIN_STOP_CHARS)
                        }
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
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
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.extendedColors.warningText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
                departures?.takeIf { it.following.isNotEmpty() }?.let { runs ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .horizontalScroll(rememberScrollState())
                            .semantics(mergeDescendants = onDepartureClick == null) {
                                contentDescription = describeRideDepartures(runs, withOwn = false)
                            },
                    ) {
                        Text(
                            text = if (arriveBy) "Plus tôt" else "Puis",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                        runs.following.forEach { label ->
                            val index = label.journeyIndex
                            TimePill(
                                time = label.time,
                                isRealtime = label.isRealtime,
                                isSuspectedPhantom = label.isSuspectedPhantom,
                                onClick = if (index != null && onDepartureClick != null) ({ onDepartureClick(index) }) else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The shortest the card shortens a boarding stop's name to ("De Halu…"). */
private const val MIN_STOP_CHARS = 6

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
    val realtime = MaterialTheme.extendedColors.liveText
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

/** The legs in a row - walk icon and minutes, line badges - chevrons between them;  (walks with their minutes), scrollable so a long chain never clips. */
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
                        imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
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
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 2.dp).size(18.dp),
                )
            }
        }
    }
}
