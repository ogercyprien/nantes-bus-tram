package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.utils.formatShortFrenchDate
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * The time chip of the results header: "Maintenant", "Partir à 10:32", "Arriver à 17:57"; another
 * day adds it, "Arriver ven. 20 · 17:57" (the verb stays: without it a departure and a deadline
 * would read the same).
 */
fun timeChipLabel(preference: ItineraryTimePreference, today: LocalDate): String {
    val at = preference.scheduledDateTime ?: return "Maintenant"
    val verb = if (preference is ItineraryTimePreference.ArriveBy) "Arriver" else "Partir"
    val time = "${at.hour.toString().padStart(2, '0')}:${at.minute.toString().padStart(2, '0')}"
    if (at.date == today) return "$verb à $time"
    val day = formatShortFrenchDate(at.date, today)
    // "jeu. 19 nov." -> "jeu. 19": the month is noise within the 90-day window; Demain stays a word.
    val short = if (day.contains(' ')) day.substringBeforeLast(' ') else day
    return "$verb $short · $time"
}

/**
 * The filters chip: "Filtres" (nothing restricted), "Filtres · 2 exclus" (modes and lines only),
 * "Filtres · 1 option" / "· 2 options" (options only), "Filtres · 3 actifs" (both). Only the modes
 * the network has ([availableModes]) count.
 */
fun filtersChipLabel(filters: ItineraryFilters, availableModes: Collection<TransportMode>): String {
    val excluded = filters.excludedModes.count { it in availableModes } + filters.excludedLineIds.size
    val options = listOf(filters.accessibleOnly, filters.lessWalking).count { it }
    return when {
        excluded == 0 && options == 0 -> "Filtres"
        options == 0 -> "Filtres · $excluded exclu${if (excluded > 1) "s" else ""}"
        excluded == 0 -> "Filtres · $options option${if (options > 1) "s" else ""}"
        else -> "Filtres · ${excluded + options} actifs"
    }
}

/** The list's first line: "4 itinéraires · du plus tardif au plus tôt" (how they are ordered). */
fun resultsCountLabel(count: Int, sort: ItinerarySort): String {
    val noun = if (count == 1) "1 itinéraire" else "$count itinéraires"
    val order = when (sort) {
        ItinerarySort.DEPARTURE -> "par heure de départ"
        ItinerarySort.LATEST_DEPARTURE -> "du plus tardif au plus tôt"
        ItinerarySort.FASTEST -> "du plus rapide"
        ItinerarySort.FEWEST_TRANSFERS -> "moins de correspondances"
        ItinerarySort.LEAST_WALKING -> "moins de marche"
    }
    return "$noun · $order"
}

/**
 * Minutes between [journey]'s arrival and the requested arrival deadline ([requested], an
 * "Arriver à" search), never negative.
 */
fun arrivalMargin(journey: Journey, requested: ItineraryTimePreference.ArriveBy, zone: TimeZone = TimeZone.of("Europe/Paris")): Int {
    val deadline = requested.dateTime.toInstant(zone)
    return ((deadline - journey.arrivalTime).inWholeSeconds / 60.0).roundToInt().coerceAtLeast(0)
}

/** "arrivée 6 min avant l'heure demandée" / "arrivée à l'heure demandée". */
fun arrivalMarginText(minutes: Int): String =
    if (minutes <= 0) "arrivée à l'heure demandée" else "arrivée $minutes min avant l'heure demandée"

/**
 * A result card's third line: "De Commerce · direct · 3 min de marche · 1,80 €" (the boarding stop,
 * the transfers, the walking when there is some, the price - [formatFare], null for a walk), and the
 * arrive-by margin when given. The price comes before the margin so that a line too long for the
 * card loses the margin first; [stopMaxChars] shortens the stop name ("De Haluchère - Bati…"), which
 * the card lowers until the line fits its two lines, so the price is never the part cut off.
 */
fun cardSummaryLine(
    boardingStop: String?,
    transferCount: Int,
    walkingMinutes: Long,
    margin: String? = null,
    fare: String? = null,
    stopMaxChars: Int? = null,
): String =
    listOfNotNull(
        boardingStop?.takeIf { it.isNotBlank() }?.let { "De ${shortened(it, stopMaxChars)}" },
        if (transferCount == 0) "direct" else formatTransferCount(transferCount),
        walkingMinutes.takeIf { it > 0 }?.let { "${formatJourneyDuration((it * 60).toInt())} de marche" },
        fare,
        margin,
    ).joinToString(" · ")

private fun shortened(name: String, maxChars: Int?): String =
    if (maxChars == null || name.length <= maxChars) name else name.take(maxChars.coerceAtLeast(1)).trimEnd() + "\u2026"
