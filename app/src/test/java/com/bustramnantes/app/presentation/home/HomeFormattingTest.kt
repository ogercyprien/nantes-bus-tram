package com.bustramnantes.app.presentation.home

import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.model.Direction
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.DisruptionCause
import com.bustramnantes.app.domain.model.DisruptionTarget
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.util.DepartureGroup
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Accueil's pure wording: favourites header, distances, banner, edit-mode scope. */
class HomeFormattingTest {

    private val zone = TimeZone.of("Europe/Paris")
    private val now = Instant.parse("2026-11-27T09:55:00Z") // 10:55 in Nantes

    private fun favorite(id: String, type: FavoriteType = FavoriteType.STOP) =
        Favorite(id, type, "FR_NAOLIB:StopPlace:$id", "Stop $id", "FR_NAOLIB:Line:C1", "C1", "C8102E", "FFFFFF", "0", "Gare Sud", 0, 0)

    private fun departure(realtime: Boolean) = Departure(
        "FR_NAOLIB:Line:C1", "C1", "", "#C8102E", "#FFFFFF", TransportMode.BUS, Direction("0", "Gare Sud"),
        now, now, isRealtime = realtime,
    )

    private fun card(id: String, realtime: Boolean? = null, error: Boolean = false, updated: Instant = now, disruptions: List<Disruption> = emptyList()) =
        FavoriteCardUiState(
            favorite = favorite(id),
            groups = realtime?.let {
                listOf(DepartureGroup("FR_NAOLIB:Line:C1", "C1", "", "#C8102E", "#FFFFFF", TransportMode.BUS, Direction("0", "Gare Sud"), listOf(departure(it))))
            }.orEmpty(),
            isError = error,
            lastUpdated = updated,
            disruptions = disruptions,
        )

    private fun notice(id: String, vararg lineIds: String) = Disruption(
        id = id, title = "Travaux $id", descriptionHtml = "", url = null, periods = emptyList(),
        targets = lineIds.map { DisruptionTarget(it, null) }, cause = DisruptionCause.CONSTRUCTION,
    )

    @Test
    fun `header says real time once, at the newest update`() {
        val cards = listOf(card("1", realtime = true, updated = now - kotlin.time.Duration.parse("2m")), card("2", realtime = true))
        assertEquals("Favoris · temps réel à 10:55", favoritesHeader(cards, zone))
    }

    @Test
    fun `header says theoretical when no card is live, offline when every card failed`() {
        assertEquals("Favoris · horaires théoriques", favoritesHeader(listOf(card("1", realtime = false)), zone))
        assertEquals("Favoris · hors connexion", favoritesHeader(listOf(card("1", error = true), card("2", error = true)), zone))
        // One failed card among live ones: still real time.
        assertEquals("Favoris · temps réel à 10:55", favoritesHeader(listOf(card("1", error = true), card("2", realtime = true)), zone))
    }

    @Test
    fun `distances in metres below a kilometre, with a decimal comma above`() {
        assertEquals("240 m", formatDistance(240))
        assertEquals("999 m", formatDistance(999))
        assertEquals("1,0 km", formatDistance(1000))
        assertEquals("1,2 km", formatDistance(1234))
        assertEquals("240 m · 5 min à pied", nearbySubtitle(240))
    }

    @Test
    fun `banner counts each notice once over all cards, with the lines they name`() {
        val a = notice("a", "FR_NAOLIB:Line:C1")
        val b = notice("b", "FR_NAOLIB:Line:1")
        val lines = mapOf(
            "FR_NAOLIB:Line:C1" to Line("FR_NAOLIB:Line:C1", "C1", "", "C8102E", "FFFFFF", TransportMode.BUS),
            "FR_NAOLIB:Line:1" to Line("FR_NAOLIB:Line:1", "1", "", "009A44", "FFFFFF", TransportMode.TRAM),
        )
        val state = favoritesDisruptions(listOf(card("1", disruptions = listOf(a, b)), card("2", disruptions = listOf(a))), lines)
        assertEquals(2, state.count)
        assertEquals(listOf("1", "C1"), state.lines.map { it.shortName }) // trams first
        assertEquals("2 perturbations sur vos lignes", disruptionBannerText(state.count))
        assertEquals("1 perturbation sur vos lignes", disruptionBannerText(1))
        assertEquals(0, favoritesDisruptions(listOf(card("1")), lines).count)
    }

    @Test
    fun `other notices are counted in words`() {
        assertNull(otherDisruptionsText(listOf(notice("a"))))
        assertEquals("et 1 autre", otherDisruptionsText(listOf(notice("a"), notice("b"))))
        assertEquals("et 2 autres", otherDisruptionsText(listOf(notice("a"), notice("b"), notice("c"))))
    }

    @Test
    fun `edit mode says the scope of each favourite`() {
        assertEquals("vers Gare Sud", favoriteScopeText(favorite("1", FavoriteType.STOP_LINE_DIRECTION)))
        assertEquals("Ligne C1, deux directions", favoriteScopeText(favorite("1", FavoriteType.STOP_LINE)))
        assertEquals("Toutes les lignes", favoriteScopeText(favorite("1", FavoriteType.STOP)))
        assertEquals("+ 1 autre direction", otherDirectionsText(1))
        assertEquals("+ 3 autres directions", otherDirectionsText(3))
    }
}
