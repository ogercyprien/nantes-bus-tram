package com.bustramnantes.app.presentation.itineraryform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.DataResult
import com.bustramnantes.app.domain.model.DepartureSource
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.RecentTrip
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.StopBoard
import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.RealtimeBoardRepository
import com.bustramnantes.app.domain.repository.RealtimePriority
import com.bustramnantes.app.domain.repository.RecentTripRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.presentation.common.navigation.PickedEndpoint
import com.bustramnantes.app.presentation.search.location.LocationProvider
import com.bustramnantes.app.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The itinerary form: "Ma position" by default, swap, and which searches become recent trips. */
@OptIn(ExperimentalCoroutinesApi::class)
class ItineraryFormViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val commerce = Stop("FR_NAOLIB:StopPlace:1", "Commerce", 47.213, -1.558, listOf("1"), true)
    private val chanzy = Stop("FR_NAOLIB:StopPlace:2", "Chanzy", 47.222, -1.543, listOf("C1"), true)

    private class FakeLocation(var granted: Boolean, var fix: Pair<Double, Double>? = 47.2 to -1.55) : LocationProvider {
        override fun hasLocationPermission() = granted
        override fun getLastKnownLocation() = if (granted) fix else null
        override suspend fun getCurrentLocation() = if (granted) fix else null
    }

    private val stops = object : StopRepository {
        override fun observeStops(): Flow<List<Stop>> = emptyFlow()
        override suspend fun searchStops(query: String, userLat: Double?, userLon: Double?) = emptyList<Stop>()
        override suspend fun getStopById(id: String): Stop? = listOf(commerce, chanzy).firstOrNull { it.id == id }
        override suspend fun getStopPlaceQuays(stopPlaceId: String) = emptyList<com.bustramnantes.app.domain.model.StopQuay>()
        override suspend fun getBoardingQuays(stopId: String) = emptyList<com.bustramnantes.app.domain.model.BoardingQuay>()
        override suspend fun getNearbyStops(lat: Double, lon: Double, limit: Int): List<Stop> = emptyList()
        override suspend fun refreshStops(): DataResult<Unit> = DataResult.Success(Unit)
        override suspend fun clearStopsCache() = Unit
        override suspend fun getStopsCacheTimestamp(): Long? = null
    }

    private val boards = object : RealtimeBoardRepository {
        override val updates: Flow<Unit> = MutableSharedFlow()
        override suspend fun boards(stopIds: Collection<String>, priority: RealtimePriority) =
            stopIds.associateWith { StopBoard(emptyList(), provisional = true, source = DepartureSource.TIMETABLE) }
        override suspend fun awaitRealtime(stopIds: Collection<String>, priority: RealtimePriority, timeoutMs: Long) = boards(stopIds, priority)
    }

    private class FakeTrips : RecentTripRepository {
        val trips = MutableStateFlow<List<RecentTrip>>(emptyList())
        override fun observeRecentTrips(): Flow<List<RecentTrip>> = trips
        override suspend fun addRecentTrip(trip: RecentTrip) { trips.value = listOf(trip) + trips.value }
        override suspend fun deleteRecentTrip(id: Long) { trips.value = trips.value.filterNot { it.id == id } }
        override suspend fun clearRecentTrips() { trips.value = emptyList() }
    }

    private val favorites = object : FavoriteRepository {
        override fun observeFavorites(): Flow<List<Favorite>> = flowOf(emptyList())
        override suspend fun getFavoriteById(id: String): Favorite? = null
        override suspend fun addFavorite(favorite: Favorite) = Unit
        override suspend fun updateFavorite(favorite: Favorite) = Unit
        override suspend fun restoreFavorite(favorite: Favorite) = Unit
        override suspend fun removeFavorite(favoriteId: String) = Unit
        override suspend fun reorderFavorites(orderedFavoriteIds: List<String>) = Unit
        override suspend fun clearAllFavorites() = Unit
    }

    private fun viewModel(location: FakeLocation, trips: FakeTrips = FakeTrips(), args: Map<String, Any?> = emptyMap()) =
        ItineraryFormViewModel(stops, location, { null }, boards, trips, favorites, SavedStateHandle(args))

    private fun prefill(stop: Stop, target: String) = mapOf(
        "prefillStopId" to stop.id, "prefillLabel" to stop.name,
        "prefillLat" to stop.lat.toString(), "prefillLon" to stop.lon.toString(), "prefillTarget" to target,
    )

    @Test
    fun `Depart defaults to Ma position only with the permission and no prefill`() = runTest(dispatcher) {
        val granted = viewModel(FakeLocation(granted = true))
        assertEquals(ItineraryEndpoint.CurrentLocation, granted.uiState.value.from)
        val refused = viewModel(FakeLocation(granted = false))
        assertNull(refused.uiState.value.from)
        val prefilled = viewModel(FakeLocation(granted = true), args = prefill(commerce, "DEPART"))
        assertEquals("Commerce", prefilled.uiState.value.from?.label)
        assertEquals(commerce.id, prefilled.uiState.value.from?.stopId)
        listOf(granted, refused, prefilled).forEach { it.viewModelScope.cancel() }
    }

    @Test
    fun `an Arrivee prefill keeps Ma position as Depart, and swap moves it`() = runTest(dispatcher) {
        val vm = viewModel(FakeLocation(granted = true), args = prefill(chanzy, "ARRIVE"))
        assertEquals(ItineraryEndpoint.CurrentLocation, vm.uiState.value.from)
        assertEquals("Chanzy", vm.uiState.value.to?.label)
        vm.onSwapItineraryFields()
        assertEquals("Chanzy", vm.uiState.value.from?.label)
        assertEquals(ItineraryEndpoint.CurrentLocation, vm.uiState.value.to)
        vm.viewModelScope.cancel()
    }

    @Test
    fun `a search between two places is recorded, one from Ma position is not`() = runTest(dispatcher) {
        val trips = FakeTrips()
        val vm = viewModel(FakeLocation(granted = true), trips)
        val routes = mutableListOf<String>()
        val collector = launch { vm.effects.collect { (it as? ItineraryFormEffect.OpenResults)?.let { e -> routes += e.route } } }
        vm.onEndpointPicked(PickedEndpoint("ARRIVE", "Chanzy", chanzy.lat, chanzy.lon, chanzy.id))
        vm.onSearch()
        assertEquals(1, routes.size)
        assertTrue(routes.single().contains("fromLabel=Ma%20position"))
        assertTrue(trips.trips.value.isEmpty())

        vm.onEndpointPicked(PickedEndpoint("DEPART", "Commerce", commerce.lat, commerce.lon, commerce.id))
        vm.onSearch()
        assertEquals(2, routes.size)
        val trip = trips.trips.value.single()
        assertEquals("Commerce" to "Chanzy", trip.fromLabel to trip.toLabel)
        assertEquals(commerce.id, trip.fromStopId)
        collector.cancel()
        vm.viewModelScope.cancel()
    }

    @Test
    fun `no position at search time asks to choose a Depart`() = runTest(dispatcher) {
        val location = FakeLocation(granted = true, fix = null)
        val vm = viewModel(location)
        val effects = mutableListOf<ItineraryFormEffect>()
        val collector = launch { vm.effects.collect { effects += it } }
        vm.onEndpointPicked(PickedEndpoint("ARRIVE", "Chanzy", chanzy.lat, chanzy.lon, chanzy.id))
        vm.onSearch()
        assertEquals(listOf(ItineraryFormEffect.ShowMessage(POSITION_NOT_FOUND_MESSAGE)), effects)
        collector.cancel()
        vm.viewModelScope.cancel()
    }

    @Test
    fun `a recent trip fills both ends, back to Maintenant, and searches`() = runTest(dispatcher) {
        val trips = FakeTrips()
        val vm = viewModel(FakeLocation(granted = false), trips)
        val routes = mutableListOf<String>()
        val collector = launch { vm.effects.collect { (it as? ItineraryFormEffect.OpenResults)?.let { e -> routes += e.route } } }
        vm.onTravelTimeChange(com.bustramnantes.app.presentation.common.utils.DepartureTimeMode.ARRIVE_BY, kotlinx.datetime.LocalDateTime(2026, 11, 29, 18, 0))
        vm.onRecentTripSelected(RecentTrip(7, "Commerce", commerce.lat, commerce.lon, commerce.id, "12 Avenue Camus 44000 Nantes", 47.2, -1.57, null, 0))
        assertEquals("Commerce", vm.uiState.value.from?.label)
        assertEquals(com.bustramnantes.app.presentation.common.utils.DepartureTimeMode.NOW, vm.uiState.value.departureTimeMode)
        assertEquals(1, routes.size)
        assertTrue(routes.single().contains("toLabel=12%20Avenue%20Camus"))
        collector.cancel()
        vm.viewModelScope.cancel()
    }

    @Test
    fun `recent trip rule is pure`() {
        val stopEnd = ItineraryEndpoint.FromStop(commerce)
        val address = ItineraryEndpoint.FromAddress(AddressResult("Ma position", "", 47.2, -1.55))
        assertNull(recentTripOf(stopEnd, 0.0 to 0.0, address, 1.0 to 1.0, 0))
        assertNull(recentTripOf(ItineraryEndpoint.CurrentLocation, 0.0 to 0.0, stopEnd, 1.0 to 1.0, 0))
        assertEquals("Commerce", recentTripOf(stopEnd, 0.0 to 0.0, ItineraryEndpoint.FromStop(chanzy), 1.0 to 1.0, 0)?.fromLabel)
    }
}
