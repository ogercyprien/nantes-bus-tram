package com.bustramnantes.app.domain.usecase.home

import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.model.Direction
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.ServedLine
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.util.walkMinutes
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** How a favourite's departures become the rows of its Accueil card. */
class FavoriteGroupsTest {

    private val now = Instant.parse("2026-11-27T09:55:00Z")
    private val toCardo = Direction("0", "Le Cardo")
    private val toGareSud = Direction("1", "Gare Sud")
    private val c1 = ServedLine("FR_NAOLIB:Line:C1", "C1", "", "#C8102E", "#FFFFFF", TransportMode.BUS, listOf(toCardo, toGareSud))
    private val tram1 = ServedLine("FR_NAOLIB:Line:1", "1", "", "#009A44", "#FFFFFF", TransportMode.TRAM, listOf(Direction("0", "Jamet")))

    private fun favorite(type: FavoriteType, direction: String? = null) =
        Favorite("f", type, "FR_NAOLIB:StopPlace:1", "Commerce", c1.lineId.takeIf { type != FavoriteType.STOP }, "C1", "C8102E", "FFFFFF", direction, null, 0, 0)

    private fun departure(line: ServedLine, direction: Direction, inMinutes: Int) = Departure(
        line.lineId, line.lineNumber, "", line.lineColor, line.lineTextColor, line.transportMode, direction,
        now + inMinutes.minutes, now + inMinutes.minutes, isRealtime = true,
    )

    @Test
    fun `a line favourite yields both directions, one with nothing to come`() {
        val groups = GetFavoritesWithDeparturesUseCase.groupsFor(
            favorite(FavoriteType.STOP_LINE),
            listOf(departure(c1, toGareSud, 5), departure(c1, toGareSud, 16)),
            listOf(c1, tram1),
        )
        assertEquals(listOf("Gare Sud", "Le Cardo"), groups.map { it.direction.name })
        assertEquals(listOf(2, 0), groups.map { it.departures.size })
    }

    @Test
    fun `a direction favourite yields that direction only`() {
        val groups = GetFavoritesWithDeparturesUseCase.groupsFor(
            favorite(FavoriteType.STOP_LINE_DIRECTION, direction = "1"),
            listOf(departure(c1, toGareSud, 5)),
            listOf(c1),
        )
        assertEquals(listOf("Gare Sud"), groups.map { it.direction.name })
    }

    @Test
    fun `a stop favourite lists the line and directions with a departure, soonest first, four per group`() {
        val groups = GetFavoritesWithDeparturesUseCase.groupsFor(
            favorite(FavoriteType.STOP),
            listOf(departure(c1, toCardo, 12), departure(tram1, tram1.directions[0], 3)) +
                (1..6).map { departure(c1, toGareSud, 7 + it) },
            emptyList(),
        )
        assertEquals(listOf("Jamet", "Gare Sud", "Le Cardo"), groups.map { it.direction.name })
        assertEquals(GetFavoritesWithDeparturesUseCase.MAX_DEPARTURES_PER_GROUP, groups[1].departures.size)
    }

    @Test
    fun `walking minutes are crow-fly times 1,3 at 4 km per hour, rounded up`() {
        assertEquals(0, walkMinutes(0))
        assertEquals(1, walkMinutes(10))
        assertEquals(5, walkMinutes(240)) // 312 m walked
        assertEquals(20, walkMinutes(1000)) // 1,300 m walked = 19.5 min
    }
}
