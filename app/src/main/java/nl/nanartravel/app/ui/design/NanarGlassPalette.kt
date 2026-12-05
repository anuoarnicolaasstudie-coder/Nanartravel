package nl.nanartravel.app.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Selectable Liquid Glass theme styles. */
enum class GlassThemeStyle {
    OBSIDIAN,
    GRAPHITE,
    COBALT,
    PETROL,
    INDIGO,
    BORDEAUX,
    PINE,
    GLACIER,
    AMETHYST,
    TITANIUM,
    COPPER,
}

/** Ambient radial glow colors for canvas background. Null for OLED black (Obsidian dark). */
@Immutable
data class AmbientGlowTokens(
    val primary: Color,
    val secondary: Color,
)

/**
 * Tokens defining a Liquid Glass theme palette in Dark or Light mode.
 */
@Immutable
data class NanarGlassPalette(
    val style: GlassThemeStyle,
    val isDark: Boolean,
    val canvas: Color,
    val ambientGlow: AmbientGlowTokens?,
    val surfaceFill: Color,
    val surfaceFillElevated: Color,
    val floatingSurfaceFill: Color,
    val specularRimTop: Color,
    val specularRimBottom: Color,
    val hairline: Color,
    val borderGradient: List<Color>,
    val uiAccent: Color,
    val uiAccentContainer: Color,
    val onUiAccent: Color,
    val glassPillActiveFill: Color,
    val glassPillActiveBorder: Color,
    val previewDots: List<Color>,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
)

val LocalNanarGlassPalette = staticCompositionLocalOf { ObsidianDarkPalette }

val NanarDesign.glass: NanarGlassPalette
    @Composable @ReadOnlyComposable get() = LocalNanarGlassPalette.current
