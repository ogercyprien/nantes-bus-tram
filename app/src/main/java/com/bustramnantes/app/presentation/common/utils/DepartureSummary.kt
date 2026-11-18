package com.bustramnantes.app.presentation.common.utils

import com.bustramnantes.app.domain.model.Departure
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong

/**
 * Beyond this many minutes a departure is shown as a clock time ("00:20"), not as "74 min": a count
 * that large is read as a time to compute, and real time never reaches that far ahead anyway.
 */
const val MAX_MINUTES_SHOWN = 60L

/**
 * One time on a departure board, as the row shows it. Not the itinerary's `DepartureTimeLabel`
 * ("HH:mm" + journey index): this one has a unit.
 *
 * @property text "5" (minutes) or "17:43" (clock time, more than [MAX_MINUTES_SHOWN] away).
 * @property unit "min" with minutes, null with a clock time.
 * @property clock the clock time ("17:43") whatever [text] is: a theoretical row shows it.
 * @property minutes minutes from now, rounded, never negative.
 */
data class BoardTimeLabel(
    val text: String,
    val unit: String?,
    val clock: String,
    val minutes: Long,
    val isRealtime: Boolean,
    val isSuspectedPhantom: Boolean,
)

/**
 * What a departure row shows for one line + direction: the next departure in large, the two after
 * it in small, and the suspected phantoms that came first (struck through above the large time).
 *
 * @property next first departure that is not a suspected phantom; null = none (all gone or all
 *   phantoms): the row says [END_OF_SERVICE_LABEL].
 * @property following up to two departures after [next], phantoms left out.
 * @property phantomsBefore clock times of the suspected phantoms scheduled before [next] (all of
 *   them when [next] is null).
 * @property followingText "puis 16, 27 min" | "puis 52 min, 00:20" | "puis 23:40, 00:20" | null.
 * @property theoreticalOnly no real-time departure among [next] and [following].
 * @property nextShortRun where [next] really ends when it is a short run of the direction passed to
 *   [summarizeDepartures] ([shortRunDestination]): the row says "→ Espace Diderot"; else null.
 */
data class DepartureSummary(
    val next: BoardTimeLabel?,
    val following: List<BoardTimeLabel>,
    val phantomsBefore: List<String>,
    val followingText: String?,
    val theoreticalOnly: Boolean,
    val nextShortRun: String? = null,
)

/** How many departures follow the large one on a row. */
private const val FOLLOWING_COUNT = 2

/**
 * Summarises [departures] (one line + direction, any order) for a departure row: see
 * [DepartureSummary]. Minutes are rounded and clamped at 0 (as [formatDepartureTime]); more than
 * [MAX_MINUTES_SHOWN] minutes away, a time is a clock time. A suspected phantom is never the large
 * time: the tagging rule (`tagSuspectedPhantoms`) is untouched, only where its result is drawn.
 *
 * @param directionName the direction the row is named after, to spot a short run
 *   ([DepartureSummary.nextShortRun]); null = don't.
 */
fun summarizeDepartures(
    departures: List<Departure>,
    now: Instant,
    zone: TimeZone = NANTES_TIME_ZONE,
    directionName: String? = null,
): DepartureSummary {
    val sorted = departures.sortedBy { it.nextDepartedTime }
    val nextIndex = sorted.indexOfFirst { !it.isSuspectedPhantom }
    val phantomsBefore = (if (nextIndex < 0) sorted else sorted.subList(0, nextIndex))
        .map { clockTime(it.nextDepartedTime, zone) }
    if (nextIndex < 0) {
        return DepartureSummary(
            next = null,
            following = emptyList(),
            phantomsBefore = phantomsBefore,
            followingText = null,
            theoreticalOnly = true,
        )
    }
    val next = boardTimeLabel(sorted[nextIndex], now, zone)
    val following = sorted.drop(nextIndex + 1)
        .filterNot { it.isSuspectedPhantom }
        .take(FOLLOWING_COUNT)
        .map { boardTimeLabel(it, now, zone) }
    return DepartureSummary(
        next = next,
        following = following,
        phantomsBefore = phantomsBefore,
        followingText = followingText(following),
        theoreticalOnly = !next.isRealtime && following.none { it.isRealtime },
        nextShortRun = directionName?.let { sorted[nextIndex].shortRunDestination(it) },
    )
}

/** One departure as a [BoardTimeLabel]: minutes up to [MAX_MINUTES_SHOWN], else its clock time. */
fun boardTimeLabel(departure: Departure, now: Instant, zone: TimeZone = NANTES_TIME_ZONE): BoardTimeLabel {
    val minutes = ((departure.nextDepartedTime - now).inWholeSeconds / 60.0).roundToLong().coerceAtLeast(0L)
    val clock = clockTime(departure.nextDepartedTime, zone)
    val inMinutes = minutes <= MAX_MINUTES_SHOWN
    return BoardTimeLabel(
        text = if (inMinutes) minutes.toString() else clock,
        unit = if (inMinutes) "min" else null,
        clock = clock,
        minutes = minutes,
        isRealtime = departure.isRealtime,
        isSuspectedPhantom = departure.isSuspectedPhantom,
    )
}

/**
 * One departure as plain text with the board's rule: "5 min" up to [MAX_MINUTES_SHOWN] minutes,
 * else its clock time ("00:20"). For the home widget, which can't lay out the large/small block.
 */
fun formatBoardTime(departure: Departure, now: Instant, zone: TimeZone = NANTES_TIME_ZONE): String =
    boardTimeLabel(departure, now, zone).let { label -> if (label.unit != null) "${label.text} ${label.unit}" else label.text }

/**
 * "puis 16, 27 min" when every time is in minutes ("min" said once), else each time in its own
 * form: "puis 52 min, 00:20", "puis 23:40, 00:20". Null when there is nothing after the large time.
 */
fun followingText(following: List<BoardTimeLabel>): String? {
    if (following.isEmpty()) return null
    return if (following.all { it.unit != null }) {
        "puis " + following.joinToString(", ") { it.text } + " min"
    } else {
        "puis " + following.joinToString(", ") { if (it.unit != null) "${it.text} ${it.unit}" else it.text }
    }
}

/**
 * What TalkBack reads for a whole row, as one sentence: "Ligne C1 vers Gare de Chantenay, prochain
 * départ dans 5 minutes, temps réel, puis 16 et 27 minutes". [lineName] / [directionName] may be
 * null when the surrounding card already says them.
 */
fun describeDepartureSummary(summary: DepartureSummary, lineName: String?, directionName: String?): String {
    val parts = mutableListOf<String>()
    val who = listOfNotNull(lineName?.let { "Ligne $it" }, directionName?.let { "vers $it" }).joinToString(" ")
    if (who.isNotEmpty()) parts += who
    summary.phantomsBefore.forEach { parts += "passage de $it $PHANTOM_DEPARTURE_LABEL" }
    val next = summary.next
    if (next == null) {
        parts += END_OF_SERVICE_LABEL.lowercase()
    } else {
        parts += "prochain départ " + spoken(next, leading = true)
        parts += if (next.isRealtime) "temps réel" else "horaire théorique"
        if (summary.following.isNotEmpty()) {
            val allMinutes = summary.following.all { it.unit != null }
            val times = summary.following.map { if (allMinutes) it.text else spoken(it, leading = false) }
            val joined = if (times.size == 1) times[0] else times.dropLast(1).joinToString(", ") + " et " + times.last()
            parts += "puis " + joined + if (allMinutes) " minutes" else ""
        }
    }
    return parts.joinToString(", ")
}

/** "dans 5 minutes" / "à 00:20" ([leading]), or "5 minutes" / "00:20" in a list. */
private fun spoken(label: BoardTimeLabel, leading: Boolean): String = when {
    label.unit == null -> if (leading) "à ${label.text}" else label.text
    label.minutes == 0L -> if (leading) "maintenant" else "0 minute"
    label.minutes == 1L -> if (leading) "dans 1 minute" else "1 minute"
    else -> if (leading) "dans ${label.text} minutes" else "${label.text} minutes"
}

/** "HH:mm" of [instant] in [zone]. */
internal fun clockTime(instant: Instant, zone: TimeZone): String {
    val local = instant.toLocalDateTime(zone)
    return local.hour.toString().padStart(2, '0') + ":" + local.minute.toString().padStart(2, '0')
}
