package com.bustramnantes.app.presentation.search

import org.junit.Assert.assertEquals
import org.junit.Test

/** The bold part of a result name: matched as the search matches, mapped back to the name. */
class HighlightRangesTest {

    @Test
    fun `a prefix is marked`() {
        assertEquals(listOf(0..5), highlightRanges("Commerce", "commer"))
    }

    @Test
    fun `accents and case are ignored, the original characters are marked`() {
        assertEquals(listOf(0..4), highlightRanges("Hôtel de Région", "hotel"))
        assertEquals(listOf(9..14), highlightRanges("Hôtel de Région", "REGION"))
        assertEquals(listOf(0..8), highlightRanges("Léon Jost", "leon jost"))
    }

    @Test
    fun `runs of spaces count as one, on both sides`() {
        assertEquals(listOf(0..8), highlightRanges("Gare  Sud", "gare sud"))
        assertEquals(listOf(0..7), highlightRanges("Gare Sud", "  gare   sud "))
    }

    @Test
    fun `St and Saint, hyphens and spaces match, the name's own spelling is marked`() {
        assertEquals(listOf(0..6), highlightRanges("St-Jean-Baptiste de la Salle", "saint jean"))
        assertEquals(listOf(0..6), highlightRanges("St-Jean-Baptiste de la Salle", "St Jean"))
        assertEquals(listOf(10..20), highlightRanges("Mairie de St-Herblain", "saint-herblain"))
        assertEquals(listOf(0..9), highlightRanges("Rond-Point de Paris", "rdpt"))
        // Half typed: "st" marks the "St" of "Stade" as typed.
        assertEquals(listOf(0..1), highlightRanges("Stade", "st"))
    }

    @Test
    fun `every occurrence is marked, in order`() {
        assertEquals(listOf(0..1, 3..4), highlightRanges("La La", "la"))
        assertEquals(listOf(0..1, 2..3), highlightRanges("Lala", "la"))
    }

    @Test
    fun `blank query or no match marks nothing`() {
        assertEquals(emptyList<IntRange>(), highlightRanges("Commerce", ""))
        assertEquals(emptyList<IntRange>(), highlightRanges("Commerce", "   "))
        assertEquals(emptyList<IntRange>(), highlightRanges("Commerce", "gare"))
    }

    @Test
    fun `a decomposed accent in the name keeps the mapping`() {
        // "e" + combining acute: two chars in the name, one in the folded form.
        val name = "République"
        assertEquals(listOf(0..3), highlightRanges(name, "rep"))
    }
}
