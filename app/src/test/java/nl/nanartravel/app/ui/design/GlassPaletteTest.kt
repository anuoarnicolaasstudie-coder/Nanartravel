package nl.nanartravel.app.ui.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassPaletteTest {

    @Test
    fun `obsidian dark palette is pure black with null ambient glow`() {
        val palette = resolveGlassPalette(GlassThemeStyle.OBSIDIAN, isDark = true)
        assertEquals(GlassThemeStyle.OBSIDIAN, palette.style)
        assertTrue(palette.isDark)
        assertEquals(Color(0xFF000000), palette.canvas)
        assertNull("Obsidian dark mode must have null ambient glow for AMOLED off", palette.ambientGlow)
        assertEquals(3, palette.previewDots.size)
        assertEquals(Color(0xFF000000), palette.previewDots[0])
    }

    @Test
    fun `obsidian light palette is crisp white with null ambient glow`() {
        val palette = resolveGlassPalette(GlassThemeStyle.OBSIDIAN, isDark = false)
        assertEquals(GlassThemeStyle.OBSIDIAN, palette.style)
        assertEquals(Color(0xFFFFFFFF), palette.canvas)
        assertNull(palette.ambientGlow)
        assertEquals(3, palette.previewDots.size)
        assertEquals(Color(0xFFFFFFFF), palette.previewDots[0])
    }

    @Test
    fun `all 11 themes resolve correctly in dark and light modes`() {
        assertEquals(11, GlassThemeStyle.entries.size)
        for (style in GlassThemeStyle.entries) {
            val dark = resolveGlassPalette(style, isDark = true)
            val light = resolveGlassPalette(style, isDark = false)
            assertEquals(style, dark.style)
            assertEquals(style, light.style)
            assertTrue(dark.isDark)
            assertTrue(!light.isDark)
            assertEquals(3, dark.previewDots.size)
            assertEquals(3, light.previewDots.size)
            if (style != GlassThemeStyle.OBSIDIAN) {
                assertNotNull("$style dark should have ambient glow", dark.ambientGlow)
                assertNotNull("$style light should have ambient glow", light.ambientGlow)
            }
        }
    }

    @Test
    fun `dutch transit brand colors are protected invariants`() {
        assertEquals(Color(0xFFFFC917), DutchTransitBrand.NsYellow)
        assertEquals(Color(0xFF003082), DutchTransitBrand.NsNavy)
        assertEquals(Color(0xFF0284C7), DutchTransitBrand.RegionalBusBlue)
        assertEquals(Color(0xFF16A34A), DutchTransitBrand.RegionalBusGreen)
        assertEquals(Color(0xFFFFFFFF), DutchTransitBrand.White)
        assertEquals(Color(0xFF22C55E), DutchTransitBrand.StatusOnTime)
        assertEquals(Color(0xFFF59E0B), DutchTransitBrand.StatusDelay)
        assertEquals(Color(0xFFEF4444), DutchTransitBrand.StatusDisruption)
    }

    @Test
    fun `palette toDesignColors bridges properly`() {
        for (style in GlassThemeStyle.entries) {
            val darkPalette = resolveGlassPalette(style, isDark = true)
            val designColors = darkPalette.toDesignColors()
            assertEquals(darkPalette.canvas, designColors.canvas)
            assertEquals(darkPalette.uiAccent, designColors.signal)
            assertEquals(darkPalette.surfaceFill, designColors.card)
            assertEquals(darkPalette.textPrimary, designColors.textPrimary)
        }
    }
}
