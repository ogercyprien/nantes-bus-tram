package com.bustramnantes.app.presentation.common

import androidx.compose.ui.graphics.Color
import com.bustramnantes.app.presentation.common.components.needsOutline
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers [needsOutline]: a badge as pale as the surface under it gets an outline, a saturated one doesn't. */
class ColorContrastTest {

    private val white = Color(0xFFFFFFFF)
    private val yellow = Color(0xFFFFED00)
    private val green = Color(0xFF009A44)
    private val darkCard = Color(0xFF1C2124)

    @Test
    fun `on a white card, white and yellow badges need an outline, green does not`() {
        assertTrue(needsOutline(white, white))
        assertTrue(needsOutline(yellow, white))
        assertFalse(needsOutline(green, white))
    }

    @Test
    fun `on the dark card no light or saturated badge needs one`() {
        assertFalse(needsOutline(white, darkCard))
        assertFalse(needsOutline(yellow, darkCard))
        assertFalse(needsOutline(green, darkCard))
    }

    @Test
    fun `a badge the colour of the dark card needs one`() {
        assertTrue(needsOutline(Color(0xFF20262A), darkCard))
    }
}
