package com.bustramnantes.app.data.network

import com.bustramnantes.app.domain.model.BoardingQuay
import com.bustramnantes.app.domain.model.LineDirection
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.transit.NetworkFormat
import com.bustramnantes.transit.haversineMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * [NetworkIndex.boardingQuays] on the seed network: the quays where each line direction boards, at
 * the stops the riders named (Rond-Point de Rennes, Bretéché, Talensac, Pirmil).
 */
class BoardingQuaysTest {
    private val index = NetworkIndex(File("src/main/assets/seed/network.bin").inputStream().use(NetworkFormat::read))

    private fun quaysAt(name: String): List<BoardingQuay> = index.boardingQuays(index.stops.single { it.name == name }.id)

    /** The quays boarding [line] in [direction] at [quays]. */
    private fun boarding(quays: List<BoardingQuay>, line: String, direction: String): List<BoardingQuay> {
        val id = index.line(line)!!.id
        return quays.filter { LineDirection(id, direction) in it.lineDirections }
    }

    private fun distance(a: BoardingQuay, b: BoardingQuay) = haversineMeters(a.lat, a.lon, b.lat, b.lon)

    @Test
    fun `Rond-Point de Rennes - the 26 and the C2 board at different quays`() {
        val quays = quaysAt("Rond-Point de Rennes")
        for (dir in listOf("0", "1")) {
            val c2 = boarding(quays, "C2", dir).single()
            val l26 = boarding(quays, "26", dir).single()
            assertNotEquals(c2, l26)
            assertTrue("C2/26 $dir: ${distance(c2, l26)} m", distance(c2, l26) > 20)
        }
    }

    @Test
    fun `Breteche - the two C6 directions board far apart`() {
        val quays = quaysAt("Bretéché")
        // Every quay of one direction far from every quay of the other: a publication can add a
        // temporary quay for a day (2026-11-30's had a third C6 one, on 2026-12-01 only).
        val there = boarding(quays, "C6", "0")
        val back = boarding(quays, "C6", "1")
        assertTrue(there.isNotEmpty() && back.isNotEmpty())
        for (a in there) for (b in back) {
            assertNotEquals(a, b)
            assertTrue("${distance(a, b)} m", distance(a, b) > 50)
        }
    }

    @Test
    fun `Talensac - facing quays, each direction on its own pavement`() {
        val quays = quaysAt("Talensac")
        assertEquals(2, quays.size)
        for (line in listOf("C2", "12", "23")) assertNotEquals(boarding(quays, line, "0").single(), boarding(quays, line, "1").single())
        // The bubble says where it goes: the direction's name, as in the Stop Detail block.
        val c2 = index.line("C2")!!
        val there = boarding(quays, "C2", "0").single().lines.single { it.lineId == c2.id }
        assertEquals(c2.directions.single { it.code == "0" }.name, there.directionName)
        assertEquals(c2.color, there.lineColor)
    }

    @Test
    fun `Pirmil - trams and buses spread over many quays`() {
        val quays = quaysAt("Pirmil")
        assertTrue(quays.size >= 5)
        assertNotEquals(boarding(quays, "2", "0").single(), boarding(quays, "2", "1").single())
        assertTrue(boarding(quays, "2", "0").single().lines.any { it.mode == TransportMode.TRAM })
        // The C4 boards on one quay each way, apart from the tram's.
        assertNotEquals(boarding(quays, "C4", "0").single(), boarding(quays, "2", "0").single())
    }

    @Test
    fun `every stop - the quays board exactly what the stop serves, nothing twice on one spot`() {
        for (stop in index.stops) {
            val quays = index.boardingQuays(stop.id)
            val served = index.servedLines(stop.id).flatMap { s -> s.directions.map { LineDirection(s.lineId, it.code) } }.toSet()
            assertEquals(stop.name, served, quays.flatMap { it.lineDirections }.toSet())
            for (i in quays.indices) for (j in i + 1 until quays.size) {
                assertTrue(stop.name, distance(quays[i], quays[j]) > NetworkIndex.SAME_POLE_METERS)
            }
        }
    }

    @Test
    fun `a merged stop lists its members' quays, a bac landing its bac`() {
        val merged = index.stops.first { it.memberIds.size > 1 }
        val owners = index.boardingQuays(merged.id).map { it.stopPlaceId }.toSet()
        assertTrue(merged.name, owners.size > 1 && owners.all { it in merged.memberIds })
        val basseIndre = index.stops.single { it.name == "Basse-Indre" }
        assertTrue(index.boardingQuays(basseIndre.id).flatMap { it.lines }.any { it.mode == TransportMode.BAC })
    }
}
