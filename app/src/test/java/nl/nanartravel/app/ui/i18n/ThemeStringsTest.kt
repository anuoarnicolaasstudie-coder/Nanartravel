package nl.nanartravel.app.ui.i18n

import nl.nanartravel.app.ui.design.GlassThemeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeStringsTest {

    @Test
    fun `dutch theme strings are localized properly`() {
        assertEquals("Glasthema", DutchThemeStrings.glassThemeSectionTitle)
        assertEquals("Obsidiaan", DutchThemeStrings.themeName(GlassThemeStyle.OBSIDIAN))
        assertEquals("Grafiet", DutchThemeStrings.themeName(GlassThemeStyle.GRAPHITE))
        assertEquals("Kobalt", DutchThemeStrings.themeName(GlassThemeStyle.COBALT))
        assertEquals("Petrol", DutchThemeStrings.themeName(GlassThemeStyle.PETROL))
        assertEquals("Indigo", DutchThemeStrings.themeName(GlassThemeStyle.INDIGO))
    }

    @Test
    fun `english theme strings are localized properly`() {
        assertEquals("Glass Theme", EnglishThemeStrings.glassThemeSectionTitle)
        assertEquals("Obsidian", EnglishThemeStrings.themeName(GlassThemeStyle.OBSIDIAN))
        assertEquals("Graphite", EnglishThemeStrings.themeName(GlassThemeStyle.GRAPHITE))
        assertEquals("Cobalt", EnglishThemeStrings.themeName(GlassThemeStyle.COBALT))
        assertEquals("Petrol", EnglishThemeStrings.themeName(GlassThemeStyle.PETROL))
        assertEquals("Indigo", EnglishThemeStrings.themeName(GlassThemeStyle.INDIGO))
    }

    @Test
    fun `appStrings themes extension respects language`() {
        assertEquals(DutchThemeStrings, DutchStrings.themes)
        assertEquals(EnglishThemeStrings, EnglishStrings.themes)
        assertNotEquals(DutchStrings.themes.glassThemeSectionTitle, EnglishStrings.themes.glassThemeSectionTitle)
    }
}
