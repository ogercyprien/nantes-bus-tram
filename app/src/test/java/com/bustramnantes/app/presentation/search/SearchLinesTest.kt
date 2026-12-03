package com.bustramnantes.app.presentation.search

import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lines in the search: short name first, long names after, trams first within each. */
class SearchLinesTest {
    private fun line(short: String, long: String, mode: TransportMode = TransportMode.BUS) =
        Line("FR_NAOLIB:Line:$short", short, long, "000000", "FFFFFF", mode)

    private val lines = listOf(
        line("C2", "Gare de Rezé - Pirmil"),
        line("C1", "Gare de Chantenay - Haluchère"),
        line("C10", "Gare de Chantenay - Le Cardo"),
        line("26", "Hôtel de Région - Gare Sud"),
        line("2", "Orvault Grand Val - Trocardière", TransportMode.TRAM),
        line("1", "François Mitterrand - Jamet", TransportMode.TRAM),
    )

    @Test
    fun `a short name prefix lists those lines, an exact one first`() {
        assertEquals(listOf("C1", "C2", "C10"), searchLines(lines, "c").map { it.shortName })
        assertEquals(listOf("C1", "C10"), searchLines(lines, "C1").map { it.shortName })
        assertEquals(listOf("2", "26"), searchLines(lines, "2").map { it.shortName })
    }

    @Test
    fun `long names match anywhere, accents ignored, after the short names`() {
        assertEquals(listOf("C1", "C10"), searchLines(lines, "chantenay").map { it.shortName })
        assertEquals(listOf("26"), searchLines(lines, "hotel de region").map { it.shortName })
        assertTrue(searchLines(lines, " ").isEmpty())
    }

    @Test
    fun `long names match the way stop names do`() {
        val withSaints = lines + line("112", "St Blaise - Savarières") + line("95", "Bois St-Lys - Haluchère - Batignolles")
        assertEquals(listOf("112"), searchLines(withSaints, "saint blaise").map { it.shortName })
        assertEquals(listOf("95"), searchLines(withSaints, "Bois Saint Lys").map { it.shortName })
    }

    @Test
    fun `Tout shows four lines, Lignes all, pick mode none`() {
        val state = SearchUiState(query = "c", lineResults = lines.take(5))
        assertEquals(LINES_UNDER_ALL, state.visibleLines.size)
        assertEquals(5, state.copy(scope = SearchScope.LINES).visibleLines.size)
        assertTrue(state.copy(scope = SearchScope.LINES).visibleStops.isEmpty())
        assertTrue(state.copy(pick = com.bustramnantes.app.presentation.common.navigation.SearchPrefillTarget.DEPART).visibleLines.isEmpty())
        assertTrue(SearchUiState(query = "zz", scope = SearchScope.LINES, isAddressSearching = true).hasNoResult)
    }
}
