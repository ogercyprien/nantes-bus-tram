package com.bustramnantes.app.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The search text: how a typed query and a name compare ([searchText], [searchNeedles]). */
class SearchTextTest {

    private fun finds(name: String, query: String) = matchesSearch(searchText(name), searchNeedles(query))

    @Test
    fun `St and Saint, hyphens and spaces, are the same`() {
        for (q in listOf("St-Jean", "St Jean", "Saint Jean", "saint-jean", "ST  JEAN", "st jean bapt", "Saint-Jean-Baptiste de la Salle")) {
            assertTrue(q, finds("St-Jean-Baptiste de la Salle", q))
        }
        for (q in listOf("St-Herblain", "St Herblain", "Saint Herblain", "saint-herblain")) {
            assertTrue(q, finds("Gare de Basse-Indre - Saint-Herblain", q))
            assertTrue(q, finds("Mairie de St-Herblain", q))
        }
        assertTrue(finds("Ste-Luce", "sainte luce"))
        assertTrue(finds("Alexandre Vincent - Ste-Thérèse", "sainte therese"))
    }

    @Test
    fun `an abbreviation is a whole word only`() {
        assertEquals("stade", searchText("Stade"))
        assertEquals("saint exupery", searchText("St-Exupéry"))
        assertFalse(finds("Stade", "saint"))
        assertFalse(finds("Rd-Point de Paris", "st"))
    }

    @Test
    fun `a query ending on an abbreviation may be half typed`() {
        assertEquals(listOf("saint", "st"), searchNeedles("st"))
        assertTrue(finds("Stade", "st"))
        assertTrue(finds("St-Jacques", "st"))
        assertTrue(finds("Place du Cirque", "pl"))
        assertTrue(finds("Plaisance", "pl"))
        // Only the last word: "st jean" is Saint Jean, not a Stjean.
        assertEquals(listOf("saint jean"), searchNeedles("st jean"))
    }

    @Test
    fun `the network's other abbreviations`() {
        for (q in listOf("bd de doulon", "boulevard de doulon", "bvd de doulon")) {
            assertTrue(q, finds("Bd de Doulon", q))
        }
        for (q in listOf("rond point de paris", "rond-point", "rd point", "rd-pt", "rdpt", "Rd Pt de Paris", "rond pt")) {
            assertTrue(q, finds("Rond-Point de Paris", q))
        }
        assertTrue(finds("Avenue Blanche", "av blanche"))
        assertTrue(finds("Place du Cirque", "pl du cirque"))
        assertTrue(finds("Route de Vannes", "rte de vannes"))
    }

    @Test
    fun `apostrophes and other signs are word breaks`() {
        assertTrue(finds("Sables d'Or", "sables d’or")) // a phone keyboard's apostrophe
        assertTrue(finds("Sables d'Or", "sables d or"))
        assertTrue(finds("TER · Nantes ↔ St Nazaire ↔ Le Croisic", "nantes saint nazaire"))
        assertTrue(finds("St-Léger-les-Vignes / Brains", "vignes brains"))
        assertTrue(searchNeedles(" - ").isEmpty())
        // A decomposed accent is part of its letter, not a break.
        assertEquals("reze", searchText("Re\u0301ze"))
    }

    @Test
    fun `each letter of the search text points back into the name`() {
        val folded = fold("St-Jean")
        assertEquals("saint jean", folded.text)
        // "saint" -> "St", the break -> "-", "jean" -> "Jean".
        assertEquals(listOf(0, 1, 1, 1, 1, 2, 3, 4, 5, 6), folded.origin.toList())
    }
}
