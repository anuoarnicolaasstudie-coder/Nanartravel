package nl.nanartravel.app.widget

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import nl.nanartravel.app.R
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.resolveGlassPalette

/** The app's `Nanar.colors` that a widget uses, with a tintable glass surface and high-contrast text. */
data class WidgetPalette(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val accent: Int,
    val amber: Int,
    val red: Int,
    val green: Int,
    /** An opaque capsule for a walk, where a line badge has its line's colour. */
    val walkPill: Int,
    val card: Int,
    val chip: Int,
    /** Base RGB surface colour (alpha applied separately for One UI blur). */
    val surfaceRgb: Int = 0x141416,
)

val DarkWidgetPalette = WidgetPalette(
    primary = 0xFFFFFFFF.toInt(),
    secondary = 0xFFB4B4BC.toInt(),
    tertiary = 0xFF9A9AA2.toInt(),
    accent = 0xFF5AA9FF.toInt(),
    amber = 0xFFFFB547.toInt(),
    red = 0xFFFF6B61.toInt(),
    green = 0xFF34D399.toInt(),
    walkPill = 0xFF2C2C33.toInt(),
    card = R.drawable.widget_bg_dark,
    chip = R.drawable.widget_chip_dark,
    surfaceRgb = 0x141416,
)

val LightWidgetPalette = WidgetPalette(
    primary = 0xFF0A0A0C.toInt(),
    secondary = 0xFF45454D.toInt(),
    tertiary = 0xFF5A5A63.toInt(),
    accent = 0xFF0055C8.toInt(),
    amber = 0xFF845000.toInt(),
    red = 0xFFB21E29.toInt(),
    green = 0xFF066A36.toInt(),
    walkPill = 0xFFE2E3E8.toInt(),
    card = R.drawable.widget_bg_light,
    chip = R.drawable.widget_chip_light,
    surfaceRgb = 0xF6F7F9,
)

/** Maps one of the app's 11 [GlassThemeStyle] palettes into a high-contrast [WidgetPalette]. */
internal fun widgetPaletteFor(style: GlassThemeStyle, isDark: Boolean): WidgetPalette {
    if (style == GlassThemeStyle.OBSIDIAN) return if (isDark) DarkWidgetPalette else LightWidgetPalette
    val glass = resolveGlassPalette(style, isDark)
    val base = if (isDark) DarkWidgetPalette else LightWidgetPalette
    val surfaceArgb = (if (isDark) glass.floatingSurfaceFill else glass.surfaceFill).toArgb()
    return base.copy(
        primary = glass.textPrimary.toArgb(),
        secondary = glass.textSecondary.toArgb(),
        tertiary = glass.textTertiary.toArgb(),
        accent = glass.uiAccent.toArgb(),
        surfaceRgb = surfaceArgb and 0x00FFFFFF,
    )
}

internal fun surfaceColorWithAlpha(surfaceRgb: Int, alpha: Int): Int =
    (alpha.coerceIn(0, 255) shl 24) or (surfaceRgb and 0x00FFFFFF)

/**
 * The app's theme setting (or per-widget override) on a widget.
 *
 * Uses [R.drawable.widget_bg_tintable] tinted via `backgroundTintList` with alpha strictly in `1..254`
 * when [useBlurGlass] is enabled so One UI Home applies native frosted wallpaper blur behind `@android:id/background`.
 */
class WidgetTheme private constructor(
    private val forced: WidgetPalette?,
    private val lightPalette: WidgetPalette,
    private val darkPalette: WidgetPalette,
    private val now: WidgetPalette,
    private val backgroundAlpha: Int,
) {
    private fun color(views: RemoteViews, id: Int, method: String, pick: (WidgetPalette) -> Int) {
        when {
            forced != null -> views.setInt(id, method, pick(forced))
            else -> views.setColorInt(id, method, pick(lightPalette), pick(darkPalette))
        }
    }

    fun text(views: RemoteViews, id: Int, pick: (WidgetPalette) -> Int) = color(views, id, "setTextColor", pick)

    fun tint(views: RemoteViews, id: Int, pick: (WidgetPalette) -> Int) = color(views, id, "setColorFilter", pick)

    fun card(views: RemoteViews, id: Int = android.R.id.background) {
        views.setInt(id, "setBackgroundResource", R.drawable.widget_bg_tintable)
        if (forced != null) {
            val argb = surfaceColorWithAlpha(forced.surfaceRgb, backgroundAlpha)
            views.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(argb))
        } else {
            val lightArgb = surfaceColorWithAlpha(lightPalette.surfaceRgb, backgroundAlpha)
            val darkArgb = surfaceColorWithAlpha(darkPalette.surfaceRgb, backgroundAlpha)
            views.setColorStateList(
                id,
                "setBackgroundTintList",
                ColorStateList.valueOf(lightArgb),
                ColorStateList.valueOf(darkArgb),
            )
        }
    }

    fun chip(views: RemoteViews, id: Int) {
        forced?.let { views.setInt(id, "setBackgroundResource", it.chip) }
    }

    companion object {
        fun of(context: Context, mode: AppearanceMode): WidgetTheme =
            of(context = context, appAppearance = mode, appGlassStyle = GlassThemeStyle.OBSIDIAN)

        fun of(
            context: Context,
            appAppearance: AppearanceMode,
            appGlassStyle: GlassThemeStyle,
            appearanceOverride: AppearanceMode? = null,
            glassStyleOverride: GlassThemeStyle? = null,
            useBlurGlass: Boolean = true,
            opacityPercent: Int = DEFAULT_OPACITY_PERCENT,
        ): WidgetTheme {
            val effectiveMode = appearanceOverride ?: appAppearance
            val effectiveStyle = glassStyleOverride ?: appGlassStyle
            val lightPalette = widgetPaletteFor(effectiveStyle, isDark = false)
            val darkPalette = widgetPaletteFor(effectiveStyle, isDark = true)
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            val now = if (night) darkPalette else lightPalette
            val forced = when (effectiveMode) {
                AppearanceMode.SYSTEM -> null
                AppearanceMode.DARK_AMOLED -> darkPalette
                AppearanceMode.LIGHT -> lightPalette
            }
            val alpha = resolvedBackgroundAlpha(useBlurGlass, opacityPercent)
            return WidgetTheme(
                forced = forced,
                lightPalette = lightPalette,
                darkPalette = darkPalette,
                now = now,
                backgroundAlpha = alpha,
            )
        }
    }
}
