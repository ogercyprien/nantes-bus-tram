package com.bustramnantes.app.domain.repository

import com.bustramnantes.app.domain.model.DataResult
import com.bustramnantes.app.domain.model.Stop
import com.bustramnantes.app.domain.model.BoardingQuay
import com.bustramnantes.app.domain.model.StopQuay
import kotlinx.coroutines.flow.Flow

/**
 * The rider-facing stops of the static network in use (GTFS StopPlaces, same-name neighbours merged),
 * read from the bundled or downloaded network: offline from the first launch. Stop search never hits
 * the network directly.
 */
interface StopRepository {

    /** Reactive view of the full local stop cache, e.g. to feed the Map screen's GeoJSON source. */
    fun observeStops(): Flow<List<Stop>>

    /**
     * Fuzzy/prefix match on stop names against the local cache. When
     * [userLat]/[userLon] are supplied and within ~50 km of Nantes, results are proximity-sorted;
     * otherwise alphabetical. Favorites are surfaced first by the caller (presentation layer),
     * not by this method.
     */
    suspend fun searchStops(query: String, userLat: Double? = null, userLon: Double? = null): List<Stop>

    suspend fun getStopById(id: String): Stop?

    /** The quays of one GTFS StopPlace (not the whole merged stop) and what boards at each. */
    suspend fun getStopPlaceQuays(stopPlaceId: String): List<StopQuay>

    /**
     * Where each line direction boards at a stop (any member id of a merged stop): its quays at their
     * GTFS positions, each with the line directions boarding there - the Plan tab's quay bubbles.
     */
    suspend fun getBoardingQuays(stopId: String): List<BoardingQuay>

    /**
     * The [limit] stops physically closest to `(lat, lon)`, nearest first, from the installed network.
     * Always distance-sorted (unlike [searchStops], which only proximity-sorts within ~50 km of
     * Nantes) - it backs the "À proximité" tab, whose whole purpose is "the stops closest to me".
     */
    suspend fun getNearbyStops(lat: Double, lon: Double, limit: Int): List<Stop>

    /** The ordered stops of a line's direction (its main route), for the line sheet. */
    suspend fun getLineStops(lineId: String, directionCode: String): List<Stop> = emptyList()

    /** Checks for a newer GTFS publication and installs it (one network for stops and lines). */
    suspend fun refreshStops(): DataResult<Unit>

    /** Forgets the downloaded network, back to the bundled seed (used together with [refreshStops] by "Effacer"). */
    suspend fun clearStopsCache()

    /** Epoch ms the installed network was written, or `null` when running on the seed. */
    suspend fun getStopsCacheTimestamp(): Long?
}
