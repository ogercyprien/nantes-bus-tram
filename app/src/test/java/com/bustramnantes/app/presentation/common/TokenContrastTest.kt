package com.bustramnantes.app.presentation.common

import androidx.compose.ui.graphics.Color
import com.bustramnantes.app.presentation.common.components.contrastRatio
import com.bustramnantes.app.presentation.common.theme.BrandBackgroundDark
import com.bustramnantes.app.presentation.common.theme.BrandBackgroundLight
import com.bustramnantes.app.presentation.common.theme.BrandOnSurfaceVariantDark
import com.bustramnantes.app.presentation.common.theme.BrandOnSurfaceVariantLight
import com.bustramnantes.app.presentation.common.theme.BrandPrimaryDark
import com.bustramnantes.app.presentation.common.theme.BrandPrimaryLight
import com.bustramnantes.app.presentation.common.theme.BrandSurfaceContainerLowestDark
import com.bustramnantes.app.presentation.common.theme.BrandSurfaceContainerLowestLight
import com.bustramnantes.app.presentation.common.theme.DarkExtendedColors
import com.bustramnantes.app.presentation.common.theme.LightExtendedColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text colours of the redesign reach 4.5:1 on what they sit on, in both themes. */
class TokenContrastTest {

    private fun assertReadable(name: String, text: Color, background: Color) {
        val ratio = contrastRatio(text, background)
        assertTrue("$name: %.2f:1".format(ratio), ratio >= 4.5)
    }

    @Test
    fun `secondary text on the ground and on cards`() {
        assertReadable("onSurfaceVariant / ground, light", BrandOnSurfaceVariantLight, BrandBackgroundLight)
        assertReadable("onSurfaceVariant / card, light", BrandOnSurfaceVariantLight, BrandSurfaceContainerLowestLight)
        assertReadable("onSurfaceVariant / ground, dark", BrandOnSurfaceVariantDark, BrandBackgroundDark)
        assertReadable("onSurfaceVariant / card, dark", BrandOnSurfaceVariantDark, BrandSurfaceContainerLowestDark)
    }

    @Test
    fun `disruption text on cards and on the warning banner`() {
        assertReadable("warningText / card, light", LightExtendedColors.warningText, BrandSurfaceContainerLowestLight)
        assertReadable("warningText / card, dark", DarkExtendedColors.warningText, BrandSurfaceContainerLowestDark)
        assertReadable("onWarningContainer, light", LightExtendedColors.onWarningContainer, LightExtendedColors.warningContainer)
        assertReadable("onWarningContainer, dark", DarkExtendedColors.onWarningContainer, DarkExtendedColors.warningContainer)
    }

    @Test
    fun `real-time minutes in primary on cards`() {
        assertReadable("primary / card, light", BrandPrimaryLight, BrandSurfaceContainerLowestLight)
        assertReadable("primary / card, dark", BrandPrimaryDark, BrandSurfaceContainerLowestDark)
    }
}
