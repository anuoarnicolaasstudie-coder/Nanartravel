package nl.nanartravel.app.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.UiDesignStyle

/**
 * Localized copy for theme selection and glass styles.
 * Kept in its own class because [AppStrings] is at the JVM 245-parameter limit.
 */
data class ThemeStrings(
    val designStyleSectionTitle: String,
    val designStyleName: (UiDesignStyle) -> String,
    val designStyleDescription: (UiDesignStyle) -> String,
    val glassThemeSectionTitle: String,
    val themeName: (GlassThemeStyle) -> String,
    val themeDescription: (GlassThemeStyle) -> String,
)

val DutchThemeStrings = ThemeStrings(
    designStyleSectionTitle = "Ontwerpstijl",
    designStyleName = { style ->
        when (style) {
            UiDesignStyle.LIQUID_GLASS -> "Liquid Glass"
            UiDesignStyle.BLURRED_GLASS -> "Blurred Glass"
        }
    },
    designStyleDescription = { style ->
        when (style) {
            UiDesignStyle.LIQUID_GLASS -> "Gelaagd 3D-glas met lichtbreking, lens-effect en levendige beweging"
            UiDesignStyle.BLURRED_GLASS -> "Strak donker matglas met zachte vervaging, dunne glasranden en directe respons"
        }
    },
    glassThemeSectionTitle = "Glasthema",
    themeName = { style ->
        when (style) {
            GlassThemeStyle.OBSIDIAN -> "Obsidiaan"
            GlassThemeStyle.GRAPHITE -> "Grafiet"
            GlassThemeStyle.COBALT -> "Kobalt"
            GlassThemeStyle.PETROL -> "Petrol"
            GlassThemeStyle.INDIGO -> "Indigo"
            GlassThemeStyle.BORDEAUX -> "Bordeaux"
            GlassThemeStyle.PINE -> "Dennengroen"
            GlassThemeStyle.GLACIER -> "Gletsjer"
            GlassThemeStyle.AMETHYST -> "Amethist"
            GlassThemeStyle.TITANIUM -> "Titanium"
            GlassThemeStyle.COPPER -> "Koper"
        }
    },
    themeDescription = { style ->
        when (style) {
            GlassThemeStyle.OBSIDIAN -> "Puur AMOLED zwart met glacier-blauw accent"
            GlassThemeStyle.GRAPHITE -> "Neutraal leisteen met subtiele diepte"
            GlassThemeStyle.COBALT -> "Diep oceaanblauw met hemelsblauw accent"
            GlassThemeStyle.PETROL -> "Donker smaragdgroen met cyaan accent"
            GlassThemeStyle.INDIGO -> "Rijk nachtpaars met lavendel accent"
            GlassThemeStyle.BORDEAUX -> "Fluwelen bordeauxrood met zachte rozenrand"
            GlassThemeStyle.PINE -> "Diep bosgroen met frisse muntglans"
            GlassThemeStyle.GLACIER -> "Helder arctisch ijsglas met cyaan accent"
            GlassThemeStyle.AMETHYST -> "Koninklijk violet dat NS-geel laat stralen"
            GlassThemeStyle.TITANIUM -> "Geborsteld warm titanium met champagneglans"
            GlassThemeStyle.COPPER -> "Diep vulkanisch koper met warme terracotta-gloed"
        }
    },
)

val EnglishThemeStrings = ThemeStrings(
    designStyleSectionTitle = "Design Style",
    designStyleName = { style ->
        when (style) {
            UiDesignStyle.LIQUID_GLASS -> "Liquid Glass"
            UiDesignStyle.BLURRED_GLASS -> "Blurred Glass"
        }
    },
    designStyleDescription = { style ->
        when (style) {
            UiDesignStyle.LIQUID_GLASS -> "Layered 3D glass with refraction, lens pills, and buoyant motion"
            UiDesignStyle.BLURRED_GLASS -> "Sleek smoked glass with heavy blur, crisp glass rims, and taut response"
        }
    },
    glassThemeSectionTitle = "Glass Theme",
    themeName = { style ->
        when (style) {
            GlassThemeStyle.OBSIDIAN -> "Obsidian"
            GlassThemeStyle.GRAPHITE -> "Graphite"
            GlassThemeStyle.COBALT -> "Cobalt"
            GlassThemeStyle.PETROL -> "Petrol"
            GlassThemeStyle.INDIGO -> "Indigo"
            GlassThemeStyle.BORDEAUX -> "Bordeaux"
            GlassThemeStyle.PINE -> "Pine"
            GlassThemeStyle.GLACIER -> "Glacier"
            GlassThemeStyle.AMETHYST -> "Amethyst"
            GlassThemeStyle.TITANIUM -> "Titanium"
            GlassThemeStyle.COPPER -> "Copper"
        }
    },
    themeDescription = { style ->
        when (style) {
            GlassThemeStyle.OBSIDIAN -> "Pure AMOLED black with glacier blue accent"
            GlassThemeStyle.GRAPHITE -> "Neutral slate with subtle depth"
            GlassThemeStyle.COBALT -> "Deep oceanic blue with sky blue accent"
            GlassThemeStyle.PETROL -> "Dark emerald teal with cyan accent"
            GlassThemeStyle.INDIGO -> "Rich midnight purple with lavender accent"
            GlassThemeStyle.BORDEAUX -> "Velvet burgundy glass with soft rose rims"
            GlassThemeStyle.PINE -> "Deep forest emerald with mint-frost edges"
            GlassThemeStyle.GLACIER -> "Crisp Scandinavian ice glass with cyan accent"
            GlassThemeStyle.AMETHYST -> "Jewel-toned royal violet that makes NS yellow pop"
            GlassThemeStyle.TITANIUM -> "Brushed warm champagne titanium without olive cast"
            GlassThemeStyle.COPPER -> "Golden-hour volcanic copper with terracotta glow"
        }
    },
)

val AppStrings.themes: ThemeStrings
    get() = if (language == AppLanguage.EN) EnglishThemeStrings else DutchThemeStrings

val currentThemeStrings: ThemeStrings
    @Composable get() = currentStrings.themes
