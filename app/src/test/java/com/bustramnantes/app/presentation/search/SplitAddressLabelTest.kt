package com.bustramnantes.app.presentation.search

import org.junit.Assert.assertEquals
import org.junit.Test

/** Address rows: the street on line one, postcode and city on line two. */
class SplitAddressLabelTest {

    @Test
    fun `postcode and city move to the second line`() {
        assertEquals("12 Avenue Camus" to "44000 Nantes", splitAddressLabel("12 Avenue Camus 44000 Nantes", "Nantes"))
        assertEquals("3 Rue de la Paix" to "44400 Rezé", splitAddressLabel("3 Rue de la Paix 44400 Rezé", "Rezé"))
        assertEquals("Place du Commerce" to "44000 Nantes", splitAddressLabel("Place du Commerce 44000 Nantes", "Nantes"))
    }

    @Test
    fun `a city with spaces stays whole`() {
        assertEquals(
            "8 Rue du Port" to "44470 Carquefou",
            splitAddressLabel("8 Rue du Port 44470 Carquefou", "Carquefou"),
        )
        assertEquals(
            "1 Allée des Pins" to "44230 Saint-Sébastien-sur-Loire",
            splitAddressLabel("1 Allée des Pins 44230 Saint-Sébastien-sur-Loire", "Saint-Sébastien-sur-Loire"),
        )
    }

    @Test
    fun `without a postcode a trailing city is moved, else the label stays whole`() {
        assertEquals("Passage Pommeraye" to "Nantes", splitAddressLabel("Passage Pommeraye Nantes", "Nantes"))
        assertEquals("Nantes" to "Nantes", splitAddressLabel("Nantes", "Nantes"))
        assertEquals("Gare de Nantes" to "", splitAddressLabel("Gare de Nantes", ""))
    }

    @Test
    fun `a label that is only a postcode and city is not emptied`() {
        assertEquals("44000 Nantes" to "Nantes", splitAddressLabel("44000 Nantes", "Nantes"))
    }
}
