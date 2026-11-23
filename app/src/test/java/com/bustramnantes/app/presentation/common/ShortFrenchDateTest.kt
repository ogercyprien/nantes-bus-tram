package com.bustramnantes.app.presentation.common

import com.bustramnantes.app.presentation.common.utils.formatShortFrenchDate
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** The date on the travel-time button. */
class ShortFrenchDateTest {
    private val today = LocalDate(2026, 11, 17) // a Tuesday

    @Test
    fun `today and tomorrow are said in words`() {
        assertEquals("Aujourd'hui", formatShortFrenchDate(today, today))
        assertEquals("Demain", formatShortFrenchDate(LocalDate(2026, 11, 18), today))
    }

    @Test
    fun `other days get a short day and month`() {
        assertEquals("jeu. 19 nov.", formatShortFrenchDate(LocalDate(2026, 11, 19), today))
        assertEquals("dim. 1 févr.", formatShortFrenchDate(LocalDate(2026, 2, 1), today))
        assertEquals("ven. 1 janv.", formatShortFrenchDate(LocalDate(2027, 1, 1), today))
        assertEquals("sam. 15 août", formatShortFrenchDate(LocalDate(2026, 8, 15), today))
    }
}
