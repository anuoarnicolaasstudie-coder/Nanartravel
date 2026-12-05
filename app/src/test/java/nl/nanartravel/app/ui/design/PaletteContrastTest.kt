package nl.nanartravel.app.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import nl.nanartravel.app.ui.kit.smokedInkFallback
import nl.nanartravel.app.ui.kit.smokedInkTint
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.atIntensity
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteContrastTest {
    private val darkGlass = Color(0xFF2A2A30)
    private val lightGlass = Color(0xFFDCDDE3)

    private fun linearize(channel: Float): Double =
        if (channel <= 0.04045f) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color): Double =
        0.2126 * linearize(color.red) + 0.7152 * linearize(color.green) + 0.0722 * linearize(color.blue)

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val opaqueFg = if (fg.alpha < 1f) fg.compositeOver(bg) else fg
        val l1 = luminance(opaqueFg)
        val l2 = luminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun assertContrast(label: String, fg: Color, bg: Color, minRatio: Double = 4.5) {
        val ratio = contrastRatio(fg, bg)
        assertTrue("$label contrast ${"%.2f".format(ratio)} < $minRatio", ratio >= minRatio)
    }

    @Test
    fun `obsidian dark palette meets WCAG 4_5 on canvas card and brightest glass`() {
        val c = ObsidianColors
        val bgs = listOf("canvas" to c.canvas, "card" to c.card.compositeOver(c.canvas), "glass" to darkGlass)
        val texts = listOf(
            "textPrimary" to c.textPrimary,
            "textSecondary" to c.textSecondary,
            "textTertiary" to c.textTertiary,
            "signal" to c.signal,
            "onTime" to c.onTime,
            "amber" to c.amber,
            "delayRed" to c.delayRed,
        )
        for ((bgName, bg) in bgs) {
            for ((fgName, fg) in texts) {
                assertContrast("Obsidian $fgName on $bgName", fg, bg)
            }
        }
        assertContrast("Obsidian onInk on ink", c.onInk, c.ink)
        assertContrast("Obsidian onSignal on signal", c.onSignal, c.signal)
    }

    @Test
    fun `porcelain light palette meets WCAG 4_5 on canvas card and brightest glass`() {
        val c = PorcelainColors
        val bgs = listOf("canvas" to c.canvas, "card" to c.card.compositeOver(c.canvas), "glass" to lightGlass)
        val texts = listOf(
            "textPrimary" to c.textPrimary,
            "textSecondary" to c.textSecondary,
            "textTertiary" to c.textTertiary,
            "signal" to c.signal,
            "onTime" to c.onTime,
            "amber" to c.amber,
            "delayRed" to c.delayRed,
        )
        for ((bgName, bg) in bgs) {
            for ((fgName, fg) in texts) {
                assertContrast("Porcelain $fgName on $bgName", fg, bg)
            }
        }
        assertContrast("Porcelain onInk on ink", c.onInk, c.ink)
        assertContrast("Porcelain onSignal on signal", c.onSignal, c.signal)
    }

    @Test
    fun `semantic 18 percent glass containers meet WCAG 4_5 across all backgrounds`() {
        val cases = listOf(
            "Obsidian" to (ObsidianColors to darkGlass),
            "Porcelain" to (PorcelainColors to lightGlass),
        )
        for ((themeName, pair) in cases) {
            val (c, glass) = pair
            val bgs = listOf("canvas" to c.canvas, "card" to c.card.compositeOver(c.canvas), "glass" to glass)
            val containers = listOf(
                Triple("signal", c.onSignalContainer, c.signalContainer),
                Triple("onTime", c.onOnTimeContainer, c.onTimeContainer),
                Triple("amber", c.onAmberContainer, c.amberContainer),
                Triple("delayRed", c.onDelayRedContainer, c.delayRedContainer),
            )
            for ((bgName, bg) in bgs) {
                for ((name, fg, tint) in containers) {
                    val surface = tint.compositeOver(bg)
                    assertContrast("$themeName ${name}Container on $bgName", fg, surface)
                }
            }
        }
    }

    @Test
    fun `canvas fields cap line colours to theme limits`() {
        val brightYellow = Color(0xFFFFD400)
        val dark = resolveCanvasFields(ObsidianColors, lineColor = brightYellow)
        val light = resolveCanvasFields(PorcelainColors, lineColor = brightYellow)
        assertTrue(dark.primary.alpha <= ObsidianColors.canvasFields.maxAlpha + 0.0001f)
        assertTrue(dark.secondary.alpha <= ObsidianColors.canvasFields.maxAlpha + 0.0001f)
        assertTrue(dark.foot.alpha <= ObsidianColors.canvasFields.maxAlpha + 0.0001f)
        assertTrue(light.primary.alpha <= PorcelainColors.canvasFields.maxAlpha + 0.0001f)
        assertTrue(light.secondary.alpha <= PorcelainColors.canvasFields.maxAlpha + 0.0001f)
        assertTrue(light.foot.alpha <= PorcelainColors.canvasFields.maxAlpha + 0.0001f)
    }

    @Test
    fun `smoked ink glass stays translucent and meets WCAG 4_5 across all themes and intensities`() {
        for (style in GlassThemeStyle.entries) {
            for (isDark in listOf(true, false)) {
                val c = resolveGlassPalette(style, isDark).toDesignColors()
                val backdrop = if (isDark) Color.Black else Color.White
                for (intensity in GlassIntensity.entries) {
                    val effective = smokedInkTint(c.ink, c.isDark, intensity, hasBackdrop = false).atIntensity(intensity)
                    assertTrue("${style.name}-$isDark-${intensity.name} alpha ${effective.alpha} >= 0.90f", effective.alpha < 0.90f)
                    val surface = effective.compositeOver(backdrop)
                    assertContrast("${style.name}-$isDark-${intensity.name} onInk", c.onInk, surface)
                }
                val fallback = smokedInkFallback(c.ink, c.isDark)
                assertTrue("${style.name}-$isDark smokedInkFallback must be opaque", fallback.alpha >= 0.999f)
                assertContrast("${style.name}-$isDark smokedInkFallback onInk", c.onInk, fallback)
            }
        }
    }

    @Test
    fun `all 11 glass palettes meet WCAG 4_5 on canvas and card surfaces`() {
        for (style in GlassThemeStyle.entries) {
            for (isDark in listOf(true, false)) {
                val p = resolveGlassPalette(style, isDark)
                val c = p.toDesignColors()
                val label = "${style.name}-${if (isDark) "Dark" else "Light"}"
                val bgs = listOf("canvas" to c.canvas, "card" to c.card.compositeOver(c.canvas))
                val fgs = listOf(
                    "textPrimary" to c.textPrimary,
                    "textSecondary" to c.textSecondary,
                    "textTertiary" to c.textTertiary,
                    "signal" to c.signal,
                )
                for ((bgName, bg) in bgs) {
                    for ((fgName, fg) in fgs) {
                        assertContrast("$label $fgName on $bgName", fg, bg)
                    }
                }
                assertContrast("$label onSignal on signal", c.onSignal, c.signal)
            }
        }
    }
}
