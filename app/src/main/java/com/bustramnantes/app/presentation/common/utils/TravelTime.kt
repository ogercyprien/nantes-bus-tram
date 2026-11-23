package com.bustramnantes.app.presentation.common.utils

import com.bustramnantes.app.presentation.common.navigation.ItineraryTimeMode
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.DatePeriod

/**
 * Itinéraire "Maintenant" / "Partir à" / "Arriver à" choice - see
 * [com.bustramnantes.app.domain.model.ItineraryTimePreference]. Shared by the itinerary form and the
 * results screen ([com.bustramnantes.app.presentation.common.components.TravelTimeSelector]).
 */
enum class DepartureTimeMode(val label: String) {
    NOW("Maintenant"),
    DEPART_AT("Partir à"),
    ARRIVE_BY("Arriver à"),
}

/**
 * The screen's mode -> the nav contract's. The two enums are kept separate so the route contract and
 * the screen state can evolve apart.
 */
fun DepartureTimeMode.toNavTimeMode(): ItineraryTimeMode = when (this) {
    DepartureTimeMode.NOW -> ItineraryTimeMode.NOW
    DepartureTimeMode.DEPART_AT -> ItineraryTimeMode.DEPART_AT
    DepartureTimeMode.ARRIVE_BY -> ItineraryTimeMode.ARRIVE_BY
}

/** The nav contract's mode -> the screen's. */
fun ItineraryTimeMode.toDepartureTimeMode(): DepartureTimeMode = when (this) {
    ItineraryTimeMode.NOW -> DepartureTimeMode.NOW
    ItineraryTimeMode.DEPART_AT -> DepartureTimeMode.DEPART_AT
    ItineraryTimeMode.ARRIVE_BY -> DepartureTimeMode.ARRIVE_BY
}

/**
 * A date on the travel-time button: "Aujourd'hui", "Demain", else "jeu. 19 nov." (French short day
 * and month, no year: the picker never goes past 90 days).
 */
fun formatShortFrenchDate(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Aujourd'hui"
    today.plus(DatePeriod(days = 1)) -> "Demain"
    else -> "${SHORT_DAYS.getValue(date.dayOfWeek)} ${date.dayOfMonth} ${SHORT_MONTHS[date.monthNumber - 1]}"
}

private val SHORT_DAYS = mapOf(
    DayOfWeek.MONDAY to "lun.",
    DayOfWeek.TUESDAY to "mar.",
    DayOfWeek.WEDNESDAY to "mer.",
    DayOfWeek.THURSDAY to "jeu.",
    DayOfWeek.FRIDAY to "ven.",
    DayOfWeek.SATURDAY to "sam.",
    DayOfWeek.SUNDAY to "dim.",
)

private val SHORT_MONTHS = listOf(
    "janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.",
)
