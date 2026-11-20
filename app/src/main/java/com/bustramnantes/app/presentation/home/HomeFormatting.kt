package com.bustramnantes.app.presentation.home

import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.util.walkMinutes
import com.bustramnantes.app.presentation.common.utils.NANTES_TIME_ZONE
import kotlin.math.roundToInt
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The header of Accueil's favourites, saying once what the cards are based on (the per-card
 * "Mis à jour à …" lines are gone):
 * - every card in error: "Favoris · hors connexion";
 * - some card has a real-time departure: "Favoris · temps réel à HH:mm", the newest update of
 *   the cards;
 * - otherwise: "Favoris · horaires théoriques".
 */
fun favoritesHeader(cards: List<FavoriteCardUiState>, zone: TimeZone = NANTES_TIME_ZONE): String {
    if (cards.isNotEmpty() && cards.all { it.isError }) return "Favoris · hors connexion"
    val live = cards.filter { !it.isError && it.hasRealtime }
    val updated = live.mapNotNull { it.lastUpdated }.maxOrNull()
    if (live.isEmpty() || updated == null) return "Favoris · horaires théoriques"
    val local = updated.toLocalDateTime(zone)
    return "Favoris · temps réel à ${local.hour.pad2()}:${local.minute.pad2()}"
}

/** "240 m" below 1 km, "1,2 km" above (French decimal comma). */
fun formatDistance(distanceMeters: Int): String =
    if (distanceMeters < 1000) {
        "$distanceMeters m"
    } else {
        val tenths = (distanceMeters / 100.0).roundToInt()
        "${tenths / 10},${tenths % 10} km"
    }

/** "240 m · 4 min à pied" under a nearby stop's name. */
fun nearbySubtitle(distanceMeters: Int): String =
    "${formatDistance(distanceMeters)} · ${walkMinutes(distanceMeters)} min à pied"

/** "1 perturbation sur vos lignes" / "2 perturbations sur vos lignes". */
fun disruptionBannerText(count: Int): String =
    if (count == 1) "1 perturbation sur vos lignes" else "$count perturbations sur vos lignes"

/** After a card's disruption title: "et 2 autres" / "et 1 autre", or `null` with one notice. */
fun otherDisruptionsText(disruptions: List<Disruption>): String? = when (val others = disruptions.size - 1) {
    in Int.MIN_VALUE..0 -> null
    1 -> "et 1 autre"
    else -> "et $others autres"
}

/**
 * Under the stop name of a favourite in edit mode: "vers Gare Sud" (a direction), "Ligne C1, deux
 * directions" (a line), "Toutes les lignes" (the whole stop).
 */
fun favoriteScopeText(favorite: Favorite): String = when (favorite.type) {
    FavoriteType.STOP -> "Toutes les lignes"
    FavoriteType.STOP_LINE -> "Ligne ${favorite.lineShortName.orEmpty()}, deux directions"
    FavoriteType.STOP_LINE_DIRECTION ->
        (favorite.directionName ?: favorite.direction)?.let { "vers $it" } ?: "Ligne ${favorite.lineShortName.orEmpty()}"
}

/** How many line + direction rows a whole-stop favourite shows before "+ n autres directions". */
const val STOP_CARD_MAX_ROWS = 4

/** "+ 1 autre direction" / "+ 3 autres directions". */
fun otherDirectionsText(hidden: Int): String =
    if (hidden == 1) "+ 1 autre direction" else "+ $hidden autres directions"

private fun Int.pad2() = toString().padStart(2, '0')
