package com.noteworky.app

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.noteworky.app.ui.theme.DarkColors
import com.noteworky.app.ui.theme.LightColors
import com.noteworky.app.ui.theme.NWColors
import com.noteworky.app.ui.theme.contrast
import com.noteworky.app.ui.theme.fromScheme
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private fun NWColors.pairs() = listOf(
        "ink/ground" to (ink to ground), "ink/card" to (ink to card),
        "tealInk/tealSoft" to (tealInk to tealSoft), "tealInk/ground" to (tealInk to ground),
        "amber/amberSoft" to (amber to amberSoft), "amber/card" to (amber to card),
        "indigo/indigoSoft" to (indigo to indigoSoft), "indigo/card" to (indigo to card),
        "onTeal/teal" to (onTeal to teal), "inkSoft/card" to (inkSoft to card),
    )

    private fun assertReadable(c: NWColors, floor: Double = 4.5) = c.pairs().forEach { (name, p) ->
        val r = contrast(p.first, p.second)
        assertTrue("$name contrast $r", r >= floor)
    }

    @Test fun `built-in palettes are readable`() {
        assertReadable(LightColors); assertReadable(DarkColors)
    }

    /** Like the Realme phone's dark Monet: dark-blue text colours on a near-black ground, pink on pink. */
    @Test fun `a broken wallpaper scheme falls back to readable colours`() {
        val bad = darkColorScheme(
            surface = Color(0xFF111318), surfaceContainer = Color(0xFF1D2024), onSurface = Color(0xFFE2E2E9),
            primary = Color(0xFF1A3A8F), onPrimaryContainer = Color(0xFF14296B), primaryContainer = Color(0xFF0F1830),
            tertiary = Color(0xFFF2A7C4), tertiaryContainer = Color(0xFFE99AB8),
            secondary = Color(0xFF2B3550), secondaryContainer = Color(0xFF232A3D),
        )
        assertReadable(fromScheme(bad, dark = true))
    }
}
