package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.TransportMode
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** The results header's chips, the count line and the card's summary line. */
class ResultsLabelsTest {

    private val today = LocalDate(2026, 11, 19) // a Thursday

    @Test
    fun `time chip`() {
        assertEquals("Maintenant", timeChipLabel(ItineraryTimePreference.Now, today))
        assertEquals("Partir à 10:32", timeChipLabel(ItineraryTimePreference.DepartAt(LocalDateTime(2026, 11, 19, 10, 32)), today))
        assertEquals("Arriver à 17:57", timeChipLabel(ItineraryTimePreference.ArriveBy(LocalDateTime(2026, 11, 19, 17, 57)), today))
        assertEquals("Arriver ven. 20 · 17:57", timeChipLabel(ItineraryTimePreference.ArriveBy(LocalDateTime(2026, 11, 20, 17, 57)), LocalDate(2026, 11, 18)))
        assertEquals("Partir Demain · 08:05", timeChipLabel(ItineraryTimePreference.DepartAt(LocalDateTime(2026, 11, 20, 8, 5)), today))
    }

    private val modes = listOf(TransportMode.BUS, TransportMode.TRAM, TransportMode.FERRY)

    @Test
    fun `filters chip says what kind of restriction is on`() {
        assertEquals("Filtres", filtersChipLabel(ItineraryFilters(), modes))
        assertEquals("Filtres · 1 exclu", filtersChipLabel(ItineraryFilters(excludedModes = setOf(TransportMode.BUS)), modes))
        assertEquals("Filtres · 2 exclus", filtersChipLabel(ItineraryFilters(excludedModes = setOf(TransportMode.BUS), excludedLineIds = setOf("L")), modes))
        assertEquals("Filtres · 1 option", filtersChipLabel(ItineraryFilters(accessibleOnly = true), modes))
        assertEquals("Filtres · 2 options", filtersChipLabel(ItineraryFilters(accessibleOnly = true, lessWalking = true), modes))
        assertEquals("Filtres · 3 actifs", filtersChipLabel(ItineraryFilters(excludedLineIds = setOf("A", "B"), lessWalking = true), modes))
        // A mode the network doesn't have doesn't count.
        assertEquals("Filtres", filtersChipLabel(ItineraryFilters(excludedModes = setOf(TransportMode.TRAIN)), modes))
    }

    @Test
    fun `count line says the order`() {
        assertEquals("4 itinéraires · du plus tardif au plus tôt", resultsCountLabel(4, ItinerarySort.LATEST_DEPARTURE))
        assertEquals("1 itinéraire · par heure de départ", resultsCountLabel(1, ItinerarySort.DEPARTURE))
        assertEquals("3 itinéraires · du plus rapide", resultsCountLabel(3, ItinerarySort.FASTEST))
        assertEquals("2 itinéraires · moins de correspondances", resultsCountLabel(2, ItinerarySort.FEWEST_TRANSFERS))
        assertEquals("2 itinéraires · moins de marche", resultsCountLabel(2, ItinerarySort.LEAST_WALKING))
    }

    @Test
    fun `arrive-by margin and the card summary`() {
        val journey = Journey(emptyList(), 600, Instant.parse("2026-11-19T16:41:00Z"), Instant.parse("2026-11-19T16:51:00Z"), 0)
        val requested = ItineraryTimePreference.ArriveBy(LocalDateTime(2026, 11, 19, 17, 57)) // 16:57 UTC
        assertEquals(6, arrivalMargin(journey, requested))
        assertEquals("arrivée 6 min avant l'heure demandée", arrivalMarginText(6))
        assertEquals("arrivée à l'heure demandée", arrivalMarginText(0))
        assertEquals("De Commerce · direct · 3 min de marche", cardSummaryLine("Commerce", 0, 3))
        assertEquals("De Commerce · 1 correspondance", cardSummaryLine("Commerce", 1, 0))
        assertEquals("direct · arrivée à l'heure demandée", cardSummaryLine(null, 0, 0, arrivalMarginText(0)))
        assertEquals("De Commerce · direct · 1,80\u00A0€", cardSummaryLine("Commerce", 0, 0, fare = "1,80\u00A0€"))
        // The price comes before the arrive-by margin, so a too-long line loses the margin first.
        assertEquals(
            "De Commerce · direct · 3 min de marche · Gratuit · arrivée à l'heure demandée",
            cardSummaryLine("Commerce", 0, 3, arrivalMarginText(0), fare = "Gratuit"),
        )
        // The card shortens the stop name until the line fits.
        assertEquals("De Haluchère\u2026 · direct · 10\u00A0€", cardSummaryLine("Haluchère - Batignolles", 0, 0, fare = "10\u00A0€", stopMaxChars = 10))
        assertEquals("De Commerce · direct", cardSummaryLine("Commerce", 0, 0, stopMaxChars = 10))
        assertEquals("Voir 4 itinéraires", filtersApplyLabel(4))
        assertEquals("Aucun itinéraire avec ces filtres", filtersApplyLabel(0))
        assertEquals("Voir les résultats", filtersApplyLabel(null))
    }
}
