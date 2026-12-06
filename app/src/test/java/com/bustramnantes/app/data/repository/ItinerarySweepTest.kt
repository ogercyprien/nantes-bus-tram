package com.bustramnantes.app.data.repository

import com.bustramnantes.app.data.network.NetworkIndex
import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.transit.NetworkFormat
import com.bustramnantes.transit.haversineMeters
import com.bustramnantes.transit.walk.WalkGraphFormat
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.ceil
import kotlin.random.Random

/**
 * 100 random trips on the seed network (fixed seed; half between any two stops, so with transfers,
 * half within 2.5 km, where walking competes; a quarter "Arriver à"; any day of the feed, 05:30 to
 * 23:30), every journey checked for the detours a person would call absurd:
 *  - getting off a stop too late: an earlier stop of the ride is closer on foot to what comes next
 *    (the next ride's stop, or the destination) and still makes it in time - riding past and walking
 *    back (St-Jean-Baptiste de la Salle -> Tortière, off the 23 at Lemoine);
 *  - getting on a stop too early: a later stop of the ride is closer on foot to where you come from
 *    (the origin, or the previous ride's stop) and the bus can still be caught there;
 *  - the same line twice in a row (to a terminus and back), two walks in a row;
 *  - beaten by the walk-only option (as long, and as much walking).
 * Walks are measured on the walking graph, with 30 m of slack. Before the fix of the access walks'
 * pruning, 64 of 550 journeys failed.
 */
class ItinerarySweepTest {
    private val index = NetworkIndex(File("src/main/assets/seed/network.bin").inputStream().use(NetworkFormat::read)) {
        File("src/main/assets/seed/walk_graph.bin").inputStream().use(WalkGraphFormat::read)
    }

    @Test
    fun `random trips make no absurd detour`() {
        val rnd = Random(20261206)
        val network = index.network
        val days = minOf(network.dayCount, 90)
        val report = StringBuilder()
        var trips = 0
        var journeys = 0
        while (trips < 100) {
            val a = index.stops.random(rnd)
            val b = if (trips % 2 == 0) {
                index.stops.random(rnd)
            } else {
                index.stops.filter { it.id != a.id && haversineMeters(a.lat, a.lon, it.lat, it.lon) < 2500 }.randomOrNull(rnd) ?: continue
            }
            if (a.id == b.id) continue
            trips++
            val date = network.validFrom.plusDays(rnd.nextInt(days).toLong())
            val minute = rnd.nextInt(5 * 60 + 30, 23 * 60 + 30)
            val at = LocalDateTime(date.year, date.monthValue, date.dayOfMonth, minute / 60, minute % 60)
            val pref = if (trips % 4 == 0) ItineraryTimePreference.ArriveBy(at) else ItineraryTimePreference.DepartAt(at)
            val js = planJourneys(index, a.lat, a.lon, b.lat, b.lon, pref, a.id, b.id)
            val walkOnly = js.firstOrNull { j -> j.sections.none { it is JourneySection.Transit } }
            for (j in js) {
                journeys++
                val found = detours(j, doubleArrayOf(a.lat, a.lon), doubleArrayOf(b.lat, b.lon), walkOnly)
                if (found.isNotEmpty()) report.append("${a.name} -> ${b.name}, $pref\n  ${describe(j)}\n  ${found.joinToString("; ")}\n")
            }
        }
        assertTrue("$journeys journeys", journeys > 300)
        assertTrue(report.toString(), report.isEmpty())
    }

    private fun walkSeconds(meters: Double) = ceil(meters / (4.0 / 3.6)).toLong()

    /** Metres on foot between two points, up to [max] (crow-fly × 1.3 off the walking graph). */
    private fun walk(a: DoubleArray, b: DoubleArray, max: Double): Double? =
        index.streetWalk(a[0], a[1], b[0], b[1], max)?.meters
            ?: (haversineMeters(a[0], a[1], b[0], b[1]) * 1.3).takeIf { it <= max }

    private fun detours(j: Journey, from: DoubleArray, to: DoubleArray, walkOnly: Journey?): List<String> {
        val out = ArrayList<String>()
        val s = j.sections
        for (i in s.indices) {
            if (i > 0 && s[i] is JourneySection.Walking && s[i - 1] is JourneySection.Walking) out += "two walks in a row"
            val ride = s[i] as? JourneySection.Transit ?: continue
            val stops = ride.concernedStops
            val next = s.drop(i + 1).firstOrNull { it is JourneySection.Transit } as? JourneySection.Transit
            if (next != null && next.lineNumber == ride.lineNumber && s.subList(i + 1, s.indexOf(next)).all { it is JourneySection.Walking }) {
                out += "line ${ride.lineNumber} twice in a row"
            }
            (s.getOrNull(i + 1) as? JourneySection.Walking)?.let { after ->
                val ride2 = s.getOrNull(i + 2) as? JourneySection.Transit
                val target = ride2?.concernedStops?.first()?.let { doubleArrayOf(it.lat, it.lon) } ?: to
                val deadline = ride2?.departureTime?.epochSeconds?.minus(60) ?: j.arrivalTime.epochSeconds
                for (p in 1 until stops.size - 1) {
                    val time = stops[p].departureTime?.epochSeconds ?: continue
                    val w = walk(doubleArrayOf(stops[p].lat, stops[p].lon), target, after.distanceMeters + 100.0) ?: continue
                    if (w < after.distanceMeters - 30 && time + walkSeconds(w) <= deadline) {
                        out += "off ${ride.lineNumber} at ${stops.last().name} then ${after.distanceMeters} m, ${stops[p].name} is ${w.toInt()} m"
                        break
                    }
                }
            }
            (s.getOrNull(i - 1) as? JourneySection.Walking)?.let { before ->
                val ride0 = s.getOrNull(i - 2) as? JourneySection.Transit
                val source = ride0?.concernedStops?.last()?.let { doubleArrayOf(it.lat, it.lon) } ?: from
                val ready = ride0?.arrivalTime?.epochSeconds
                for (p in 1 until stops.size - 1) {
                    val time = stops[p].departureTime?.epochSeconds ?: continue
                    val w = walk(source, doubleArrayOf(stops[p].lat, stops[p].lon), before.distanceMeters + 100.0) ?: continue
                    if (w < before.distanceMeters - 30 && (ready == null || ready + walkSeconds(w) + 60 <= time)) {
                        out += "on ${ride.lineNumber} at ${stops.first().name} after ${before.distanceMeters} m, ${stops[p].name} is ${w.toInt()} m"
                        break
                    }
                }
            }
        }
        val direct = walkOnly?.sections?.singleOrNull() as? JourneySection.Walking
        if (direct != null && s.any { it is JourneySection.Transit } && j.totalDurationSeconds >= direct.durationSeconds &&
            s.filterIsInstance<JourneySection.Walking>().sumOf { it.distanceMeters } >= direct.distanceMeters
        ) {
            out += "beaten by walking (${direct.durationSeconds / 60} min, ${direct.distanceMeters} m)"
        }
        return out
    }

    private fun describe(j: Journey) = j.sections.joinToString(" / ") {
        when (it) {
            is JourneySection.Transit -> "${it.lineNumber} ${it.concernedStops.first().name} -> ${it.concernedStops.last().name}"
            is JourneySection.Walking -> "walk ${it.distanceMeters} m"
            else -> it.toString()
        }
    }
}
