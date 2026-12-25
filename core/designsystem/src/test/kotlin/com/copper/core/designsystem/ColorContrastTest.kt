package com.copper.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Surfaces come from the wallpaper, so these use Material's baseline light and dark surfaces
 * as stand-ins. WCAG asks for 3:1 for icons and 4.5:1 for text.
 */
class ColorContrastTest {
    private val lightSurface = Color(0xFFFEF7FF)
    private val darkSurface = Color(0xFF141218)

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun onTint(color: Color, surface: Color) =
        contrast(color, color.copy(alpha = 0.14f).compositeOver(surface))

    @Test
    fun `category icons stand out from their tinted circle in both themes`() {
        CategoryStyle.entries.forEach {
            assertTrue("${it.name} light", onTint(it.light, lightSurface) >= 3f)
            assertTrue("${it.name} dark", onTint(it.dark, darkSurface) >= 3f)
        }
    }

    @Test
    fun `credit green is readable as text in both themes`() {
        assertTrue(contrast(LightMoneyColors.credit, lightSurface) >= 4.5f)
        assertTrue(contrast(DarkMoneyColors.credit, darkSurface) >= 4.5f)
    }

    @Test
    fun `no two categories share a colour or an icon`() {
        val all = CategoryStyle.entries
        assertEquals(all.size, all.map { it.light }.toSet().size)
        assertEquals(all.size, all.map { it.dark }.toSet().size)
        assertEquals(all.size, all.map { it.icon.name }.toSet().size)
    }
}
