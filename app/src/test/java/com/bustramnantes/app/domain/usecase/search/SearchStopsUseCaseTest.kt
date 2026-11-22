package com.bustramnantes.app.domain.usecase.search

import com.bustramnantes.app.domain.model.DataResult
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.util.normalizeForMatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Favourites: listed on a blank query, flagged in place (never pinned) on a typed one. */
class SearchStopsUseCaseTest {

    private val stops = listOf(
        Stop("FR_NAOLIB:StopPlace:1", "Commerce", 47.21, -1.56, listOf("1", "C1"), true),
        Stop("FR_NAOLIB:StopPlace:2", "Chanzy", 47.22, -1.54, listOf("C1"), true),
        Stop("FR_NAOLIB:StopPlace:3", "Place du Cirque", 47.22, -1.56, listOf("C1"), true, memberIds = listOf("FR_NAOLIB:StopPlace:3", "FR_NAOLIB:StopPlace:33")),
    )

    private val stopRepository = object : StopRepository {
        override fun observeStops(): Flow<List<Stop>> = emptyFlow()
        override suspend fun searchStops(query: String, userLat: Double?, userLon: Double?) =
            stops.filter { normalizeForMatch(it.name).contains(normalizeForMatch(query)) }
        override suspend fun getStopById(id: String): Stop? = stops.firstOrNull { id in it.memberIds }
        override suspend fun getStopPlaceQuays(stopPlaceId: String) = emptyList<com.bustramnantes.app.domain.model.StopQuay>()
        override suspend fun getBoardingQuays(stopId: String) = emptyList<com.bustramnantes.app.domain.model.BoardingQuay>()
        override suspend fun getNearbyStops(lat: Double, lon: Double, limit: Int): List<Stop> = emptyList()
        override suspend fun refreshStops(): DataResult<Unit> = DataResult.Success(Unit)
        override suspend fun clearStopsCache() = Unit
        override suspend fun getStopsCacheTimestamp(): Long? = null
    }

    private val lineRepository = object : LineRepository {
        override fun observeLines(): Flow<List<Line>> = flowOf(
            listOf(
                Line("FR_NAOLIB:Line:C1", "C1", "", "C8102E", "FFFFFF", TransportMode.BUS),
                Line("FR_NAOLIB:Line:1", "1", "", "009A44", "FFFFFF", TransportMode.TRAM),
            ),
        )
        override suspend fun getLineById(id: String): Line? = null
        override suspend fun getLineByShortName(shortName: String): Line? = null
        override suspend fun refreshLines(): DataResult<Unit> = DataResult.Success(Unit)
        override suspend fun clearLinesCache() = Unit
        override suspend fun getLinesCacheTimestamp(): Long? = null
    }

    private fun favorites(vararg stopIds: String) = object : FavoriteRepository {
        override fun observeFavorites(): Flow<List<Favorite>> = flowOf(
            stopIds.mapIndexed { i, id -> Favorite("f$i", FavoriteType.STOP, id, id, null, null, null, null, null, null, i, 0) },
        )
        override suspend fun getFavoriteById(id: String): Favorite? = null
        override suspend fun addFavorite(favorite: Favorite) = Unit
        override suspend fun updateFavorite(favorite: Favorite) = Unit
        override suspend fun restoreFavorite(favorite: Favorite) = Unit
        override suspend fun removeFavorite(favoriteId: String) = Unit
        override suspend fun reorderFavorites(orderedFavoriteIds: List<String>) = Unit
        override suspend fun clearAllFavorites() = Unit
    }

    @Test
    fun `a typed query flags matching favourites in place and leaves the others out`() = runTest {
        val useCase = SearchStopsUseCase(stopRepository, lineRepository, favorites("FR_NAOLIB:StopPlace:1", "FR_NAOLIB:StopPlace:2"))
        val results = useCase("comm")
        assertTrue(results.favorites.isEmpty())
        assertEquals(listOf("Commerce"), results.matches.map { it.stop.name })
        assertTrue(results.matches.single().isFavorite)
        assertEquals(listOf("1", "C1"), results.matches.single().lines.map { it.shortName }) // trams first
    }

    @Test
    fun `a blank query lists the favourite stops only, a member id resolving to its stop`() = runTest {
        val useCase = SearchStopsUseCase(stopRepository, lineRepository, favorites("FR_NAOLIB:StopPlace:33", "FR_NAOLIB:StopPlace:2", "FR_NAOLIB:StopPlace:3"))
        val results = useCase("")
        assertEquals(listOf("Place du Cirque", "Chanzy"), results.favorites.map { it.stop.name })
        assertTrue(results.favorites.all { it.isFavorite })
        assertTrue(results.matches.isEmpty())
    }

    @Test
    fun `a recent stop resolves to its row, flagged when favourite`() = runTest {
        val useCase = SearchStopsUseCase(stopRepository, lineRepository, favorites())
        assertEquals("Place du Cirque", useCase.resultFor("FR_NAOLIB:StopPlace:33", emptySet())?.stop?.name)
        assertTrue(useCase.resultFor("FR_NAOLIB:StopPlace:2", setOf("FR_NAOLIB:StopPlace:2"))!!.isFavorite)
        assertEquals(null, useCase.resultFor("gone", emptySet()))
    }
}
