package com.bustramnantes.app.presentation.common.map

import com.bustramnantes.app.domain.model.BoardingQuay
import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.model.QuayLine
import com.bustramnantes.app.domain.model.TransportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapBubblesTest {
    private fun line(n: String, dir: String, name: String, mode: TransportMode = TransportMode.BUS) =
        QuayLine("FR_NAOLIB:Line:$n", n, "e2001a", "ffffff", mode, dir, name)

    private fun quay(lat: Double, lon: Double, vararg lines: QuayLine) = BoardingQuay("sp", lat, lon, lines.toList())

    @Test
    fun `sides follow the dominant direction, above or below unless clearly sideways`() {
        assertEquals(BubbleSide.ABOVE, MapBubbles.sideToward(0.0, 0.0))
        assertEquals(BubbleSide.ABOVE, MapBubbles.sideToward(1.0, 1.0))
        assertEquals(BubbleSide.BELOW, MapBubbles.sideToward(-1.0, -1.2))
        assertEquals(BubbleSide.RIGHT, MapBubbles.sideToward(2.0, 1.0))
        assertEquals(BubbleSide.LEFT, MapBubbles.sideToward(-2.0, 0.5))
    }

    @Test
    fun `facing quays get bubbles on opposite pavements, a lone quay above`() {
        // Two quays 20 m apart north-south (Talensac-like), and one far away.
        val north = quay(47.2002, -1.55, line("C2", "0", "Le Cardo"))
        val south = quay(47.2000, -1.55, line("C2", "1", "Gare Sud"))
        val bubbles = MapBubbles.forQuays(listOf(north, south), emptySet(), "stop")
        assertEquals(listOf(BubbleSide.ABOVE, BubbleSide.BELOW), bubbles.map { it.side })
        assertEquals(BubbleSide.ABOVE, MapBubbles.forQuays(listOf(north), emptySet(), null).single().side)
        // Exact positions, the quay's own.
        assertEquals(47.2002, bubbles[0].lat, 0.0)
        // East-west neighbours: side by side.
        val east = quay(47.2, -1.5497, line("26", "0", "Jonelière"))
        val west = quay(47.2, -1.5500, line("26", "1", "Hôtel de Région"))
        assertEquals(listOf(BubbleSide.RIGHT, BubbleSide.LEFT), MapBubbles.forQuays(listOf(east, west), emptySet(), null).map { it.side })
    }

    @Test
    fun `lines going the same way share a row, too many directions are counted`() {
        val pirmil = quay(
            47.19, -1.54,
            line("C4", "1", "Greneraie"), line("36", "0", "Greneraie"), line("38", "0", "Greneraie"),
            line("3B", "0", "Marcel Paul", TransportMode.TRAM),
        )
        val rows = MapBubbles.quayRows(pirmil)
        assertEquals(listOf("vers Greneraie", "vers Marcel Paul"), rows.map { it.label })
        assertEquals(listOf("C4", "36", "38"), rows[0].badges.map { it.text })
        assertEquals("#E2001A", rows[0].badges[0].color)
        assertEquals(TransportMode.TRAM, rows[1].badges.single().mode)

        val four = quay(47.19, -1.54, *(1..4).map { line("$it", "0", "Dest $it") }.toTypedArray())
        assertEquals((1..4).map { "vers Dest $it" }, MapBubbles.quayRows(four).map { it.label })

        val five = quay(47.19, -1.54, *(1..5).map { line("$it", "0", "Dest $it") }.toTypedArray())
        val fiveRows = MapBubbles.quayRows(five)
        assertEquals(MapBubbles.MAX_ROWS + 1, fiveRows.size)
        assertEquals("vers Dest 4", fiveRows[MapBubbles.MAX_ROWS - 1].label)
        assertEquals("+ 1 autre direction", fiveRows.last().label)

        val busy = quay(47.19, -1.54, *(1..7).map { line("$it", "0", "Dest $it") }.toTypedArray())
        assertEquals("+ 3 autres directions", MapBubbles.quayRows(busy).last().label)
    }

    @Test
    fun `the sheet's focus emphasises the quays boarding it and puts them first`() {
        val a = quay(47.2002, -1.55, line("C2", "0", "Le Cardo"))
        val b = quay(47.2000, -1.55, line("C2", "1", "Gare Sud"), line("12", "0", "Jules Verne"))
        val focus = setOf(LineDirection("FR_NAOLIB:Line:12", "0"))
        val bubbles = MapBubbles.forQuays(listOf(a, b), focus, "stop")
        assertFalse(bubbles[0].emphasised)
        assertTrue(bubbles[1].emphasised)
        assertEquals(0, bubbles[1].priority)
        assertTrue(bubbles[0].priority > 0)
        assertEquals(b.lineDirections, bubbles[1].lineDirections)
        assertNotEquals(bubbles[0].key, bubbles[1].key)
        assertEquals("stop", bubbles[1].stopId)
    }

    @Test
    fun `a tapped compact bubble focuses its quay, and a focused bubble is drawn full`() {
        val a = quay(47.2002, -1.55, line("C2", "0", "Le Cardo"))
        val b = quay(47.2000, -1.55, line("C2", "1", "Gare Sud"), line("12", "0", "Jules Verne"))
        // MapScreen's tap on a bubble selects the stop again with that bubble's own directions.
        val tapped = MapBubbles.forQuays(listOf(a, b), emptySet(), "stop")[1]
        val after = MapBubbles.forQuays(listOf(a, b), tapped.lineDirections, "stop")
        // Emphasised bubbles go to the layer that always draws the full icon.
        assertTrue(after[1].emphasised)
        assertFalse(after[0].emphasised)
    }

    @Test
    fun `the camera keeps room for the bubbles on each side`() {
        val base = intArrayOf(10, 100, 10, 400)
        val sized = listOf(
            Triple(BubbleSide.ABOVE, 200, 80),
            Triple(BubbleSide.ABOVE, 150, 120),
            Triple(BubbleSide.LEFT, 180, 60),
        )
        assertEquals(listOf(10 + 180 + 16, 100 + 120 + 16, 10, 400), MapBubbles.paddingFor(sized, base, 16).toList())
        assertEquals(base.toList(), MapBubbles.paddingFor(emptyList(), base, 16).toList())
    }
}
