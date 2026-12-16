package nl.nanartravel.app.ui.design

import androidx.compose.ui.graphics.Color
import nl.nanartravel.app.ui.liquid.GlassIntensity
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeContrastTest {

    private fun linearize(channel: Float): Double =
        if (channel <= 0.04045f) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color): Double =
        0.2126 * linearize(color.red) + 0.7152 * linearize(color.green) + 0.0722 * linearize(color.blue)

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = luminance(fg)
        val l2 = luminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    @Test
    fun chromeTextKeepsWcag4_5OverExtremeBackdropsInBothThemes() {
        val backdrops = listOf(
            "NS yellow" to Color(0xFFFFC917),
            "Red" to Color(0xFFE0241B),
            "White" to Color.White,
            "Black" to Color.Black,
        )
        val themes = listOf(
            "Obsidian" to ObsidianColors,
            "Porcelain" to PorcelainColors,
        )
        for ((themeName, colors) in themes) {
            for ((bgName, backdrop) in backdrops) {
                val composited = compositeChromeColor(backdrop, colors)
                val primaryRatio = contrastRatio(colors.textPrimary, composited)
                val secondaryRatio = contrastRatio(colors.textSecondary, composited)
                assertTrue(
                    "$themeName textPrimary on $bgName ($composited) ratio ${"%.2f".format(primaryRatio)} < 4.5",
                    primaryRatio >= 4.5,
                )
                assertTrue(
                    "$themeName textSecondary on $bgName ($composited) ratio ${"%.2f".format(secondaryRatio)} < 4.5",
                    secondaryRatio >= 4.5,
                )
            }
        }
    }

    @Test
    fun chromeTextKeepsWcag4_5AcrossAllGlassThemeStyles() {
        val backdrops = listOf(
            "NS yellow" to Color(0xFFFFC917),
            "Red" to Color(0xFFE0241B),
            "White" to Color.White,
            "Black" to Color.Black,
        )
        for (style in GlassThemeStyle.entries) {
            for (isDark in listOf(true, false)) {
                val colors = resolveGlassPalette(style, isDark).toDesignColors()
                val label = "${style.name}-${if (isDark) "Dark" else "Light"}"
                for ((bgName, backdrop) in backdrops) {
                    val composited = compositeChromeColor(backdrop, colors)
                    val primaryRatio = contrastRatio(colors.textPrimary, composited)
                    val secondaryRatio = contrastRatio(colors.textSecondary, composited)
                    assertTrue(
                        "$label textPrimary on $bgName ($composited) ratio ${"%.2f".format(primaryRatio)} < 4.5",
                        primaryRatio >= 4.5,
                    )
                    assertTrue(
                        "$label textSecondary on $bgName ($composited) ratio ${"%.2f".format(secondaryRatio)} < 4.5",
                        secondaryRatio >= 4.5,
                    )
                }
            }
        }
    }

    @Test
    fun lowPowerOpaqueFallbacksMeetWcag4_5AndMatchThemeAcrossAllStyles() {
        val obsidianDark = resolveGlassPalette(GlassThemeStyle.OBSIDIAN, isDark = true).toDesignColors()
        for (style in GlassThemeStyle.entries) {
            for (isDark in listOf(true, false)) {
                val c = resolveGlassPalette(style, isDark).toDesignColors()
                val label = "${style.name}-${if (isDark) "Dark" else "Light"}"
                val surfaces = listOf(
                    "chromeFallback" to c.chromeFallback,
                    "dockFallback" to c.dockFallback,
                    "panelFallback" to c.panelFallback,
                    "sheetFallback" to c.sheetFallback,
                    "lensFallback" to c.lensFallback,
                )
                for ((name, surface) in surfaces) {
                    assertTrue("$label $name must be opaque (alpha=${surface.alpha})", surface.alpha >= 0.999f)
                    val primaryRatio = contrastRatio(c.textPrimary, surface)
                    val secondaryRatio = contrastRatio(c.textSecondary, surface)
                    assertTrue("$label textPrimary on $name ratio ${"%.2f".format(primaryRatio)} < 4.5", primaryRatio >= 4.5)
                    assertTrue("$label textSecondary on $name ratio ${"%.2f".format(secondaryRatio)} < 4.5", secondaryRatio >= 4.5)
                }
                if (isDark && style != GlassThemeStyle.OBSIDIAN) {
                    assertTrue(
                        "$label dockFallback should reflect theme hue instead of Obsidian grey",
                        c.dockFallback != obsidianDark.dockFallback,
                    )
                }
            }
        }
    }

    @Test
    fun blurredGlassChromeTextKeepsWcag4_5AcrossAllGlassThemeStyles() {
        val backdrops = listOf(
            "NS yellow" to Color(0xFFFFC917),
            "Red" to Color(0xFFE0241B),
            "White" to Color.White,
            "Black" to Color.Black,
        )
        for (style in GlassThemeStyle.entries) {
            for (isDark in listOf(true, false)) {
                val colors = resolveGlassPalette(style, isDark).toDesignColors(UiDesignStyle.BLURRED_GLASS)
                val label = "BLURRED-${style.name}-${if (isDark) "Dark" else "Light"}"
                for (intensity in GlassIntensity.entries) {
                    for ((bgName, backdrop) in backdrops) {
                        val composited = compositeChromeColor(
                            backdrop = backdrop,
                            colors = colors,
                            intensity = intensity,
                            designStyle = UiDesignStyle.BLURRED_GLASS,
                        )
                        val primaryRatio = contrastRatio(colors.textPrimary, composited)
                        val secondaryRatio = contrastRatio(colors.textSecondary, composited)
                        assertTrue(
                            "$label/${intensity.name} textPrimary on $bgName ($composited) ratio ${"%.2f".format(primaryRatio)} < 4.5",
                            primaryRatio >= 4.5,
                        )
                        assertTrue(
                            "$label/${intensity.name} textSecondary on $bgName ($composited) ratio ${"%.2f".format(secondaryRatio)} < 4.5",
                            secondaryRatio >= 4.5,
                        )
                    }
                }
                val fallbacks = listOf(
                    "chromeFallback" to colors.chromeFallback,
                    "dockFallback" to colors.dockFallback,
                    "panelFallback" to colors.panelFallback,
                    "controlFallback" to colors.controlFallback,
                    "sheetFallback" to colors.sheetFallback,
                )
                for ((name, surface) in fallbacks) {
                    assertTrue("$label $name must be opaque (alpha=${surface.alpha})", surface.alpha >= 0.999f)
                    val primaryRatio = contrastRatio(colors.textPrimary, surface)
                    val secondaryRatio = contrastRatio(colors.textSecondary, surface)
                    assertTrue("$label textPrimary on $name ratio ${"%.2f".format(primaryRatio)} < 4.5", primaryRatio >= 4.5)
                    assertTrue("$label textSecondary on $name ratio ${"%.2f".format(secondaryRatio)} < 4.5", secondaryRatio >= 4.5)
                }
            }
        }
    }
}
