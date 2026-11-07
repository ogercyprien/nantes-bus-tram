package com.bustramnantes.app.presentation.map

import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.model.StopQuay
import com.bustramnantes.transit.lines.LineMap
import com.bustramnantes.transit.lines.WebMercator
import kotlin.math.hypot

/**
 * Which of a stop's markers the user means, on a line map where one stop can have several: a
 * StopPlace whose quays are on lines drawn apart gets a marker per group (see the `lines/` README,
 * "A marker per direction"), and same-name StopPlaces merged into one
 * [com.bustramnantes.app.domain.model.Stop] keep a marker each. Two kinds of split StopPlace:
 * - **by direction**: Toutes Joies, C8 one way on each street (26 on one of them);
 * - **by line**: Facultés from z14, the tram 2 on one side, 75 and the night buses on the other.
 *
 * Every marker of such a stop opens the same, whole stop; the ring goes on the marker that was tapped
 * (the nearest to the finger, not the first one listed), and on a stop split by direction the sheet
 * focuses the directions boarding on that side ([directionsAt]).
 */
object StopMarkerPick {

    /** The marker of one of [stopIds] nearest ([x], [y]) (Web Mercator), or null when none of them has one. */
    fun nearest(markers: List<LineMap.StopMarker>, stopIds: Set<String>, x: Double, y: Double): LineMap.StopMarker? =
        markers.filter { it.stopId in stopIds }.minByOrNull { hypot(it.x - x, it.y - y) }

    /**
     * The line directions boarding at [marker] when its StopPlace is split by direction in [markers]
     * (a line boards at two of its markers: Toutes Joies), else empty - one marker, or a split by
     * line (Facultés), where a side is a set of lines, not a direction: the whole stop, no focus.
     * Each of the StopPlace's [quays] belongs to its nearest marker: the builder puts a group's marker
     * on the line next to that group's quays, so the other group's marker is farther away.
     */
    fun directionsAt(marker: LineMap.StopMarker, markers: List<LineMap.StopMarker>, quays: List<StopQuay>): Set<LineDirection> {
        val own = markers.filter { it.stopId == marker.stopId }
        if (own.size < 2) return emptySet()
        val bySide = HashMap<LineMap.StopMarker, MutableSet<LineDirection>>()
        for (quay in quays) {
            if (quay.boarding.isEmpty()) continue
            val qx = WebMercator.x(quay.lon)
            val qy = WebMercator.y(quay.lat)
            bySide.getOrPut(own.minBy { hypot(it.x - qx, it.y - qy) }) { HashSet() } += quay.boarding
        }
        val linesBySide = bySide.values.map { side -> side.mapTo(HashSet()) { it.lineId } }
        val splitByDirection = linesBySide.flatten().size > linesBySide.flatten().toSet().size
        return if (splitByDirection) bySide[marker].orEmpty() else emptySet()
    }
}
