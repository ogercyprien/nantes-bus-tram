package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.JourneySection
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong

/** Formats an [Instant] as a bare `"HH:mm"` clock time in [zone] - used for journey/leg endpoints. */
fun formatClockTime(
    instant: Instant,
    zone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val local = instant.toLocalDateTime(zone)
    val hh = local.hour.toString().padStart(2, '0')
    val mm = local.minute.toString().padStart(2, '0')
    return "$hh:$mm"
}

/** Formats a duration in seconds as `"23 min"` or, past the hour mark, `"1 h 05"`. */
fun formatJourneyDuration(totalSeconds: Int): String {
    val totalMinutes = (totalSeconds / 60.0).roundToLong().coerceAtLeast(0L)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "$hours h ${minutes.toString().padStart(2, '0')}" else "$minutes min"
}

/** `"Trajet direct"` / `"1 correspondance"` / `"N correspondances"` per [transferCount]. */
fun formatTransferCount(transferCount: Int): String = when (transferCount) {
    0 -> "Trajet direct"
    1 -> "1 correspondance"
    else -> "$transferCount correspondances"
}

/**
 * Total walking time of a journey, in whole minutes, as the rider would add it up from the detail
 * view: each [JourneySection.Walking] leg is rounded to the minute **individually** (exactly like
 * [formatWalkingSummary]'s `~N min`) and those per-leg minutes are summed. Summing raw seconds and
 * rounding once could disagree with the detail screen by a minute (e.g. 2 x 90 s shows "~2 min" twice
 * but would total "3 min").
 *
 * Pass the journey's sections as returned by the use case - they are already trimmed of the
 * redundant access/egress walks at picked stops ([com.bustramnantes.app.domain.usecase.trimAccessEgressWalks]),
 * so the total matches the legs actually displayed.
 */
fun totalWalkingMinutes(sections: List<JourneySection>): Long =
    sections.filterIsInstance<JourneySection.Walking>()
        .sumOf { (it.durationSeconds / 60.0).roundToLong().coerceAtLeast(0L) }

/**
 * `"Temps total de marche : 12 min"` (or `"... : 1 h 05"` past the hour, same format as
 * [formatJourneyDuration]), with a no-break space before the colon per French typography. Returns
 * `null` when there is no walking to speak of (no walk leg, or every leg rounds to 0 min) - the card
 * then simply omits the line rather than stating the obvious.
 */
fun formatTotalWalkingTime(sections: List<JourneySection>): String? {
    val minutes = totalWalkingMinutes(sections)
    if (minutes <= 0L) return null
    return "Temps total de marche\u00A0: ${formatJourneyDuration((minutes * 60).toInt())}"
}

/** One time of a "10:35, puis 10:42, 10:51" line: `"HH:mm"`, and how the board knows that run. */
data class DepartureTimeLabel(
    val time: String,
    val isRealtime: Boolean,
    val isSuspectedPhantom: Boolean,
    /** The results journey this run is (tap = open it), or null for a run with no journey of its own. */
    val journeyIndex: Int? = null,
)

/**
 * A ride's departures as the results card shows them for the journey's **first** ride: its boarding
 * stop, the journey's own run ([own]) and the next runs doing the same ride ([following], see
 * [JourneySection.Transit.followingDepartures]) - real-time where the board has them, timetable
 * otherwise - so the rider sees at a glance what happens if they miss it.
 */
data class RideDepartures(
    val stopName: String,
    val own: DepartureTimeLabel,
    val following: List<DepartureTimeLabel>,
)

/** [RideDepartures] of [leg] (times in [zone]). */
fun rideDepartures(leg: JourneySection.Transit, zone: TimeZone = TimeZone.currentSystemDefault()): RideDepartures =
    RideDepartures(
        stopName = leg.concernedStops.firstOrNull()?.name.orEmpty(),
        own = DepartureTimeLabel(
            time = formatClockTime(leg.departureTime, zone),
            isRealtime = leg.timeSourceType == com.bustramnantes.app.domain.model.TimeSourceType.REALTIME,
            isSuspectedPhantom = leg.isSuspectedPhantom,
        ),
        following = leg.followingDepartures.map {
            DepartureTimeLabel(formatClockTime(it.time, zone), it.isRealtime, it.isSuspectedPhantom)
        },
    )

/** [rideDepartures] of the journey's first ride, or null for a walk-only journey. */
fun firstRideDepartures(sections: List<JourneySection>, zone: TimeZone = TimeZone.currentSystemDefault()): RideDepartures? =
    sections.firstNotNullOfOrNull { it as? JourneySection.Transit }?.let { rideDepartures(it, zone) }

/**
 * Spoken form of a departures line: "Départ à 10:35 de Commerce, puis à 10:42 en temps réel, 10:51".
 * [withOwn] = false for the detail view, where the ride's own time is already said above.
 */
fun describeRideDepartures(d: RideDepartures, withOwn: Boolean = true): String {
    fun DepartureTimeLabel.spoken() = time +
        (if (isRealtime) " en temps réel" else "") +
        (if (isSuspectedPhantom) ", passage probablement supprimé" else "")
    val following = d.following.joinToString(", ") { it.spoken() }
    return buildString {
        if (withOwn) {
            append("Départ à ${d.own.spoken()}")
            if (d.stopName.isNotBlank()) append(" de ${d.stopName}")
            if (following.isNotEmpty()) append(", puis à $following")
        } else if (following.isNotEmpty()) {
            append("Ensuite à $following")
        }
    }
}

/** Minutes shown beside a walk's icon in the mode sequence (rounded like [totalWalkingMinutes]); null under a minute. */
fun walkMinutesLabel(section: JourneySection.Walking): String? =
    (section.durationSeconds / 60.0).roundToLong().takeIf { it > 0 }?.toString()
