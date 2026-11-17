package com.bustramnantes.app.domain.util

import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** Covers [LineDisplayOrder]: trams, Busway and Chronobus, buses by number, boats, bacs, trains, night lines. */
class LineOrderTest {

    private fun line(shortName: String, mode: TransportMode = TransportMode.BUS) =
        Line(id = Line.idFor(shortName), shortName = shortName, longName = shortName, color = "000000", textColor = "FFFFFF", mode = mode)

    @Test
    fun `mixed list is ordered by group then number`() {
        val lines = listOf(
            line("NC"),
            line("TER C4", TransportMode.TRAIN),
            line("26"),
            line("C10"),
            line("N1", TransportMode.FERRY),
            line("3", TransportMode.TRAM),
            line("B1", TransportMode.BAC),
            line("C2"),
            line("4"),
            line("10"),
            line("1", TransportMode.TRAM),
            line("LCE"),
            line("5"),
            line("C1"),
            line("2", TransportMode.TRAM),
            line("NA"),
            line("TER C7", TransportMode.TRAIN),
            line("E5"),
        )
        assertEquals(
            listOf(
                "1", "2", "3", // trams
                "4", "5", "C1", "C2", "C10", // Busway, then Chronobus
                "10", "26", "E5", "LCE", // other buses, numbers first
                "N1", // Navibus
                "B1", // bac
                "TER C4", "TER C7", // trains
                "NA", "NC", // night lines
            ),
            lines.sortedWith(LineDisplayOrder).map { it.shortName },
        )
    }

    @Test
    fun `numbers compare by value, not as text`() {
        assertEquals(listOf("2", "9", "10", "100"), listOf("100", "10", "9", "2").sortedWith(lineNumberOrder))
        assertEquals(listOf("C2", "C9", "C20"), listOf("C20", "C9", "C2").sortedWith(lineNumberOrder))
    }

    @Test
    fun `a Navibus boat named N1 is not a night line`() {
        assertEquals(3, lineGroup("N1", TransportMode.FERRY))
        assertEquals(7, lineGroup("NS", TransportMode.BUS))
    }
}
