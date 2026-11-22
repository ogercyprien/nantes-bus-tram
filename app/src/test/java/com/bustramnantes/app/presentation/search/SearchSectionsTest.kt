package com.bustramnantes.app.presentation.search

import com.bustramnantes.app.domain.model.AddressResult
import com.bustramnantes.app.domain.model.RecentSearch
import com.bustramnantes.app.domain.model.RecentSearchType
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sections of the search screen: recents against favourites, scopes, "no result". */
class SearchSectionsTest {

    private var nextId = 1L

    private fun stopEntry(stopId: String?, name: String = stopId ?: "?") = RecentEntry(
        RecentSearch(nextId++, name, RecentSearchType.STOP, stopId, null, null, 0),
        stopId?.let { StopSearchResult(Stop(it, name, 0.0, 0.0, emptyList(), false), emptyList(), isFavorite = false) },
    )

    private fun addressEntry(label: String, lat: Double? = 47.2, lon: Double? = -1.55) =
        RecentEntry(RecentSearch(nextId++, label, RecentSearchType.ADDRESS, null, lat, lon, 0), null)

    @Test
    fun `recent favourite stops are left to the Favoris section`() {
        val entries = listOf(stopEntry("A"), stopEntry("FAV"), addressEntry("12 Avenue Camus 44000 Nantes"))
        assertEquals(listOf("A", "12 Avenue Camus 44000 Nantes"), recentsNotFavorite(entries, setOf("FAV")).map { it.recent.query })
    }

    @Test
    fun `a stop searched twice (or through two member ids) shows once, newest first`() {
        val newest = stopEntry("A", "Commerce")
        val older = stopEntry("A", "Commerce (ancien)")
        assertEquals(listOf(newest), recentsNotFavorite(listOf(newest, older, addressEntry("x"), addressEntry("X")), emptySet()).take(1))
        assertEquals(2, recentsNotFavorite(listOf(newest, older, addressEntry("Rue X"), addressEntry("rue x")), emptySet()).size)
    }

    @Test
    fun `stops that no longer resolve and addresses without position are dropped, at most five kept`() {
        val entries = listOf(stopEntry(null, "Disparu"), addressEntry("Sans position", lat = null)) +
            (1..8).map { stopEntry("S$it") }
        val kept = recentsNotFavorite(entries, emptySet())
        assertEquals(MAX_RECENTS, kept.size)
        assertEquals("S1", kept.first().recent.query)
    }

    private val commerce = StopSearchResult(Stop("C", "Commerce", 0.0, 0.0, emptyList(), false), emptyList(), false)
    private val addresses = (1..7).map { AddressResult("$it Rue du Commerce 44000 Nantes", "Nantes", 47.2, -1.55) }

    @Test
    fun `Tout shows the stops and five addresses, Adresses all of them, Arrets none`() {
        val state = SearchUiState(query = "commerce", stopResults = listOf(commerce), addressResults = addresses)
        assertEquals(1, state.visibleStops.size)
        assertEquals(ADDRESSES_UNDER_ALL, state.visibleAddresses.size)
        assertEquals(7, state.copy(scope = SearchScope.ADDRESSES).visibleAddresses.size)
        assertEquals(0, state.copy(scope = SearchScope.ADDRESSES).visibleStops.size)
        assertEquals(0, state.copy(scope = SearchScope.STOPS).visibleAddresses.size)
        assertFalse(state.copy(scope = SearchScope.STOPS).showsAddressSection)
    }

    @Test
    fun `no result only once nothing is loading, and an address failure is not no result`() {
        val empty = SearchUiState(query = "zzz")
        assertTrue(empty.hasNoResult)
        assertFalse(empty.copy(isAddressSearching = true).hasNoResult)
        assertFalse(empty.copy(addressError = true).hasNoResult)
        assertTrue(empty.copy(addressError = true).showsAddressSection)
        assertFalse(SearchUiState(query = "").hasNoResult)
        // Under three characters no address is searched: the section stays hidden.
        assertFalse(SearchUiState(query = "co", addressError = true).showsAddressSection)
    }
}
