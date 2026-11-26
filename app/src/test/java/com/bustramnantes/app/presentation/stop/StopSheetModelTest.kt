package com.bustramnantes.app.presentation.stop

import com.bustramnantes.app.domain.model.Direction
import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.DisruptionCause
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.domain.util.StopDisruptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stop sheet's header subtitle, favourite stars and disruption line. */
class StopSheetModelTest {

    @Test
    fun `focus subtitle names up to three directions, then counts`() {
        assertNull(focusSubtitle(emptyList()))
        assertEquals("Côté Perray", focusSubtitle(listOf("Perray", "Perray")))
        assertEquals("Côté Perray, Jules Verne", focusSubtitle(listOf("Perray", "Jules Verne")))
        assertEquals("Côté A, B, C", focusSubtitle(listOf("A", "B", "C")))
        assertEquals("Côté A, B et 2 autres", focusSubtitle(listOf("A", "B", "C", "D")))
    }

    private fun group(line: String, code: String) =
        DepartureGroup("FR_NAOLIB:Line:$line", line, "", "#000000", "#FFFFFF", TransportMode.BUS, Direction(code, "Dir $code"), emptyList())

    private fun favorite(type: FavoriteType, line: String? = null, direction: String? = null) =
        Favorite("f", type, "s", "Stop", line?.let { "FR_NAOLIB:Line:$it" }, line, null, null, direction, null, 0, 0)

    @Test
    fun `a favourite covers the rows of its scope`() {
        val c1Out = group("C1", "0")
        val c1Back = group("C1", "1")
        val c2 = group("C2", "0")
        assertTrue(isCoveredByFavorite(c2, listOf(favorite(FavoriteType.STOP))))
        val line = listOf(favorite(FavoriteType.STOP_LINE, "C1"))
        assertTrue(isCoveredByFavorite(c1Out, line) && isCoveredByFavorite(c1Back, line))
        assertFalse(isCoveredByFavorite(c2, line))
        val direction = listOf(favorite(FavoriteType.STOP_LINE_DIRECTION, "C1", "1"))
        assertTrue(isCoveredByFavorite(c1Back, direction))
        assertFalse(isCoveredByFavorite(c1Out, direction))
        assertFalse(isCoveredByFavorite(c1Out, emptyList()))
    }

    private fun notice(id: String) = Disruption(id, "Travaux $id", "", null, emptyList(), emptyList(), DisruptionCause.CONSTRUCTION)

    @Test
    fun `the disruption line puts the stop's notice first and counts the others`() {
        assertNull(disruptionLine(StopDisruptions.NONE))
        val line = disruptionLine(StopDisruptions(atStop = listOf(notice("stop")), onLines = listOf(notice("a"), notice("b"))))!!
        assertEquals("stop", line.first.id)
        assertEquals("et 2 autres", line.othersText)
        assertNull(disruptionLine(StopDisruptions(emptyList(), listOf(notice("a"))))!!.othersText)
    }
}
