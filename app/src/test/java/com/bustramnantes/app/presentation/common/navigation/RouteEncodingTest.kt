package com.bustramnantes.app.presentation.common.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/** Route arguments are encoded like `android.net.Uri.encode`, which Navigation decodes. */
class RouteEncodingTest {

    @Test
    fun `spaces, accents and reserved characters are escaped, unreserved ones kept`() {
        assertEquals("Ma%20position", encodeRouteArg("Ma position"))
        assertEquals("H%C3%B4tel%20de%20R%C3%A9gion", encodeRouteArg("Hôtel de Région"))
        assertEquals("a%26b%3Dc%2Fd%3F", encodeRouteArg("a&b=c/d?"))
        assertEquals("FR_NAOLIB%3AStopPlace%3A1", encodeRouteArg("FR_NAOLIB:StopPlace:1"))
        assertEquals("47.2-1_x!~'()*", encodeRouteArg("47.2-1_x!~'()*"))
    }

    @Test
    fun `an itinerary route carries its prefill encoded`() {
        assertEquals(
            "itinerary?prefillLabel=L%C3%A9on%20Jost&prefillTarget=ARRIVE",
            Screen.Itinerary.createRoute(prefillLabel = "Léon Jost", prefillTarget = SearchPrefillTarget.ARRIVE),
        )
    }
}
