package com.bustramnantes.app.presentation.map

import com.bustramnantes.app.data.network.NetworkIndex
import com.bustramnantes.transit.NetworkFormat
import com.bustramnantes.transit.lines.LineMapFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Taps on stops with several markers, on the seed network and its line map. */
class StopMarkerPickTest {
    private val index = NetworkIndex(File("src/main/assets/seed/network.bin").inputStream().use(NetworkFormat::read))
    private val maps = File("src/main/assets/seed/line_map.bin").inputStream().use(LineMapFormat::read)

    private fun stopPlaceIds(name: String) =
        index.network.stopPlaces.filter { it.name == name }.map { it.id }

    @Test
    fun `each side of Toutes Joies stands for its own directions`() {
        val markers = maps.layoutFor(15.0).stops
        val id = stopPlaceIds("Toutes Joies").single { sp -> markers.count { it.stopId == sp } >= 2 }
        val own = markers.filter { it.stopId == id }
        val quays = index.stopPlaceQuays(id)
        val sides = own.map { StopMarkerPick.directionsAt(it, markers, quays) }
        sides.forEach { assertTrue(it.isNotEmpty()) }
        // No direction on two sides, and every direction boarding there on one of them.
        assertEquals(sides.sumOf { it.size }, sides.flatten().toSet().size)
        assertEquals(quays.flatMap { it.boarding }.toSet(), sides.flatten().toSet())
        // C8 boards on both sides, one direction each.
        val c8 = index.line("C8")!!.id
        assertEquals(own.size, sides.count { side -> side.any { it.lineId == c8 } })
        // A tap lands on the marker under the finger, not on the first one listed.
        for (m in own) assertSame(m, StopMarkerPick.nearest(markers, setOf(id), m.x + 1, m.y - 1))
    }

    @Test
    fun `Facultes is split by line, the whole stop opens from either marker`() {
        val markers = maps.layoutFor(15.0).stops
        val id = stopPlaceIds("Facultés").single()
        val own = markers.filter { it.stopId == id }
        assertEquals(2, own.size)
        val quays = index.stopPlaceQuays(id)
        for (m in own) {
            assertSame(m, StopMarkerPick.nearest(markers, setOf(id), m.x - 1, m.y + 1))
            assertEquals(emptySet<Any>(), StopMarkerPick.directionsAt(m, markers, quays))
        }
    }
}
