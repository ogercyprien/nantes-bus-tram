package com.bustramnantes.app.presentation.itinerary

import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.util.journeyFare
import com.bustramnantes.app.presentation.common.theme.tabular
import com.bustramnantes.app.presentation.itinerary.share.JourneyShareIntents
import com.bustramnantes.app.presentation.itinerary.share.JourneyShareSheet
import com.bustramnantes.app.presentation.itinerary.share.formatFrenchDate
import com.bustramnantes.app.presentation.itinerary.share.journeyTitle
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Step-by-step detail view for one [Journey], as one timeline ([journeyTimeline],
 * [JourneyTimelineView]): from the start to the destination, each ride's boarding with its line,
 * time source in words, notice, collapsed stops and next runs. The map is the host's
 * ([com.bustramnantes.app.presentation.itinerary.map.JourneyMap], under the sheet this content sits in).
 *
 * The header carries the calendar and share buttons, both opening [JourneyShareSheet].
 * [fromLabel]/[toLabel] are the search's endpoint labels, used to title shared trips.
 *
 * **Share as image.** Android offers apps no "scroll capture" API, and the [LazyColumn] only
 * composes what is on screen, so the image is a separate, *non-scrolling* render of the whole detail
 * ([JourneyShareImageContent]) composed only while a capture is pending. It is measured with
 * unbounded height but reports a 0x0 size to its parent, and its draw pass is *recorded* into a
 * `GraphicsLayer` (`rememberGraphicsLayer()` + `record { drawContent() }`) without ever being drawn
 * to the screen; a frame later `GraphicsLayer.toImageBitmap()` yields the full-height bitmap,
 * shared as PNG by [JourneyShareIntents.shareImage].
 */
@Composable
fun JourneyDetailContent(
    journey: Journey,
    onStopClick: (stopId: String) -> Unit,
    modifier: Modifier = Modifier,
    timetableRoutes: Map<JourneySection.Transit, String> = emptyMap(),
    onOpenTimetable: (route: String) -> Unit = {},
    fromLabel: String = "",
    toLabel: String = "",
    legDisruptions: Map<JourneySection.Transit, List<Disruption>> = emptyMap(),
    linesOf: (Disruption) -> List<Line> = { emptyList() },
    onOpenDisruption: (Disruption) -> Unit = {},
) {
    val context = LocalContext.current
    var isCapturingImage by remember { mutableStateOf(false) }
    val captureLayer = rememberGraphicsLayer()

    if (isCapturingImage) {
        LaunchedEffect(journey) {
            try {
                // Frame 1 composes/lays out/draws (= records) the off-screen render; wait one more
                // to be sure the recording has happened before reading the layer back.
                withFrameNanos { }
                withFrameNanos { }
                val bitmap = captureLayer.toImageBitmap().asAndroidBitmap().let {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && it.config == Bitmap.Config.HARDWARE) {
                        it.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        it
                    }
                }
                JourneyShareIntents.shareImage(context, bitmap, journeyTitle(journey, fromLabel, toLabel))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, "Impossible de créer l'image du trajet.", Toast.LENGTH_SHORT).show()
            } finally {
                isCapturingImage = false
            }
        }
    }

    val nodes = remember(journey, fromLabel, toLabel) { journeyTimeline(journey, fromLabel, toLabel) }
    var shareSheet by rememberSaveable { mutableStateOf<String?>(null) } // null, "share" or "calendar"
    var showFareSheet by rememberSaveable { mutableStateOf(false) }
    val actions = TimelineActions(
        onStopClick = onStopClick,
        timetableRoute = { timetableRoutes[it] },
        onOpenTimetable = onOpenTimetable,
        legDisruptions = legDisruptions,
        onOpenDisruption = onOpenDisruption,
    )

    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 16.dp),
        ) {
            item(key = "header") {
                JourneyDetailHeader(
                    journey = journey,
                    onCalendar = { shareSheet = "calendar" },
                    onShare = { shareSheet = "share" },
                    onFareClick = { showFareSheet = true },
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
            item(key = "timeline") { JourneyTimelineView(nodes = nodes, actions = actions) }
        }

        if (isCapturingImage) {
            JourneyShareImageContent(
                journey = journey,
                nodes = nodes,
                fromLabel = fromLabel,
                toLabel = toLabel,
                modifier = Modifier
                    .clearAndSetSemantics { }
                    // Measure at the screen's width with unbounded height, but take no room.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                        )
                        layout(0, 0) { placeable.place(0, 0) }
                    }
                    // Record only - never drawn on screen.
                    .drawWithContent { captureLayer.record { this@drawWithContent.drawContent() } },
            )
        }
    }

    if (showFareSheet) {
        val fare = remember(journey) { journeyFare(journey) }
        if (fare != null) FareSheet(fare = fare, onDismiss = { showFareSheet = false }) else showFareSheet = false
    }

    shareSheet?.let { mode ->
        JourneyShareSheet(
            journey = journey,
            fromLabel = fromLabel,
            toLabel = toLabel,
            onShareImage = { isCapturingImage = true },
            onDismiss = { shareSheet = null },
            isImageBusy = isCapturingImage,
            calendarFirst = mode == "calendar",
        )
    }
}

/**
 * The full, non-scrolling itinerary as it appears in the shared image: title and date, the summary,
 * then the same timeline with every ride's stops listed (no buttons, nothing clickable), on an
 * opaque background. No map.
 */
@Composable
private fun JourneyShareImageContent(
    journey: Journey,
    nodes: List<TimelineNode>,
    fromLabel: String,
    toLabel: String,
    modifier: Modifier = Modifier,
) {
    val zone = TimeZone.currentSystemDefault()
    val tripDate = journey.departureTime.toLocalDateTime(zone).date
    val dateLabel = formatFrenchDate(tripDate).replaceFirstChar { it.uppercase() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(16.dp),
    ) {
        Text(
            text = journeyTitle(journey, fromLabel, toLabel),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(text = dateLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))
        JourneyDetailHeader(journey)
        Spacer(modifier = Modifier.height(16.dp))
        JourneyTimelineView(nodes = nodes, actions = TimelineActions(), expandAll = true)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Bus et Tram Nantes",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

/**
 * "17:27 → 17:37" (24 sp, tabular) over "11 min · direct · 3 min de marche"; on the right, apart
 * from the times, the calendar and share disc buttons ([onCalendar], [onShare]; none in the image).
 * Under them the fare row ([FareRow], "Tarif · 1,80 €", [journeyFare]; none for a walk), opening
 * the [FareSheet] through [onFareClick] (not clickable in the image).
 */
@Composable
internal fun JourneyDetailHeader(
    journey: Journey,
    modifier: Modifier = Modifier,
    onCalendar: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onFareClick: (() -> Unit)? = null,
) {
    val fare = remember(journey) { journeyFare(journey) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatClockTime(journey.departureTime),
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "à",
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
                    )
                    Text(
                        text = formatClockTime(journey.arrivalTime),
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = listOfNotNull(
                        formatJourneyDuration(journey.totalDurationSeconds),
                        if (journey.transferCount == 0) "direct" else formatTransferCount(journey.transferCount),
                        totalWalkingMinutes(journey.sections).takeIf { it > 0 }?.let { "$it min de marche" },
                    ).joinToString(" · "),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onCalendar != null) DiscButton(Icons.Outlined.Event, "Ajouter au calendrier", onCalendar)
            if (onShare != null) {
                Spacer(Modifier.width(8.dp))
                DiscButton(Icons.Outlined.Share, "Partager", onShare)
            }
        }
        fare?.let { FareRow(it, modifier = Modifier.padding(top = 4.dp), onClick = onFareClick) }
    }
}

/** A 44 dp neutral disc icon button. */
@Composable
private fun DiscButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface)
    }
}
