package com.bustramnantes.app.presentation.search

import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.RecentSearch
import com.bustramnantes.app.domain.util.LineDisplayOrder
import com.bustramnantes.app.domain.model.RecentSearchType
import com.bustramnantes.app.domain.usecase.search.StopSearchResult
import com.bustramnantes.app.domain.util.fold
import com.bustramnantes.app.domain.util.matchesSearch
import com.bustramnantes.app.domain.util.normalizeForMatch
import com.bustramnantes.app.domain.util.searchNeedles
import com.bustramnantes.app.domain.util.searchText

/** The result scope chips shown while typing: "Tout" · "Arrêts" · "Adresses". */
enum class SearchScope(val label: String) {
    ALL("Tout"),
    STOPS("Arrêts"),
    ADDRESSES("Adresses"),
    LINES("Lignes"),
}

/** Lines shown under "Tout" (all of them under "Lignes"). */
const val LINES_UNDER_ALL = 4

/**
 * The lines matching [query]: a short name equal to it or starting with it first ("c" → C1…C9,
 * "26" → 26), then (from three characters) the long names containing it as the search compares
 * names ([searchNeedles]: "st blaise" finds 112 "St Blaise - Savarières"), each part in
 * [LineDisplayOrder] (trams first). Accents and case ignored. Empty for a blank query.
 */
fun searchLines(lines: List<Line>, query: String): List<Line> {
    val q = normalizeForMatch(query)
    val needles = searchNeedles(query)
    if (q.isEmpty() || needles.isEmpty()) return emptyList()
    val byName = lines.filter { normalizeForMatch(it.shortName).startsWith(q) }.sortedWith(
        compareBy<Line> { normalizeForMatch(it.shortName) != q }.then(LineDisplayOrder),
    )
    // A letter or two would match half the long names ("c" in "François"): from three characters.
    val byLongName = if (q.length < 3) {
        emptyList()
    } else {
        lines.filter { it !in byName && matchesSearch(searchText(it.longName), needles) }.sortedWith(LineDisplayOrder)
    }
    return byName + byLongName
}

/** Addresses shown under "Tout" (all of them under "Adresses"). */
const val ADDRESSES_UNDER_ALL = 5

/** Recent searches shown on an empty field. */
const val MAX_RECENTS = 5

/** Characters typed before addresses are searched (Géoplateforme). */
const val ADDRESS_MIN_CHARS = 3

/**
 * A recent search on the empty field: a stop's [stop] row (for its badges and favourite flag), or
 * `null` for an address.
 */
data class RecentEntry(
    val recent: RecentSearch,
    val stop: StopSearchResult?,
)

/**
 * The "Récents" section of the empty field: the recent searches that are not a favourite stop
 * (those are already in "Favoris"), de-duplicated by resolved stop (two member ids of a merged stop
 * are one stop) and by address label, a stop that no longer resolves dropped, at most [max].
 * [entries] come newest first.
 */
fun recentsNotFavorite(entries: List<RecentEntry>, favoriteStopIds: Set<String>, max: Int = MAX_RECENTS): List<RecentEntry> =
    entries
        .filter { entry ->
            when (entry.recent.type) {
                RecentSearchType.STOP -> entry.stop != null && entry.stop.stop.id !in favoriteStopIds
                RecentSearchType.ADDRESS -> entry.recent.lat != null && entry.recent.lon != null
            }
        }
        .distinctBy { entry -> entry.stop?.stop?.id?.let { "stop:$it" } ?: "address:${normalizeForMatch(entry.recent.query)}" }
        .take(max)

/**
 * The parts of [name] to draw in bold for [query]: every occurrence of the query, compared as the
 * search compares names ([searchNeedles]: accents, case, word breaks and abbreviations), mapped back
 * to [name]'s own characters - "commer" marks "Commer" in "Commerce", "hotel" marks "Hôtel",
 * "saint jean" marks "St-Jean". Empty for a blank query or no occurrence. Ranges are inclusive, in
 * order, never overlapping.
 */
fun highlightRanges(name: String, query: String): List<IntRange> {
    val folded = fold(name)
    val needle = searchNeedles(query).firstOrNull { folded.text.contains(it) } ?: return emptyList()
    val ranges = mutableListOf<IntRange>()
    var from = 0
    while (true) {
        val at = folded.text.indexOf(needle, from)
        if (at < 0) break
        ranges += folded.origin[at]..folded.origin[at + needle.length - 1]
        from = at + needle.length
    }
    return ranges
}

/**
 * An address result on two lines: the street, then the postcode and city. Géoplateforme labels end
 * with "<postcode> <city>" ("12 Avenue Camus 44000 Nantes"): that tail becomes the second line.
 * Without a postcode, a trailing [city] is moved instead; with neither, the label stays whole over
 * [city].
 */
fun splitAddressLabel(label: String, city: String): Pair<String, String> {
    val trimmed = label.trim()
    POSTCODE_TAIL.find(trimmed)?.let { match ->
        val street = trimmed.substring(0, match.range.first).trim().trimEnd(',')
        if (street.isNotEmpty()) return street to match.value.trim()
    }
    if (city.isNotBlank() && trimmed.length > city.length &&
        normalizeForMatch(trimmed).endsWith(" " + normalizeForMatch(city))
    ) {
        val street = trimmed.dropLast(city.length).trim().trimEnd(',')
        if (!street.all { it.isDigit() }) return street to city
    }
    return trimmed to city
}


/** " 44000 Nantes" / " 44400 Rezé" at the end of a label. */
private val POSTCODE_TAIL = "\\s\\d{5}\\s+\\S.*$".toRegex()
