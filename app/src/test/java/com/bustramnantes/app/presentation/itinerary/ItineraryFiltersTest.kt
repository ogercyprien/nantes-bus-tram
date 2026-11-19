package com.bustramnantes.app.presentation.itinerary

import com.bustramnantes.app.domain.model.ConcernedStop
import com.bustramnantes.app.domain.model.FollowingDeparture
import com.bustramnantes.app.domain.model.ItineraryFilters
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TimeSourceType
import com.bustramnantes.app.domain.model.TransportMode
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The results screen's mode/line filters ([itineraryFilterUiState], toggles) and the departures line. */
class ItineraryFiltersTest {

    private fun line(short: String, mode: TransportMode) = Line(Line.idFor(short), short, short, "000000", "FFFFFF", mode)

    /** Network order, as the GTFS sorts it: trams first. */
    private val network = listOf(
        line("1", TransportMode.TRAM), line("2", TransportMode.TRAM),
        line("C1", TransportMode.BUS), line("23", TransportMode.BUS), line("54", TransportMode.BUS),
        line("N1", TransportMode.FERRY),
        line("B1", TransportMode.BAC),
    )
    private val allModes = listOf(TransportMode.BUS, TransportMode.TRAM, TransportMode.FERRY, TransportMode.BAC)

    private val paris = TimeZone.of("Europe/Paris")
    private fun t(hm: String) = Instant.parse("2026-10-13T$hm:00+02:00")

    private fun ride(short: String, dep: String, following: List<FollowingDeparture> = emptyList(), source: TimeSourceType = TimeSourceType.THEORICAL) =
        JourneySection.Transit(
            lineId = Line.idFor(short), lineNumber = short, lineColor = "", lineTextColor = "", transportMode = TransportMode.BUS,
            directionName = "", concernedStops = listOf(ConcernedStop("s", "Commerce", 0.0, 0.0, null)), tripGeometryWkt = "",
            timeSourceType = source, departureTime = t(dep), arrivalTime = t(dep), followingDepartures = following,
        )

    private fun walk(seconds: Int) = JourneySection.Walking(emptyList(), 0.0, seconds, 0)

    @Test
    fun `modes come from the network, in enum order, whatever the results`() {
        val state = itineraryFilterUiState(network, resultLineIds = setOf(Line.idFor("C1")), filters = ItineraryFilters())
        assertEquals(allModes, state.modes)
        assertEquals(0, state.excludedModeCount)
    }

    @Test
    fun `lines offered are those of the results plus the excluded ones, by mode then network order`() {
        val filters = ItineraryFilters(excludedLineIds = setOf(Line.idFor("23")), excludedModes = setOf(TransportMode.TRAM))
        val state = itineraryFilterUiState(network, setOf(Line.idFor("54"), Line.idFor("2"), Line.idFor("C1")), filters)
        assertEquals(listOf(TransportMode.BUS, TransportMode.TRAM), state.lineGroups.map { it.mode })
        // The unticked 23 stays listed (it's no longer in the results) so it can be ticked again.
        assertEquals(listOf("C1", "23", "54"), state.lineGroups[0].lines.map { it.shortName })
        assertFalse(state.lineGroups[0].modeExcluded)
        assertTrue(state.lineGroups[1].modeExcluded)
        assertEquals(1, state.excludedModeCount)
        assertEquals(1, state.excludedLineCount)
    }

    @Test
    fun `line ids of the results, in order of first use`() {
        val js = listOf(
            Journey(listOf(walk(60), ride("C1", "10:00"), ride("23", "10:10")), 0, t("10:00"), t("10:20"), 1),
            Journey(listOf(ride("23", "10:05")), 0, t("10:05"), t("10:20"), 0),
        )
        assertEquals(listOf(Line.idFor("C1"), Line.idFor("23")), lineIdsOf(js).toList())
    }

    @Test
    fun `the last mode still allowed can't be unticked`() {
        var f = ItineraryFilters()
        f = f.toggleMode(TransportMode.BUS, allModes).toggleMode(TransportMode.FERRY, allModes).toggleMode(TransportMode.BAC, allModes)
        assertEquals(setOf(TransportMode.BUS, TransportMode.FERRY, TransportMode.BAC), f.excludedModes)
        assertFalse(f.canExcludeMode(TransportMode.TRAM, allModes))
        assertSame(f, f.toggleMode(TransportMode.TRAM, allModes))
        // Ticking one back is always possible.
        assertEquals(setOf(TransportMode.FERRY, TransportMode.BAC), f.toggleMode(TransportMode.BUS, allModes).excludedModes)
        assertTrue(f.isActive)
    }

    @Test
    fun `a line toggles on and off, and the planner check follows`() {
        val f = ItineraryFilters().toggleLine(Line.idFor("C1"))
        assertFalse(f.allows(Line.idFor("C1"), TransportMode.BUS))
        assertTrue(f.allows(Line.idFor("23"), TransportMode.BUS))
        assertFalse(f.copy(excludedModes = setOf(TransportMode.BUS)).allows(Line.idFor("23"), TransportMode.BUS))
        assertEquals(ItineraryFilters(), f.toggleLine(Line.idFor("C1")))
    }

    @Test
    fun `the first ride's departures, real time where the board has it`() {
        val following = listOf(
            FollowingDeparture(t("10:42"), "a", isRealtime = true),
            FollowingDeparture(t("10:51"), "b", isSuspectedPhantom = true),
            FollowingDeparture(t("11:00"), "c"),
        )
        val sections = listOf(walk(240), ride("C1", "10:35", following, TimeSourceType.REALTIME), ride("23", "10:50"))
        val d = firstRideDepartures(sections, paris)!!
        assertEquals("Commerce", d.stopName)
        assertEquals(DepartureTimeLabel("10:35", isRealtime = true, isSuspectedPhantom = false), d.own)
        assertEquals(listOf("10:42", "10:51", "11:00"), d.following.map { it.time })
        assertEquals(
            "Départ à 10:35 en temps réel de Commerce, puis à 10:42 en temps réel, 10:51, passage probablement supprimé, 11:00",
            describeRideDepartures(d),
        )
        assertEquals("Ensuite à 10:42 en temps réel, 10:51, passage probablement supprimé, 11:00", describeRideDepartures(d, withOwn = false))
        assertNull(firstRideDepartures(listOf(walk(600)), paris))
    }

    @Test
    fun `walk minutes beside the icon, none under a minute`() {
        assertEquals("4", walkMinutesLabel(walk(230)))
        assertNull(walkMinutesLabel(walk(20)))
    }

    @Test
    fun `active filter chips, each removing its own restriction`() {
        val f = ItineraryFilters(
            excludedModes = setOf(TransportMode.FERRY, TransportMode.BUS),
            excludedLineIds = setOf(Line.idFor("C1"), "gone"),
            accessibleOnly = true,
            lessWalking = true,
        )
        val chips = activeFilterChips(f, modeLabel = { it.name.lowercase() }, lineName = { id -> if (id == "gone") null else "Ligne ${id.substringAfterLast(':')}" })
        assertEquals(listOf("bus exclu", "ferry exclu", "Ligne C1 exclue", "Accessible fauteuil", "Marche limitée"), chips.map { it.label })
        assertEquals(setOf(TransportMode.FERRY), chips[0].without.excludedModes)
        assertEquals(setOf("gone"), chips[2].without.excludedLineIds)
        assertFalse(chips[3].without.accessibleOnly)
        assertFalse(chips[4].without.lessWalking)
        assertTrue(activeFilterChips(ItineraryFilters(), { "" }, { "" }).isEmpty())
        assertTrue(ItineraryFilters(lessWalking = true).isActive)
        assertEquals(2, ItineraryFilterUiState(filters = f).optionCount)
    }

    @Test
    fun `the time chip's picker values round trip`() {
        val at = kotlinx.datetime.LocalDateTime(2026, 10, 13, 8, 30)
        listOf(
            com.bustramnantes.app.domain.model.ItineraryTimePreference.Now,
            com.bustramnantes.app.domain.model.ItineraryTimePreference.DepartAt(at),
            com.bustramnantes.app.domain.model.ItineraryTimePreference.ArriveBy(at),
        ).forEach { p ->
            val (mode, time) = p.toPickerValue()
            assertEquals(p, timePreferenceOf(mode, time))
        }
        assertEquals(
            com.bustramnantes.app.domain.model.ItineraryTimePreference.Now,
            timePreferenceOf(com.bustramnantes.app.presentation.itineraryform.DepartureTimeMode.ARRIVE_BY, null),
        )
    }
}
