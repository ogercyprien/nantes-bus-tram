package com.bustramnantes.app.presentation.stop

import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.domain.util.StopDisruptions

/**
 * The subtitle of a stop split by direction, opened from one of its sides on the map: "Côté
 * Perray, Jules Verne" (the directions boarding there), up to three names, beyond that the first two
 * and "et 2 autres". `null` without names.
 */
fun focusSubtitle(names: List<String>): String? {
    val distinct = names.filter { it.isNotBlank() }.distinct()
    return when {
        distinct.isEmpty() -> null
        distinct.size <= 3 -> "Côté " + distinct.joinToString(", ")
        else -> "Côté ${distinct[0]}, ${distinct[1]} et ${distinct.size - 2} autres"
    }
}

/**
 * Whether one of [favorites] follows [group]'s row: a whole-stop favourite covers every row, a line
 * favourite its line's rows, a line + direction favourite its own row.
 */
fun isCoveredByFavorite(group: DepartureGroup, favorites: List<Favorite>): Boolean = favorites.any { favorite ->
    when (favorite.type) {
        FavoriteType.STOP -> true
        FavoriteType.STOP_LINE -> favorite.lineId == group.lineId
        FavoriteType.STOP_LINE_DIRECTION -> favorite.lineId == group.lineId && favorite.direction == group.direction.code
    }
}

/**
 * The stop sheet's one disruption line: the most relevant notice ("À cet arrêt" first) and how many
 * others ("et 2 autres"), or `null` without any.
 */
data class DisruptionLine(val first: Disruption, val all: List<Disruption>) {
    /** "et 1 autre" / "et 2 autres", or null for a single notice. */
    val othersText: String?
        get() = when (val others = all.size - 1) {
            0 -> null
            1 -> "et 1 autre"
            else -> "et $others autres"
        }
}

/** See [DisruptionLine]. */
fun disruptionLine(disruptions: StopDisruptions): DisruptionLine? {
    val all = (disruptions.atStop + disruptions.onLines).distinctBy { it.id }
    return all.firstOrNull()?.let { DisruptionLine(it, all) }
}
