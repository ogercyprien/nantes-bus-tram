package com.bustramnantes.app.presentation.common.utils

import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.model.Direction
import com.bustramnantes.app.domain.model.TransportMode
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Covers [summarizeDepartures] and [describeDepartureSummary]: the one-row-per-direction board. */
class DepartureSummaryTest {

    /** 23:00 in Nantes. */
    private val now: Instant = LocalDateTime(2026, 11, 25, 23, 0).toInstant(NANTES_TIME_ZONE)

    private fun departure(
        inMinutes: Int,
        realtime: Boolean = true,
        phantom: Boolean = false,
        extraSeconds: Int = 0,
        destination: String? = null,
    ) =
        Departure(
            lineId = "FR_NAOLIB:Line:C1",
            lineNumber = "C1",
            lineName = "C1",
            lineColor = "#000000",
            lineTextColor = "#FFFFFF",
            transportMode = TransportMode.BUS,
            direction = Direction("0", "Gare de Chantenay"),
            nextDepartedTime = now + inMinutes.minutes + extraSeconds.seconds,
            nextArrivalTime = now + inMinutes.minutes,
            isRealtime = realtime,
            isSuspectedPhantom = phantom,
            destinationName = destination,
        )

    @Test
    fun `next in minutes, two following, min said once`() {
        val summary = summarizeDepartures(listOf(departure(16), departure(5), departure(27), departure(40)), now)
        assertEquals("5", summary.next?.text)
        assertEquals("min", summary.next?.unit)
        assertEquals("23:05", summary.next?.clock)
        assertEquals(listOf("16", "27"), summary.following.map { it.text })
        assertEquals("puis 16, 27 min", summary.followingText)
        assertFalse(summary.theoreticalOnly)
        assertTrue(summary.phantomsBefore.isEmpty())
    }

    @Test
    fun `minutes are rounded and clamped at zero`() {
        assertEquals("0", summarizeDepartures(listOf(departure(-2)), now).next?.text)
        assertEquals("4", summarizeDepartures(listOf(departure(3, extraSeconds = 31)), now).next?.text)
    }

    @Test
    fun `60 minutes is still minutes, 61 is a clock time`() {
        val at60 = summarizeDepartures(listOf(departure(60)), now).next!!
        assertEquals("60", at60.text)
        assertEquals("min", at60.unit)
        val at61 = summarizeDepartures(listOf(departure(61)), now).next!!
        assertEquals("00:01", at61.text)
        assertNull(at61.unit)
    }

    @Test
    fun `following beyond an hour each carry their own form`() {
        val mixed = summarizeDepartures(listOf(departure(10), departure(52), departure(80)), now)
        assertEquals("puis 52 min, 00:20", mixed.followingText)
        val clocks = summarizeDepartures(listOf(departure(10), departure(70), departure(80)), now)
        assertEquals("puis 00:10, 00:20", clocks.followingText)
    }

    @Test
    fun `a phantom first is never the large time`() {
        val summary = summarizeDepartures(
            listOf(departure(2, realtime = false, phantom = true), departure(9), departure(12, realtime = false, phantom = true), departure(20)),
            now,
        )
        assertEquals("9", summary.next?.text)
        assertEquals(listOf("23:02"), summary.phantomsBefore)
        assertEquals(listOf("20"), summary.following.map { it.text })
        assertEquals("puis 20 min", summary.followingText)
    }

    @Test
    fun `all phantoms leave no next departure`() {
        val summary = summarizeDepartures(
            listOf(departure(2, realtime = false, phantom = true), departure(8, realtime = false, phantom = true)),
            now,
        )
        assertNull(summary.next)
        assertEquals(listOf("23:02", "23:08"), summary.phantomsBefore)
        assertNull(summary.followingText)
    }

    @Test
    fun `theoretical only when no real time among the times shown`() {
        assertTrue(summarizeDepartures(listOf(departure(5, realtime = false), departure(15, realtime = false)), now).theoreticalOnly)
        assertFalse(summarizeDepartures(listOf(departure(5, realtime = false), departure(15)), now).theoreticalOnly)
    }

    @Test
    fun `empty list`() {
        val summary = summarizeDepartures(emptyList(), now)
        assertNull(summary.next)
        assertTrue(summary.following.isEmpty())
        assertTrue(summary.phantomsBefore.isEmpty())
        assertNull(summary.followingText)
    }

    @Test
    fun `spoken as one sentence`() {
        val summary = summarizeDepartures(listOf(departure(5), departure(16), departure(27)), now)
        assertEquals(
            "Ligne C1 vers Gare de Chantenay, prochain départ dans 5 minutes, temps réel, puis 16 et 27 minutes",
            describeDepartureSummary(summary, "C1", "Gare de Chantenay"),
        )
        val late = summarizeDepartures(listOf(departure(80, realtime = false)), now)
        assertEquals("prochain départ à 00:20, horaire théorique", describeDepartureSummary(late, null, null))
        assertEquals("Ligne C1, aucun passage à venir", describeDepartureSummary(summarizeDepartures(emptyList(), now), "C1", null))
    }

    @Test
    fun `a short run of the named direction is reported`() {
        val short = summarizeDepartures(listOf(departure(5, destination = "Espace Diderot")), now, directionName = "Gare de Chantenay")
        assertEquals("Espace Diderot", short.nextShortRun)
        val full = summarizeDepartures(listOf(departure(5, destination = "Gare de Chantenay")), now, directionName = "Gare de Chantenay")
        assertNull(full.nextShortRun)
        assertNull(summarizeDepartures(listOf(departure(5, destination = "Espace Diderot")), now).nextShortRun)
    }

    @Test
    fun `widget text uses minutes up to an hour, then the clock`() {
        assertEquals("5 min", formatBoardTime(departure(5), now))
        assertEquals("00:20", formatBoardTime(departure(80), now))
    }
}
