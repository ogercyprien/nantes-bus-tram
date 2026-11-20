package com.bustramnantes.app.presentation.home

import com.bustramnantes.app.domain.model.DataResult
import com.bustramnantes.app.domain.model.DepartureSource
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.StopBoard
import com.bustramnantes.app.domain.repository.DisruptionRepository
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.RealtimeBoardRepository
import com.bustramnantes.app.domain.repository.RealtimePriority
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.usecase.home.GetFavoritesWithDeparturesUseCase
import com.bustramnantes.app.domain.usecase.home.RemoveFavoriteUseCase
import com.bustramnantes.app.domain.usecase.home.ReorderFavoritesUseCase
import com.bustramnantes.app.domain.usecase.nearby.GetNearbyStopsUseCase
import com.bustramnantes.app.domain.repository.TimetableRepository
import com.bustramnantes.app.presentation.search.location.LocationProvider
import com.bustramnantes.app.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Accueil's ViewModel: the nearby section's states, edit mode, and pull-to-refresh.
 *
 * Pull-to-refresh on Home. Regression: boards come from the real-time cache instantly, so the
 * spinner went on and off within one frame; Material 3's PullToRefreshBox never saw it "refreshing"
 * and stayed stuck at its threshold.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val favorite = Favorite("f1", FavoriteType.STOP, "FR_NAOLIB:StopPlace:1", "Commerce", null, null, null, null, null, null, 0, 0)

    private class InstantBoards : RealtimeBoardRepository {
        val updatesFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        override val updates: Flow<Unit> = updatesFlow
        override suspend fun boards(stopIds: Collection<String>, priority: RealtimePriority) =
            stopIds.associateWith { StopBoard(emptyList(), provisional = false, source = DepartureSource.SIRI) }
        override suspend fun awaitRealtime(stopIds: Collection<String>, priority: RealtimePriority, timeoutMs: Long) =
            boards(stopIds, priority)
    }

    private val favoriteRepository = object : FavoriteRepository {
        override fun observeFavorites(): Flow<List<Favorite>> = flowOf(listOf(favorite))
        override suspend fun getFavoriteById(id: String): Favorite? = favorite
        override suspend fun addFavorite(favorite: Favorite) = Unit
        override suspend fun updateFavorite(favorite: Favorite) = Unit
        override suspend fun restoreFavorite(favorite: Favorite) = Unit
        override suspend fun removeFavorite(favoriteId: String) = Unit
        override suspend fun reorderFavorites(orderedFavoriteIds: List<String>) = Unit
        override suspend fun clearAllFavorites() = Unit
    }

    private val lineRepository = object : LineRepository {
        override fun observeLines(): Flow<List<Line>> = flowOf(emptyList())
        override suspend fun getLineById(id: String): Line? = null
        override suspend fun getLineByShortName(shortName: String): Line? = null
        override suspend fun refreshLines(): DataResult<Unit> = DataResult.Success(Unit)
        override suspend fun clearLinesCache() = Unit
        override suspend fun getLinesCacheTimestamp(): Long? = null
    }

    private val stopRepository = object : StopRepository {
        override fun observeStops(): Flow<List<Stop>> = emptyFlow()
        override suspend fun searchStops(query: String, userLat: Double?, userLon: Double?): List<Stop> = emptyList()
        override suspend fun getStopById(id: String): Stop? = null
        override suspend fun getStopPlaceQuays(stopPlaceId: String) = emptyList<com.bustramnantes.app.domain.model.StopQuay>()
        override suspend fun getBoardingQuays(stopId: String) = emptyList<com.bustramnantes.app.domain.model.BoardingQuay>()
        override suspend fun getNearbyStops(lat: Double, lon: Double, limit: Int): List<Stop> = emptyList()
        override suspend fun refreshStops(): DataResult<Unit> = DataResult.Success(Unit)
        override suspend fun clearStopsCache() = Unit
        override suspend fun getStopsCacheTimestamp(): Long? = null
    }

    /** Location source whose last-known and current fixes are set independently (a stale cache). */
    private class FakeLocationProvider(
        var granted: Boolean = true,
        var lastKnown: Pair<Double, Double>? = null,
        var current: Pair<Double, Double>? = null,
    ) : LocationProvider {
        override fun hasLocationPermission() = granted
        override fun getLastKnownLocation() = if (granted) lastKnown else null
        override suspend fun getCurrentLocation() = if (granted) current ?: lastKnown else null
    }

    private val oldPlace = 47.20 to -1.55
    private val newPlace = 47.22 to -1.56

    /** One stop where the user is, named after the fix it was found from. */
    private val nearbyStops = object : StopRepository by stopRepository {
        override suspend fun getNearbyStops(lat: Double, lon: Double, limit: Int): List<Stop> {
            val name = if (lat to lon == oldPlace) "OLD" else "NEW"
            return listOf(Stop(id = name, name = name, lat = lat + 0.001, lon = lon, linkedLines = emptyList(), accessible = false))
        }
    }

    private val timetableRepository = object : TimetableRepository {
        override suspend fun getServedLines(stopId: String) = emptyList<com.bustramnantes.app.domain.model.ServedLine>()
    }

    private val disruptionRepository = object : DisruptionRepository {
        override val disruptions: StateFlow<List<Disruption>> = MutableStateFlow(emptyList())
        override suspend fun refreshIfStale() = Unit
    }

    private fun viewModel(boards: InstantBoards, location: FakeLocationProvider = FakeLocationProvider(granted = false)) = HomeViewModel(
        favoriteRepository,
        GetFavoritesWithDeparturesUseCase(boards, lineRepository, timetableRepository),
        RemoveFavoriteUseCase(favoriteRepository),
        ReorderFavoritesUseCase(favoriteRepository),
        disruptionRepository,
        stopRepository,
        lineRepository,
        location,
        GetNearbyStopsUseCase(nearbyStops, lineRepository, favoriteRepository),
    )

    private fun HomeViewModel.nearbyNames() =
        (nearbyState.value as? HomeNearbyUiState.Stops)?.stops?.map { it.result.stop.name }

    @Test
    fun `a resume shows the stops near the current fix, after the last-known one`() = runTest(dispatcher) {
        val vm = viewModel(InstantBoards(), FakeLocationProvider(lastKnown = oldPlace, current = newPlace))
        vm.onEvent(HomeEvent.ScreenResumed)
        runCurrent()
        assertEquals(listOf("NEW"), vm.nearbyNames())
        val stop = (vm.nearbyState.value as HomeNearbyUiState.Stops).stops.single()
        assertEquals(111, stop.distanceMeters) // 0.001 degree of latitude
        vm.onEvent(HomeEvent.ScreenPaused)
    }

    @Test
    fun `without permission the section invites to allow it, and a grant loads the stops`() = runTest(dispatcher) {
        val location = FakeLocationProvider(granted = false, current = newPlace)
        val vm = viewModel(InstantBoards(), location)
        assertEquals(HomeNearbyUiState.NeedsPermission, vm.nearbyState.value)
        vm.onEvent(HomeEvent.ScreenResumed)
        runCurrent()
        assertEquals(HomeNearbyUiState.NeedsPermission, vm.nearbyState.value)

        location.granted = true
        vm.onEvent(HomeEvent.LocationPermissionResult(granted = true))
        runCurrent()
        assertEquals(listOf("NEW"), vm.nearbyNames())
        vm.onEvent(HomeEvent.ScreenPaused)
    }

    @Test
    fun `a refused prompt keeps the invitation`() = runTest(dispatcher) {
        val vm = viewModel(InstantBoards(), FakeLocationProvider(granted = false))
        vm.onEvent(HomeEvent.LocationPermissionResult(granted = false))
        assertEquals(HomeNearbyUiState.NeedsPermission, vm.nearbyState.value)
    }

    @Test
    fun `no fix hides the section`() = runTest(dispatcher) {
        val vm = viewModel(InstantBoards(), FakeLocationProvider(granted = true))
        vm.onEvent(HomeEvent.ScreenResumed)
        runCurrent()
        assertEquals(HomeNearbyUiState.Hidden, vm.nearbyState.value)
        vm.onEvent(HomeEvent.ScreenPaused)
    }

    @Test
    fun `edit mode is entered from Modifier and left by Termine`() = runTest(dispatcher) {
        val vm = viewModel(InstantBoards())
        runCurrent()
        vm.onEvent(HomeEvent.EditModeEntered)
        assertTrue((vm.uiState.value as HomeUiState.Content).isEditMode)
        vm.onEvent(HomeEvent.EditModeExited)
        assertEquals(false, (vm.uiState.value as HomeUiState.Content).isEditMode)
    }

    @Test
    fun `pull-to-refresh shows the spinner, then clears it, even when boards are instant`() = runTest(dispatcher) {
        val vm = viewModel(InstantBoards())
        val seen = mutableListOf<Boolean>()
        val collector = launch { vm.uiState.collect { (it as? HomeUiState.Content)?.let { c -> seen += c.isRefreshing } } }

        vm.onEvent(HomeEvent.RefreshRequested)
        runCurrent()
        assertTrue((vm.uiState.value as HomeUiState.Content).isRefreshing)

        advanceTimeBy(700)
        assertEquals(false, (vm.uiState.value as HomeUiState.Content).isRefreshing)
        // The UI observed it start and stop - what PullToRefreshBox needs to animate and hide.
        val firstOn = seen.indexOf(true)
        assertTrue(firstOn >= 0 && seen.subList(firstOn, seen.size).contains(false))
        collector.cancel()
    }

    @Test
    fun `a background refresh does not cancel or clear a pull-to-refresh in progress`() = runTest(dispatcher) {
        val boards = InstantBoards()
        val vm = viewModel(boards)
        vm.onEvent(HomeEvent.ScreenResumed)
        vm.onEvent(HomeEvent.RefreshRequested)
        runCurrent()
        boards.updatesFlow.tryEmit(Unit) // a real-time fetch lands -> the poller re-asks
        runCurrent()
        assertTrue((vm.uiState.value as HomeUiState.Content).isRefreshing)
        advanceTimeBy(700)
        assertEquals(false, (vm.uiState.value as HomeUiState.Content).isRefreshing)
        vm.onEvent(HomeEvent.ScreenPaused)
    }
}
