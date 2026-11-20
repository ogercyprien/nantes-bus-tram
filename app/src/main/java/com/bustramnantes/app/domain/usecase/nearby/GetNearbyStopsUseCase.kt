package com.bustramnantes.app.domain.usecase.nearby

import com.bustramnantes.app.domain.repository.FavoriteRepository
import com.bustramnantes.app.domain.repository.LineRepository
import com.bustramnantes.app.domain.repository.StopRepository
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.domain.usecase.search.toStopSearchResult
import com.bustramnantes.transit.haversineMeters
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import kotlin.math.roundToInt

/** A stop near the user: the search row shape plus its crow-fly distance. */
data class NearbyStop(
    val result: StopSearchResult,
    /** Crow-fly distance from the user's position, metres. */
    val distanceMeters: Int,
)

/**
 * Backs Accueil's "À proximité" section: the [limit] stops closest to `(lat, lon)`, each joined
 * with its [com.bustramnantes.app.domain.model.Line] badges and a favorite flag (the
 * [StopSearchResult] shape the search screen renders, via [toStopSearchResult]) and its distance.
 *
 * Distance ordering comes from [StopRepository.getNearbyStops]; everything is local (the bundled or
 * downloaded network), so this works offline.
 */
class GetNearbyStopsUseCase @Inject constructor(
    private val stopRepository: StopRepository,
    private val lineRepository: LineRepository,
    private val favoriteRepository: FavoriteRepository,
) {

    suspend operator fun invoke(lat: Double, lon: Double, limit: Int = DEFAULT_LIMIT): List<NearbyStop> {
        val linesByShortName = lineRepository.observeLines().first().associateBy { it.shortName }
        val favoriteStopIds = favoriteRepository.observeFavorites().first()
            .mapTo(mutableSetOf()) { it.stopId }

        return stopRepository.getNearbyStops(lat, lon, limit).map { stop ->
            NearbyStop(
                result = stop.toStopSearchResult(linesByShortName, isFavorite = stop.memberIds.any { it in favoriteStopIds }),
                distanceMeters = haversineMeters(lat, lon, stop.lat, stop.lon).roundToInt(),
            )
        }
    }

    companion object {
        /** Accueil shows the three nearest; the search screen's empty state lists more. */
        const val DEFAULT_LIMIT = 3
    }
}
