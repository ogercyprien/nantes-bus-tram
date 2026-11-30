package com.bustramnantes.app.presentation.common.map

import com.bustramnantes.app.domain.model.BoardingQuay
import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.model.TransportMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Where a bubble sits relative to the point it marks; its tail points back at the point. The value is
 * MapLibre's `icon-anchor` for that placement: a bubble [ABOVE] its point is anchored by its bottom
 * (the tail's tip, at the bottom centre of the icon), and so on.
 */
enum class BubbleSide(val iconAnchor: String) {
    ABOVE("bottom"),
    BELOW("top"),
    LEFT("right"),
    RIGHT("left"),
}

/** A line badge in a bubble: [color]/[textColor] as `#RRGGBB`, [mode] gives its shape (like `LineBadge`). */
data class BubbleBadge(val text: String, val color: String, val textColor: String, val mode: TransportMode)

/** One line of a bubble: badges, then a label ("vers Hôtel de Ville", or a stop name); either may be empty. */
data class BubbleRow(val badges: List<BubbleBadge>, val label: String? = null)

/**
 * A callout on a map pointing at an exact boarding point (a quay): a white rounded box with a tail,
 * an optional [title] in [titleColor] ("Montez ici"), then [rows]. Drawn by [MapBubbleIcons] as a
 * bitmap and placed by [MapBubbleLayers].
 *
 * Two sizes: the full bubble, and a compact one (from [compactTitle] and the rows' distinct badges, on
 * one line) at lower zooms, where full bubbles would pile up. [emphasised] bubbles are always full,
 * outlined in the selection colour and never hidden by a collision; the others give way, the lower
 * [priority] placed first (MapLibre `symbol-sort-key`). A dot marks [lat]/[lon] whatever the zoom.
 *
 * [key] identifies the bubble among those shown (its icon names, taps); [stopId] / [lineDirections]
 * say what a tap on it opens or focuses.
 */
data class MapBubble(
    val key: String,
    val lat: Double,
    val lon: Double,
    val side: BubbleSide,
    val rows: List<BubbleRow>,
    val title: String? = null,
    val compactTitle: String? = null,
    val titleColor: String = "#212121",
    val emphasised: Boolean = false,
    val priority: Int = 0,
    val stopId: String? = null,
    val lineDirections: Set<LineDirection> = emptySet(),
)

/** Pure helpers that turn boarding points into [MapBubble]s (placement, grouping). */
object MapBubbles {
    /** Other points closer than this push a bubble away (metres): the quays of one stop, a transfer's two quays. */
    const val NEIGHBOUR_METERS = 150.0

    /**
     * Direction rows a quay bubble shows; past them one more row sums up the rest ("+ n autres
     * directions"). Four keeps a busy quay (Pirmil, Haluchère) readable without a second look.
     */
    const val MAX_ROWS = 4

    /** Badges on a row (or a compact bubble) before a "+n". */
    const val MAX_BADGES = 6

    /**
     * Picks the side for a bubble whose point should move along ([dx] east, [dy] north): the dominant
     * axis, preferring above/below (bubbles are wider than tall, so a side placement needs a clear
     * lead: |dx| > 1.5 |dy|). No direction at all: above.
     */
    fun sideToward(dx: Double, dy: Double): BubbleSide = when {
        dx == 0.0 && dy == 0.0 -> BubbleSide.ABOVE
        abs(dx) > 1.5 * abs(dy) -> if (dx > 0) BubbleSide.RIGHT else BubbleSide.LEFT
        dy >= 0 -> BubbleSide.ABOVE
        else -> BubbleSide.BELOW
    }

    /**
     * The direction ([dx] east, [dy] north, unitless) pushing the bubble of point [i] away from its
     * neighbours among [points] (lat, lon): each other point within [NEIGHBOUR_METERS] pushes with a
     * weight falling linearly from 1 (same place) to 0 (at that distance), so the nearest ones lead.
     * Two quays facing each other across a street get bubbles on opposite pavements; the quays of a
     * big stop (Pirmil) spread out like a star. [bias] (a unit vector, weighted) is added - the itinerary
     * maps use it to keep a bubble off the ride's own line.
     */
    fun awayFromNeighbours(points: List<Pair<Double, Double>>, i: Int, bias: Pair<Double, Double> = 0.0 to 0.0): Pair<Double, Double> {
        val (lat, lon) = points[i]
        val k = cos(Math.toRadians(lat)) * METERS_PER_DEGREE
        var dx = bias.first
        var dy = bias.second
        for ((j, p) in points.withIndex()) {
            if (j == i) continue
            val ex = (lon - p.second) * k
            val ey = (lat - p.first) * METERS_PER_DEGREE
            val d = hypot(ex, ey)
            if (d >= NEIGHBOUR_METERS || d < 0.01) continue
            val w = 1 - d / NEIGHBOUR_METERS
            dx += ex / d * w
            dy += ey / d * w
        }
        return dx to dy
    }

    /**
     * The Plan tab's bubbles for an open stop's [quays] ([BoardingQuay], from the network): one per
     * quay, at its GTFS position, saying which lines board there and where they go. Lines going the
     * same way share a row ("[C4] [36] [38] vers Greneraie"); past [MAX_ROWS] rows the rest is counted.
     * Each bubble sits on the side away from the stop's other quays. Quays boarding one of [focus]
     * (the directions the sheet focuses) are [MapBubble.emphasised] and come first.
     */
    /**
     * The camera padding (left, top, right, bottom, px) that keeps every bubble of a stop on screen:
     * [base] (the search bar above, the sheet's peek below, a margin on the sides) plus, for each
     * side, the largest bubble drawn on that side ([sized]: side, width, height in px) and [marginPx].
     * A bubble above its quay needs room above the quays, one to the left room on the left, etc.
     */
    fun paddingFor(sized: List<Triple<BubbleSide, Int, Int>>, base: IntArray, marginPx: Int): IntArray {
        fun extent(side: BubbleSide, horizontal: Boolean) =
            sized.filter { it.first == side }.maxOfOrNull { if (horizontal) it.second else it.third }?.plus(marginPx) ?: 0
        return intArrayOf(
            base[0] + extent(BubbleSide.LEFT, horizontal = true),
            base[1] + extent(BubbleSide.ABOVE, horizontal = false),
            base[2] + extent(BubbleSide.RIGHT, horizontal = true),
            base[3] + extent(BubbleSide.BELOW, horizontal = false),
        )
    }

    fun forQuays(quays: List<BoardingQuay>, focus: Set<LineDirection>, stopId: String?): List<MapBubble> {
        val points = quays.map { it.lat to it.lon }
        return quays.mapIndexed { i, quay ->
            val (dx, dy) = awayFromNeighbours(points, i)
            val emphasised = quay.lines.any { it.lineDirection in focus }
            MapBubble(
                key = "q$i",
                lat = quay.lat,
                lon = quay.lon,
                side = sideToward(dx, dy),
                rows = quayRows(quay),
                emphasised = emphasised,
                priority = if (emphasised) 0 else i + 1,
                stopId = stopId,
                lineDirections = quay.lineDirections,
            )
        }
    }

    /**
     * A quay's rows: its lines grouped by where they go (in the quay's line order), each row
     * "badges vers direction"; past [MAX_ROWS] rows, one extra row counts the directions left.
     */
    fun quayRows(quay: BoardingQuay): List<BubbleRow> {
        val byDirection = LinkedHashMap<String, MutableList<BubbleBadge>>()
        for (line in quay.lines) {
            val badge = BubbleBadge(line.lineNumber, hex(line.lineColor, "#5C6BC0"), hex(line.lineTextColor, "#FFFFFF"), line.mode)
            val badges = byDirection.getOrPut(line.directionName) { ArrayList() }
            if (badges.none { it.text == badge.text }) badges += badge
        }
        val rows = byDirection.map { (name, badges) -> BubbleRow(badges, if (name.isBlank()) null else "vers $name") }
        if (rows.size <= MAX_ROWS) return rows
        val rest = rows.size - MAX_ROWS
        val more = if (rest == 1) "+ 1 autre direction" else "+ $rest autres directions"
        return rows.take(MAX_ROWS) + BubbleRow(emptyList(), more)
    }

    /** `"007A45"` or `"#007A45"` -> `"#007A45"`; blank/invalid -> [fallback]. */
    fun hex(raw: String, fallback: String): String {
        val h = raw.trim().removePrefix("#")
        return if (h.length == 6 && h.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) "#${h.uppercase()}" else fallback
    }

    private const val METERS_PER_DEGREE = 111_320.0
}
