package nl.nanartravel.app.ui.i18n

import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.UiDesignStyle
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
        assertEquals("Bordeaux", DutchThemeStrings.themeName(GlassThemeStyle.BORDEAUX))
        assertEquals("Dennengroen", DutchThemeStrings.themeName(GlassThemeStyle.PINE))
        assertEquals("Gletsjer", DutchThemeStrings.themeName(GlassThemeStyle.GLACIER))
        assertEquals("Amethist", DutchThemeStrings.themeName(GlassThemeStyle.AMETHYST))
        assertEquals("Titanium", DutchThemeStrings.themeName(GlassThemeStyle.TITANIUM))
        assertEquals("Koper", DutchThemeStrings.themeName(GlassThemeStyle.COPPER))
    }

    @Test
    fun `english theme strings are localized properly`() {
        assertEquals("Glass Theme", EnglishThemeStrings.glassThemeSectionTitle)
        assertEquals("Obsidian", EnglishThemeStrings.themeName(GlassThemeStyle.OBSIDIAN))
        assertEquals("Graphite", EnglishThemeStrings.themeName(GlassThemeStyle.GRAPHITE))
        assertEquals("Cobalt", EnglishThemeStrings.themeName(GlassThemeStyle.COBALT))
        assertEquals("Petrol", EnglishThemeStrings.themeName(GlassThemeStyle.PETROL))
        assertEquals("Indigo", EnglishThemeStrings.themeName(GlassThemeStyle.INDIGO))
        assertEquals("Bordeaux", EnglishThemeStrings.themeName(GlassThemeStyle.BORDEAUX))
        assertEquals("Pine", EnglishThemeStrings.themeName(GlassThemeStyle.PINE))
        assertEquals("Glacier", EnglishThemeStrings.themeName(GlassThemeStyle.GLACIER))
        assertEquals("Amethyst", EnglishThemeStrings.themeName(GlassThemeStyle.AMETHYST))
        assertEquals("Titanium", EnglishThemeStrings.themeName(GlassThemeStyle.TITANIUM))
        assertEquals("Copper", EnglishThemeStrings.themeName(GlassThemeStyle.COPPER))
    }

    @Test
    fun `all 11 themes have non-blank distinct localized descriptions`() {
        val nlDescs = GlassThemeStyle.entries.map { DutchThemeStrings.themeDescription(it) }
        val enDescs = GlassThemeStyle.entries.map { EnglishThemeStrings.themeDescription(it) }
        nlDescs.forEach { assert(it.isNotBlank()) }
        enDescs.forEach { assert(it.isNotBlank()) }
        assertEquals(11, nlDescs.toSet().size)
        assertEquals(11, enDescs.toSet().size)
    }

    @Test
    fun `appStrings themes extension respects language`() {
        assertEquals(DutchThemeStrings, DutchStrings.themes)
        assertEquals(EnglishThemeStrings, EnglishStrings.themes)
        assertNotEquals(DutchStrings.themes.glassThemeSectionTitle, EnglishStrings.themes.glassThemeSectionTitle)
    }

    @Test
    fun `design style strings are non-blank and distinct in both languages`() {
        assertEquals("Ontwerpstijl", DutchThemeStrings.designStyleSectionTitle)
        assertEquals("Design Style", EnglishThemeStrings.designStyleSectionTitle)
        val nlNames = UiDesignStyle.entries.map { DutchThemeStrings.designStyleName(it) }
        val enNames = UiDesignStyle.entries.map { EnglishThemeStrings.designStyleName(it) }
        val nlDescs = UiDesignStyle.entries.map { DutchThemeStrings.designStyleDescription(it) }
        val enDescs = UiDesignStyle.entries.map { EnglishThemeStrings.designStyleDescription(it) }
        (nlNames + enNames + nlDescs + enDescs).forEach { assert(it.isNotBlank()) }
        assertEquals(UiDesignStyle.entries.size, nlNames.toSet().size)
        assertEquals(UiDesignStyle.entries.size, enNames.toSet().size)
        assertEquals(UiDesignStyle.entries.size, nlDescs.toSet().size)
        assertEquals(UiDesignStyle.entries.size, enDescs.toSet().size)
    }
}
