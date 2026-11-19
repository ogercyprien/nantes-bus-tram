package com.bustramnantes.app.presentation.common.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The persisted last-active tab, from the four-tab versions to the three tabs. */
class StartTabTest {

    @Test
    fun `current tab names start on their tab`() {
        assertEquals(Screen.Home.route, resolveStartTab("home"))
        assertEquals(Screen.Itinerary.ROUTE_PATTERN, resolveStartTab("itinerary"))
        assertEquals(Screen.Map.route, resolveStartTab("map"))
    }

    @Test
    fun `tabs of earlier versions land on Accueil`() {
        assertEquals("home", resolveStartTab("nearby").let(::tabNameOf))
        assertEquals("home", resolveStartTab("search").let(::tabNameOf))
    }

    @Test
    fun `nothing stored or unknown lands on Accueil`() {
        assertEquals(Screen.Home.route, resolveStartTab(null))
        assertEquals(Screen.Home.route, resolveStartTab("plan"))
    }

    @Test
    fun `tab names round trip and other destinations are no tab`() {
        listOf("home", "itinerary", "map").forEach { name ->
            assertEquals(name, tabNameOf(resolveStartTab(name)))
        }
        assertNull(tabNameOf(Screen.Search.ROUTE_PATTERN))
        assertNull(tabNameOf(Screen.Settings.route))
        assertNull(tabNameOf(null))
    }
}
