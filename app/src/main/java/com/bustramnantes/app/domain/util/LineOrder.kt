package com.bustramnantes.app.domain.util

import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.transit.lines.LineStyle

/**
 * The order lines are listed in everywhere (badge strips, filters, pickers): trams first, then
 * Busway and Chronobus (the major lines, [LineStyle.isMajor], the same set the line map draws wider),
 * then the other buses by number, then the Navibus boats, the bacs, the trains, and the night lines
 * last ([LineStyle.isNight]). Within a group, by [lineNumberOrder] ("2" before "10", "C2" before
 * "C10"). A strip that doesn't fit then shows the trams before it starts moving.
 */
val LineDisplayOrder: Comparator<Line> =
    compareBy<Line> { lineGroup(it.shortName, it.mode) }.then { a, b -> lineNumberOrder.compare(a.shortName, b.shortName) }

/**
 * Rank of a line's group in [LineDisplayOrder], from its short name and mode, for callers holding
 * loose fields rather than a [Line] (a departure, a favourite).
 */
fun lineGroup(shortName: String, mode: TransportMode): Int = when {
    mode == TransportMode.TRAM -> 0
    mode == TransportMode.BUS && LineStyle.isNight(shortName) -> 7
    mode == TransportMode.BUS && LineStyle.isMajor(shortName) -> 1
    mode == TransportMode.BUS -> 2
    mode == TransportMode.FERRY -> 3
    mode == TransportMode.BAC -> 4
    mode == TransportMode.TRAIN -> 5
    else -> 6
}

/**
 * Natural order of short names: the letters before the first number, then that number by value,
 * then the whole name ("1" < "2" < "10" < "C1" < "C2" < "C10" < "E5" < "LCE"; "TER C4" < "TER C7").
 */
val lineNumberOrder: Comparator<String> = Comparator { a, b ->
    val ka = numberKey(a)
    val kb = numberKey(b)
    compareValuesBy(ka, kb, { it.first }, { it.second }).takeIf { it != 0 } ?: a.compareTo(b)
}

private val FIRST_NUMBER = Regex("\\d+")

/** (prefix before the first number, that number or [Long.MAX_VALUE] when there is none). */
private fun numberKey(shortName: String): Pair<String, Long> {
    val match = FIRST_NUMBER.find(shortName) ?: return shortName to Long.MAX_VALUE
    val number = match.value.take(18).toLong()
    return shortName.substring(0, match.range.first) to number
}
