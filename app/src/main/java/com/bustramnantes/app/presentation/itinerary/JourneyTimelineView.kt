package com.bustramnantes.app.presentation.itinerary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.LineBadgeWithAlert
import com.bustramnantes.app.presentation.common.components.LIVE_DOT_GAP
import com.bustramnantes.app.presentation.common.components.LiveDot
import com.bustramnantes.app.presentation.common.components.TimePill
import com.bustramnantes.app.presentation.common.components.parseHexColor
import com.bustramnantes.app.presentation.common.theme.extendedColors
import com.bustramnantes.app.presentation.common.theme.tabular
import com.bustramnantes.app.presentation.common.utils.PHANTOM_DEPARTURE_LABEL

/** What the timeline does when tapped; all null for the shared image (nothing clickable). */
class TimelineActions(
    val onStopClick: ((stopId: String) -> Unit)? = null,
    val timetableRoute: (JourneySection.Transit) -> String? = { null },
    val onOpenTimetable: ((route: String) -> Unit)? = null,
    val legDisruptions: Map<JourneySection.Transit, List<Disruption>> = emptyMap(),
    val onOpenDisruption: ((Disruption) -> Unit)? = null,
)

/**
 * The journey detail's single timeline ([journeyTimeline]): a time column, a rail (a white disc with
 * a dark border per node, then the line colour for a ride or a dotted grey line for a walk), and
 * the node's content. [expandAll] = the shared image: every ride's stops listed, no buttons.
 */
@Composable
fun JourneyTimelineView(
    nodes: List<TimelineNode>,
    actions: TimelineActions,
    modifier: Modifier = Modifier,
    expandAll: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        nodes.forEachIndexed { index, node ->
            val segment = when {
                index == nodes.lastIndex -> Segment.None
                node is TimelineNode.Board -> Segment.Ride(parseHexColor(node.leg.lineColor) ?: MaterialTheme.colorScheme.primary)
                node is TimelineNode.Origin || (node is TimelineNode.Alight && node.walkAfter != null) -> Segment.Walk
                else -> Segment.Plain
            }
            TimelineRow(node = node, segment = segment, isLast = node is TimelineNode.Destination) {
                when (node) {
                    is TimelineNode.Origin -> {
                        NodeTitle(node.title, onClick = null)
                        WalkLine(node.walk)
                    }
                    is TimelineNode.Board -> BoardContent(node, actions, expandAll)
                    is TimelineNode.Alight -> {
                        NodeTitle(node.title, onClick = node.stopId?.let { id -> actions.onStopClick?.let { { it(id) } } })
                        node.walkAfter?.let { WalkLine(it) }
                        node.transferMinutes?.let { minutes ->
                            Text(
                                text = "Correspondance · $minutes min",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                            )
                        }
                    }
                    is TimelineNode.Destination -> NodeTitle(node.title, onClick = node.stopId?.let { id -> actions.onStopClick?.let { { it(id) } } })
                }
            }
        }
    }
}

private sealed interface Segment {
    data object None : Segment
    data object Plain : Segment
    data object Walk : Segment
    data class Ride(val color: Color) : Segment
}

/** Time column (44 dp), rail (16 dp), content. The rail's segment runs the row's whole height. */
@Composable
private fun TimelineRow(node: TimelineNode, segment: Segment, isLast: Boolean, content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.onSurface
    val walkColor = MaterialTheme.colorScheme.outline
    val disc = MaterialTheme.colorScheme.surfaceContainerLowest
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Text(
            text = node.time?.let { formatClockTime(it) }.orEmpty(),
            style = MaterialTheme.typography.bodyLarge.tabular(),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(48.dp).padding(top = 1.dp),
        )
        Box(modifier = Modifier.width(16.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Canvas(modifier = Modifier.fillMaxHeight().width(16.dp)) {
                val x = size.width / 2
                val top = 10.dp.toPx()
                when (segment) {
                    is Segment.Ride -> drawLine(segment.color, Offset(x, top), Offset(x, size.height), strokeWidth = 6.dp.toPx())
                    Segment.Walk -> drawLine(
                        walkColor, Offset(x, top + 6.dp.toPx()), Offset(x, size.height),
                        strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.dp.toPx())),
                    )
                    Segment.Plain -> drawLine(walkColor, Offset(x, top), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                    Segment.None -> Unit
                }
            }
            NodeMarker(square = isLast, ring = dark, fill = if (isLast) dark else disc, modifier = Modifier.padding(top = 3.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, bottom = 12.dp)) { content() }
    }
}

/** A 14 dp white disc with a 3 dp dark border; the destination is a dark rounded square. */
@Composable
private fun NodeMarker(square: Boolean, ring: Color, fill: Color, modifier: Modifier = Modifier) {
    val shape = if (square) RoundedCornerShape(3.dp) else CircleShape
    Box(
        modifier = modifier
            .size(14.dp)
            .background(fill, shape)
            .border(3.dp, ring, shape),
    )
}

@Composable
private fun NodeTitle(title: String, onClick: (() -> Unit)?) {
    Text(
        text = title,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    )
}

/** Walk icon + "Marche 3 min · 196 m vers le nord-ouest". */
@Composable
private fun WalkLine(walk: JourneySection.Walking) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
        Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = formatWalkingSummary(walk), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A ride's boarding: stop, badge + direction, time source in words, notice, stops, next runs, timetable. */
@Composable
private fun BoardContent(node: TimelineNode.Board, actions: TimelineActions, expandAll: Boolean) {
    val leg = node.leg
    val disruptions = actions.legDisruptions[leg].orEmpty()
    NodeTitle(node.title, onClick = node.stopId?.let { id -> actions.onStopClick?.let { { it(id) } } })
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        LineBadgeWithAlert(
            shortName = leg.lineNumber,
            backgroundColorHex = leg.lineColor,
            textColorHex = leg.lineTextColor,
            mode = leg.transportMode,
            hasDisruption = disruptions.isNotEmpty(),
            size = LineBadgeSize.Small,
        )
        Spacer(Modifier.width(8.dp))
        Text(text = "vers ${leg.directionName}", fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        if (leg.timeSourceType == TimeSourceType.REALTIME) {
            LiveDot()
            Spacer(Modifier.width(LIVE_DOT_GAP))
            Text("Temps réel", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("Horaire théorique", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (leg.isSuspectedPhantom) {
        Text(
            text = "Passage $PHANTOM_DEPARTURE_LABEL : aucun véhicule n'est suivi pour ce bus",
            fontSize = 13.sp,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
    disruptions.firstOrNull()?.let { first ->
        val open = actions.onOpenDisruption
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 4.dp)
                .then(if (open != null) Modifier.clickable { open(first) } else Modifier)
                .heightIn(min = 32.dp),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = DisruptionAmber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = first.title + if (disruptions.size > 1) " (+${disruptions.size - 1})" else "",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.extendedColors.warningText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    IntermediateStops(node, expandAll, actions.onStopClick)
    val runs = rideDepartures(leg).following
    if (runs.isNotEmpty()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = describeRideDepartures(rideDepartures(leg), withOwn = false) },
        ) {
            Text("Ensuite", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
            runs.take(3).forEach { TimePill(time = it.time, isRealtime = it.isRealtime, isSuspectedPhantom = it.isSuspectedPhantom) }
        }
    }
    val route = actions.timetableRoute(leg)
    val openTimetable = actions.onOpenTimetable
    if (!expandAll && route != null && openTimetable != null) {
        TextButton(onClick = { openTimetable(route) }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Horaires")
        }
    }
}

/** "3 arrêts · 8 min", tap to list the stops ridden through (each with its time, tappable). */
@Composable
private fun IntermediateStops(node: TimelineNode.Board, expandAll: Boolean, onStopClick: ((String) -> Unit)?) {
    var expanded by rememberSaveable(node.leg.tripId, node.time.toEpochMilliseconds()) { mutableStateOf(false) }
    val shown = expandAll || expanded
    val label = intermediateStopsLabel(node.intermediateStops.size, node.rideMinutes)
    if (expandAll) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    } else if (node.intermediateStops.isNotEmpty()) {
        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
            Text(label, fontSize = 13.sp)
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    } else {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
    if (shown) {
        Column(modifier = Modifier.padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            node.intermediateStops.forEach { stop -> IntermediateStopRow(stop, onStopClick) }
        }
    }
}

@Composable
private fun IntermediateStopRow(stop: ConcernedStop, onStopClick: ((String) -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onStopClick != null && stop.stopId.isNotBlank()) Modifier.clickable { onStopClick(stop.stopId) } else Modifier)
            .heightIn(min = 32.dp),
    ) {
        Text(stop.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(
            stop.departureTime?.let { formatClockTime(it) }.orEmpty(),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
