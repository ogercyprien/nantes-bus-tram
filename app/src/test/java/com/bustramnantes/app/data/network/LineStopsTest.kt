package com.bustramnantes.app.data.network

import com.bustramnantes.transit.NetworkFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** [NetworkIndex.lineStops] on the seed network: the line sheet's stops, in order. */
class LineStopsTest {
    private val index = NetworkIndex(File("src/main/assets/seed/network.bin").inputStream().use(NetworkFormat::read))

    @Test
    fun `tram 1 runs from one terminus to the other and every stop serves it`() {
        val line = index.line("1")!!
        val there = index.lineStops(line.id, "0")
        val back = index.lineStops(line.id, "1")
        assertTrue("${there.size} stops", there.size > 20)
        assertTrue(there.all { "1" in it.linkedLines })
        // The two directions run between the same termini, the other way round.
        assertEquals(there.first().name, back.last().name)
        assertEquals(there.last().name, back.first().name)
        // No stop twice in a row.
        assertTrue(there.zipWithNext().none { (a, b) -> a.id == b.id })
    }

    @Test
    fun `unknown line or direction gives nothing`() {
        assertEquals(emptyList<Any>(), index.lineStops("FR_NAOLIB:Line:nope", "0"))
        assertEquals(emptyList<Any>(), index.lineStops(index.line("1")!!.id, "x"))
    }
}
