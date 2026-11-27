package com.bustramnantes.app.presentation.disruptions

import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.DisruptionCause
import com.bustramnantes.app.domain.model.DisruptionPeriod
import com.bustramnantes.app.domain.model.DisruptionTarget
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.utils.formatDisruptionEndShort
import com.bustramnantes.app.presentation.common.utils.formatDisruptionStartShort
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Perturbations screen: its scopes, counts, sections, and the short dates of its rows. */
class DisruptionsScopesTest {

    private val now = Instant.parse("2026-11-19T09:00:00Z") // 10:00 in Nantes
    private val c1 = Line("FR_NAOLIB:Line:C1", "C1", "", "C8102E", "FFFFFF", TransportMode.BUS)
    private val t2 = Line("FR_NAOLIB:Line:2", "2", "", "E2001A", "FFFFFF", TransportMode.TRAM)
    private val l23 = Line("FR_NAOLIB:Line:23", "23", "", "A05EB5", "FFFFFF", TransportMode.BUS)

    private fun d(id: String, line: Line, start: Instant, end: Instant, cause: DisruptionCause = DisruptionCause.OTHER) =
        Disruption(id, id, "", null, listOf(DisruptionPeriod(start, end)), listOf(DisruptionTarget(line.id, null)), cause)

    private val incident = d("Manifestation", c1, now - 1.hours, now + 2.hours)
    private val works = d("Travaux rue X", l23, now - 2.days, now + 20.days)
    private val tramWorks = d("Travaux tram", t2, now - 2.days, now + 3.days)
    private val upcoming = d("Grève", c1, now + 1.days, now + 1.days + 5.hours)
    private val all = listOf(incident, works, tramWorks, upcoming)

    private val chanzy = Stop("FR_NAOLIB:StopPlace:1", "Chanzy", 0.0, 0.0, listOf("C1"), true)
    private val favorite = FavoriteStop(Favorite("f", FavoriteType.STOP_LINE, chanzy.id, "Chanzy", c1.id, "C1", null, null, null, null, 0, 0), chanzy)

    private fun build(favorites: List<FavoriteStop>, scope: DisruptionScope? = null, byLine: Boolean = false, lineId: String? = null) =
        DisruptionsViewModel.build(all, listOf(l23, c1, t2), favorites, scope, byLine, lineId, null, now)

    @Test
    fun `with favourites it opens on Mes lignes, both counts shown`() {
        val state = build(listOf(favorite))
        assertEquals(DisruptionScope.MINE, state.scope)
        assertEquals(2, state.mineCount)
        assertEquals(4, state.allCount)
        assertEquals(listOf("Manifestation"), state.incidents.map { it.id })
        assertTrue(state.works.isEmpty())
        assertEquals(listOf("Grève"), state.upcoming.map { it.id })
    }

    @Test
    fun `without favourites, or on Tout le reseau, every notice by kind`() {
        val state = build(emptyList())
        assertEquals(DisruptionScope.ALL, state.scope)
        assertEquals(listOf("Manifestation"), state.incidents.map { it.id })
        assertEquals(listOf("Travaux tram", "Travaux rue X"), state.works.map { it.id }) // soonest end first
        assertEquals(DisruptionScope.ALL, build(listOf(favorite), DisruptionScope.ALL).scope)
    }

    @Test
    fun `Par ligne lists the lines trams first and narrows to one`() {
        val state = build(emptyList(), byLine = true, lineId = l23.id)
        assertEquals(listOf("2", "C1", "23"), state.lineFilters.map { it.shortName })
        assertEquals(listOf("Travaux rue X"), state.works.map { it.id })
        assertTrue(state.incidents.isEmpty())
        // The line filter means nothing with "Par ligne" off.
        assertEquals(4, build(emptyList(), byLine = false, lineId = l23.id).let { it.incidents.size + it.works.size + it.upcoming.size })
    }

    @Test
    fun `short dates of the compact rows`() {
        assertEquals("jusqu'à 12:00", formatDisruptionEndShort(incident, now))
        assertEquals("jusqu'au 09/12", formatDisruptionEndShort(works, now))
        assertEquals("dès le 20/11", formatDisruptionStartShort(upcoming, now))
    }
}
